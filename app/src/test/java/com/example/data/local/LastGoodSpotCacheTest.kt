package com.example.data.local

import com.example.data.remote.LocationWaterConditions
import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.SolunarCalculator
import com.example.data.remote.WaterBodyIntelligence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LastGoodSpotCacheTest {

  private fun water(name: String, lat: Double = 29.76, lon: Double = -95.36, category: String = "Bayou") =
    NearbyWaterBody(
      name = name,
      waterCategory = category,
      distanceLabel = "1.0 mi",
      latitude = lat,
      longitude = lon,
      keySpecies = emptyList(),
      suggestedTackle = "",
      accessNote = "",
    )

  private fun intel(
    source: String,
    waters: List<NearbyWaterBody>,
    preset: Boolean = false,
  ) =
    WaterBodyIntelligence(
      locationName = "Houston, Texas",
      regionLabel = "Local waters",
      latitude = 29.74,
      longitude = -95.42,
      waterType = "Mixed",
      hereSummary = "test",
      overview = "test",
      nearbyWaters = waters,
      species = emptyList(),
      waterConditions =
        LocationWaterConditions("Mixed", 60.0, "", "", "", "", "", ""),
      stockingStatusSummary = "",
      stockingReports = emptyList(),
      isPresetOffline = preset,
      nearbyWatersSource = source,
    )

  @Test
  fun areaKey_roundsToPrivacyCell() {
    assertEquals(LastGoodSpotCache.areaKey(29.74, -95.42), LastGoodSpotCache.areaKey(29.73, -95.41))
    assertTrue(LastGoodSpotCache.areaKey(29.74, -95.42) != LastGoodSpotCache.areaKey(30.20, -95.42))
  }

  @Test
  fun failedFetch_doesNotReplaceOsmResultsWithGeminiCoastalList() {
    val osm = intel("openstreetmap", listOf(water("Buffalo Bayou"), water("McGovern Lake")))
    val gemini =
      intel(
        "gemini-fallback",
        listOf(
          water("Galveston Bay", 29.30, -94.80, "Bay"),
          water("West Bay", 29.25, -94.95, "Bay"),
          water("Trinity Bay", 29.70, -94.75, "Bay"),
          water("East Bay", 29.50, -94.70, "Bay"),
        ),
      )
    assertTrue(LastGoodSpotCache.isOsmQuality(osm))
    assertTrue(LastGoodSpotCache.isLegacyGeminiIntel(gemini))
    assertFalse(LastGoodSpotCache.shouldReplaceDisplayed(osm, gemini))
    assertFalse(LastGoodSpotCache.shouldReplaceDisplayed(osm, null))
  }

  @Test
  fun missingSourceOnDisk_isTreatedAsLegacyGemini() {
    val legacy = intel("", listOf(water("Galveston Bay", category = "Bay")))
    assertTrue(LastGoodSpotCache.isLegacyGeminiIntel(legacy))
    assertFalse(LastGoodSpotCache.shouldReplaceDisplayed(null, legacy))
  }

  @Test
  fun newerOsmList_mayReplaceOlderOsmList() {
    val first = intel("openstreetmap", listOf(water("Buffalo Bayou")))
    val second = intel("openstreetmap", listOf(water("Buffalo Bayou"), water("Brays Bayou")))
    assertTrue(LastGoodSpotCache.shouldReplaceDisplayed(first, second))
  }

  @Test
  fun pickWeather_keepsLastGoodLiveReadingAndTimestamp() {
    val live =
      SolunarCalculator.offlineFallback("Houston, Texas", 29.74, -95.42)
        .copy(isLive = true, airTempF = 58.0, fetchedAtMillis = 1_000L)
    val dummy =
      SolunarCalculator.offlineFallback("Houston, Texas", 29.74, -95.42)
        .copy(isLive = false, airTempF = 64.0, fetchedAtMillis = 2_000L)
    val picked = LastGoodSpotCache.pickWeather(live, dummy, disk = live)
    assertTrue(picked.isLive)
    assertEquals(58.0, picked.airTempF, 0.01)
    assertEquals(1_000L, picked.fetchedAtMillis)
  }

  @Test
  fun typeBadge_coversRequestedWaterTypes() {
    assertEquals("LK", LastGoodSpotCache.typeBadge("Lake"))
    assertEquals("PD", LastGoodSpotCache.typeBadge("Pond"))
    assertEquals("RSV", LastGoodSpotCache.typeBadge("Reservoir"))
    assertEquals("RV", LastGoodSpotCache.typeBadge("River"))
    assertEquals("BYU", LastGoodSpotCache.typeBadge("Bayou"))
    assertEquals("STR", LastGoodSpotCache.typeBadge("Creek"))
    assertEquals("CNL", LastGoodSpotCache.typeBadge("Canal"))
  }
}
