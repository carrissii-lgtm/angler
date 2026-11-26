package com.example.data.local

import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.WeatherConditions
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure helpers for last-good OSM nearby-water + weather fallback.
 * A later weak or failed fetch must never replace a good live result.
 */
object LastGoodSpotCache {
  const val PURGE_VERSION = 5
  const val NAME_LABEL_MIN_ZOOM = 13.0
  private const val CELL_DEG = 0.05

  fun areaKey(lat: Double, lon: Double): String {
    val cellLat = (lat / CELL_DEG).roundToInt() * CELL_DEG
    val cellLon = (lon / CELL_DEG).roundToInt() * CELL_DEG
    return String.format(Locale.US, "%.2f,%.2f", cellLat, cellLon)
  }

  fun isOsmQuality(intel: WaterBodyIntelligence?): Boolean =
    intel != null &&
      !intel.isPresetOffline &&
      intel.nearbyWatersSource == "openstreetmap" &&
      intel.nearbyWaters.isNotEmpty()

  /**
   * Legacy Gemini / pre-v4 Spot Intel lists (often coastal bays far from inland GPS).
   * Missing source + any waters is treated as legacy because v2/v3 did not persist the source.
   */
  fun isLegacyGeminiIntel(intel: WaterBodyIntelligence?): Boolean {
    if (intel == null || intel.isPresetOffline) return false
    if (intel.nearbyWatersSource == "openstreetmap") return false
    if (intel.nearbyWatersSource == "none") return false
    if (intel.nearbyWatersSource == "gemini-fallback") return true
    return intel.nearbyWaters.isNotEmpty()
  }

  /**
   * Whether [candidate] may replace what is already on screen.
   * Once OSM waters are showing, only a newer OSM list may replace them.
   */
  fun shouldReplaceDisplayed(
    current: WaterBodyIntelligence?,
    candidate: WaterBodyIntelligence?,
  ): Boolean {
    if (candidate == null) return false
    if (isLegacyGeminiIntel(candidate) && !isOsmQuality(candidate)) return false
    if (current == null) return isOsmQuality(candidate) || !isLegacyGeminiIntel(candidate)
    if (isOsmQuality(current)) return isOsmQuality(candidate)
    if (isOsmQuality(candidate)) return true
    return !isLegacyGeminiIntel(candidate)
  }

  /**
   * Prefer a live observation (keeping its "as of" time) over an offline dummy
   * or a failed refresh.
   */
  fun pickWeather(
    current: WeatherConditions?,
    incoming: WeatherConditions,
    disk: WeatherConditions? = null,
  ): WeatherConditions {
    if (incoming.isLive) return incoming
    val live = listOfNotNull(current, disk).filter { it.isLive }.maxByOrNull { it.fetchedAtMillis }
    return live ?: incoming
  }

  fun typeBadge(category: String): String {
    val c = category.lowercase(Locale.US)
    return when {
      "bayou" in c -> "BYU"
      "creek" in c || "stream" in c || "brook" in c -> "STR"
      "reservoir" in c -> "RSV"
      "pond" in c -> "PD"
      "lake" in c -> "LK"
      "river" in c -> "RV"
      "canal" in c || "ditch" in c || "drain" in c -> "CNL"
      "bay" in c || "strait" in c -> "BAY"
      else -> "WTR"
    }
  }

  fun accessLabel(kind: String): String =
    when (kind.trim().lowercase(Locale.US)) {
      "public" -> "Public access (OSM)"
      "private" -> "Private property — stay waterborne; do not trespass on shore."
      else -> "Access unknown (no OSM access tag)"
    }

  fun pinColorArgb(category: String, accessKind: String, showAccess: Boolean): Int {
    val kind = accessKind.lowercase(Locale.US)
    if (showAccess && kind == "public") return 0xFF009646.toInt()
    if (showAccess && kind == "private") return 0xFFC62828.toInt()
    val c = category.lowercase(Locale.US)
    return when {
      "bayou" in c || "creek" in c || "stream" in c -> 0xFF00695C.toInt()
      "reservoir" in c || "lake" in c -> 0xFF01579B.toInt()
      "pond" in c -> 0xFF0277BD.toInt()
      "river" in c -> 0xFF0277BD.toInt()
      "canal" in c -> 0xFF37474F.toInt()
      "bay" in c -> 0xFF006064.toInt()
      else -> 0xFF00796B.toInt()
    }
  }

  fun enrichWaterFromLaterIntel(opened: NearbyWaterBody, latest: WaterBodyIntelligence?): NearbyWaterBody {
    if (latest == null) return opened
    val match =
      latest.nearbyWaters.firstOrNull { it.name.equals(opened.name, ignoreCase = true) }
        ?: return opened
    return opened.copy(
      keySpecies = opened.keySpecies.ifEmpty { match.keySpecies },
      suggestedTackle = opened.suggestedTackle.ifBlank { match.suggestedTackle },
      accessNote = opened.accessNote.ifBlank { match.accessNote },
      accessKind = if (opened.accessKind != "unknown") opened.accessKind else match.accessKind,
    )
  }
}
