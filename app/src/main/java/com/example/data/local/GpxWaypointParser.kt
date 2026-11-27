package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.Xml
import androidx.core.content.FileProvider
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaypointPin
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong
import org.xmlpull.v1.XmlPullParser

data class GpxImportResult(
  val waypoints: List<WaypointPin>,
  val skippedCount: Int,
  val sourceName: String,
)

private data class RawGpxPoint(
  val lat: Double,
  val lon: Double,
  val name: String,
  val desc: String,
  val comment: String,
  val symbol: String,
  val elevationMeters: Double?,
  val depthMeters: Double?,
)

object GpxWaypointParser {

  fun parseFromUri(
    context: Context,
    uri: Uri,
    targetChart: WaterBodyChart,
    sourceName: String = "GPX File",
  ): Result<GpxImportResult> {
    return try {
      val stream =
        context.contentResolver.openInputStream(uri)
          ?: return Result.failure(IllegalStateException("Could not open the selected GPX file."))
      stream.use { input ->
        val parsed = parseStream(input, targetChart, sourceName)
        Result.success(parsed)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  internal fun parseStream(
    input: InputStream,
    targetChart: WaterBodyChart,
    sourceName: String,
  ): GpxImportResult {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(input, null)

    val rawPoints = mutableListOf<RawGpxPoint>()
    var skipped = 0

    var inPoint = false
    var currentLat: Double? = null
    var currentLon: Double? = null
    var currentName = ""
    var currentDesc = ""
    var currentCmt = ""
    var currentSym = ""
    var currentEle: Double? = null
    var currentDepthMeters: Double? = null
    var activeTag: String? = null

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
      when (eventType) {
        XmlPullParser.START_TAG -> {
          val tagName = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
          if (tagName == "wpt" || tagName == "rtept") {
            inPoint = true
            currentLat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
            currentLon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
            currentName = ""
            currentDesc = ""
            currentCmt = ""
            currentSym = ""
            currentEle = null
            currentDepthMeters = null
            activeTag = null
          } else if (inPoint) {
            activeTag = tagName
          }
        }
        XmlPullParser.TEXT -> {
          if (inPoint && activeTag != null) {
            val text = parser.text.orEmpty().trim()
            if (text.isNotEmpty()) {
              when (activeTag) {
                "name" -> currentName = if (currentName.isEmpty()) text else "$currentName $text"
                "desc" -> currentDesc = if (currentDesc.isEmpty()) text else "$currentDesc $text"
                "cmt" -> currentCmt = if (currentCmt.isEmpty()) text else "$currentCmt $text"
                "sym", "type" -> currentSym = text
                "ele" -> currentEle = text.toDoubleOrNull()
                "depth", "waterdepth" -> currentDepthMeters = text.toDoubleOrNull()
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tagName = parser.name.orEmpty().substringAfter(':').lowercase(Locale.US)
          if (tagName == "wpt" || tagName == "rtept") {
            val lat = currentLat
            val lon = currentLon
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
              rawPoints +=
                RawGpxPoint(
                  lat = lat,
                  lon = lon,
                  name = currentName.ifBlank { "GPX Spot #${rawPoints.size + 1}" },
                  desc = currentDesc,
                  comment = currentCmt,
                  symbol = currentSym,
                  elevationMeters = currentEle,
                  depthMeters = currentDepthMeters,
                )
            } else {
              skipped++
            }
            inPoint = false
            activeTag = null
          } else if (inPoint && activeTag == tagName) {
            activeTag = null
          }
        }
      }
      eventType = parser.next()
    }

    if (rawPoints.isEmpty()) {
      return GpxImportResult(emptyList(), skipped, sourceName)
    }

    val minLat = rawPoints.minOf { it.lat }
    val maxLat = rawPoints.maxOf { it.lat }
    val minLon = rawPoints.minOf { it.lon }
    val maxLon = rawPoints.maxOf { it.lon }
    val latSpan = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.02
    val lonSpan = (maxLon - minLon).takeIf { it > 0.0005 } ?: 0.02

    val pins =
      rawPoints.mapIndexed { idx, pt ->
        val relX =
          if (rawPoints.size == 1) {
            val chartRelX = 0.5 + (pt.lon - targetChart.centerLon) / 0.02
            if (chartRelX in 0.08..0.92) chartRelX else 0.52
          } else {
            (0.12 + ((pt.lon - minLon) / lonSpan) * 0.76).coerceIn(0.08, 0.92)
          }
        val relY =
          if (rawPoints.size == 1) {
            val chartRelY = 0.5 - (pt.lat - targetChart.centerLat) / 0.02
            if (chartRelY in 0.08..0.92) chartRelY else 0.48
          } else {
            (0.88 - ((pt.lat - minLat) / latSpan) * 0.76).coerceIn(0.08, 0.92)
          }

        val combinedText = "${pt.name} ${pt.desc} ${pt.comment} ${pt.symbol}".lowercase(Locale.US)
        val depthFt =
          when {
            pt.depthMeters != null && pt.depthMeters > 0.0 -> (pt.depthMeters * 3.28084).roundToLong().coerceAtLeast(1L)
            pt.elevationMeters != null && pt.elevationMeters < 0.0 ->
              (abs(pt.elevationMeters) * 3.28084).roundToLong().coerceAtLeast(1L)
            else -> extractDepthFeetFromText(combinedText) ?: 14L
          }
        val structureType =
          when {
            combinedText.contains("wreck") -> "Artificial Wreck"
            combinedText.contains("timber") || combinedText.contains("brush") || combinedText.contains("tree") ->
              "Submerged Timber"
            combinedText.contains("weed") || combinedText.contains("grass") || combinedText.contains("kelp") ->
              "Weed Bed"
            combinedText.contains("channel") || combinedText.contains("drop") || combinedText.contains("ledge") ->
              "Creek Channel"
            combinedText.contains("bridge") || combinedText.contains("dam") || combinedText.contains("dock") ->
              "Bridge / Dam"
            else -> "Rocky Reef"
          }
        val waypointKind =
          when {
            combinedText.contains("caught") || combinedText.contains("fished") || combinedText.contains("fish") ->
              "FISHED"
            combinedText.contains("scout") || combinedText.contains("try") || combinedText.contains("plan") ->
              "WANT_TO_FISH"
            else -> "STRUCTURE"
          }
        val hasSeaweed =
          combinedText.contains("weed") || combinedText.contains("grass") || combinedText.contains("lily") ||
            combinedText.contains("kelp")
        val mergedNotes =
          listOfNotNull(
            pt.desc.takeIf { it.isNotBlank() },
            pt.comment.takeIf { it.isNotBlank() && it != pt.desc },
            "Imported via GPX ($sourceName)",
          ).joinToString(" • ")

        WaypointPin(
          id = "",
          mapChartId = targetChart.id,
          name = pt.name.ifBlank { "GPX Waypoint ${idx + 1}" },
          waypointKind = waypointKind,
          structureType = structureType,
          bottomComposition = if (hasSeaweed) "Grass & Lily" else "Rock & Gravel",
          depthFt = depthFt,
          deepWater = depthFt >= 18L,
          hasSeaweed = hasSeaweed,
          relX = relX,
          relY = relY,
          latitude = pt.lat,
          longitude = pt.lon,
          notes = mergedNotes,
        )
      }

    return GpxImportResult(waypoints = pins, skippedCount = skipped, sourceName = sourceName)
  }

  private fun extractDepthFeetFromText(text: String): Long? {
    val ftMatch = Regex("""(\d{1,3})\s*(?:ft|feet|')""").find(text)
    ftMatch?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it.coerceIn(1L, 400L) }
    val mMatch = Regex("""(\d{1,3})\s*m\b""").find(text)
    mMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let {
      return (it * 3.28084).roundToLong().coerceIn(1L, 400L)
    }
    return null
  }

  fun exportWaypointsToGpxUri(context: Context, waypoints: List<WaypointPin>): Uri? {
    return try {
      val dir = File(context.cacheDir, "exports").apply { mkdirs() }
      val file = File(dir, "angleriq_waypoints_${System.currentTimeMillis()}.gpx")
      val isoFmt =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      val nowIso = isoFmt.format(Date())
      val xml =
        buildString {
          appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
          appendLine(
            """<gpx version="1.1" creator="Angler Command" xmlns="http://www.topografix.com/GPX/1/1">"""
          )
          appendLine("  <metadata>")
          appendLine("    <name>Angler Command Offline Waypoints</name>")
          appendLine("    <time>$nowIso</time>")
          appendLine("  </metadata>")
          waypoints.forEach { wp ->
            val safeName = escapeXml(wp.name.ifBlank { "Waypoint" })
            val safeDesc =
              escapeXml(
                "${wp.structureType} • ${wp.depthFt} ft • ${wp.bottomComposition}" +
                  if (wp.notes.isNotBlank()) " — ${wp.notes}" else ""
              )
            val depthMeters = String.format(Locale.US, "%.2f", wp.depthFt / 3.28084)
            appendLine(
              String.format(
                Locale.US,
                """  <wpt lat="%.6f" lon="%.6f">""",
                wp.latitude,
                wp.longitude,
              )
            )
            appendLine("    <name>$safeName</name>")
            appendLine("    <desc>$safeDesc</desc>")
            appendLine("    <sym>${escapeXml(wp.waypointKind)}</sym>")
            appendLine("    <extensions><depth>$depthMeters</depth></extensions>")
            appendLine("  </wpt>")
          }
          appendLine("</gpx>")
        }
      file.writeText(xml)
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
      null
    }
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
}
