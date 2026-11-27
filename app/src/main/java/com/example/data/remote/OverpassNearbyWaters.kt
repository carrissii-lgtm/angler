package com.example.data.remote

import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/** Result of an OpenStreetMap Overpass nearby-water lookup. */
data class OverpassLookupResult(
  val waters: List<NearbyWaterBody>,
  val errorMessage: String? = null,
  val fromCache: Boolean = false,
)

/**
 * Pure parsing / ranking helpers for Overpass `out tags center` JSON.
 * Kept free of Android types so unit tests can run on the JVM.
 */
object OverpassWaterParser {
  const val DEFAULT_RADIUS_METERS = 25_000 // ~15.5 miles; bbox queries stay fast
  const val DEFAULT_MAX_RESULTS = 40
  const val QUERY_TIMEOUT_SECONDS = 15
  private const val EARTH_RADIUS_MILES = 3958.8
  private const val METERS_PER_DEGREE_LAT = 111_320.0

  private val NAME_KEYS = listOf("name", "name:en", "official_name", "loc_name", "alt_name")
  private val SUBSTANTIAL_UNNAMED_WATER =
    setOf("lake", "reservoir", "pond", "lagoon", "oxbow", "basin", "bay")

  /** South, west, north, east in decimal degrees for an Overpass bbox. */
  fun boundingBox(lat: Double, lon: Double, radiusMeters: Int = DEFAULT_RADIUS_METERS): DoubleArray {
    val r = radiusMeters.coerceIn(500, 80_000)
    val latDelta = r / METERS_PER_DEGREE_LAT
    val lonDelta = r / (METERS_PER_DEGREE_LAT * kotlin.math.abs(cos(Math.toRadians(lat))).coerceAtLeast(0.01))
    return doubleArrayOf(lat - latDelta, lon - lonDelta, lat + latDelta, lon + lonDelta)
  }

  fun buildQuery(lat: Double, lon: Double, radiusMeters: Int = DEFAULT_RADIUS_METERS): String {
    val box = boundingBox(lat, lon, radiusMeters)
    val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", box[0], box[1], box[2], box[3])
    // Named waters only, via a bbox (faster than around:) and a 15s server timeout.
    // nwr = nodes, ways, and relations so way/relation lakes are not missed. out center tags
    // supplies centroids for ways and relations.
    return """
      [out:json][timeout:$QUERY_TIMEOUT_SECONDS];
      (
        nwr($bbox)["natural"="water"]["name"];
        nwr($bbox)["waterway"~"^(river|stream|canal)$"]["name"];
        nwr($bbox)["natural"="bay"]["name"];
        nwr($bbox)["landuse"="reservoir"]["name"];
      );
      out center tags;
    """.trimIndent()
  }

  fun displayName(tags: Map<String, String>): String? {
    for (key in NAME_KEYS) {
      val value = tags[key]?.trim().orEmpty()
      if (value.isNotEmpty()) return value
    }
    return null
  }

  fun normalizeName(name: String): String =
    name.trim().lowercase(Locale.US).replace(Regex("^the\\s+"), "").replace(Regex("\\s+"), " ")

  fun categorize(tags: Map<String, String>, name: String = displayName(tags).orEmpty()): String {
    val water = tags["water"].orEmpty().lowercase(Locale.US)
    val waterway = tags["waterway"].orEmpty().lowercase(Locale.US)
    val natural = tags["natural"].orEmpty().lowercase(Locale.US)
    val landuse = tags["landuse"].orEmpty().lowercase(Locale.US)
    val lowered = name.lowercase(Locale.US)

    // Prefer explicit OSM tags, then fall back to words in the name.
    // "Bayou" must win over generic river/stream tagging — common around Houston.
    if (water == "bayou" || waterway.contains("bayou") || lowered.contains("bayou")) return "Bayou"
    if (natural == "bay" || water == "bay") return "Bay"
    if (natural == "strait") return "Strait"
    if (landuse == "reservoir" || water == "reservoir") return "Reservoir"
    if (water == "lake" || water == "oxbow" || water == "lagoon") return "Lake"
    if (water == "pond" || water == "fishpond" || water == "reflecting_pool") return "Pond"
    if (waterway == "canal" || water == "canal") return "Canal"
    if (waterway == "river" || water == "river") return "River"
    if (waterway == "stream" || water == "stream") {
      return if (lowered.contains("creek") || lowered.contains("brook")) "Creek" else "Creek"
    }
    if (waterway == "tidal_channel") return "Tidal channel"
    if (waterway == "ditch" || waterway == "drain" || waterway == "fairway") return "Canal"
    if (landuse == "basin" || water == "basin") return "Basin"
    // Name-only fallback when tags are generic (e.g. natural=water with no water=*).
    if (lowered.contains("reservoir")) return "Reservoir"
    if (lowered.contains("pond")) return "Pond"
    if (lowered.contains("lake")) return "Lake"
    if (lowered.contains("bay") && !lowered.contains("bayou")) return "Bay"
    if (lowered.contains("canal")) return "Canal"
    if (lowered.contains("river")) return "River"
    if (lowered.contains("creek") || lowered.contains("brook")) return "Creek"
    if (natural == "water" || water.isNotEmpty()) return "Water"
    if (waterway.isNotEmpty()) return "Waterway"
    return "Water"
  }

