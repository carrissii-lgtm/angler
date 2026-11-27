package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.AnglerRepository
import com.example.ui.LureRecommendation
import com.example.ui.screens.LureVisualKind
import com.example.ui.screens.extractLureSizeLabel
import com.example.ui.screens.inferLureVisualKind
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NwsWeatherServiceTest {

  private val sampleHourlyHouston =
    """
    {
      "properties": {
        "periods": [
          {
            "number": 1,
            "startTime": "2026-11-26T14:00:00-06:00",
            "temperature": 58,
            "windSpeed": "9 mph",
            "windDirection": "NNE",
            "shortForecast": "Sunny",
            "probabilityOfPrecipitation": { "value": 5 }
          },
          {
            "number": 2,
            "startTime": "2026-11-26T15:00:00-06:00",
            "temperature": 57,
            "windSpeed": "8 mph",
            "windDirection": "NE",
            "shortForecast": "Sunny",
            "probabilityOfPrecipitation": { "value": 5 }
          },
          {
            "number": 3,
            "startTime": "2026-11-26T22:00:00-06:00",
            "temperature": 44,
            "windSpeed": "6 mph",
            "windDirection": "E",
            "shortForecast": "Clear",
            "probabilityOfPrecipitation": { "value": 0 }
          }
        ]
      }
    }
    """.trimIndent()

  private val sample14PeriodHouston =
    """
    {
      "properties": {
        "periods": [
          { "number": 1, "name": "Today", "isDaytime": true, "temperature": 58, "windSpeed": "8 to 12 mph", "windDirection": "NNE", "shortForecast": "Sunny", "probabilityOfPrecipitation": { "value": 5 } },
          { "number": 2, "name": "Tonight", "isDaytime": false, "temperature": 39, "windSpeed": "6 mph", "windDirection": "E", "shortForecast": "Mostly Clear", "probabilityOfPrecipitation": { "value": 5 } },
          { "number": 3, "name": "Friday", "isDaytime": true, "temperature": 68, "windSpeed": "10 mph", "windDirection": "SE", "shortForecast": "Partly Sunny", "probabilityOfPrecipitation": { "value": 15 } },
          { "number": 4, "name": "Friday Night", "isDaytime": false, "temperature": 54, "windSpeed": "9 mph", "windDirection": "SE", "shortForecast": "Mostly Cloudy", "probabilityOfPrecipitation": { "value": 20 } },
          { "number": 5, "name": "Saturday", "isDaytime": true, "temperature": 75, "windSpeed": "12 to 16 mph", "windDirection": "S", "shortForecast": "Chance Showers", "probabilityOfPrecipitation": { "value": 55 } },
          { "number": 6, "name": "Saturday Night", "isDaytime": false, "temperature": 68, "windSpeed": "12 mph", "windDirection": "S", "shortForecast": "Showers Likely", "probabilityOfPrecipitation": { "value": 65 } },
          { "number": 7, "name": "Sunday", "isDaytime": true, "temperature": 73, "windSpeed": "10 mph", "windDirection": "SW", "shortForecast": "Partly Cloudy", "probabilityOfPrecipitation": { "value": 30 } },
          { "number": 8, "name": "Sunday Night", "isDaytime": false, "temperature": 52, "windSpeed": "14 mph", "windDirection": "NW", "shortForecast": "Partly Cloudy", "probabilityOfPrecipitation": { "value": 15 } },
          { "number": 9, "name": "Monday", "isDaytime": true, "temperature": 61, "windSpeed": "12 mph", "windDirection": "N", "shortForecast": "Sunny", "probabilityOfPrecipitation": { "value": 10 } },
          { "number": 10, "name": "Monday Night", "isDaytime": false, "temperature": 43, "windSpeed": "7 mph", "windDirection": "NNE", "shortForecast": "Clear", "probabilityOfPrecipitation": { "value": 5 } },
          { "number": 11, "name": "Tuesday", "isDaytime": true, "temperature": 65, "windSpeed": "8 mph", "windDirection": "E", "shortForecast": "Sunny", "probabilityOfPrecipitation": { "value": 10 } },
          { "number": 12, "name": "Tuesday Night", "isDaytime": false, "temperature": 49, "windSpeed": "7 mph", "windDirection": "SE", "shortForecast": "Mostly Clear", "probabilityOfPrecipitation": { "value": 10 } },
          { "number": 13, "name": "Wednesday", "isDaytime": true, "temperature": 71, "windSpeed": "10 mph", "windDirection": "SSE", "shortForecast": "Partly Sunny", "probabilityOfPrecipitation": { "value": 20 } },
          { "number": 14, "name": "Wednesday Night", "isDaytime": false, "temperature": 58, "windSpeed": "9 mph", "windDirection": "S", "shortForecast": "Partly Cloudy", "probabilityOfPrecipitation": { "value": 20 } }
        ]
      }
    }
    """.trimIndent()

  private val sampleObservationsFalling =
    """
    {
      "features": [
        { "properties": { "barometricPressure": { "value": 101120.0 } } },
        { "properties": { "barometricPressure": { "value": 101280.0 } } },
        { "properties": { "barometricPressure": { "value": 101460.0 } } }
      ]
    }
    """.trimIndent()

  @Test
  fun parseNwsWeather_usesReal7DayHighsLowsPressureAndWarmupShifts() {
    val parsed =
      NwsWeatherService.parseNwsWeather(
        locationLabel = "Houston, TX",
        latitude = 29.7604,
        longitude = -95.3698,
        hourlyJson = sampleHourlyHouston,
        forecastJson = sample14PeriodHouston,
        observationsJson = sampleObservationsFalling,
        nowMillis = 1_764_200_000_000L,
      )
    assertNotNull(parsed)
    val w = parsed!!
    assertTrue(w.isLive)
    assertEquals(1011.2, w.pressureHpa, 0.1)
    assertEquals(29.86, w.pressureInHg, 0.02)
    assertEquals("Falling", w.pressureTrend)

    assertEquals(10, w.dailyForecasts.size)
    // Day 0: Today 58 / 39
    assertEquals(58.0, w.dailyForecasts[0].highTempF, 0.1)
    assertEquals(39.0, w.dailyForecasts[0].lowTempF, 0.1)
    // Day 1: Friday warm-up 68 / 54 -> Gradual Warm-Up
    assertEquals(68.0, w.dailyForecasts[1].highTempF, 0.1)
    assertEquals(54.0, w.dailyForecasts[1].lowTempF, 0.1)
    assertEquals("Gradual Warm-Up", w.dailyForecasts[1].frontPhase)
    // Day 2: Saturday 75 / 68 with 65% rain -> Before a Front & Prime bite
    assertEquals(75.0, w.dailyForecasts[2].highTempF, 0.1)
    assertEquals(68.0, w.dailyForecasts[2].lowTempF, 0.1)
    assertEquals(65, w.dailyForecasts[2].precipProbPercent)
    assertEquals("Before a Front", w.dailyForecasts[2].frontPhase)
    assertEquals("Prime", w.dailyForecasts[2].biteRating)
    // Day 4: Monday drops from 73 to 61 -> After Cold Front
    assertEquals(61.0, w.dailyForecasts[4].highTempF, 0.1)
    assertEquals("After Cold Front", w.dailyForecasts[4].frontPhase)

    // Days 7..9 extend smoothly from Day 6 (71 / 58), never offline synthetic tags
    w.dailyForecasts.forEach { day ->
      assertFalse(day.conditionLabel.contains("Offline", ignoreCase = true))
      assertTrue(day.highTempF >= day.lowTempF)
    }
    assertTrue(abs(w.dailyForecasts[7].highTempF - w.dailyForecasts[6].highTempF) <= 3.5)
    assertTrue(abs(w.dailyForecasts[9].highTempF - w.dailyForecasts[6].highTempF) <= 5.0)
  }

  @Test
  fun parseNwsWeather_handlesEveningTonightFirstPeriodCleanly() {
    val eveningForecast =
      """
      {
        "properties": {
          "periods": [
            { "number": 1, "name": "Tonight", "isDaytime": false, "temperature": 39, "windSpeed": "6 mph", "windDirection": "E", "shortForecast": "Clear", "probabilityOfPrecipitation": { "value": 0 } },
            { "number": 2, "name": "Friday", "isDaytime": true, "temperature": 68, "windSpeed": "10 mph", "windDirection": "SE", "shortForecast": "Partly Sunny", "probabilityOfPrecipitation": { "value": 15 } },
            { "number": 3, "name": "Friday Night", "isDaytime": false, "temperature": 54, "windSpeed": "9 mph", "windDirection": "SE", "shortForecast": "Mostly Cloudy", "probabilityOfPrecipitation": { "value": 20 } }
          ]
        }
      }
      """.trimIndent()

    val parsed =
      NwsWeatherService.parseNwsWeather(
        locationLabel = "Houston, TX",
        latitude = 29.7604,
        longitude = -95.3698,
        hourlyJson = sampleHourlyHouston,
        forecastJson = eveningForecast,
        observationsJson = null,
        nowMillis = 1_764_215_000_000L,
      )
    assertNotNull(parsed)
    val w = parsed!!
    assertEquals(58.0, w.dailyForecasts[0].highTempF, 0.1)
    assertEquals(39.0, w.dailyForecasts[0].lowTempF, 0.1)
    assertEquals(68.0, w.dailyForecasts[1].highTempF, 0.1)
    assertEquals(54.0, w.dailyForecasts[1].lowTempF, 0.1)
  }

  @Test
  fun frontBiteHud_distinguishesColdSlowVsPreFrontFastBite() {
    val base = SolunarCalculator.offlineFallback("Houston, TX", 29.76, -95.37)
    val cold =
      base.copy(
        airTempF = 49.0,
        estimatedWaterTempF = 51.5,
        frontPhase = "After Cold Front",
        biteScore = 44,
        biteRating = "Slow",
      )
    val coldHud = cold.frontBiteHud(selectedDayIndex = 0, currentHourOfDay = 8)
    assertEquals("Cold • Slow Finesse Bite", coldHud.bitePaceLabel)

    val preFront =
      base.copy(
        airTempF = 74.0,
        estimatedWaterTempF = 68.0,
        frontPhase = "Before a Front",
        biteScore = 88,
        biteRating = "Prime",
      )
    val warmHud = preFront.frontBiteHud(selectedDayIndex = 0, currentHourOfDay = 7)
    assertEquals("Warming Pre-Front • Fast Aggressive Bite", warmHud.bitePaceLabel)
    assertTrue(warmHud.peakWindowTime.isNotBlank())
  }

  @Test
  fun copyPhotoAndCommunityThumbnail_strip100PercentOfExifGpsMetadata() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val rawFile = File(context.cacheDir, "raw_with_gps.jpg")
    val bmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
    FileOutputStream(rawFile).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, out) }

    // Inject sensitive GPS coordinates into source JPEG EXIF tags
    val sourceExif = ExifInterface(rawFile.absolutePath)
    sourceExif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, "29/1,45/1,37/1")
    sourceExif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
    sourceExif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "95/1,22/1,11/1")
    sourceExif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
    sourceExif.setAttribute(ExifInterface.TAG_MAKE, "SecretHoneyHoleCam")
    sourceExif.saveAttributes()
    assertNotNull(ExifInterface(rawFile.absolutePath).getAttribute(ExifInterface.TAG_GPS_LATITUDE))

    val savedPath = AnglerRepository.scrubAndSavePhotoToStorage(context, Uri.fromFile(rawFile))
    assertNotNull(savedPath)
    val scrubbedExif = ExifInterface(savedPath!!)
    assertNull(scrubbedExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
    assertNull(scrubbedExif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
    assertNull(scrubbedExif.getAttribute(ExifInterface.TAG_MAKE))

    val thumbB64 = AnglerRepository.encodeScrubbedThumbnailBase64(savedPath)
    assertNotNull(thumbB64)
    assertTrue(thumbB64!!.length in 100..AnglerRepository.MAX_COMMUNITY_PHOTO_BASE64_CHARS)
    val thumbBytes = Base64.decode(thumbB64, Base64.DEFAULT)
    val thumbExif = ExifInterface(ByteArrayInputStream(thumbBytes))
    assertNull(thumbExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
    assertNull(thumbExif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
  }

  @Test
  fun lureVisualClassifier_mapsAllEightRequestedLureIllustrationsAndSizes() {
    assertEquals(LureVisualKind.HOLLOW_FROG, inferLureVisualKind("Weedless Hollow Frog"))
    assertEquals(LureVisualKind.TEXAS_WORM, inferLureVisualKind("Texas-Rigged Senko"))
    assertEquals(LureVisualKind.CHATTERBAIT, inferLureVisualKind("1/4 oz Bladed Jig (ChatterBait)"))
    assertEquals(LureVisualKind.SPINNERBAIT, inferLureVisualKind("3/8 oz Double-Willow Spinnerbait"))
    assertEquals(LureVisualKind.CRANKBAIT, inferLureVisualKind("Squarebill Crankbait (1.5)"))
    assertEquals(LureVisualKind.POPPING_CORK, inferLureVisualKind("Popping Cork + Shrimp"))
    assertEquals(LureVisualKind.SPOON, inferLureVisualKind("Gold Weedless Spoon"))
    assertEquals(LureVisualKind.JIG, inferLureVisualKind("3/8–1/2 oz Football Jig + Craw Trailer"))

    val rec =
      LureRecommendation(
        item = null,
        title = "3/8 oz Double-Willow Spinnerbait",
        colorAdvice = "Chartreuse/White",
        retrieveAdvice = "Slow-roll",
        reason = "Stained water",
        score = 95,
      )
    assertEquals("3/8 oz", extractLureSizeLabel(rec))
  }
}
