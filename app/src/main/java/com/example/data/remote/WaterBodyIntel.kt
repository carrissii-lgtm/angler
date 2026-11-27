package com.example.data.remote

import kotlin.math.roundToInt

data class NearbyWaterBody(
  val name: String,
  val waterCategory: String, // e.g., "Lake", "River", "Bayou", "Creek", "Bay", "Reservoir", "Pond"
  val distanceLabel: String, // e.g., "3.2 mi E", "14 mi N"
  val latitude: Double,
  val longitude: Double,
  val keySpecies: List<String>,
  val suggestedTackle: String,
  val accessNote: String,
  /** "public", "private", or "unknown" — from OSM access tags when available. */
  val accessKind: String = "unknown",
)

data class LocationFishSpecies(
  val speciesName: String,
  val abundance: String, // e.g., "Abundant", "Common", "Stocked", "Seasonal"
  val activityRating: String, // "Hot", "Active", "Moderate", "Slow"
  val bestBiteWindow: String,
  val holdingDepth: String,
  val topTechnique: String,
  val suggestedRig: String = "",
)

data class LocationWaterConditions(
  val waterType: String,
  val waterTempF: Double,
  val clarity: String,
  val surfaceAndWave: String,
  val flowOrTideSummary: String,
  val pressureAndFront: String,
  val bottomAndCover: String,
  val depthProfile: String,
)

data class LocationStockingReport(
  val agency: String,
  val speciesStocked: String,
  val quantityAndSize: String,
  val scheduleOrDate: String,
  val dropLocation: String,
  val reportType: String, // "STOCKING", "WILD_FISHERY", "BIO_SURVEY", "HABITAT"
  val notes: String,
)

data class LocationRegulationSummary(
  val agency: String,
  val licenseNote: String,
  val seasonStatus: String,
  val sanctuaryOrSpecialNote: String,
  val speciesRules: List<SpeciesRegulationRule>,
)

data class WaterBodyIntelligence(
  val locationName: String,
  val regionLabel: String,
  val latitude: Double,
  val longitude: Double,
  val waterType: String,
  val hereSummary: String,
  val overview: String,
  val marineChartNote: String = "",
  val nearbyWaters: List<NearbyWaterBody>,
  val species: List<LocationFishSpecies>,
  val waterConditions: LocationWaterConditions,
  val regulations: LocationRegulationSummary? = null,
  val stockingStatusSummary: String,
  val stockingReports: List<LocationStockingReport>,
  val isPresetOffline: Boolean = false,
  val generatedAtMillis: Long = System.currentTimeMillis(),
  /** "openstreetmap", "gemini-fallback", "none", or empty for preset/offline. */
  val nearbyWatersSource: String = "",
  /** User-facing note when OSM lookup failed or returned nothing. */
  val nearbyWatersLookupNote: String? = null,
)

object OfflineWaterBodyIntelBuilder {

