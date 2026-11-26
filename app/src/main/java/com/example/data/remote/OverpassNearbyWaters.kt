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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
  const val DEFAULT_RADIUS_METERS = 48_280 // 30 miles
  const val DEFAULT_MAX_RESULTS = 40
  private const val EARTH_RADIUS_MILES = 3958.8

  private val NAME_KEYS = listOf("name", "name:en", "official_name", "loc_name", "alt_name")
  private val SUBSTANTIAL_UNNAMED_WATER =
    setOf("lake", "reservoir", "pond", "lagoon", "oxbow", "basin", "bay")

  fun buildQuery(lat: Double, lon: Double, radiusMeters: Int = DEFAULT_RADIUS_METERS): String {
    val r = radiusMeters.coerceIn(500, 80_000)
    val around = String.format(Locale.US, "around:%d,%.5f,%.5f", r, lat, lon)
    // Named features of every water type, plus unnamed lakes/reservoirs/ponds/bays only.
    // nwr = nodes, ways, and relations. A nodes-only query would miss almost all real waters.
    return """
      [out:json][timeout:60];
      (
        nwr($around)["natural"="water"]["name"];
        nwr($around)["natural"="water"]["name:en"];
        nwr($around)["water"]["name"];
        nwr($around)["water"]["name:en"];
        nwr($around)["waterway"~"^(river|stream|canal|tidal_channel|ditch|drain|fairway)$"]["name"];
        nwr($around)["waterway"~"^(river|stream|canal|tidal_channel|ditch|drain|fairway)$"]["name:en"];
        nwr($around)["natural"="bay"]["name"];
        nwr($around)["natural"="bay"]["name:en"];
        nwr($around)["natural"="strait"]["name"];
        nwr($around)["landuse"="reservoir"]["name"];
        nwr($around)["landuse"="reservoir"]["name:en"];
        nwr($around)["landuse"="basin"]["name"];
        nwr($around)["natural"="water"]["water"~"^(lake|reservoir|pond|lagoon|oxbow|basin)$"][!"name"][!"name:en"];
        nwr($around)["landuse"="reservoir"][!"name"][!"name:en"];
        nwr($around)["natural"="bay"][!"name"][!"name:en"];
      );
      out tags center;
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
              accessNote = "",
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
 * HTTPS Overpass client with endpoint fallbacks, timeouts, and a small in-memory
 * per-area cache so repeat opens in the same privacy cell are fast.
 * No API key and no billing.
 */
class OverpassNearbyWatersClient(
  private val httpClient: OkHttpClient = defaultHttpClient(),
  private val endpoints: List<String> = DEFAULT_ENDPOINTS,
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
      val errors = mutableListOf<String>()
      for (endpoint in endpoints) {
        try {
          val body = postQuery(endpoint, query)
          if (body.isNullOrBlank()) {
            errors += "$endpoint: empty response"
            continue
          }
          if (body.trimStart().startsWith("<")) {
            errors += "$endpoint: non-JSON response"
            continue
          }
          val waters = OverpassWaterParser.parseElements(body, lat, lon, maxResults)
          val result = OverpassLookupResult(waters = waters, errorMessage = null)
          cache[cacheKey] = CacheEntry(nowMillis, result)
          return@withContext result
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          errors += "${endpoint.substringAfter("//").substringBefore("/")}: ${e.message ?: e.javaClass.simpleName}"
        }
      }
      OverpassLookupResult(
        waters = emptyList(),
        errorMessage =
          "Couldn't reach OpenStreetMap Overpass (${errors.joinToString("; ").ifBlank { "all endpoints failed" }}).",
      )
    }

  fun clearCache() {
    cache.clear()
  }

  private fun postQuery(endpoint: String, query: String): String? {
    val request =
      Request.Builder()
        .url(endpoint)
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .post(FormBody.Builder().add("data", query).build())
        .build()
    httpClient.newCall(request).execute().use { response ->
      val body = response.body?.string()
      if (!response.isSuccessful) {
        throw IOException("HTTP ${response.code}")
      }
      return body
    }
  }

  companion object {
    val shared: OverpassNearbyWatersClient by lazy { OverpassNearbyWatersClient() }

    val DEFAULT_ENDPOINTS: List<String> =
      listOf(
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
      )

    private const val USER_AGENT = "AnglerIQ/1.0 (nearby water lookup; https://github.com/carrissii-lgtm/angler)"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

    private fun defaultHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    internal fun cacheKey(lat: Double, lon: Double, radiusMeters: Int): String {
      // Same 0.05° cell used by privacy mode (~3.5 mi), so coarsened coords still hit the cache.
      val cellLat = ((lat / 0.05).roundToInt() * 0.05)
      val cellLon = ((lon / 0.05).roundToInt() * 0.05)
      return String.format(Locale.US, "%.2f,%.2f:%d", cellLat, cellLon, radiusMeters)
    }
  }
}