  fun isSubstantialUnnamed(tags: Map<String, String>): Boolean {
    if (displayName(tags) != null) return true
    val water = tags["water"].orEmpty().lowercase(Locale.US)
    val natural = tags["natural"].orEmpty().lowercase(Locale.US)
    val landuse = tags["landuse"].orEmpty().lowercase(Locale.US)
    return water in SUBSTANTIAL_UNNAMED_WATER ||
      landuse == "reservoir" ||
      natural == "bay"
  }

  /**
   * Classify shoreline/boat access from OSM tags only. Returns "public", "private",
   * or "unknown" — never guesses when the tags are silent.
   */
  fun accessKind(tags: Map<String, String>): String {
    // Only access* tags decide public/private. `boat=no` means no boating, not private land.
    val access =
      sequenceOf(tags["access"], tags["access:boat"])
        .map { it.orEmpty().trim().lowercase(Locale.US) }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
    val leisure = tags["leisure"].orEmpty().lowercase(Locale.US)
    return when {
      access in setOf("private", "no", "destination", "customers", "military", "permit") -> "private"
      access in setOf("yes", "public", "permissive", "designated") -> "public"
      leisure == "fishing" || leisure == "slipway" -> "public"
      else -> "unknown"
    }
  }

  fun accessNote(tags: Map<String, String>, kind: String = accessKind(tags)): String {
    return when (kind) {
      "public" -> "Public access (OSM)"
      "private" -> "Private property — stay waterborne; do not trespass on shore."
      else -> ""
    }
  }