  fun fromPresetChart(
    chart: WaterBodyChart,
    weather: WeatherConditions,
    selectedDayOffset: Int = 0,
  ): WaterBodyIntelligence {
    val activeDay =
      weather.dailyForecasts.getOrNull(
        selectedDayOffset.coerceIn(0, (weather.dailyForecasts.size - 1).coerceAtLeast(0))
      )
    val waterTemp = activeDay?.estimatedWaterTempF ?: weather.estimatedWaterTempF
    val windMph = activeDay?.windSpeedMph ?: weather.windSpeedMph
    val windDir = activeDay?.windDirection ?: weather.windDirection
    val pressureInHg = activeDay?.pressureInHg ?: weather.pressureInHg
    val pressureTrend = activeDay?.pressureTrend ?: weather.pressureTrend
    val frontPhase = activeDay?.frontPhase ?: weather.frontPhase
    val rainIntensity = activeDay?.rainIntensity ?: weather.rainIntensity
    val biteScore = activeDay?.biteScore ?: weather.biteScore
    val tide = activeDay?.tideForecast ?: weather.tideForecast

    val clarity =
      when {
        rainIntensity == "Heavy Rain" -> "Stained to Muddy (runoff)"
        rainIntensity == "Light Rain" -> "Lightly Stained (2–4 ft vis)"
        chart.waterType.equals("Saltwater", ignoreCase = true) -> "Clear Emerald (6–10 ft vis)"
        chart.id == "driftwood_river" -> "Gin Clear (5–8 ft vis)"
        else -> "Clear to Lightly Stained (4–7 ft vis)"
      }

    val activityBase =
      when {
        biteScore >= 78 -> "Hot"
        biteScore >= 62 -> "Active"
        biteScore >= 48 -> "Moderate"
        else -> "Slow"
      }

    val speciesList =
      chart.speciesRules.mapIndexed { idx, rule ->
        val matchingStructure =
          chart.builtInStructures.getOrNull(idx % chart.builtInStructures.size.coerceAtLeast(1))
        val bestWindow =
          when {
            chart.tidalWater && idx % 2 == 0 ->
              "Incoming Tide (${tide.nextHighLabel.substringBefore(" ")}) & Dawn"
            idx == 0 -> activeDay?.majorBiteWindow ?: weather.majorBiteWindow
            idx == 1 ->
              (activeDay?.biteWindows ?: weather.biteWindows).getOrNull(2)?.timeRange
                ?: "Dusk Low-Light"
            else ->
              (activeDay?.biteWindows ?: weather.biteWindows).getOrNull(1)?.timeRange
                ?: "Midday Solunar"
          }
        val holding =
          if (matchingStructure != null) {
            "${matchingStructure.depthFt} ft • ${matchingStructure.structureType} (${matchingStructure.bottomComposition})"
          } else {
            "8–${(chart.maxDepthFt / 2).coerceAtLeast(10)} ft structure edges"
          }
        val technique =
          matchingStructure?.recommendedLures
            ?: if (chart.tidalWater) "Gold Spoon, Popping Cork & Shrimp" else "Ned Rig, Jig & Swimbait"
        val rig =
          when {
            chart.tidalWater -> "7'0\" Medium Inshore Spinning • 20lb Braid + 20lb Fluoro Leader"
            rule.speciesName.contains("Trout", ignoreCase = true) ->
              "6'6\" Light Spinning • 6lb Fluorocarbon or 9' 5wt Fly Rod"
            else -> "7'0\" Medium-Heavy Casting/Spinning • 12–15lb Fluorocarbon"
          }
        val isStocked =
          chart.quietWaterIntel.any {
            it.intelType == "STOCKING" &&
              it.speciesOrTarget.contains(rule.speciesName.substringBefore(" "), ignoreCase = true)
          }
        LocationFishSpecies(
          speciesName = rule.speciesName,
          abundance = if (isStocked) "Stocked & Common" else if (idx < 2) "Abundant" else "Common",
          activityRating = activityBase,
          bestBiteWindow = bestWindow,
          holdingDepth = holding,
          topTechnique = technique,
          suggestedRig = rig,
        )
      }

    val nearbySpots =
      chart.builtInStructures.map { st ->
        NearbyWaterBody(
          name = st.name,
          waterCategory = st.structureType,
          distanceLabel = "${st.depthFt} ft zone",
          latitude = chart.centerLat + (0.5 - st.relY) * 0.02,
          longitude = chart.centerLon + (st.relX - 0.5) * 0.02,
          keySpecies = chart.speciesRules.take(3).map { it.speciesName },
          suggestedTackle = st.recommendedLures,
          accessNote = st.notes,
        )
      }

    val bottomSummary =
      chart.builtInStructures
        .map { "${it.structureType} (${it.bottomComposition})" }
        .distinct()
        .joinToString(" • ")
        .ifBlank { "Mixed rock, gravel & shoreline cover" }

    val flowOrTide =
      if (chart.tidalWater) {
        "${tide.stage} (${tide.heightFt} ft) • High ${tide.nextHighLabel}"
      } else {
        "Non-tidal ${chart.waterType} • Est. basin flow ~${if (chart.id == "driftwood_river") "1,420" else "680"} CFS"
      }

    val waveEst = (((windMph * 0.095).coerceIn(0.2, 6.5)) * 10.0).roundToInt() / 10.0

    val conditions =
      LocationWaterConditions(
        waterType = chart.waterType,
        waterTempF = waterTemp,
        clarity = clarity,
        surfaceAndWave = "${waveEst} ft chop • ${windMph.roundToInt()} mph $windDir",
        flowOrTideSummary = flowOrTide,
        pressureAndFront = "$pressureInHg inHg ($pressureTrend) • $frontPhase",
        bottomAndCover = bottomSummary,
        depthProfile =
          "Max ${chart.maxDepthFt} ft • Key structure ${chart.builtInStructures.minOfOrNull { it.depthFt } ?: 6}–${chart.builtInStructures.maxOfOrNull { it.depthFt } ?: chart.maxDepthFt} ft",
      )

    val stockingReports =
      chart.quietWaterIntel.map { intel ->
        LocationStockingReport(
          agency = chart.regulations.regionAgency,
          speciesStocked = intel.speciesOrTarget,
          quantityAndSize =
            when (intel.intelType) {
              "STOCKING" -> intel.title
              "BIO_SURVEY" -> "Biologist Field Survey"
              else -> "Installed Fish Habitat"
            },
          scheduleOrDate = intel.scheduleOrDate,
          dropLocation =
            chart.boatRamps.firstOrNull()?.name ?: "${chart.name} (~${intel.depthFt} ft)",
          reportType = intel.intelType,
          notes = intel.summary,
        )
      }

    val hasStocking = stockingReports.any { it.reportType == "STOCKING" }
    val stockingSummary =
      if (hasStocking) {
        "Active hatchery stocking schedule & biologist survey intel logged by ${chart.regulations.regionAgency}."
      } else {
        "Wild self-sustaining ${chart.waterType.lowercase()} fishery monitored by ${chart.regulations.regionAgency} (no hatchery trout plants; artificial reef & survey data below)."
      }

    val topSpNames = speciesList.take(3).joinToString(", ") { it.speciesName }
    val topLure = speciesList.firstOrNull()?.topTechnique ?: "Versatile Jig"

    return WaterBodyIntelligence(
      locationName = chart.name,
      regionLabel = chart.regulations.regionAgency,
      latitude = chart.centerLat,
      longitude = chart.centerLon,
      waterType = chart.waterType,
      hereSummary =
        "Viewing ${chart.name} (${chart.waterType}). Target $topSpNames using $topLure—or tap GPS to auto-load all lakes, rivers & bayous around you.",
      overview =
        "${chart.name} (${chart.waterType}, max ${chart.maxDepthFt} ft) — ${chart.regulations.seasonStatus}. ${chart.regulations.slotLimitNote}.",
      marineChartNote =
        if (chart.tidalWater) {
          "NOAA ENC coastal navigation + OpenSeaMap channel buoys & shoal contours active (max depth ${chart.maxDepthFt} ft). Verify tide clearance over grass bars."
        } else {
          "Offline bathymetric contours & submerged structure chart (max depth ${chart.maxDepthFt} ft) + OpenSeaMap inland markers."
        },
      nearbyWaters = nearbySpots,
      species = speciesList,
      waterConditions = conditions,
      regulations =
        LocationRegulationSummary(
          agency = chart.regulations.regionAgency,
          licenseNote = "Valid state fishing license required (${chart.regulations.dailyBagLimit}).",
          seasonStatus = chart.regulations.seasonStatus,
          sanctuaryOrSpecialNote = chart.regulations.sanctuaryNote,
          speciesRules = chart.speciesRules,
        ),
      stockingStatusSummary = stockingSummary,
      stockingReports = stockingReports,
      isPresetOffline = true,
    )
  }
}
