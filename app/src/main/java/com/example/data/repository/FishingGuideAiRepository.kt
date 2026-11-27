package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.remote.CatchRecord
import com.example.data.remote.CommunityCatchPost
import com.example.data.remote.LocationFishSpecies
import com.example.data.remote.LocationRegulationSummary
import com.example.data.remote.LocationStockingReport
import com.example.data.remote.LocationWaterConditions
import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.NearbyWatersMerger
import com.example.data.remote.OpenMeteoClient
import com.example.data.remote.OverpassLookupResult
import com.example.data.remote.OverpassNearbyWatersClient
import com.example.data.remote.SolunarCalculator
import com.example.data.remote.SpeciesRegulationRule
import com.example.data.remote.TackleItem
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.WeatherConditions
import com.example.data.remote.recordNonFatalError
import com.example.data.remote.SpotIntelFallback
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private const val TAG = "FishingGuideAI"

data class FishingGuideAdvice(
  val resolvedLocationLabel: String,
  val headline: String,
  val spotSummary: String,
  val targetSpecies: List<String>,
  val recommendedLure: String,
  val recommendedRigSetup: String,
  val weatherAndWaterAdvice: String,
  val spokenReply: String,
  val regsAndSafetyNote: String,
  val voiceAction: String,
  val spotWeatherSummary: String?,
  val resolvedLatitude: Double?,
  val resolvedLongitude: Double?,
)

data class LureVisionIdentification(
  val isLureDetected: Boolean = true,
  val name: String,
  val category: String, // "Soft Plastic", "Jig", "Crankbait", "Topwater", "Spinner / Spoon"
  val colorPattern: String,
  val weightOz: String,
  val targetDepth: String, // "SHALLOW", "MID", "DEEP"
  val weedless: Boolean,
  val clarityMatch: String, // "ALL", "CLEAR", "STAINED", "MURKY"
  val bestUseTip: String,
)

/**
 * Lightweight per-session fair-use guard so rapid duplicate taps don't burn Gemini quota.
 */
object AiFairUseGuard {
  private const val WINDOW_MS = 60 * 60 * 1000L
  private const val MAX_REQUESTS_PER_HOUR = 45
  private val recentTimestamps = ArrayDeque<Long>()

  @Synchronized
  fun tryAcquire(nowMillis: Long = System.currentTimeMillis()): Boolean {
    while (recentTimestamps.isNotEmpty() && nowMillis - recentTimestamps.first() > WINDOW_MS) {
      recentTimestamps.removeFirst()
    }
    if (recentTimestamps.size >= MAX_REQUESTS_PER_HOUR) return false
    recentTimestamps.addLast(nowMillis)
    return true
  }
}

class FishingGuideAiRepository {

  private val adviceSchema =
    Schema.obj(
      properties =
        mapOf(
          "resolvedLocationLabel" to
            Schema.string(
              description =
                "The target fishing destination, city landmark, or water body discussed (e.g., Buffalo Bayou, Lake Conroe, or Schuylkill River)."
            ),
          "headline" to
            Schema.string(description = "Short, actionable 4-8 word headline summarizing the briefing."),
          "spotSummary" to
            Schema.string(
              description =
                "Clear explanation of what is at that spot. If it is a dry urban landmark, clarify that and point out the closest real fishable rivers, lakes, bayous, or ponds nearby, plus structure, depth, and species."
            ),
          "targetSpecies" to
            Schema.array(
              items = Schema.string(),
              description = "2 to 4 likely fish species for that water and season.",
            ),
          "recommendedLure" to
            Schema.string(
              description =
                "Specific primary lure or bait (plus color) tailored to current weather, cloud cover, wind, and the angler's tacklebox if applicable."
            ),
          "recommendedRigSetup" to
            Schema.string(
              description =
                "Specific Rod, Reel, Line test, terminal weight/hook, and retrieve cadence."
            ),
          "weatherAndWaterAdvice" to
            Schema.string(
              description =
                "How current weather (barometric trend, wind, cloud cover, air/water temp, tides/solunar) shapes where fish hold and how to fish."
            ),
          "spokenReply" to
            Schema.string(
              description =
                "Conversational 2-3 sentence spoken answer suitable for Text-to-Speech while the angler has hands on a rod."
            ),
          "regsAndSafetyNote" to
            Schema.string(
              description =
                "Short reminder on state fishing license/local slot rules and any weather/wind/urban-water safety guidance."
            ),
          "voiceAction" to
            Schema.enumeration(
              values = listOf("NONE", "OPEN_MAP", "OPEN_LOG_CATCH", "OPEN_CAMERA_ID"),
              description =
                "Set OPEN_MAP if user explicitly asked to open the map, OPEN_LOG_CATCH if they asked to log a catch, OPEN_CAMERA_ID if they asked to open fish photo/camera identification, otherwise NONE.",
            ),
        ),
    )

  private val candidateModels = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-3.8-flash")