  fun haversineMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a =
      sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    return EARTH_RADIUS_MILES * c
  }

  fun compassDirection(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): String {
    val dLon = Math.toRadians(toLon - fromLon)
    val y = sin(dLon) * cos(Math.toRadians(toLat))
    val x =
      cos(Math.toRadians(fromLat)) * sin(Math.toRadians(toLat)) -
        sin(Math.toRadians(fromLat)) * cos(Math.toRadians(toLat)) * cos(dLon)
    val bearing = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = ((bearing + 22.5) / 45.0).toInt() % 8
    return dirs[idx]
  }

  fun distanceLabel(miles: Double, direction: String): String {
    if (miles < 0.15) return "Right here"
    val rounded = if (miles < 10) ((miles * 10).roundToInt() / 10.0) else miles.roundToInt().toDouble()
    val text = if (miles < 10) String.format(Locale.US, "%.1f", rounded) else String.format(Locale.US, "%.0f", rounded)
    return "$text mi $direction"
  }

  fun elementCoordinates(element: JSONObject): Pair<Double, Double>? {
    if (element.has("lat") && element.has("lon")) {
      val lat = element.optDouble("lat", Double.NaN)
      val lon = element.optDouble("lon", Double.NaN)
      if (!lat.isNaN() && !lon.isNaN()) return lat to lon
    }
    val center = element.optJSONObject("center") ?: return null
    val lat = center.optDouble("lat", Double.NaN)
    val lon = center.optDouble("lon", Double.NaN)
    if (lat.isNaN() || lon.isNaN()) return null
    return lat to lon
  }

  fun tagsOf(element: JSONObject): Map<String, String> {
    val obj = element.optJSONObject("tags") ?: return emptyMap()
    val out = LinkedHashMap<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      val value = obj.optString(key, "").trim()
      if (value.isNotEmpty()) out[key] = value
    }
    return out
  }

  /**
   * Parse Overpass JSON, prefer named features, keep useful unnamed polygons,
   * dedupe by normalized name (and near-identical coordinates), sort nearest first, cap results.
   */
  fun parseElements(
    jsonText: String,
    originLat: Double,
    originLon: Double,
    maxResults: Int = DEFAULT_MAX_RESULTS,
  ): List<NearbyWaterBody> {
    val root = JSONObject(jsonText)
    val elements: JSONArray = root.optJSONArray("elements") ?: JSONArray()
    data class Candidate(
      val body: NearbyWaterBody,
      val named: Boolean,
      val miles: Double,
      val normName: String,
    )
    val candidates = ArrayList<Candidate>(elements.length())
    for (i in 0 until elements.length()) {
      val element = elements.optJSONObject(i) ?: continue
      val type = element.optString("type")
      if (type == "count") continue
      val tags = tagsOf(element)
      if (tags.isEmpty()) continue
      val named = displayName(tags)
      if (named == null && !isSubstantialUnnamed(tags)) continue
      val coords = elementCoordinates(element) ?: continue
      val (lat, lon) = coords
      if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
      val category = categorize(tags, named.orEmpty())
      val labelName = named ?: "Unnamed ${category.lowercase(Locale.US)}"
      val miles = haversineMiles(originLat, originLon, lat, lon)
      val direction = compassDirection(originLat, originLon, lat, lon)
      candidates +=
        Candidate(
          body =
            NearbyWaterBody(
              name = labelName,
              waterCategory = category,
              distanceLabel = distanceLabel(miles, direction),
              latitude = lat,
              longitude = lon,
              keySpecies = emptyList(),
              suggestedTackle = "",
              accessNote = accessNote(tags),
              accessKind = accessKind(tags),
            ),
          named = named != null,
          miles = miles,
          normName = if (named != null) normalizeName(named) else "unnamed:${"%.4f".format(Locale.US, lat)},${"%.4f".format(Locale.US, lon)}",
        )
    }

    // Named features first, then nearest. Dedupe by normalized name, keeping the closer one.
    // Near-identical unnamed points within ~400 ft are also collapsed.
    val sorted =
      candidates.sortedWith(compareBy<Candidate> { !it.named }.thenBy { it.miles })
    val kept = ArrayList<Candidate>()
    for (candidate in sorted) {
      val duplicate =
        kept.any { existing ->
          if (candidate.named && existing.named && existing.normName == candidate.normName) {
            true
          } else {
            haversineMiles(
              existing.body.latitude,
              existing.body.longitude,
              candidate.body.latitude,
              candidate.body.longitude,
            ) < 0.08 && existing.body.waterCategory == candidate.body.waterCategory
          }
        }
      if (!duplicate) kept += candidate
      if (kept.size >= maxResults) break
    }
    return kept.map { it.body }
  }
}

/**
 * HTTPS Overpass client. Endpoints are queried in parallel with short timeouts;
 * the first non-empty result wins so a single overloaded mirror cannot stall the
 * map. A small in-memory per-area cache makes repeat opens in the same privacy
 * cell instant. No API key and no billing.
 */
