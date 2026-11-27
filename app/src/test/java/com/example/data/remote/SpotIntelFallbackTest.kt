package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotIntelFallbackTest {

  @Test
  fun noteMentionsOsmWhenWatersExist() {
    val note = SpotIntelFallback.noteForGeminiFailure(hasOsmWaters = true)
    assertTrue(note.startsWith(SpotIntelFallback.SPECIES_NOTES_UNAVAILABLE))
    assertTrue(note.contains("OpenStreetMap"))
  }

  @Test
  fun noteStaysNonBlockingWhenOsmIsEmpty() {
    val note =
      SpotIntelFallback.noteForGeminiFailure(
        hasOsmWaters = false,
        osmLookupError = "Firebase App Check token is invalid.",
      )
    assertTrue(note.startsWith(SpotIntelFallback.SPECIES_NOTES_UNAVAILABLE))
    assertFalse(note.contains("Could not load spot intelligence"))
  }

  @Test
  fun appCheckMessagesAreDetected() {
    val err = IllegalStateException("Firebase App Check token is invalid.")
    assertTrue(SpotIntelFallback.isAppCheckFailure(err))
    assertTrue(SpotIntelFallback.isAppCheckFailure(RuntimeException("wrap", err)))
    assertFalse(SpotIntelFallback.isAppCheckFailure(IllegalStateException("Overpass timed out")))
  }

  @Test
  fun softIntelKeepsOsmWatersAndSpeciesNote() {
    val weather = SolunarCalculator.offlineFallback("Houston, Texas", 29.74, -95.42)
    val waters =
      listOf(
        NearbyWaterBody(
          name = "Buffalo Bayou",
          waterCategory = "Bayou",
          distanceLabel = "1.0 mi",
          latitude = 29.76,
          longitude = -95.36,
          keySpecies = emptyList(),
          suggestedTackle = "",
          accessNote = "",
        )
      )
    val intel =
      SpotIntelFallback.softIntel(
        locationLabel = "Houston, Texas",
        lat = 29.74,
        lon = -95.42,
        weather = weather,
        waters = waters,
        note = SpotIntelFallback.noteForGeminiFailure(hasOsmWaters = true),
      )
    assertEquals(1, intel.nearbyWaters.size)
    assertEquals("openstreetmap", intel.nearbyWatersSource)
    assertEquals("Buffalo Bayou", intel.nearbyWaters.first().name)
    assertTrue(intel.species.isNotEmpty())
    assertTrue(intel.nearbyWatersLookupNote!!.startsWith(SpotIntelFallback.SPECIES_NOTES_UNAVAILABLE))
    assertFalse(intel.isPresetOffline)
  }
}
