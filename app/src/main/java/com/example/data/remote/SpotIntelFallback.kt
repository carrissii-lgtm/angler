package com.example.data.remote

import kotlin.math.roundToInt

/** Soft-fallback helpers so Nearby Waters never depends on App Check or Gemini. */
object SpotIntelFallback {
  const val SPECIES_NOTES_UNAVAILABLE = "Species notes unavailable"

  fun noteForGeminiFailure(hasOsmWaters: Boolean, osmLookupError: String? = null): String {
    return when {
      hasOsmWaters -> "$SPECIES_NOTES_UNAVAILABLE. Nearby waters are from OpenStreetMap."
      !osmLookupError.isNullOrBlank() -> "$SPECIES_NOTES_UNAVAILABLE. $osmLookupError"
      else -> SPECIES_NOTES_UNAVAILABLE
    }
  }

  fun isAppCheckFailure(error: Throwable): Boolean {
    val text =
      generateSequence(error) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" ")
    return text.contains("App Check", ignoreCase = true) ||
      text.contains("FirebaseAppCheck", ignoreCase = true)
  }

  fun softIntel(
    locationLabel: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
    waters: List<NearbyWaterBody> = emptyList(),
    note: String = SPECIES_NOTES_UNAVAILABLE,
  ): WaterBodyIntelligence {
    return WaterBodyIntelligence(
      locationName = locationLabel,
      regionLabel = "Local waters",
      latitude = lat,
      longitude = lon,
      waterType = "Mixed",
      hereSummary =
        if (waters.isNotEmpty()) {
          "Nearby lakes, rivers, and ponds around $locationLabel are listed from OpenStreetMap."
        } else {
          "Nearby waters around $locationLabel could not be refreshed right now."
        },
      overview = note,
      nearbyWaters = waters,
      species = emptyList(),
      waterConditions =
        LocationWaterConditions(
          waterType = "Mixed",
          waterTempF = weather.estimatedWaterTempF,
          clarity = "See local conditions",
          surfaceAndWave =
            "${weather.waveHeightFt} ft chop • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection}",
          flowOrTideSummary = "${weather.tideForecast.stage} (${weather.tideForecast.heightFt} ft)",
          pressureAndFront =
            "${weather.pressureInHg} inHg (${weather.pressureTrend}) • ${weather.frontPhase}",
          bottomAndCover = "Check the water you select for cover and depth.",
          depthProfile = "Varies by water body",
        ),
      stockingStatusSummary = note,
      stockingReports = emptyList(),
      isPresetOffline = false,
      nearbyWatersSource = if (waters.isNotEmpty()) "openstreetmap" else "none",
      nearbyWatersLookupNote = note,
    )
  }
}
