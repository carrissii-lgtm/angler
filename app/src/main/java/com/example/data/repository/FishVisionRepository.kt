package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.remote.recordNonFatalError
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.InputStream
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FishVisionRepo"

data class FishVisionContext(
  val locationLabel: String = "",
  val latitude: Double? = null,
  val longitude: Double? = null,
  val localSpeciesHint: List<String> = emptyList(),
  val weatherSummary: String = "",
  val fishingHistorySummary: String = "",
)

data class FishCandidateMatch(
  val speciesName: String,
  val confidencePercent: Int,
  val distinguishingDifference: String,
)

data class FishVisionIdentification(
  val isFishDetected: Boolean = true,
  val speciesName: String,
  val scientificName: String = "",
  val confidence: String,
  val confidencePercent: Int = 85,
  val estimatedLengthIn: Double?,
  val estimatedWeightLbs: Double?,
  val detectedLure: String,
  val identifyingTraits: String,
  val recommendedLures: String,
  val suggestedRig: String = "",
  val contextualBiteInsight: String = "",
  val personalHistoryComparison: String = "",
  val handlingAndSafetyNote: String = "",
  val waterPreference: String,
  val alternateCandidates: List<FishCandidateMatch> = emptyList(),
)

class FishVisionRepository {
  private val responseSchema =
    Schema.obj(
      properties =
        mapOf(
          "isFishDetected" to
            Schema.boolean(
              description =
                "True if at least one fish is visibly present in the photo; false if no fish can be seen."
            ),
          "speciesName" to
            Schema.string(
              description =
                "Most likely fish species common name (e.g., Largemouth Bass, Rainbow Trout, Red Drum (Redfish)), or 'No Fish Detected' if isFishDetected is false."
            ),
          "scientificName" to
            Schema.string(
              description =
                "Latin scientific binomial name (e.g., Micropterus salmoides), or empty string if no fish detected."
            ),
          "confidence" to
            Schema.enumeration(
              values = listOf("High", "Medium", "Low"),
              description = "Visual confidence level based on photo clarity, diagnostic markings, and regional likelihood.",
            ),
          "confidencePercent" to
            Schema.integer(
              description =
                "Estimated probability score from 0 to 100 for the top species identification."
            ),
          "estimatedLengthIn" to
            Schema.double(
              description = "Estimated fish length in inches based on visual proportions.",
              nullable = true,
            ),
          "estimatedWeightLbs" to
            Schema.double(
              description = "Estimated fish weight in pounds based on species and proportions.",
              nullable = true,
            ),
          "detectedLure" to
            Schema.string(
              description =
                "Lure, fly, or bait visible in or near the fish's mouth, or empty string if none visible."
            ),
          "identifyingTraits" to
            Schema.string(
              description =
                "Specific 2-sentence anatomical breakdown of markings, jaw/mouth position, dorsal/tail fins, and coloration visible in this photo."
            ),
          "recommendedLures" to
            Schema.string(
              description = "Top 2-3 proven lures or baits for catching this species right now under the current weather."
            ),
          "suggestedRig" to
            Schema.string(
              description =
                "Concise rod, line test, leader, and hook/rig setup for targeting this species."
            ),
          "contextualBiteInsight" to
            Schema.string(
              description =
                "2-sentence tactical insight combining this identified species with the angler's exact location, current weather/barometer/wind/water temperature, and where more of these fish are holding right now."
            ),
          "personalHistoryComparison" to
            Schema.string(
              description =
                "1-2 sentence comparison referencing the angler's logged fishing history (past catches of this species, personal bests, top-producing lures, or noting it's a new species for their log)."
            ),
          "handlingAndSafetyNote" to
            Schema.string(
              description =
                "Practical angler note covering sharp spines/teeth safety, wet-hands catch-and-release care, and reminding to check local slot/bag regulations."
            ),
          "waterPreference" to
            Schema.enumeration(
              values = listOf("Freshwater", "Saltwater", "Brackish"),
              description = "Primary water type habitat.",
            ),
          "alternateCandidates" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "speciesName" to
                        Schema.string(description = "Close lookalike species common name."),
                      "confidencePercent" to
                        Schema.integer(description = "Secondary match probability 1-49."),
                      "distinguishingDifference" to
                        Schema.string(
                          description =
                            "One short anatomical clue that separates this lookalike from the top match."
                        ),
                    )
                ),
              description =
                "Up to 2 closest lookalike species so the angler can verify subtle field markings (empty list if no fish detected).",
            ),
        ),
      optionalProperties = listOf("estimatedLengthIn", "estimatedWeightLbs"),
    )

  private val candidateModels = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-3.8-flash")

  private suspend fun generateWithModelFallback(
    bitmap: Bitmap,
    prompt: String,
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
                responseSchema = this@FishVisionRepository.responseSchema
              },
          )
        return m.generateContent(
          content {
            image(bitmap)
            text(prompt)
          }
        )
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
    throw (lastError ?: IllegalStateException("No compatible Gemini Vision model available."))
  }

  suspend fun identifyFishFromUri(
    context: Context,
    photoUri: Uri,
    knownSpeciesHint: List<String>,
    visionContext: FishVisionContext = FishVisionContext(),
  ): Result<FishVisionIdentification> {
    if (!AiFairUseGuard.tryAcquire()) {
      return Result.failure(
        IllegalStateException("Fair-use hourly AI scan limit reached. Use the Offline Visual Trait Matcher below or try again shortly.")
      )
    }
    return try {
      val bitmap =
        withContext(Dispatchers.IO) { decodeScaledBitmap(context, photoUri, maxEdgePx = 1024) }
          ?: return Result.failure(IllegalStateException("Could not decode the selected photo."))

      val speciesSample = knownSpeciesHint.take(45).joinToString(", ")
      val contextBlock =
        buildString {
          if (visionContext.locationLabel.isNotBlank()) {
            val coordsPart =
              if (visionContext.latitude != null && visionContext.longitude != null) {
                " (${String.format("%.3f, %.3f", visionContext.latitude, visionContext.longitude)})"
              } else {
                ""
              }
            append("LOCATION: ${visionContext.locationLabel}$coordsPart.\n")
          }
          if (visionContext.localSpeciesHint.isNotEmpty()) {
            append(
              "LOCAL WATERSHED SPECIES: ${visionContext.localSpeciesHint.take(12).joinToString(", ")}.\n"
            )
          }
          if (visionContext.weatherSummary.isNotBlank()) {
            append("CURRENT WEATHER & WATER TELEMETRY: ${visionContext.weatherSummary}.\n")
          }
          if (visionContext.fishingHistorySummary.isNotBlank()) {
            append("ANGLER FISHING HISTORY: ${visionContext.fishingHistorySummary}.\n")
          }
        }

      val prompt =
        "You are an expert ichthyologist, fisheries biologist, and tournament fishing guide.\n" +
          "Perform image-based AI fish identification fused with the angler's live location, weather, and personal fishing history:\n" +
          contextBlock +
          "Instructions:\n" +
          "1) First determine whether an actual fish is visible in the photo (set isFishDetected=false if no fish is visible).\n" +
          "2) Use BOTH visual anatomy in the photo AND the angler's geographic location/watershed to accurately identify the species " +
          "(prefer exact common names from this database list when matching: $speciesSample) and avoid geographically impossible lookalikes.\n" +
          "3) Provide scientific name, calibrated confidencePercent (0-100), up to 2 close lookalike alternateCandidates with distinguishing clues, " +
          "visual estimates of length (inches) and weight (lbs), any visible lure/bait, and specific anatomical identifyingTraits.\n" +
          "4) In contextualBiteInsight, fuse the identified species with the current location and weather/barometer/wind/water temp to explain where more fish of this species are holding and how to pattern them right now.\n" +
          "5) In personalHistoryComparison, reference the angler's fishing history summary above (compare size to prior catches/PB, note winning lures from their log, or celebrate a new species for their log).\n" +
          "6) Provide weather-adjusted recommendedLures, suggestedRig, and a brief handlingAndSafetyNote."

      val response =
        withTimeout(60_000L) {
          generateWithModelFallback(bitmap, prompt)
        }

      val jsonText =
        response.text?.takeIf { it.isNotBlank() }
          ?: return Result.failure(IllegalStateException("AI Vision returned an empty response."))

      val json = JSONObject(jsonText)
      val isFish = json.optBoolean("isFishDetected", true)
      val estLength =
        if (json.isNull("estimatedLengthIn")) null else json.optDouble("estimatedLengthIn")
      val estWeight =
        if (json.isNull("estimatedWeightLbs")) null else json.optDouble("estimatedWeightLbs")

      val altArr = json.optJSONArray("alternateCandidates")
      val alternates =
        if (altArr != null) {
          (0 until altArr.length()).mapNotNull { idx ->
            val obj = altArr.optJSONObject(idx) ?: return@mapNotNull null
            val name = obj.optString("speciesName", "").trim()
            if (name.isBlank()) return@mapNotNull null
            FishCandidateMatch(
              speciesName = name,
              confidencePercent = obj.optInt("confidencePercent", 10).coerceIn(1, 99),
              distinguishingDifference = obj.optString("distinguishingDifference", "").trim(),
            )
          }
        } else {
          emptyList()
        }

      val rawConfidence = json.optString("confidence", "Medium")
      val rawPercent =
        json.optInt(
          "confidencePercent",
          when (rawConfidence.lowercase()) {
            "high" -> 92
            "low" -> 48
            else -> 76
          },
        ).coerceIn(0, 100)

      Result.success(
        FishVisionIdentification(
          isFishDetected = isFish,
          speciesName =
            json.optString("speciesName", if (isFish) "Unknown Species" else "No Fish Detected"),
          scientificName = json.optString("scientificName", "").trim(),
          confidence = rawConfidence,
          confidencePercent = rawPercent,
          estimatedLengthIn = if (isFish) estLength?.takeIf { !it.isNaN() && it > 0.0 } else null,
          estimatedWeightLbs = if (isFish) estWeight?.takeIf { !it.isNaN() && it > 0.0 } else null,
          detectedLure = if (isFish) json.optString("detectedLure", "").trim() else "",
          identifyingTraits = json.optString("identifyingTraits", "").trim(),
          recommendedLures = if (isFish) json.optString("recommendedLures", "").trim() else "",
          suggestedRig = if (isFish) json.optString("suggestedRig", "").trim() else "",
          contextualBiteInsight =
            if (isFish) json.optString("contextualBiteInsight", "").trim() else "",
          personalHistoryComparison =
            if (isFish) json.optString("personalHistoryComparison", "").trim() else "",
          handlingAndSafetyNote = json.optString("handlingAndSafetyNote", "").trim(),
          waterPreference = json.optString("waterPreference", "Freshwater"),
          alternateCandidates = if (isFish) alternates else emptyList(),
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Fish identification timed out", e)
      recordNonFatalError(TAG, e, "Fish identification timed out")
      Result.failure(
        IllegalStateException("Photo analysis timed out after 60 seconds. Please try again.")
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Fish identification failed", e)
      recordNonFatalError(TAG, e, "Fish identification failed")
      Result.failure(e)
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