class OverpassNearbyWatersClient(
  private val httpClient: OkHttpClient = defaultHttpClient(),
  private val endpoints: List<String> = DEFAULT_ENDPOINTS,
  private val perEndpointTimeoutMs: Long = PER_ENDPOINT_TIMEOUT_MS,
  private val overallTimeoutMs: Long = OVERALL_TIMEOUT_MS,
) {
  private data class CacheEntry(val storedAtMillis: Long, val result: OverpassLookupResult)

  private val cache = ConcurrentHashMap<String, CacheEntry>()

  suspend fun fetchNearbyWaters(
    lat: Double,
    lon: Double,
    radiusMeters: Int = OverpassWaterParser.DEFAULT_RADIUS_METERS,
    maxResults: Int = OverpassWaterParser.DEFAULT_MAX_RESULTS,
    nowMillis: Long = System.currentTimeMillis(),
  ): OverpassLookupResult =
    withContext(Dispatchers.IO) {
      val cacheKey = cacheKey(lat, lon, radiusMeters)
      cache[cacheKey]?.let { entry ->
        if (nowMillis - entry.storedAtMillis < CACHE_TTL_MS) {
          return@withContext entry.result.copy(fromCache = true)
        }
      }

      val query = OverpassWaterParser.buildQuery(lat, lon, radiusMeters)
      val errors = ConcurrentLinkedQueue<String>()
      val winner = CompletableDeferred<OverpassLookupResult>()

      supervisorScope {
        val jobs =
          endpoints.map { endpoint ->
            launch {
              val host = endpoint.substringAfter("//").substringBefore("/")
              try {
                withTimeout(perEndpointTimeoutMs) {
                  val body = postQuery(endpoint, query)
                  if (body.isNullOrBlank()) {
                    errors += "$host: empty response"
                    return@withTimeout
                  }
                  val trimmed = body.trimStart()
                  if (trimmed.startsWith("<") || trimmed.startsWith("#")) {
                    errors += "$host: non-JSON response"
                    return@withTimeout
                  }
                  val waters = OverpassWaterParser.parseElements(body, lat, lon, maxResults)
                  if (waters.isEmpty()) {
                    // Empty can mean a regional extract or a capacity stub — try others.
                    errors += "$host: no waters in this area"
                  } else if (!winner.isCompleted) {
                    winner.complete(OverpassLookupResult(waters = waters, errorMessage = null))
                  }
                }
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                errors += "$host: ${e.message ?: e.javaClass.simpleName}"
              }
            }
          }

        val result = withTimeoutOrNull(overallTimeoutMs) { winner.await() }
        jobs.forEach { it.cancel() }
        if (result != null) {
          cache[cacheKey] = CacheEntry(nowMillis, result)
          return@supervisorScope result
        }
        OverpassLookupResult(
          waters = emptyList(),
          errorMessage =
            "Couldn't reach OpenStreetMap Overpass (${errors.joinToString("; ").ifBlank { "all endpoints failed or timed out" }}).",
        )
      }
    }

  fun clearCache() {
    cache.clear()
  }

  private suspend fun postQuery(endpoint: String, query: String): String? =
    suspendCancellableCoroutine { cont ->
      val request =
        Request.Builder()
          .url(endpoint)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/json")
          .post(FormBody.Builder().add("data", query).build())
          .build()
      val call = httpClient.newCall(request)
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
          }

          override fun onResponse(call: Call, response: Response) {
            response.use { resp ->
              val body = resp.body?.string()
              if (!cont.isActive) return
              if (!resp.isSuccessful) {
                val hint = body?.trim()?.lineSequence()?.firstOrNull()?.take(80).orEmpty()
                cont.resumeWithException(IOException("HTTP ${resp.code}${if (hint.isNotEmpty()) " $hint" else ""}"))
              } else {
                cont.resume(body)
              }
            }
          }
        },
      )
    }

  companion object {
    val shared: OverpassNearbyWatersClient by lazy { OverpassNearbyWatersClient() }

    // Official mirrors first, plus the French public instance which stays up when
    // de/kumi/coffee are at capacity. Regional extracts (e.g. osm.ch) are omitted
    // because a successful empty body would hide waters in other countries.
    val DEFAULT_ENDPOINTS: List<String> =
      listOf(
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
      )

    const val PER_ENDPOINT_TIMEOUT_MS = 8_000L
    const val OVERALL_TIMEOUT_MS = 10_000L

    private const val USER_AGENT = "AnglerIQ/1.0 (nearby water lookup; https://github.com/carrissii-lgtm/angler)"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

    private fun defaultHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    internal fun cacheKey(lat: Double, lon: Double, radiusMeters: Int): String {
      // Same 0.05° cell used by privacy mode (~3.5 mi), so coarsened coords still hit the cache.
      val cellLat = ((lat / 0.05).roundToInt() * 0.05)
      val cellLon = ((lon / 0.05).roundToInt() * 0.05)
      return String.format(Locale.US, "%.2f,%.2f:%d", cellLat, cellLon, radiusMeters)
    }
  }
}

/**
 * Nearby water pins and the Spot Intel water list are sourced from OpenStreetMap
 * around the user's real coordinates. Gemini may enrich species/tackle on a
 * matching OSM name, but its own coordinates are never used as a fallback —
 * those suggestions often jump to famous coastal bays far from inland GPS.
 */
object NearbyWatersMerger {
  data class Result(
    val waters: List<NearbyWaterBody>,
    val source: String,
    val note: String?,
  )

  fun merge(
    osmWaters: List<NearbyWaterBody>,
    geminiWaters: List<NearbyWaterBody>,
    osmErrorMessage: String?,
  ): Result {
    if (osmWaters.isNotEmpty()) {
      val geminiByName = geminiWaters.associateBy { it.name.trim().lowercase(Locale.US) }
      val merged =
        osmWaters.map { osm ->
          val hint = geminiByName[osm.name.trim().lowercase(Locale.US)]
          if (hint == null) osm
          else
            osm.copy(
              keySpecies = osm.keySpecies.ifEmpty { hint.keySpecies },
              suggestedTackle = osm.suggestedTackle.ifBlank { hint.suggestedTackle },
              accessNote = osm.accessNote.ifBlank { hint.accessNote },
            )
        }
      return Result(merged, "openstreetmap", null)
    }
    val note =
      osmErrorMessage
        ?: "No nearby lakes, rivers, or ponds were found around this location. Tap Refresh to try again."
    return Result(emptyList(), "none", note)
  }
}
