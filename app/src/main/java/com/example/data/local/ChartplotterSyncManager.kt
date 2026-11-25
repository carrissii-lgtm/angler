package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaypointPin
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

enum class ChartplotterBrand(val label: String) {
  GARMIN("Garmin"),
  LOWRANCE("Lowrance"),
  HUMMINBIRD("Humminbird"),
}

data class SonarContourPoint(
  val latitude: Double,
  val longitude: Double,
  val depthFt: Double,
  val waterTempF: Double? = null,
  val relX: Double = 0.5,
  val relY: Double = 0.5,
)

data class ImportedSonarContourTrack(
  val id: String,
  val brand: String,
  val name: String,
  val importedAtMillis: Long,
  val minDepthFt: Double,
  val maxDepthFt: Double,
  val points: List<SonarContourPoint>,
)

data class ChartplotterSyncImportResult(
  val brand: ChartplotterBrand,
  val waypoints: List<WaypointPin>,
  val contourTrack: ImportedSonarContourTrack?,
)

/**
 * Offline, Zero-Leak Chartplotter & Sonar Log Importer for Garmin, Lowrance, and Humminbird.
 * Parses GPX waypoints/tracklogs (<wpt>, <rtept>, <trkpt> with depth/water-temp extensions)
 * and CSV sonar depth logs (Quickdraw / Genesis / AutoChart) and stores custom depth contours
 * strictly on-device in private app storage.
 */
class ChartplotterSyncManager(private val appContext: Context) {

  private val dir: File by lazy {
    File(appContext.filesDir, "chartplotter_contours").apply { mkdirs() }
  }
  private val tracksFile: File by lazy { File(dir, "tracks.json") }

  private val _contourTracks = MutableStateFlow<List<ImportedSonarContourTrack>>(emptyList())
  val contourTracks: StateFlow<List<ImportedSonarContourTrack>> = _contourTracks.asStateFlow()

  suspend fun hydrateFromDisk() =
    withContext(Dispatchers.IO) {
      _contourTracks.value = loadTracksFromDisk()
    }

  suspend fun importFile(
    context: Context,
    uri: Uri,
    brand: ChartplotterBrand,
    targetChart: WaterBodyChart,
  ): Result<ChartplotterSyncImportResult> =
    withContext(Dispatchers.IO) {
      try {
        val rawBytes =
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext Result.failure(
              IllegalStateException("Could not read the selected ${brand.label} file.")
            )
        val sourceName =
          uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "${brand.label} Export" }
            ?: "${brand.label} Export"

        val headText =
          rawBytes
            .copyOfRange(0, minOf(rawBytes.size, 512))
            .toString(Charsets.UTF_8)
            .trimStart()
        val isXmlGpx =
          headText.startsWith("<") || sourceName.lowercase(Locale.US).endsWith(".gpx") ||
            sourceName.lowercase(Locale.US).endsWith(".xml")

        val waypoints: List<WaypointPin>
        val rawTrackPts: List<RawDepthPoint>

        if (isXmlGpx) {
          val gpxParsed =
            GpxWaypointParser.parseStream(
              ByteArrayInputStream(rawBytes),
              targetChart,
              "${brand.label} ($sourceName)",
            )
          waypoints = gpxParsed.waypoints
          rawTrackPts = parseGpxTrackDepthPoints(ByteArrayInputStream(rawBytes))
        } else {
          waypoints = emptyList()
          rawTrackPts = parseCsvSonarDepthPoints(ByteArrayInputStream(rawBytes))
        }

        val contourTrack =
          if (rawTrackPts.isNotEmpty()) {
            val projected = projectDepthPoints(rawTrackPts, targetChart)
            val track =
              ImportedSonarContourTrack(
                id = UUID.randomUUID().toString(),
                brand = brand.label,
                name = sourceName.substringBeforeLast('.').ifBlank { "${brand.label} Sonar Log" },
                importedAtMillis = System.currentTimeMillis(),
                minDepthFt = projected.minOf { it.depthFt },
                maxDepthFt = projected.maxOf { it.depthFt },
                points = projected,
              )
            val updated = (listOf(track) + _contourTracks.value).take(8)
            _contourTracks.value = updated
            saveTracksToDisk(updated)
            track
          } else {
            null
          }

        if (waypoints.isEmpty() && contourTrack == null) {
          return@withContext Result.failure(
            IllegalArgumentException(
              "No waypoints or sonar depth log rows found in '$sourceName'. Supported: Garmin, Lowrance, and Humminbird GPX or CSV depth logs."
            )
          )
        }

        Result.success(
          ChartplotterSyncImportResult(
            brand = brand,
            waypoints = waypoints,
            contourTrack = contourTrack,
          )
        )
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun clearContourTracks() =
    withContext(Dispatchers.IO) {
      _contourTracks.value = emptyList()
      try {
        if (tracksFile.exists()) tracksFile.delete()
      } catch (_: Exception) {}
    }

  private data class RawDepthPoint(
    val lat: Double,
    val lon: Double,
    val depthFt: Double,
    val waterTempF: Double?,
  )

  private fun parseGpxTrackDepthPoints(input: ByteArrayInputStream): List<RawDepthPoint> {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(input, null)

    val points = mutableListOf<RawDepthPoint>()
    var inTrkPt = false
    var lat: Double? = null
    var lon: Double? = null
    var depthMeters: Double? = null
    var eleMeters: Double? = null
    var waterTempC: Double? = null
    var activeTag: String? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
          if (tag == "trkpt") {
            inTrkPt = true
            lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
            lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
            depthMeters = null
            eleMeters = null
            waterTempC = null
            activeTag = null
          } else if (inTrkPt) {
            activeTag = tag
          }
        }
        XmlPullParser.TEXT -> {
          if (inTrkPt && activeTag != null) {
            val txt = parser.text.orEmpty().trim()
            if (txt.isNotEmpty()) {
              when (activeTag) {
                "depth", "waterdepth" -> depthMeters = txt.toDoubleOrNull()
                "ele" -> eleMeters = txt.toDoubleOrNull()
                "wtemp", "watertemp", "temp" -> waterTempC = txt.toDoubleOrNull()
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
          if (tag == "trkpt") {
            val la = lat
            val lo = lon
            if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
              val dFt =
                when {
                  depthMeters != null && depthMeters > 0.0 -> depthMeters * 3.28084
                  eleMeters != null && eleMeters < 0.0 -> abs(eleMeters) * 3.28084
                  else -> 12.0
                }
              val tempF =
                waterTempC?.let { raw ->
                  if (raw < 42.0) raw * 9.0 / 5.0 + 32.0 else raw
                }
              points += RawDepthPoint(la, lo, dFt.coerceIn(0.5, 400.0), tempF)
            }
            inTrkPt = false
            activeTag = null
          } else if (inTrkPt && activeTag == tag) {
            activeTag = null
          }
        }
      }
      event = parser.next()
    }
    return downsample(points, maxPoints = 220)
  }

