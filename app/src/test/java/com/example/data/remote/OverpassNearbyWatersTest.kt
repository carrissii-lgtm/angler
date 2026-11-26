package com.example.data.remote

import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverpassNearbyWatersTest {

  private val houstonLat = 29.74
  private val houstonLon = -95.42

  private fun tags(vararg pairs: Pair<String, String>): Map<String, String> = mapOf(*pairs)

  private fun element(
    type: String,
    lat: Double,
    lon: Double,
    tags: Map<String, String>,
    useCenter: Boolean = type != "node",
  ): JSONObject {
    val obj = JSONObject().put("type", type).put("id", type.hashCode() + lat.hashCode())
    val tagObj = JSONObject()
    tags.forEach { (k, v) -> tagObj.put(k, v) }
    obj.put("tags", tagObj)
    if (useCenter) {
      obj.put("center", JSONObject().put("lat", lat).put("lon", lon))
    } else {
      obj.put("lat", lat).put("lon", lon)
    }
    return obj
  }

  private fun overpassJson(vararg elements: JSONObject): String {
    val arr = JSONArray()
    elements.forEach { arr.put(it) }
    return JSONObject().put("elements", arr).toString()
  }

  @Test
  fun categorize_detectsBayouAheadOfRiverTag() {
    assertEquals(
      "Bayou",
      OverpassWaterParser.categorize(tags("waterway" to "river", "name" to "Buffalo Bayou"), "Buffalo Bayou"),
    )
    assertEquals(
      "Bayou",
      OverpassWaterParser.categorize(tags("waterway" to "stream", "name" to "Brays Bayou")),
    )
  }

  @Test
  fun categorize_coversStandardWaterTypes() {
    assertEquals("Lake", OverpassWaterParser.categorize(tags("natural" to "water", "water" to "lake", "name" to "Lake Houston")))
    assertEquals("Pond", OverpassWaterParser.categorize(tags("natural" to "water", "water" to "pond", "name" to "McGovern Lake")))
    assertEquals("Reservoir", OverpassWaterParser.categorize(tags("landuse" to "reservoir", "name" to "Barker Reservoir")))
    assertEquals("River", OverpassWaterParser.categorize(tags("waterway" to "river", "name" to "San Jacinto River")))
    assertEquals("Creek", OverpassWaterParser.categorize(tags("waterway" to "stream", "name" to "White Oak Creek")))
    assertEquals("Canal", OverpassWaterParser.categorize(tags("waterway" to "canal", "name" to "Houston Ship Channel")))
    assertEquals("Bay", OverpassWaterParser.categorize(tags("natural" to "bay", "name" to "Galveston Bay")))
    assertEquals("Tidal channel", OverpassWaterParser.categorize(tags("waterway" to "tidal_channel", "name" to "Clear Creek Channel")))
    assertEquals("Basin", OverpassWaterParser.categorize(tags("landuse" to "basin", "name" to "Storm Basin")))
  }

  @Test
  fun displayName_prefersNameThenLocalizedKeys() {
    assertEquals("Buffalo Bayou", OverpassWaterParser.displayName(tags("name" to "Buffalo Bayou", "name:en" to "Other")))
    assertEquals("Clear Lake", OverpassWaterParser.displayName(tags("name:en" to "Clear Lake")))
    assertEquals("Official Pond", OverpassWaterParser.displayName(tags("official_name" to "Official Pond")))
    assertEquals(null, OverpassWaterParser.displayName(tags("water" to "lake")))
  }

  @Test
  fun parse_prefersNamedAndKeepsSubstantialUnnamed() {
    val json =
      overpassJson(
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "Buffalo Bayou")),
        element("way", 29.75, -95.43, tags("natural" to "water", "water" to "lake")), // unnamed lake, keep
        element("way", 29.741, -95.421, tags("waterway" to "ditch")), // unnamed ditch, drop
        element("relation", 29.55, -94.90, tags("natural" to "bay", "name" to "Galveston Bay")),
      )
    val waters = OverpassWaterParser.parseElements(json, houstonLat, houstonLon, maxResults = 40)
    val names = waters.map { it.name }
    assertTrue(names.contains("Buffalo Bayou"))
    assertTrue(names.contains("Galveston Bay"))
    assertTrue(names.any { it.startsWith("Unnamed lake") })
    assertFalse(names.any { it.contains("ditch", ignoreCase = true) })
    assertEquals("Bayou", waters.first { it.name == "Buffalo Bayou" }.waterCategory)
    assertEquals("Bay", waters.first { it.name == "Galveston Bay" }.waterCategory)
  }

  @Test
  fun parse_readsNodeLatLonAndWayCenter() {
    val json =
      overpassJson(
        element("node", 29.74, -95.41, tags("natural" to "water", "water" to "pond", "name" to "Node Pond"), useCenter = false),
        element("way", 29.73, -95.40, tags("natural" to "water", "water" to "lake", "name" to "Center Lake"), useCenter = true),
      )
    val waters = OverpassWaterParser.parseElements(json, houstonLat, houstonLon)
    assertEquals(2, waters.size)
    val pond = waters.first { it.name == "Node Pond" }
    val lake = waters.first { it.name == "Center Lake" }
    assertEquals(29.74, pond.latitude, 0.0001)
    assertEquals(-95.41, pond.longitude, 0.0001)
    assertEquals(29.73, lake.latitude, 0.0001)
    assertEquals(-95.40, lake.longitude, 0.0001)
  }

  @Test
  fun parse_dedupesSameNameKeepingCloserAndSortsNearestFirst() {
    val json =
      overpassJson(
        element("way", 29.90, -95.42, tags("waterway" to "river", "name" to "Buffalo Bayou")), // farther
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "buffalo  bayou")), // closer, same name
        element("way", 29.80, -95.50, tags("natural" to "water", "water" to "lake", "name" to "Sheldon Lake")),
      )
    val waters = OverpassWaterParser.parseElements(json, houstonLat, houstonLon)
    assertEquals(1, waters.count { OverpassWaterParser.normalizeName(it.name) == "buffalo bayou" })
    val buffalo = waters.first { OverpassWaterParser.normalizeName(it.name) == "buffalo bayou" }
    assertEquals(29.76, buffalo.latitude, 0.0001)
    assertTrue(waters.first().name.contains("Buffalo") || waters.first().name.contains("buffalo") || waters[0].waterCategory.isNotBlank())
    // Nearest first among remaining unique names — Buffalo at ~4 mi should beat Sheldon (~8 mi+)
    assertEquals("buffalo bayou", OverpassWaterParser.normalizeName(waters.first().name))
  }

  @Test
  fun parse_capsResultsAndSkipsInvalidCoordinates() {
    val elements = mutableListOf<JSONObject>()
    repeat(50) { i ->
      elements +=
        element(
          "way",
          29.74 + i * 0.01,
          -95.42,
          tags("natural" to "water", "water" to "pond", "name" to "Pond $i"),
        )
    }
    elements += element("way", 999.0, -95.42, tags("natural" to "water", "water" to "lake", "name" to "Invalid"))
    val waters = OverpassWaterParser.parseElements(overpassJson(*elements.toTypedArray()), houstonLat, houstonLon, maxResults = 40)
    assertEquals(40, waters.size)
    assertFalse(waters.any { it.name == "Invalid" })
    // First should be the closest (Pond 0 at the origin)
    assertEquals("Pond 0", waters.first().name)
  }

  @Test
  fun distanceLabel_andHaversine_areReasonableForHouston() {
    val miles = OverpassWaterParser.haversineMiles(29.74, -95.42, 29.76, -95.36)
    assertTrue("expected a few miles, got $miles", miles in 3.0..6.0)
    assertEquals("Right here", OverpassWaterParser.distanceLabel(0.05, "E"))
    val label = OverpassWaterParser.distanceLabel(miles, OverpassWaterParser.compassDirection(29.74, -95.42, 29.76, -95.36))
    assertTrue(label.contains("mi"))
    // Buffalo Bayou center used here is east-northeast of 29.74, -95.42
    val dir = OverpassWaterParser.compassDirection(29.74, -95.42, 29.76, -95.36)
    assertTrue("direction was $dir", dir in setOf("E", "NE", "N"))
    assertTrue(abs(OverpassWaterParser.haversineMiles(0.0, 0.0, 0.0, 0.0)) < 0.0001)
  }

  @Test
  fun accessKind_readsOnlyExplicitOsmTags() {
    assertEquals("public", OverpassWaterParser.accessKind(tags("access" to "yes")))
    assertEquals("public", OverpassWaterParser.accessKind(tags("access" to "permissive", "name" to "Park Pond")))
    assertEquals("public", OverpassWaterParser.accessKind(tags("leisure" to "fishing")))
    assertEquals("private", OverpassWaterParser.accessKind(tags("access" to "private")))
    assertEquals("private", OverpassWaterParser.accessKind(tags("access:boat" to "no")))
    assertEquals("unknown", OverpassWaterParser.accessKind(tags("natural" to "water", "name" to "Buffalo Bayou")))
    assertEquals("unknown", OverpassWaterParser.accessKind(tags("waterway" to "canal", "boat" to "no", "name" to "Ditch")))
  }

  @Test
  fun parse_copiesAccessKindAndNoteOntoWaters() {
    val json =
      overpassJson(
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "Buffalo Bayou", "access" to "yes")),
        element("way", 29.75, -95.40, tags("natural" to "water", "water" to "pond", "name" to "Private Pond", "access" to "private")),
        element("way", 29.74, -95.41, tags("natural" to "water", "water" to "lake", "name" to "McGovern Lake")),
      )
    val waters = OverpassWaterParser.parseElements(json, houstonLat, houstonLon)
    val buffalo = waters.first { it.name == "Buffalo Bayou" }
    val pond = waters.first { it.name == "Private Pond" }
    val lake = waters.first { it.name == "McGovern Lake" }
    assertEquals("public", buffalo.accessKind)
    assertTrue(buffalo.accessNote.contains("Public", ignoreCase = true))
    assertEquals("private", pond.accessKind)
    assertTrue(pond.accessNote.contains("Private", ignoreCase = true))
    assertEquals("unknown", lake.accessKind)
    assertEquals("", lake.accessNote)
  }

  @Test
  fun buildQuery_usesBboxTimeout15AndCenterTags() {
    val query = OverpassWaterParser.buildQuery(29.73, -95.42)
    assertTrue(query.contains("[timeout:15]"))
    assertTrue(query.contains("out center tags"))
    assertTrue(query.contains("""["natural"="water"]["name"]"""))
    assertTrue(query.contains("""["waterway"~"^(river|stream|canal)$"]["name"]"""))
    assertTrue(query.contains("""["natural"="bay"]["name"]"""))
    assertTrue(query.contains("""["landuse"="reservoir"]["name"]"""))
    assertFalse("around: is slower than a bbox for this query", query.contains("around:"))
    assertFalse(query.contains("node("))
    // 25 km bbox around Houston should include Brays/Buffalo Bayou (~2 mi) and not be tiny.
    val box = OverpassWaterParser.boundingBox(29.73, -95.42)
    assertEquals(4, box.size)
    assertTrue("south ${box[0]}", box[0] in 29.40..29.60)
    assertTrue("west ${box[1]}", box[1] in -95.80..-95.55)
    assertTrue("north ${box[2]}", box[2] in 29.90..30.05)
    assertTrue("east ${box[3]}", box[3] in -95.30..-95.10)
    val bboxNeedle = String.format(java.util.Locale.US, "nwr(%.5f,%.5f,%.5f,%.5f)", box[0], box[1], box[2], box[3])
    assertTrue("missing $bboxNeedle in $query", query.contains(bboxNeedle))
  }

  @Test
  fun cacheKey_roundsToPrivacyCell() {
    val a = OverpassNearbyWatersClient.cacheKey(29.74, -95.42, 25_000)
    val b = OverpassNearbyWatersClient.cacheKey(29.76, -95.41, 25_000)
    // 29.74 and 29.76 both round to 29.75; -95.42 and -95.41 both round to -95.40
    assertEquals(a, b)
    val far = OverpassNearbyWatersClient.cacheKey(30.10, -95.42, 25_000)
    assertFalse(a == far)
  }

  private fun scriptedClient(bodiesByHost: Map<String, String>): OverpassNearbyWatersClient {
    val interceptor = Interceptor { chain ->
      val host = chain.request().url.host
      val payload = bodiesByHost[host] ?: error("unexpected host $host")
      Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(payload.toResponseBody("application/json".toMediaType()))
        .build()
    }
    val http = OkHttpClient.Builder().addInterceptor(interceptor).build()
    val endpoints = bodiesByHost.keys.map { "https://$it/api/interpreter" }
    return OverpassNearbyWatersClient(
      httpClient = http,
      endpoints = endpoints,
      perEndpointTimeoutMs = 2_000,
      overallTimeoutMs = 3_000,
    )
  }

  @Test
  fun client_skipsEmptyJsonAndReturnsFirstNonEmpty() = runBlocking {
    val full =
      overpassJson(
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "Buffalo Bayou"), useCenter = true),
        element("way", 29.75, -95.40, tags("waterway" to "river", "name" to "Brays Bayou"), useCenter = true),
      )
    val client =
      scriptedClient(
        mapOf(
          "empty.example" to """{"elements":[]}""",
          "full.example" to full,
        )
      )
    val result = client.fetchNearbyWaters(29.73, -95.42)
    assertEquals(null, result.errorMessage)
    assertEquals(2, result.waters.size)
    assertTrue(result.waters.any { it.name == "Buffalo Bayou" })
    assertTrue(result.waters.any { it.name == "Brays Bayou" })
  }

  @Test
  fun client_timesOutAHungEndpointAndUsesAFastSibling() = runBlocking {
    val full =
      overpassJson(
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "Buffalo Bayou"), useCenter = true),
      )
    val interceptor = Interceptor { chain ->
      when (chain.request().url.host) {
        "hang.example" -> {
          try {
            Thread.sleep(5_000)
          } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
          }
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("""{"elements":[]}""".toResponseBody("application/json".toMediaType()))
            .build()
        }
        "fast.example" ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(full.toResponseBody("application/json".toMediaType()))
            .build()
        else -> error("unexpected host")
      }
    }
    val http =
      OkHttpClient.Builder()
        .addInterceptor(interceptor)
        .callTimeout(2, TimeUnit.SECONDS)
        .build()
    val client =
      OverpassNearbyWatersClient(
        httpClient = http,
        endpoints = listOf("https://hang.example/api/interpreter", "https://fast.example/api/interpreter"),
        perEndpointTimeoutMs = 400,
        overallTimeoutMs = 1_500,
      )
    val started = System.currentTimeMillis()
    val result = client.fetchNearbyWaters(29.73, -95.42)
    val elapsed = System.currentTimeMillis() - started
    assertEquals(listOf("Buffalo Bayou"), result.waters.map { it.name })
    assertTrue("should not wait on the hung endpoint, took ${elapsed}ms", elapsed < 1_500)
  }

  @Test
  fun client_cachesByRoundedCell() = runBlocking {
    var hits = 0
    val full =
      overpassJson(
        element("way", 29.76, -95.36, tags("waterway" to "river", "name" to "Buffalo Bayou"), useCenter = true),
      )
    val interceptor = Interceptor { chain ->
      hits += 1
      Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(full.toResponseBody("application/json".toMediaType()))
        .build()
    }
    val client =
      OverpassNearbyWatersClient(
        httpClient = OkHttpClient.Builder().addInterceptor(interceptor).build(),
        endpoints = listOf("https://once.example/api/interpreter"),
      )
    val first = client.fetchNearbyWaters(29.73, -95.42, nowMillis = 1_000)
    val second = client.fetchNearbyWaters(29.74, -95.41, nowMillis = 2_000)
    assertEquals(1, hits)
    assertFalse(first.fromCache)
    assertTrue(second.fromCache)
    assertEquals("Buffalo Bayou", second.waters.single().name)
  }

  private fun water(
    name: String,
    lat: Double,
    lon: Double,
    species: List<String> = emptyList(),
    tackle: String = "",
    access: String = "",
  ) =
    NearbyWaterBody(
      name = name,
      waterCategory = "Bayou",
      distanceLabel = "1.0 mi",
      latitude = lat,
      longitude = lon,
      keySpecies = species,
      suggestedTackle = tackle,
      accessNote = access,
    )

  @Test
  fun merge_keepsOsmWatersAndIgnoresGeminiCoordinates() {
    val osm = listOf(water("Buffalo Bayou", 29.76, -95.36))
    val gemini =
      listOf(
        water("Buffalo Bayou", 29.10, -94.90, species = listOf("Redfish"), tackle = "Soft plastic"),
        water("Galveston Bay", 29.30, -94.80, species = listOf("Speckled Trout")),
        water("West Bay", 29.25, -94.95),
        water("East Bay", 29.50, -94.70),
      )
    val merged = NearbyWatersMerger.merge(osm, gemini, osmErrorMessage = null)
    assertEquals("openstreetmap", merged.source)
    assertEquals(listOf("Buffalo Bayou"), merged.waters.map { it.name })
    assertEquals(29.76, merged.waters.single().latitude, 0.0001)
    assertEquals(-95.36, merged.waters.single().longitude, 0.0001)
    assertEquals(listOf("Redfish"), merged.waters.single().keySpecies)
    assertEquals("Soft plastic", merged.waters.single().suggestedTackle)
    assertTrue(merged.note == null)
  }

  @Test
  fun merge_doesNotUseGeminiCoastalFallbackWhenOsmIsEmpty() {
    val gemini =
      listOf(
        water("Galveston Bay", 29.30, -94.80),
        water("West Bay", 29.25, -94.95),
        water("Trinity Bay", 29.70, -94.75),
        water("East Bay", 29.50, -94.70),
      )
    val merged = NearbyWatersMerger.merge(emptyList(), gemini, osmErrorMessage = "Overpass timed out")
    assertEquals("none", merged.source)
    assertTrue(merged.waters.isEmpty())
    assertTrue(merged.note!!.contains("Overpass timed out"))
  }

  @Test
  fun liveWeatherCache_hitsWithin15MinutesAndExpiresAfter() {
    LiveWeatherCache.clear()
    val weather = SolunarCalculator.offlineFallback("Houston, Texas", 29.74, -95.42).copy(isLive = true, airTempF = 58.0)
    val t0 = 1_000_000L
    assertTrue(LiveWeatherCache.get(29.74, -95.42, t0) == null)
    LiveWeatherCache.put(29.74, -95.42, weather, t0)
    val hit = LiveWeatherCache.get(29.73, -95.41, t0 + 14 * 60 * 1000L)
    assertNotNull(hit)
    assertEquals(58.0, hit!!.airTempF, 0.01)
    // Different privacy cell should miss.
    assertTrue(LiveWeatherCache.get(30.20, -95.42, t0 + 1_000L) == null)
    assertTrue(LiveWeatherCache.get(29.74, -95.42, t0 + LiveWeatherCache.TTL_MS) == null)
    LiveWeatherCache.clear()
  }

  @Test
  fun mapHeaderWeatherLine_includesObservationTimeWhenLive() {
    val live =
      SolunarCalculator.offlineFallback("Houston, Texas", 29.74, -95.42)
        .copy(isLive = true, airTempF = 58.0, windSpeedMph = 11.0, windDirection = "NW", fetchedAtMillis = 1_000L)
    val line = live.mapHeaderWeatherLine()
    assertTrue(line.startsWith("58°F • 11 mph NW • as of "))
    val offline = live.copy(isLive = false)
    assertEquals("58°F • 11 mph NW • Offline", offline.mapHeaderWeatherLine())
  }
}
