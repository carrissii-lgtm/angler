package com.example.data.remote

import kotlin.math.roundToInt

/** Soft-fallback helpers so Nearby Waters and Species Intel never break offline or without App Check. */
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

  fun isLikelyCoastal(locationLabel: String, lat: Double, lon: Double): Boolean {
    val lower = locationLabel.lowercase()
    val coastalKeywords =
      listOf(
        "galveston", "matagorda", "freeport", "surfside", "corpus", "laguna", "port aransas",
        "rockport", "sabine", "trinity bay", "west bay", "east bay", "san luis", "bayou",
        "bay", "gulf", "coast", "inlet", "pass", "jetty", "marsh", "beach", "island", "estuary",
        "tampa", "miami", "keys", "charleston", "mobile", "biloxi", "pensacola", "savannah",
      )
    if (coastalKeywords.any { it in lower }) return true
    // Texas / Gulf Coast littoral band heuristic
    return lat in 25.5..30.15 && lon in -97.8..-80.0 && (lat < 29.75 || lower.contains("tx"))
  }

  fun regionalFallbackSpecies(
    locationLabel: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
  ): List<LocationFishSpecies> {
    val coastal = isLikelyCoastal(locationLabel, lat, lon)
    val tempF = weather.estimatedWaterTempF.roundToInt()
    val frontNote = "${weather.frontPhase} (${weather.pressureTrend} ${weather.pressureInHg} inHg)"
    return if (coastal) {
      listOf(
        LocationFishSpecies(
          speciesName = "Speckled Trout (Spotted Seatrout)",
          abundance = "Common",
          activityRating = if (weather.biteScore >= 75) "Hot" else "Active",
          bestBiteWindow = "Dawn & outgoing tide • $frontNote",
          holdingDepth = if (tempF < 60) "4–8 ft mud/shell drop-offs" else "2–5 ft shell reefs & grass edges",
          topTechnique = "Slow-roll 4\" paddle tail on 1/8–1/4 oz jighead or suspending twitchbait (MirrOlure/Corky)",
          suggestedRig = "15 lb braid + 20 lb fluorocarbon leader",
        ),
        LocationFishSpecies(
          speciesName = "Red Drum (Redfish)",
          abundance = "Abundant",
          activityRating = "Active",
          bestBiteWindow = "Moving tide around marsh drains & wind-blown shorelines",
          holdingDepth = "1–4 ft marsh drains, grass lines & oyster shell",
          topTechnique = "Weedless gold spoon, popping cork + shrimp, or paddle tail along drain mouths",
          suggestedRig = "20 lb braid + 25 lb fluorocarbon leader",
        ),
        LocationFishSpecies(
          speciesName = "Southern Flounder",
          abundance = "Common",
          activityRating = "Moderate",
          bestBiteWindow = "Falling tide at channel mouths & marsh guts",
          holdingDepth = "3–10 ft sandy/muddy drop-offs & bulkhead edges",
          topTechnique = "Slow-drag Gulp! Swimming Mullet on 1/4 oz jighead; pause 3 seconds on taps",
          suggestedRig = "15 lb braid + 20 lb fluorocarbon leader",
        ),
        LocationFishSpecies(
          speciesName = "Sheepshead",
          abundance = "Common",
          activityRating = "Active",
          bestBiteWindow = "Slack-to-slow tide along jetties & pilings",
          holdingDepth = "4–12 ft rock jetties, barnacle pilings & shell",
          topTechnique = "Vertical drop live shrimp or fiddler crab tight to structure",
          suggestedRig = "20 lb braid + 20 lb fluorocarbon + #1 live-bait hook",
        ),
      )
    } else {
      listOf(
        LocationFishSpecies(
          speciesName = "Largemouth Bass",
          abundance = "Abundant",
          activityRating = if (weather.biteScore >= 75) "Hot" else "Active",
          bestBiteWindow = "Dawn, dusk & pre-front windows • $frontNote",
          holdingDepth = if (tempF < 58) "8–18 ft channel ledges & brush" else "2–10 ft grass edges, docks & points",
          topTechnique = "Spinnerbait or ChatterBait on wind-blown banks; Texas-rigged worm or Ned rig in cover",
          suggestedRig = "12–15 lb fluorocarbon or 30 lb braid for heavy cover",
        ),
        LocationFishSpecies(
          speciesName = "White & Black Crappie",
          abundance = "Common",
          activityRating = "Active",
          bestBiteWindow = "Early morning & late afternoon near shaded timber",
          holdingDepth = "6–16 ft brush piles, bridge pilings & creek channels",
          topTechnique = "Vertical jig 1/16–1/8 oz tube/minnow plastic slowly above cover",
          suggestedRig = "6 lb monofilament or 4 lb fluorocarbon",
        ),
        LocationFishSpecies(
          speciesName = "Channel Catfish",
          abundance = "Abundant",
          activityRating = "Active",
          bestBiteWindow = "Overcast skies, dusk & after rain runoff",
          holdingDepth = "6–20 ft creek channels, riprap & wind-blown coves",
          topTechnique = "Carolina-rigged cut shad or punch bait anchored on bottom",
          suggestedRig = "15–20 lb mono + 1/2 oz egg sinker + 2/0 circle hook",
        ),
        LocationFishSpecies(
          speciesName = "Bluegill / Sunfish",
          abundance = "Abundant",
          activityRating = "Hot",
          bestBiteWindow = "Mid-morning to sunset along shallow banks",
          holdingDepth = "1–6 ft docks, riprap & shallow weed edges",
          topTechnique = "1/32 oz micro-jig or live worm under a small float",
          suggestedRig = "4 lb monofilament + #8 Aberdeen hook",
        ),
      )
    }
  }

  fun softIntel(
    locationLabel: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
    waters: List<NearbyWaterBody> = emptyList(),
    note: String = SPECIES_NOTES_UNAVAILABLE,
  ): WaterBodyIntelligence {
    val coastal = isLikelyCoastal(locationLabel, lat, lon)
    val species = regionalFallbackSpecies(locationLabel, lat, lon, weather)
    val waterTypeLabel = if (coastal) "Coastal Saltwater / Inshore" else "Freshwater Lake / River"
    val overviewText =
      if (waters.isNotEmpty()) {
        "Local offline species & tactics loaded for $locationLabel ($waterTypeLabel). Nearby waters from OpenStreetMap."
      } else {
        "Local offline species & tactics loaded for $locationLabel ($waterTypeLabel)."
      }

    return WaterBodyIntelligence(
      locationName = locationLabel,
      regionLabel = if (coastal) "Coastal Inshore Waters" else "Regional Inland Waters",
      latitude = lat,
      longitude = lon,
      waterType = waterTypeLabel,
      hereSummary =
        if (waters.isNotEmpty()) {
          "Nearby waters around $locationLabel loaded from OpenStreetMap with regional species & rig notes."
        } else {
          "Regional species & rig intel loaded offline for $locationLabel."
        },
      overview = overviewText,
      nearbyWaters = waters,
      species = species,
      waterConditions =
        LocationWaterConditions(
          waterType = waterTypeLabel,
          waterTempF = weather.estimatedWaterTempF,
          clarity = if (coastal && weather.windSpeedMph >= 12.0) "Stained" else "Clear to Stained",
          surfaceAndWave =
            "${weather.waveHeightFt} ft chop • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection}",
          flowOrTideSummary = "${weather.tideForecast.stage} (${weather.tideForecast.heightFt} ft)",
          pressureAndFront =
            "${weather.pressureInHg} inHg (${weather.pressureTrend}) • ${weather.frontPhase}",
          bottomAndCover =
            if (coastal) "Mud/shell flats, oyster reefs, marsh drains & grass lines"
            else "Channel drop-offs, brush piles, timber, docks & grass edges",
          depthProfile = if (coastal) "1–12 ft flats & guts" else "2–25 ft banks & channels",
        ),
      stockingStatusSummary = "Local offline intel active — tap Refresh with signal for state stocking bulletins.",
      stockingReports = emptyList(),
      isPresetOffline = false,
      nearbyWatersSource = if (waters.isNotEmpty()) "openstreetmap" else "none",
      nearbyWatersLookupNote = note,
    )
  }
}