  private fun parseCsvSonarDepthPoints(input: ByteArrayInputStream): List<RawDepthPoint> {
    val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
    val lines = reader.readLines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }
    if (lines.isEmpty()) return emptyList()

    val delimiter = if (lines.first().contains(';')) ';' else ','
    val firstCols = lines.first().split(delimiter).map { it.trim().trim('"').lowercase(Locale.US) }
    val hasHeader = firstCols.any { it.contains("lat") || it.contains("depth") || it.contains("lon") }

    var latIdx = 0
    var lonIdx = 1
    var depthIdx = 2
    var tempIdx = -1
    var depthIsMeters = false

    if (hasHeader) {
      latIdx = firstCols.indexOfFirst { it == "lat" || it.contains("latitude") }.takeIf { it >= 0 } ?: 0
      lonIdx =
        firstCols.indexOfFirst { it == "lon" || it == "lng" || it.contains("longitude") }.takeIf { it >= 0 }
          ?: 1
      depthIdx =
        firstCols.indexOfFirst { it.contains("depth") || it.contains("waterdepth") || it == "z" || it == "ele" }
          .takeIf { it >= 0 } ?: 2
      tempIdx = firstCols.indexOfFirst { it.contains("temp") || it.contains("wtemp") }
      val depthHeader = firstCols.getOrNull(depthIdx).orEmpty()
      depthIsMeters = depthHeader.contains("_m") || depthHeader.contains("(m)") || depthHeader.endsWith("m")
    }