  private suspend fun generateJsonWithModelFallback(
    schema: Schema,
    invoke: suspend (com.google.firebase.ai.GenerativeModel) -> com.google.firebase.ai.type.GenerateContentResponse,
  ): com.google.firebase.ai.type.GenerateContentResponse {
    var lastError: Throwable? = null
    for (modelName in candidateModels) {
      try {
        val m =
          Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig =
              generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
              },
          )
        return invoke(m)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        lastError = e
        val msg = e.message.orEmpty()
        val retryableModelErr =
          msg.contains("not found", ignoreCase = true) ||
            msg.contains("404") ||
            msg.contains("endpoint", ignoreCase = true) ||
            msg.contains("not supported", ignoreCase = true) ||
            msg.contains("model", ignoreCase = true)
        if (!retryableModelErr) throw e
      }
    }
    throw (lastError ?: IllegalStateException("No compatible Gemini Flash model available."))
  }

  private val lureVisionSchema =
    Schema.obj(
      properties =
        mapOf(
          "isLureDetected" to
            Schema.boolean(
              description = "True if a fishing lure, soft plastic bait, rig, fly, float/popping cork, or terminal tackle is visible in the photo."
            ),
          "name" to
            Schema.string(
              description =
                "Specific angler name of the lure/rig (e.g., 'Hollow-Body Topwater Frog', 'ChatterBait Bladed Jig', 'Squarebill Crankbait 1.5', 'Texas-Rigged Senko', 'Double-Willow Spinnerbait', 'Popping Cork + Shrimp Rig', 'Gold Weedless Spoon', 'Football Jig')."
            ),
          "category" to
            Schema.enumeration(
              values = listOf("Soft Plastic", "Jig", "Crankbait", "Topwater", "Spinner / Spoon"),
              description = "Closest tacklebox category.",
            ),
          "colorPattern" to
            Schema.string(
              description =
                "Color pattern visible on the lure (e.g., 'Green Pumpkin', 'Chartreuse / White', 'Black & Blue', 'Sexy Shad', 'Gold Flash', 'Watermelon Red', 'Red Craw')."
            ),
          "weightOz" to
            Schema.string(
              description =
                "Estimated weight or length size label (e.g., '3/8 oz', '1/2 oz', '1/4 oz', '5 in')."
            ),
          "targetDepth" to
            Schema.enumeration(
              values = listOf("SHALLOW", "MID", "DEEP"),
              description = "Primary water column zone this lure fishes best.",
            ),
          "weedless" to
            Schema.boolean(
              description = "True if the lure is rigged weedless, hollow-body, skirted with weedguard, or single-hook grass-friendly; false if exposed trebles."
            ),
          "clarityMatch" to
            Schema.enumeration(
              values = listOf("ALL", "CLEAR", "STAINED", "MURKY"),
              description = "Water clarity where this lure color & vibration profile excels.",
            ),
          "bestUseTip" to
            Schema.string(
              description = "Concise 1-sentence retrieve & target cover tip for the angler's tacklebox notes."
            ),
        ),
    )

  suspend fun identifyLureFromUri(
    context: Context,
    photoUri: Uri,
  ): Result<LureVisionIdentification> {
    if (!AiFairUseGuard.tryAcquire()) {
      return Result.failure(
        IllegalStateException("Fair-use hourly AI scan limit reached. Wait a few minutes or enter lure details below.")
      )
    }
    return try {
      val bitmap =
        withContext(Dispatchers.IO) { decodeScaledBitmap(context, photoUri, maxEdgePx = 1024) }
          ?: return Result.failure(IllegalStateException("Could not decode the selected lure photo."))

      val prompt =
        "You are an expert tournament tackle specialist.\n" +
          "Inspect this tacklebox photo and identify the fishing lure, soft plastic, jig, crankbait, spinnerbait, spoon, topwater frog, or popping cork rig.\n" +
          "Examine body shape, diving bill/lip, metal blade (willow/Colorado/coffin chatter blade), skirt, hook style (offset EWG weedless, jighead + weedguard, trebles, hollow-body double hook), color pattern, and approximate size/weight.\n" +
          "If no lure or tackle is visible, set isLureDetected=false."

      val response =
        withTimeout(45_000L) {
          generateJsonWithModelFallback(lureVisionSchema) { m ->
            m.generateContent(
              content {
                image(bitmap)
                text(prompt)
              }
            )
          }
        }
      val jsonText =
        response.text?.takeIf { it.isNotBlank() }
          ?: return Result.failure(IllegalStateException("AI Vision returned an empty lure response."))
      val json = JSONObject(jsonText)
      val detected = json.optBoolean("isLureDetected", true)
      val validCategories = listOf("Soft Plastic", "Jig", "Crankbait", "Topwater", "Spinner / Spoon")
      val rawCat = json.optString("category", "Soft Plastic")
      val category = validCategories.firstOrNull { it.equals(rawCat, ignoreCase = true) } ?: "Soft Plastic"
      val rawDepth = json.optString("targetDepth", "MID").uppercase(Locale.US)
      val depth = if (rawDepth in listOf("SHALLOW", "MID", "DEEP")) rawDepth else "MID"
      val rawClarity = json.optString("clarityMatch", "ALL").uppercase(Locale.US)
      val clarity = if (rawClarity in listOf("ALL", "CLEAR", "STAINED", "MURKY")) rawClarity else "ALL"

      Result.success(
        LureVisionIdentification(
          isLureDetected = detected,
          name = json.optString("name", if (detected) "Identified Lure" else "").trim(),
          category = category,
          colorPattern = json.optString("colorPattern", "Natural").trim().ifBlank { "Natural" },
          weightOz = json.optString("weightOz", "3/8 oz").trim().ifBlank { "3/8 oz" },
          targetDepth = depth,
          weedless = json.optBoolean("weedless", false),
          clarityMatch = clarity,
          bestUseTip = json.optString("bestUseTip", "").trim(),
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Lure identification timed out", e)
      recordNonFatalError(TAG, e, "Lure identification timed out")
      Result.failure(IllegalStateException("Lure scan timed out. Please try again in good lighting."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Lure identification failed", e)
      recordNonFatalError(TAG, e, "Lure identification failed")
      Result.failure(e)
    }
  }

  private val waterBodyIntelSchema =
    Schema.obj(
      properties =
        mapOf(
          "locationName" to
            Schema.string(
              description =
                "City/region or specific waterbody name (e.g., 'Houston, TX' when located in Houston, 'Philadelphia, PA' when in Philly, or the exact lake/river/bayou name if searching a specific water)."
            ),
          "regionLabel" to
            Schema.string(
              description =
                "State/region and managing wildlife/fisheries agency (e.g., Texas Parks & Wildlife — Upper Gulf Coast, or Pennsylvania Fish & Boat Commission — Southeast Region)."
            ),
          "waterType" to
            Schema.string(
              description =
                "Water classification such as Bayous, Lakes & Coastal Bays, Tidal Rivers & Creeks, Freshwater Reservoir, or Coastal Saltwater."
            ),
          "hereSummary" to
            Schema.string(
              description =
                "Direct 2-sentence 'This is where you are, what is here, and how to catch them' welcome briefing tailored to this exact location and today's weather."
            ),
          "overview" to
            Schema.string(
              description =
                "Concise 1-2 sentence angling overview of the local fishery, access character, and seasonal bite pattern."
            ),
          "marineChartNote" to
            Schema.string(
              description =
                "1-2 sentence navigation, NOAA ENC marine chart, depth contour, shoal, tide channel, or dam/hazard note for boaters and shore anglers here."
            ),
          "nearbyWaters" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "name" to
                        Schema.string(
                          description = "Exact real name of a nearby lake, river, bayou, creek, reservoir, pond, or bay (e.g., Buffalo Bayou, Lake Houston, Galveston Bay, Schuylkill River, Delaware River, Wissahickon Creek)."
                        ),
                      "waterCategory" to
                        Schema.string(
                          description = "Short water type: Lake, River, Bayou, Creek, Bay, Reservoir, or Pond."
                        ),
                      "distanceLabel" to
                        Schema.string(
                          description = "Approximate distance & direction from the user's coordinates (e.g., '2 mi W', '15 mi NE', 'Right Here')."
                        ),
                      "latitude" to
                        Schema.double(
                          description = "Real approximate WGS84 latitude of this waterbody."
                        ),
                      "longitude" to
                        Schema.double(
                          description = "Real approximate WGS84 longitude of this waterbody."
                        ),
                      "keySpecies" to
                        Schema.array(
                          items = Schema.string(),
                          description = "3 to 5 primary fish species found in this specific lake/river/bayou.",
                        ),
                      "suggestedTackle" to
                        Schema.string(
                          description = "Exact recommended lure/bait, color, and rod/line/hook tackle to catch fish in this specific water right now."
                        ),
                      "accessNote" to
                        Schema.string(
                          description = "Brief public bank, pier, kayak, or boat ramp access note."
                        ),
                    ),
                ),
              description = "5 to 8 real nearby lakes, rivers, bayous, creeks, ponds, or bays within ~30 miles of the coordinates.",
            ),
          "species" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "speciesName" to Schema.string(description = "Common name of fish species present here."),
                      "abundance" to
                        Schema.string(
                          description = "e.g., Abundant, Common, Stocked, Seasonal, or Trophy Potential."
                        ),
                      "activityRating" to
                        Schema.enumeration(
                          values = listOf("Hot", "Active", "Moderate", "Slow"),
                          description = "Current expected activity based on season, barometer, and weather.",
                        ),
                      "bestBiteWindow" to
                        Schema.string(
                          description = "Best feeding period for this species today (e.g., Dawn 5:45-8:00 AM or Incoming Tide)."
                        ),
                      "holdingDepth" to
                        Schema.string(
                          description = "Likely depth & structure where this species holds right now (e.g., 8-14 ft rocky points or bayou eddies)."
                        ),
                      "topTechnique" to
                        Schema.string(
                          description = "Best specific lure or bait + color pattern for current conditions."
                        ),
                      "suggestedRig" to
                        Schema.string(
                          description = "Specific rod/reel/line test/hook/weight tackle setup to catch this species here."
                        ),
                    ),
                ),
              description = "5 to 7 key fish species found in this location's waters.",
            ),
          "waterConditions" to
            Schema.obj(
              properties =
                mapOf(
                  "clarity" to
                    Schema.string(
                      description = "Typical & current expected water clarity with visibility estimate (e.g., Stained Bayou 1-2 ft vis, or Clear 4-6 ft vis)."
                    ),
                  "flowOrTideSummary" to
                    Schema.string(
                      description = "Current flow/CFS character for rivers/bayous, tidal/current note for coastal waters, or basin stability for lakes."
                    ),
                  "bottomAndCover" to
                    Schema.string(
                      description = "Dominant bottom composition and cover (e.g., Cypress knees, bridge pilings, submerged timber, rocky shoals, oyster bars)."
                    ),
                  "depthProfile" to
                    Schema.string(
                      description = "Typical shallow-to-max depth range for this waterbody."
                    ),
                ),
              description = "Localized water condition characteristics.",
            ),
          "stockingStatusSummary" to
            Schema.string(
              description =
                "1-2 sentence summary of whether waters here are actively stocked by state hatcheries or managed as wild fisheries, naming the real state agency."
            ),
          "stockingReports" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "agency" to
                        Schema.string(description = "Real state wildlife agency (e.g., Texas Parks & Wildlife (TPWD), Pennsylvania Fish & Boat Commission (PFBC))."),
                      "speciesStocked" to
                        Schema.string(description = "Fish species stocked, surveyed, or targeted by habitat program."),
                      "quantityAndSize" to
                        Schema.string(description = "Typical stocking size/class or survey metric (e.g., Neighborhood Fishin' Rainbow Trout / Channel Catfish, or Wild Recruitment)."),
                      "scheduleOrDate" to
                        Schema.string(description = "Typical stocking window/cadence or survey season (e.g., Bi-weekly Winter Trout Dec-Mar, Spring Catfish, or Year-Round Wild Fishery). Do NOT invent fake exact future truck dates."),
                      "dropLocation" to
                        Schema.string(description = "Public park pond, boat ramp, creek section, or lake zone where stocking/habitat occurs."),
                      "reportType" to
                        Schema.enumeration(
                          values = listOf("STOCKING", "WILD_FISHERY", "BIO_SURVEY", "HABITAT"),
                          description = "STOCKING for hatchery plants, WILD_FISHERY for unstocked wild/coastal waters, BIO_SURVEY for biologist sampling, HABITAT for brush piles/reefs.",
                        ),
                      "notes" to
                        Schema.string(description = "Actionable angler takeaway from the stocking or fisheries report."),
                    ),
                ),
              description = "2 to 4 realistic location-specific stocking, biologist survey, habitat, or wild fishery management reports.",
            ),
          "regulations" to
            Schema.obj(
              properties =
                mapOf(
                  "agency" to
                    Schema.string(
                      description = "Governing state/regional wildlife & fisheries agency (e.g., Texas Parks & Wildlife Department (TPWD), Pennsylvania Fish & Boat Commission (PFBC))."
                    ),
                  "licenseNote" to
                    Schema.string(
                      description = "Short fishing license, trout stamp, or saltwater endorsement reminder for this location."
                    ),
                  "seasonStatus" to
                    Schema.string(
                      description = "Current general fishing season status (e.g., Open Year-Round — Verify Trout Stocked Waters)."
                    ),
                  "sanctuaryOrSpecialNote" to
                    Schema.string(
                      description = "Any local catch-and-release zones, consumption advisories, or special waterway rules."
                    ),
                  "speciesRules" to
                    Schema.array(
                      items =
                        Schema.obj(
                          properties =
                            mapOf(
                              "speciesName" to Schema.string(description = "Fish species common name."),
                              "waterType" to
                                Schema.enumeration(
                                  values = listOf("Freshwater", "Saltwater"),
                                  description = "Freshwater or Saltwater.",
                                ),
                              "minLengthIn" to
                                Schema.double(
                                  description = "Minimum legal harvest length in inches (0 if no minimum length).",
                                ),
                              "maxLengthIn" to
                                Schema.double(
                                  description = "Maximum legal slot length in inches (0 if no max length limit).",
                                ),
                              "slotProtected" to
                                Schema.boolean(
                                  description = "True if fish INSIDE [minLengthIn..maxLengthIn] must be released (protected slot); false if min..max is a harvestable slot.",
                                ),
                              "seasonOpen" to
                                Schema.boolean(description = "True if harvest season is generally open today."),
                              "dailyBagLimit" to
                                Schema.string(description = "Daily bag limit label (e.g., '5/day', '3/day', '25/day')."),
                              "ruleSummary" to
                                Schema.string(description = "Concise 1-line summary of size & bag limits."),
                              "specialException" to
                                Schema.string(description = "Any trophy tag, barbless hook, or local exception note."),
                            ),
                        ),
                      description = "4 to 6 key local species regulation rules for this exact state/region.",
                    ),
                ),
              description = "Localized fishing regulations, license notes, and per-species size/bag rules for this exact location.",
            ),
        ),
    )

  suspend fun fetchLocationWaterBodyIntel(
    locationLabel: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
    onOsmReady: ((WaterBodyIntelligence) -> Unit)? = null,
  ): Result<WaterBodyIntelligence> {
    val osmLookup =
      try {
        OverpassNearbyWatersClient.shared.fetchNearbyWaters(lat, lon)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Overpass nearby-water lookup failed for $locationLabel", e)
        recordNonFatalError(TAG, e, "Overpass nearby-water lookup failed")
        OverpassLookupResult(
          waters = emptyList(),
          errorMessage = "Couldn't load nearby lakes and ponds from OpenStreetMap. ${e.message ?: "Please try again."}",
        )
      }

    // Show OSM waters immediately. Gemini species/tackle enrichment must not block the list.
    if (osmLookup.waters.isNotEmpty()) {
      onOsmReady?.invoke(
        partialIntelFromOverpass(
          locationLabel,
          lat,
          lon,
          weather,
          osmLookup,
          "Nearby waters are from OpenStreetMap. Species and tackle tips are still loading.",
        )
      )
    }

    return try {
      val dateStr = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date())
      val prompt = buildString {
        appendLine("You are Angler Command's local fishing guide & fisheries biologist engine.")
        appendLine("An angler just opened the app at this location and wants to immediately know: 'This is where you are, these are the lakes/rivers/bayous/creeks/bays here, these are the fish in them, and this is the exact tackle to catch them.'")
        appendLine()
        appendLine("Target Location: $locationLabel")
        appendLine("Coordinates: ${String.format(Locale.US, "%.4f, %.4f", lat, lon)}")
        appendLine("Date: $dateStr")
        appendLine()
        appendLine("=== LIVE OPEN-METEO & SOLUNAR TELEMETRY ===")
        appendLine("Sky & Rain: ${weather.conditionLabel}, cloud cover ${weather.cloudCoverPercent}%, rain ${weather.rainIntensity}")
        appendLine("Air Temp: ${weather.airTempF.roundToInt()}°F | Est. Surface Water Temp: ${weather.estimatedWaterTempF.roundToInt()}°F")
        appendLine("Wind: ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection} (gusts ${weather.windGustsMph.roundToInt()} mph), est. wave ${weather.waveHeightFt} ft")
        appendLine("Barometer: ${weather.pressureInHg} inHg (${weather.pressureTrend} — ${weather.frontPhase})")
        appendLine("Solunar: ${weather.moonPhase} (${weather.moonIlluminationPercent}%), Bite Score ${weather.biteScore}/100 (${weather.biteRating}), Major Window ${weather.majorBiteWindow}")
        appendLine()
        appendLine("Instructions:")
        appendLine("1. Populate 'nearbyWaters' with 5 to 8 REAL local lakes, rivers, bayous, creeks, ponds, reservoirs, or coastal bays around these coordinates (with accurate lat/lon coordinates so we can drop map pins on them!). For example, around Houston TX include waters like Buffalo Bayou, Lake Houston, Lake Conroe, Clear Lake, Galveston Bay, Sheldon Lake, Brazos River; around Philadelphia PA include Schuylkill River, Delaware River, Wissahickon Creek, Pennypack Creek, FDR Park Lakes, Marsh Creek Lake.")
        appendLine("2. For every nearby waterbody AND every species in 'species', give specific, actionable suggested tackle (exact lures/baits, colors, rod power, line test, hook/weight rig).")
        appendLine("3. Write 'hereSummary' as a crisp 2-sentence welcome telling the angler right where they are, the top nearby waters/species, and the #1 tackle setup to tie on today.")
        appendLine("4. For 'stockingReports': identify the real state wildlife/fisheries agency for those coordinates (e.g., TPWD in Texas, PFBC in Pennsylvania). Include authentic local stocking programs (e.g., TPWD Neighborhood Fishin' winter rainbow trout / channel catfish, PFBC spring trout stockings) or mark wild/coastal fisheries honestly as WILD_FISHERY / BIO_SURVEY / HABITAT without inventing fake exact future truck dates.")
        appendLine("5. Populate 'regulations' with accurate state/regional fishing rules for those coordinates (agency, license/stamp note, season status, special waterway notes, and 4 to 6 speciesRules with realistic min/max length limits in inches and daily bag limits so the Quick-Measure Ruler & Catch Limit Reminder work accurately here) plus a practical 'marineChartNote' covering depth contours, channels, hazards, or NOAA marine chart guidance.")
      }

      val response =
        withTimeout(60_000L) {
          generateJsonWithModelFallback(waterBodyIntelSchema) { m ->
            m.generateContent(prompt)
          }
        }

      val jsonText =
        response.text?.takeIf { it.isNotBlank() }
      if (jsonText == null) {
        return Result.success(
          partialIntelFromOverpass(
            locationLabel,
            lat,
            lon,
            weather,
            osmLookup,
            SpotIntelFallback.noteForGeminiFailure(
              hasOsmWaters = osmLookup.waters.isNotEmpty(),
              osmLookupError = osmLookup.errorMessage,
            ),
          )
        )
      }

      val json = JSONObject(jsonText)
      val resolvedName = json.optString("locationName", locationLabel).ifBlank { locationLabel }
      val regionLabel = json.optString("regionLabel", "Local Fisheries District")
      val waterType = json.optString("waterType", "Freshwater")
      val hereSummary =
        json.optString("hereSummary", "").ifBlank {
          "You're near $resolvedName ($regionLabel). Check the local waters, target species, and suggested tackle below."
        }
      val overview = json.optString("overview", "")

      val nearbyJson = json.optJSONArray("nearbyWaters")
      val nearbyWatersList = buildList {
        if (nearbyJson != null) {
          for (i in 0 until nearbyJson.length()) {
            val obj = nearbyJson.optJSONObject(i) ?: continue
            val wName = obj.optString("name").trim()
            if (wName.isBlank()) continue
            val spArr = obj.optJSONArray("keySpecies")
            val keySp = buildList {
              if (spArr != null) {
                for (j in 0 until spArr.length()) {
                  val s = spArr.optString(j).trim()
                  if (s.isNotBlank()) add(s)
                }
              }
            }
            val wLat = obj.optDouble("latitude", lat).takeIf { !it.isNaN() && it in -90.0..90.0 } ?: lat
            val wLon = obj.optDouble("longitude", lon).takeIf { !it.isNaN() && it in -180.0..180.0 } ?: lon
            add(
              NearbyWaterBody(
                name = wName,
                waterCategory = obj.optString("waterCategory", "Waterbody"),
                distanceLabel = obj.optString("distanceLabel", "Nearby"),
                latitude = wLat,
                longitude = wLon,
                keySpecies = keySp,
                suggestedTackle = obj.optString("suggestedTackle", "Medium spinning rod, 12lb line, jig or swimbait"),
                accessNote = obj.optString("accessNote", "Public shoreline & launch access"),
              )
            )
          }
        }
      }

      val speciesJson = json.optJSONArray("species")
      val speciesList = buildList {
        if (speciesJson != null) {
          for (i in 0 until speciesJson.length()) {
            val obj = speciesJson.optJSONObject(i) ?: continue
            val name = obj.optString("speciesName").trim()
            if (name.isBlank()) continue
            add(
              LocationFishSpecies(
                speciesName = name,
                abundance = obj.optString("abundance", "Common"),
                activityRating = obj.optString("activityRating", "Active"),
                bestBiteWindow = obj.optString("bestBiteWindow", weather.majorBiteWindow),
                holdingDepth = obj.optString("holdingDepth", "6–15 ft structure"),
                topTechnique = obj.optString("topTechnique", "Jig or Swimbait"),
                suggestedRig = obj.optString("suggestedRig", "7' Medium spinning/casting rod, 12–15lb line"),
              )
            )
          }
        }
      }

      val wcObj = json.optJSONObject("waterConditions")
      val waterConditions =
        LocationWaterConditions(
          waterType = waterType,
          waterTempF = weather.estimatedWaterTempF,
          clarity = wcObj?.optString("clarity", "Moderate visibility") ?: "Moderate visibility",
          surfaceAndWave =
            "${weather.waveHeightFt} ft chop • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection}",
          flowOrTideSummary =
            wcObj?.optString("flowOrTideSummary", "${weather.tideForecast.stage} (${weather.tideForecast.heightFt} ft)")
              ?: "${weather.tideForecast.stage} (${weather.tideForecast.heightFt} ft)",
          pressureAndFront = "${weather.pressureInHg} inHg (${weather.pressureTrend}) • ${weather.frontPhase}",
          bottomAndCover = wcObj?.optString("bottomAndCover", "Mixed rock, sand & shoreline cover")
            ?: "Mixed rock, sand & shoreline cover",
          depthProfile = wcObj?.optString("depthProfile", "Variable shallow flats to channel drops")
            ?: "Variable shallow flats to channel drops",
        )

      val stockingJson = json.optJSONArray("stockingReports")
      val stockingReports = buildList {
        if (stockingJson != null) {
          for (i in 0 until stockingJson.length()) {
            val obj = stockingJson.optJSONObject(i) ?: continue
            val sp = obj.optString("speciesStocked").trim()
            if (sp.isBlank()) continue
            add(
              LocationStockingReport(
                agency = obj.optString("agency", regionLabel),
                speciesStocked = sp,
                quantityAndSize = obj.optString("quantityAndSize", "Seasonal Program"),
                scheduleOrDate = obj.optString("scheduleOrDate", "Seasonal"),
                dropLocation = obj.optString("dropLocation", resolvedName),
                reportType = obj.optString("reportType", "STOCKING"),
                notes = obj.optString("notes", ""),
              )
            )
          }
        }
      }

      val stockingSummary =
        json.optString("stockingStatusSummary", "").ifBlank {
          "Regional fisheries management & stocking overview for $resolvedName."
        }
      val marineChartNote = json.optString("marineChartNote", "").trim()

      val regObj = json.optJSONObject("regulations")
      val parsedRegulations =
        if (regObj != null) {
          val rulesArr = regObj.optJSONArray("speciesRules")
          val rulesList = buildList {
            if (rulesArr != null) {
              for (i in 0 until rulesArr.length()) {
                val rObj = rulesArr.optJSONObject(i) ?: continue
                val spName = rObj.optString("speciesName").trim()
                if (spName.isBlank()) continue
                val minLen = rObj.optDouble("minLengthIn", 0.0).takeIf { !it.isNaN() && it > 0.5 }
                val maxLen = rObj.optDouble("maxLengthIn", 0.0).takeIf { !it.isNaN() && it > 0.5 }
                add(
                  SpeciesRegulationRule(
                    speciesName = spName,
                    waterType = rObj.optString("waterType", "Freshwater").ifBlank { "Freshwater" },
                    minLengthIn = minLen,
                    maxLengthIn = maxLen,
                    slotProtected = rObj.optBoolean("slotProtected", false),
                    seasonOpen = rObj.optBoolean("seasonOpen", true),
                    dailyBagLimit = rObj.optString("dailyBagLimit", "Check local bag limit").ifBlank { "Check local limit" },
                    ruleSummary = rObj.optString("ruleSummary", "Verify current state size & bag limits."),
                    specialException = rObj.optString("specialException", ""),
                  )
                )
              }
            }
          }
          LocationRegulationSummary(
            agency = regObj.optString("agency", regionLabel).ifBlank { regionLabel },
            licenseNote =
              regObj.optString("licenseNote", "Valid state fishing license required.")
                .ifBlank { "Valid state fishing license required." },
            seasonStatus = regObj.optString("seasonStatus", "Verify active season dates").ifBlank { "Open — verify local dates" },
            sanctuaryOrSpecialNote =
              regObj.optString("sanctuaryOrSpecialNote", "Check posted waterway signage for local special regulations."),
            speciesRules = rulesList,
          )
        } else {
          null
        }

      val merged = mergeNearbyWaters(osmLookup, nearbyWatersList)
      Result.success(
        WaterBodyIntelligence(
          locationName = resolvedName,
          regionLabel = regionLabel,
          latitude = lat,
          longitude = lon,
          waterType = waterType,
          hereSummary = hereSummary,
          overview = overview,
          marineChartNote = marineChartNote,
          nearbyWaters = merged.waters,
          species = speciesList,
          waterConditions = waterConditions,
          regulations = parsedRegulations,
          stockingStatusSummary = stockingSummary,
          stockingReports = stockingReports,
          isPresetOffline = false,
          nearbyWatersSource = merged.source,
          nearbyWatersLookupNote = merged.note,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "WaterBody intel timed out for $locationLabel", e)
      recordNonFatalError(TAG, e, "WaterBody intel timed out")
      Result.success(
        partialIntelFromOverpass(
          locationLabel,
          lat,
          lon,
          weather,
          osmLookup,
          SpotIntelFallback.noteForGeminiFailure(
            hasOsmWaters = osmLookup.waters.isNotEmpty(),
            osmLookupError = osmLookup.errorMessage,
          ),
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "WaterBody intel failed for $locationLabel", e)
      recordNonFatalError(TAG, e, "WaterBody intel failed")
      Result.success(
        partialIntelFromOverpass(
          locationLabel,
          lat,
          lon,
          weather,
          osmLookup,
          SpotIntelFallback.noteForGeminiFailure(
            hasOsmWaters = osmLookup.waters.isNotEmpty(),
            osmLookupError = osmLookup.errorMessage,
          ),
        )
      )
    }
  }

  private data class MergedNearbyWaters(
    val waters: List<NearbyWaterBody>,
    val source: String,
    val note: String?,
  )

  private fun mergeNearbyWaters(
    osmLookup: OverpassLookupResult,
    geminiWaters: List<NearbyWaterBody>,
  ): MergedNearbyWaters {
    val merged = NearbyWatersMerger.merge(osmLookup.waters, geminiWaters, osmLookup.errorMessage)
    return MergedNearbyWaters(merged.waters, merged.source, merged.note)
  }

  private fun partialIntelFromOverpass(
    locationLabel: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
    osmLookup: OverpassLookupResult,
    note: String,
  ): WaterBodyIntelligence {
    val isCoastalOrTidal =
      osmLookup.waters.any { w ->
        val cat = w.waterCategory.lowercase(Locale.US)
        val nm = w.name.lowercase(Locale.US)
        cat.contains("bay") ||
          cat.contains("salt") ||
          cat.contains("estuary") ||
          nm.contains("bay") ||
          nm.contains("pass") ||
          nm.contains("lagoon") ||
          nm.contains("sound") ||
          nm.contains("gulf")
      }
    val waterTypeLabel = if (isCoastalOrTidal) "Inshore / Brackish & Freshwater" else "Freshwater"
    val cleanOverview =
      if (osmLookup.waters.isNotEmpty()) {
        "Mapped ${osmLookup.waters.size} fishable waters around $locationLabel with live weather, pressure trend, and solunar bite windows."
      } else {
        "Live weather, barometric trend, and solunar bite windows active for $locationLabel. Tap Refresh on open signal to load nearby water pins."
      }
    val fallbackSpecies =
      if (isCoastalOrTidal) {
        listOf(
          LocationFishSpecies(
            speciesName = "Red Drum (Redfish)",
            abundance = "Common",
            activityRating = "Active",
            bestBiteWindow = "Moving tide & dawn/dusk",
            holdingDepth = "1–4 ft grass flats & marsh drains",
            topTechnique = "Gold weedless spoon or shrimp under popping cork",
            suggestedRig = "1/4 oz gold spoon or popping cork + 18 in fluorocarbon leader",
          ),
          LocationFishSpecies(
            speciesName = "Speckled Trout",
            abundance = "Common",
            activityRating = "Active",
            bestBiteWindow = "First light & major solunar",
            holdingDepth = "2–6 ft over shell & grass",
            topTechnique = "Popping cork with shrimp or paddletail jig",
            suggestedRig = "1/8–1/4 oz jighead with 3.5 in soft plastic paddletail",
          ),
          LocationFishSpecies(
            speciesName = "Largemouth Bass",
            abundance = "Common",
            activityRating = "Moderate",
            bestBiteWindow = "Early morning & dusk",
            holdingDepth = "2–8 ft near shoreline cover",
            topTechnique = "Texas-rigged senko or bladed swim jig",
            suggestedRig = "3/0 EWG hook weightless or 3/8 oz ChatterBait",
          ),
        )
      } else {
        listOf(
          LocationFishSpecies(
            speciesName = "Largemouth Bass",
            abundance = "Common",
            activityRating = "Active",
            bestBiteWindow = "Dawn, dusk & major solunar",
            holdingDepth = "2–10 ft around weed edges, docks & laydowns",
            topTechnique = "Texas-rigged green pumpkin worm or ChatterBait",
            suggestedRig = "3/0 EWG Texas rig (3/16 oz) or 3/8 oz bladed jig",
          ),
          LocationFishSpecies(
            speciesName = "Channel Catfish",
            abundance = "Common",
            activityRating = "Active",
            bestBiteWindow = "Late afternoon through night",
            holdingDepth = "6–18 ft channel swings & creek mouths",
            topTechnique = "Cut bait or punch bait on bottom",
            suggestedRig = "Carolina slip-sinker rig with 2/0 circle hook",
          ),
          LocationFishSpecies(
            speciesName = "Crappie & Sunfish",
            abundance = "Common",
            activityRating = "Moderate",
            bestBiteWindow = "Morning shade & evening calm",
            holdingDepth = "4–12 ft brush piles, bridge pilings & docks",
            topTechnique = "Small marabou/tube jig or live minnow under float",
            suggestedRig = "1/16 oz jighead on 6 lb light spinning tackle",
          ),
        )
      }
    val userNote =
      if (osmLookup.waters.isNotEmpty()) null
      else osmLookup.errorMessage ?: "Nearby water pins haven't loaded yet — tap Refresh when signal improves."

    return WaterBodyIntelligence(
      locationName = locationLabel,
      regionLabel = "Local waters",
      latitude = lat,
      longitude = lon,
      waterType = waterTypeLabel,
      hereSummary = "Nearby lakes, rivers, bayous, and ponds around $locationLabel mapped from OpenStreetMap.",
      overview = cleanOverview,
      nearbyWaters = osmLookup.waters,
      species = fallbackSpecies,
      waterConditions =
        LocationWaterConditions(
          waterType = waterTypeLabel,
          waterTempF = weather.estimatedWaterTempF,
          clarity = "Check shoreline visibility",
          surfaceAndWave =
            "${weather.waveHeightFt} ft chop • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection}",
          flowOrTideSummary = "${weather.tideForecast.stage} (${weather.tideForecast.heightFt} ft)",
          pressureAndFront = "${weather.pressureInHg} inHg (${weather.pressureTrend}) • ${weather.frontPhase}",
          bottomAndCover = "Target shoreline grass, points, drains, and depth transitions.",
          depthProfile = "Varies by selected water body",
        ),
      stockingStatusSummary = "Check state wildlife agency stocking schedules for seasonal trout, bass, and catfish releases.",
      stockingReports = emptyList(),
      isPresetOffline = false,
      nearbyWatersSource = if (osmLookup.waters.isNotEmpty()) "openstreetmap" else "none",
      nearbyWatersLookupNote = userNote,
    )
  }

  suspend fun askGuide(
    context: Context,
    userQuery: String,
    currentWeather: WeatherConditions,
    selectedChart: WaterBodyChart,
    gpsCoords: Pair<Double, Double>?,
    ownedTackle: List<TackleItem>,
    recentCatches: List<CatchRecord>,
    communityReports: List<CommunityCatchPost>,
    attachedPhotoUri: Uri? = null,
  ): Result<FishingGuideAdvice> {
    if (!AiFairUseGuard.tryAcquire()) {
      return Result.failure(
        IllegalStateException("Fair-use hourly AI guide limit reached. Please wait a few minutes and try again.")
      )
    }
    return try {
      val mentionedPlace = extractDestinationPhrase(userQuery)
      val geocodedSpot =
        if (mentionedPlace != null) resolvePlaceCoordinates(context, mentionedPlace) else null

      val spotWeather: WeatherConditions? =
        if (geocodedSpot != null) {
          fetchWeatherSafe(geocodedSpot.label, geocodedSpot.lat, geocodedSpot.lon)
        } else {
          null
        }

      val photoBitmap: Bitmap? =
        if (attachedPhotoUri != null) {
          withContext(Dispatchers.IO) { decodeScaledBitmap(context, attachedPhotoUri, maxEdgePx = 1024) }
        } else {
          null
        }

      val activeWeather = spotWeather ?: currentWeather
      val tackleSummary =
        if (ownedTackle.isEmpty()) "No items saved in user tacklebox yet."
        else
          ownedTackle.take(15).joinToString("; ") {
            "${it.name} (${it.colorPattern}, ${it.weightOz}, ${it.targetDepth}${if (it.weedless) ", weedless" else ""})"
          }

      val recentCatchSummary =
        if (recentCatches.isEmpty()) "None logged yet."
        else
          recentCatches.take(5).joinToString("; ") {
            "${it.speciesName} at ${it.locationName} on ${it.lure.ifBlank { "unspecified lure" }} (${if (it.deepWater) "deep" else "shallow"}${if (it.hasSeaweed) ", seaweed" else ""})"
          }

      val communitySummary =
        if (communityReports.isEmpty()) "No community reports yet."
        else
          communityReports.take(5).joinToString("; ") {
            "${it.speciesName} near ${it.regionLabel} (${it.lure.ifBlank { "bait" }})"
          }

      val promptText = buildString {
        appendLine("You are Angler Command, an expert voice-controlled fishing guide and tackle strategist.")
        appendLine("User question / voice command: \"$userQuery\"")
        appendLine()
        appendLine("=== USER LOCATION & ACTIVE WATER BODY ===")
        appendLine("Selected App Water Body: ${selectedChart.name} (${selectedChart.waterType}, max depth ${selectedChart.maxDepthFt} ft, tidal=${selectedChart.tidalWater})")
        appendLine(
          "Device GPS: " +
            if (gpsCoords != null) String.format(Locale.US, "%.4f, %.4f", gpsCoords.first, gpsCoords.second)
            else "Not currently locked / using selected chart"
        )
        if (geocodedSpot != null) {
          appendLine(
            "Mentioned Destination Resolved: ${geocodedSpot.label} (${String.format(Locale.US, "%.4f, %.4f", geocodedSpot.lat, geocodedSpot.lon)})"
          )
        } else if (mentionedPlace != null) {
          appendLine("Mentioned Destination Name: $mentionedPlace")
        }
        appendLine()
        appendLine("=== WEATHER & WATER TELEMETRY (${activeWeather.locationLabel}) ===")
        appendLine("Live Telemetry Available: ${activeWeather.isLive}")
        appendLine("Sky & Rain: ${activeWeather.conditionLabel}, cloud cover ${activeWeather.cloudCoverPercent}%, rain ${activeWeather.rainIntensity}")
        appendLine("Temps: Air ${activeWeather.airTempF.roundToInt()}°F, Est. Water ${activeWeather.estimatedWaterTempF.roundToInt()}°F")
        appendLine("Wind: ${activeWeather.windSpeedMph.roundToInt()} mph ${activeWeather.windDirection} (gusts ${activeWeather.windGustsMph.roundToInt()} mph)")
        appendLine("Barometer: ${activeWeather.pressureInHg} inHg (${activeWeather.pressureTrend} — ${activeWeather.frontPhase})")
        appendLine("Solunar: ${activeWeather.moonPhase}, Bite Rating ${activeWeather.biteRating}, Major Window ${activeWeather.majorBiteWindow}")
        if (selectedChart.tidalWater && spotWeather == null) {
          appendLine("Tide: ${activeWeather.tideForecast.stage} (${activeWeather.tideForecast.heightFt} ft)")
        }
        if (activeWeather.dailyForecasts.isNotEmpty()) {
          appendLine()
          appendLine("=== 10-DAY FORWARD OUTLOOK (${activeWeather.locationLabel}) ===")
          activeWeather.dailyForecasts.forEach { day ->
            appendLine(
              "- ${day.shortDayLabel} (${day.dateLabel}): ${day.highTempF.roundToInt()}/${day.lowTempF.roundToInt()}°F, ${day.conditionLabel} (${day.precipProbPercent}% rain), Wind ${day.windSpeedMph.roundToInt()} mph ${day.windDirection}, ${day.frontPhase}, Moon ${day.moonPhase} (${day.moonIlluminationPercent}%), Bite ${day.biteScore}/100 (${day.biteRating}), Window ${day.majorBiteWindow}"
            )
          }
        }
        appendLine()
        appendLine("=== ANGLER TACKLEBOX & LOG CONTEXT ===")
        appendLine("User's Tacklebox: $tackleSummary")
        appendLine("User's Recent Catches: $recentCatchSummary")
        appendLine("Nearby Community Catches: $communitySummary")
        if (photoBitmap != null) {
          appendLine("Photo attached by angler: inspect water clarity, structure/weeds, lure, or fish visible in the photo and weave that directly into your lure/rig advice.")
        }
        appendLine()
        appendLine("Instructions:")
        appendLine("1. Give genuinely practical, localized fishing advice. If the user asks about an urban plaza, ballpark, park, or city landmark, explain clearly what it is and recommend the closest real fishable waterways nearby, species present, and access notes.")
        appendLine("2. Prioritize lures from the user's Tacklebox when they match the weather, clarity, depth, and structure; otherwise recommend exact specific lures, colors, and complete Rod/Reel/Line setups.")
        appendLine("3. Keep 'spokenReply' crisp, friendly, and natural so Text-to-Speech sounds helpful on the water.")
      }

      val response =
        withTimeout(60_000L) {
          generateJsonWithModelFallback(adviceSchema) { m ->
            m.generateContent(
              content {
                if (photoBitmap != null) {
                  image(photoBitmap)
                }
                text(promptText)
              }
            )
          }
        }

      val jsonText =
        response.text?.takeIf { it.isNotBlank() }
          ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))

      val json = JSONObject(jsonText)
      val speciesArray = json.optJSONArray("targetSpecies")
      val speciesList =
        if (speciesArray != null) {
          (0 until speciesArray.length()).mapNotNull { idx ->
            speciesArray.optString(idx).takeIf { it.isNotBlank() }
          }
        } else {
          emptyList()
        }

      val weatherNote =
        if (spotWeather != null) {
          "${spotWeather.airTempF.roundToInt()}°F • ${spotWeather.conditionLabel} • Wind ${spotWeather.windSpeedMph.roundToInt()} mph ${spotWeather.windDirection} • ${spotWeather.pressureInHg} inHg (${spotWeather.pressureTrend})"
        } else {
          null
        }

      Result.success(
        FishingGuideAdvice(
          resolvedLocationLabel =
            json.optString("resolvedLocationLabel", geocodedSpot?.label ?: activeWeather.locationLabel),
          headline = json.optString("headline", "Fishing Briefing"),
          spotSummary = json.optString("spotSummary", ""),
          targetSpecies = speciesList,
          recommendedLure = json.optString("recommendedLure", ""),
          recommendedRigSetup = json.optString("recommendedRigSetup", ""),
          weatherAndWaterAdvice = json.optString("weatherAndWaterAdvice", ""),
          spokenReply = json.optString("spokenReply", ""),
          regsAndSafetyNote = json.optString("regsAndSafetyNote", ""),
          voiceAction = json.optString("voiceAction", "NONE"),
          spotWeatherSummary = weatherNote,
          resolvedLatitude = geocodedSpot?.lat,
          resolvedLongitude = geocodedSpot?.lon,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Voice AI Guide timed out", e)
      recordNonFatalError(TAG, e, "Voice AI Guide timed out")
      Result.failure(IllegalStateException("AI Guide timed out after 60 seconds. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Voice AI Guide failed", e)
      recordNonFatalError(TAG, e, "Voice AI Guide failed")
      Result.failure(e)
    }
  }

  private fun extractDestinationPhrase(query: String): String? {
    val patterns =
      listOf(
        Regex(
          """(?i)\b(?:go to|going to|head to|heading to|fish at|fishing at|fish in|fishing in|at|near|around|about)\s+([A-Z0-9][A-Za-z0-9\s.'-]{2,42}?)(?=\s+(?:for fishing|to fish|what's|what is|how's|how is|today|tomorrow|right now)\b|[?.!,]|$)"""
        ),
        Regex("""(?i)\b([A-Z][a-z]+(?:\s+[A-Z][a-z]+){1,3})\b"""),
      )
    for (regex in patterns) {
      val match = regex.find(query)
      val candidate = match?.groupValues?.getOrNull(1)?.trim()
      if (
        !candidate.isNullOrBlank() &&
          !candidate.equals("Hey", ignoreCase = true) &&
          !candidate.equals("What", ignoreCase = true) &&
          !candidate.equals("McGregor", ignoreCase = true)
      ) {
        return candidate
      }
    }
    return null
  }

  private data class GeocodedSpot(val label: String, val lat: Double, val lon: Double)

  suspend fun resolvePlaceCoordinatesPublic(
    context: Context,
    place: String,
  ): Triple<String, Double, Double>? {
    val spot = resolvePlaceCoordinates(context, place) ?: return null
    return Triple(spot.label, spot.lat, spot.lon)
  }

  suspend fun reverseGeocodeLabel(context: Context, lat: Double, lon: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    val address =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine<Address?> { cont ->
              geocoder.getFromLocation(
                lat,
                lon,
                1,
                object : Geocoder.GeocodeListener {
                  override fun onGeocode(addresses: MutableList<Address>) {
                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                  }

                  override fun onError(errorMessage: String?) {
                    if (cont.isActive) cont.resume(null)
                  }
                },
              )
            }
          }
        } else {
          withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Reverse geocoding failed: ${e.message}")
        null
      } ?: return null

    val parts =
      listOfNotNull(
          address.locality ?: address.subAdminArea ?: address.featureName,
          address.adminArea,
        )
        .filter { it.isNotBlank() }
        .distinct()
    return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
  }

  private suspend fun resolvePlaceCoordinates(context: Context, place: String): GeocodedSpot? {
    // Try Android Geocoder first (handles landmarks like "McGregor Square" well)
    val androidAddress = geocodeWithAndroidGeocoder(context, place)
    if (androidAddress != null) {
      val localityParts =
        listOfNotNull(
            androidAddress.featureName,
            androidAddress.locality,
            androidAddress.adminArea,
          )
          .distinct()
          .take(3)
      val label =
        if (localityParts.isNotEmpty()) localityParts.joinToString(", ") else place
      return GeocodedSpot(label, androidAddress.latitude, androidAddress.longitude)
    }

    // Fall back to Open-Meteo Geocoding API (handles cities, lakes, regions)
    return try {
      val res = OpenMeteoClient.geocodingApi.searchPlace(name = place)
      val first = res.results?.firstOrNull() ?: return null
      val label =
        listOfNotNull(first.name, first.admin1, first.country).distinct().joinToString(", ")
      GeocodedSpot(label, first.latitude, first.longitude)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Geocoding lookup failed for '$place': ${e.message}")
      null
    }
  }

  private suspend fun geocodeWithAndroidGeocoder(context: Context, place: String): Address? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        withTimeoutOrNull(4_000L) {
          suspendCancellableCoroutine { cont ->
            geocoder.getFromLocationName(
              place,
              1,
              object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                  if (cont.isActive) cont.resume(addresses.firstOrNull())
                }

                override fun onError(errorMessage: String?) {
                  if (cont.isActive) cont.resume(null)
                }
              },
            )
          }
        }
      } else {
        withContext(Dispatchers.IO) {
          @Suppress("DEPRECATION")
          geocoder.getFromLocationName(place, 1)?.firstOrNull()
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Android Geocoder failed for '$place': ${e.message}")
      null
    }
  }

  private suspend fun fetchWeatherSafe(
    label: String,
    lat: Double,
    lon: Double,
  ): WeatherConditions? {
    return try {
      val response = OpenMeteoClient.api.getForecast(latitude = lat, longitude = lon)
      SolunarCalculator.fromApiResponse(label, response)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Could not fetch spot weather for $label: ${e.message}")
      null
    }
  }

  private fun decodeScaledBitmap(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val longest = max(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longest / sampleSize > maxEdgePx * 2) {
      sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val raw: Bitmap =
      context.contentResolver.openInputStream(uri)?.use { stream: InputStream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null

    val scale = maxEdgePx.toFloat() / max(raw.width, raw.height).toFloat()
    return if (scale < 1f) {
      Bitmap.createScaledBitmap(
        raw,
        (raw.width * scale).toInt().coerceAtLeast(1),
        (raw.height * scale).toInt().coerceAtLeast(1),
        true,
      )
    } else {
      raw
    }
  }
}