    val startRow = if (hasHeader) 1 else 0
    val points = mutableListOf<RawDepthPoint>()
    for (i in startRow until lines.size) {
      val cols = lines[i].split(delimiter).map { it.trim().trim('"') }
      val la = cols.getOrNull(latIdx)?.toDoubleOrNull() ?: continue
      val lo = cols.getOrNull(lonIdx)?.toDoubleOrNull() ?: continue
      val rawDepth = cols.getOrNull(depthIdx)?.toDoubleOrNull() ?: continue
      if (la !in -90.0..90.0 || lo !in -180.0..180.0) continue
      val depthFt = (if (depthIsMeters) abs(rawDepth) * 3.28084 else abs(rawDepth)).coerceIn(0.5, 400.0)
      val rawTemp = if (tempIdx >= 0) cols.getOrNull(tempIdx)?.toDoubleOrNull() else null
      val tempF = rawTemp?.let { if (it < 42.0) it * 9.0 / 5.0 + 32.0 else it }
      points += RawDepthPoint(la, lo, depthFt, tempF)
    }
    return downsample(points, maxPoints = 220)
  }

  private fun downsample(list: List<RawDepthPoint>, maxPoints: Int): List<RawDepthPoint> {
    if (list.size <= maxPoints) return list
    val step = list.size.toDouble() / maxPoints
    return List(maxPoints) { idx -> list[(idx * step).toInt().coerceIn(0, list.lastIndex)] }
  }

  private fun projectDepthPoints(
    raw: List<RawDepthPoint>,
    targetChart: WaterBodyChart,
  ): List<SonarContourPoint> {
    val minLat = raw.minOf { it.lat }
    val maxLat = raw.maxOf { it.lat }
    val minLon = raw.minOf { it.lon }
    val maxLon = raw.maxOf { it.lon }
    val latSpan = (maxLat - minLat).takeIf { it > 0.0004 } ?: 0.02
    val lonSpan = (maxLon - minLon).takeIf { it > 0.0004 } ?: 0.02

    return raw.map { pt ->
      val relX =
        if (raw.size == 1) {
          (0.5 + (pt.lon - targetChart.centerLon) / 0.02).coerceIn(0.10, 0.90)
        } else {
          (0.14 + ((pt.lon - minLon) / lonSpan) * 0.72).coerceIn(0.10, 0.90)
        }
      val relY =
        if (raw.size == 1) {
          (0.5 - (pt.lat - targetChart.centerLat) / 0.02).coerceIn(0.10, 0.90)
        } else {
          (0.86 - ((pt.lat - minLat) / latSpan) * 0.72).coerceIn(0.10, 0.90)
        }
      SonarContourPoint(
        latitude = pt.lat,
        longitude = pt.lon,
        depthFt = pt.depthFt,
        waterTempF = pt.waterTempF,
        relX = relX,
        relY = relY,
      )
    }
  }

  private fun saveTracksToDisk(tracks: List<ImportedSonarContourTrack>) {
    try {
      val arr = JSONArray()
      tracks.forEach { tr ->
        val ptsArr = JSONArray()
        tr.points.forEach { p ->
          ptsArr.put(
            JSONObject().apply {
              put("lat", p.latitude)
              put("lon", p.longitude)
              put("depthFt", p.depthFt)
              p.waterTempF?.let { put("waterTempF", it) }
              put("relX", p.relX)
              put("relY", p.relY)
            }
          )
        }
        arr.put(
          JSONObject().apply {
            put("id", tr.id)
            put("brand", tr.brand)
            put("name", tr.name)
            put("importedAtMillis", tr.importedAtMillis)
            put("minDepthFt", tr.minDepthFt)
            put("maxDepthFt", tr.maxDepthFt)
            put("points", ptsArr)
          }
        )
      }
      tracksFile.writeText(arr.toString())
    } catch (_: Exception) {}
  }

  private fun loadTracksFromDisk(): List<ImportedSonarContourTrack> {
    if (!tracksFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(tracksFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val ptsJson = obj.optJSONArray("points") ?: JSONArray()
          val pts =
            buildList {
              for (j in 0 until ptsJson.length()) {
                val po = ptsJson.getJSONObject(j)
                add(
                  SonarContourPoint(
                    latitude = po.getDouble("lat"),
                    longitude = po.getDouble("lon"),
                    depthFt = po.getDouble("depthFt"),
                    waterTempF = if (po.has("waterTempF")) po.getDouble("waterTempF") else null,
                    relX = po.optDouble("relX", 0.5),
                    relY = po.optDouble("relY", 0.5),
                  )
                )
              }
            }
          if (pts.isNotEmpty()) {
            add(
              ImportedSonarContourTrack(
                id = obj.optString("id", UUID.randomUUID().toString()),
                brand = obj.optString("brand", "Garmin"),
                name = obj.optString("name", "Sonar Depth Track"),
                importedAtMillis = obj.optLong("importedAtMillis", 0L),
                minDepthFt = obj.optDouble("minDepthFt", pts.minOf { it.depthFt }),
                maxDepthFt = obj.optDouble("maxDepthFt", pts.maxOf { it.depthFt }),
                points = pts,
              )
            )
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
