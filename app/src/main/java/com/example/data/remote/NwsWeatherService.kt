package com.example.data.remote

import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * National Weather Service (api.weather.gov) client for US waters.
 * Free, public-domain US government data with no non-commercial restriction.
 */
object NwsWeatherService {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()

  private fun isWithinUsBounds(lat: Double, lon: Double): Boolean =
    lat in 18.0..72.0 && lon in -179.0..-65.0

  private fun parseWindMph(raw: String?): Double {
    if (raw.isNullOrBlank()) return 5.0
    val nums = Regex("\\d+").findAll(raw).mapNotNull { it.value.toDoubleOrNull() }.toList()
    return when {
      nums.isEmpty() -> 5.0
      nums.size == 1 -> nums.first()
      else -> nums.average()
    }
  }

  suspend fun fetchUsWeatherOrNull(
    locationLabel: String,
    latitude: Double,
    longitude: Double,
  ): WeatherConditions? =
    withContext(Dispatchers.IO) {
      if (!isWithinUsBounds(latitude, longitude)) return@withContext null
      try {
        val pointsUrl =
          "https://api.weather.gov/points/${String.format(java.util.Locale.US, "%.4f,%.4f", latitude, longitude)}"
        val pointsReq =
          Request.Builder()
            .url(pointsUrl)
            .header("User-Agent", "AnglerIQ/1.0 (carrissii@gmail.com)")
            .header("Accept", "application/geo+json")
            .build()
        val pointsBody =
          client.newCall(pointsReq).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            resp.body?.string() ?: return@withContext null
          }
        val forecastHourlyUrl =
          JSONObject(pointsBody).optJSONObject("properties")?.optString("forecastHourly")
            ?.takeIf { it.isNotBlank() } ?: return@withContext null

        val hourlyReq =
          Request.Builder()
            .url(forecastHourlyUrl)
            .header("User-Agent", "AnglerIQ/1.0 (carrissii@gmail.com)")
            .header("Accept", "application/geo+json")
            .build()
        val hourlyBody =
          client.newCall(hourlyReq).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            resp.body?.string() ?: return@withContext null
          }
        val periods =
          JSONObject(hourlyBody).optJSONObject("properties")?.optJSONArray("periods")
            ?: return@withContext null
        if (periods.length() == 0) return@withContext null

        val current = periods.getJSONObject(0)
        val airTempF = current.optDouble("temperature", 65.0)
        val shortForecast = current.optString("shortForecast", "Partly Cloudy")
        val windSpeedMph = parseWindMph(current.optString("windSpeed"))
        val windGustsMph = (windSpeedMph * 1.35).coerceAtLeast(windSpeedMph + 2.0)
        val windDir = current.optString("windDirection", "SW").ifBlank { "SW" }
        val precipProb =
          current.optJSONObject("probabilityOfPrecipitation")?.optInt("value", 0) ?: 0
        val cloudCover =
          when {
            shortForecast.contains("Clear", true) || shortForecast.contains("Sunny", true) -> 10
            shortForecast.contains("Partly", true) -> 45
            shortForecast.contains("Mostly Cloudy", true) -> 75
            shortForecast.contains("Cloudy", true) || shortForecast.contains("Overcast", true) -> 90
            else -> 60
          }
        val rainIntensity =
          when {
            shortForecast.contains("Thunder", true) || shortForecast.contains("Heavy", true) -> "Heavy Rain"
            shortForecast.contains("Rain", true) || shortForecast.contains("Shower", true) -> "Light Rain"
            else -> "None"
          }

        val nowMillis = System.currentTimeMillis()
        val moon = SolunarCalculator.calculateMoonPhase(nowMillis)
        val estWater = ((airTempF * 0.68 + 18.0) * 10.0).roundToInt() / 10.0
        val windAdvisory =
          when {
            windSpeedMph >= 18.0 || windGustsMph >= 26.0 ->
              "Strong gusts — open water unsafe; seek sheltered lee shores."
            windSpeedMph >= 12.0 ->
              "Moderate choppy wind (12–18 mph) — exercise caution on open water."
            windSpeedMph >= 4.0 ->
              "Light windward push — target banks receiving the breeze."
            else -> "Calm surface (< 4 mph) — use lighter line and subtle presentations."
          }

        val waveHeightFt =
          (((windSpeedMph * 0.095 + windGustsMph * 0.025).coerceIn(0.2, 9.5)) * 10.0).roundToInt() / 10.0
        val biteRating =
          when {
            rainIntensity == "Heavy Rain" || windSpeedMph >= 20.0 -> "Caution"
            cloudCover >= 60 || rainIntensity == "Light Rain" -> "Prime"
            else -> "Good"
          }
        val windows =
          SolunarCalculator.computeBiteWindows(
            moonIllum = moon.second,
            frontPhase = if (precipProb >= 40) "Before a Front" else "Stable Pattern",
            cloudCoverPercent = cloudCover,
            rainIntensity = rainIntensity,
            windSpeedMph = windSpeedMph,
          )
        val tide = SolunarCalculator.computeTideForecast(longitude, moon.second, nowMillis)
        val solunar = SolunarCalculator.computeSolunarTable(moon.second)
        val insights =
          listOf(
            WeatherInsight(
              title = "NWS Forecast: $shortForecast",
              detail = "Air ${airTempF.roundToInt()}°F • Wind ${windSpeedMph.roundToInt()} mph $windDir • Precip chance $precipProb%.",
              impact = if (biteRating == "Caution") "CAUTION" else "GOOD",
            )
          )

        WeatherConditions(
          locationLabel = locationLabel,
          latitude = latitude,
          longitude = longitude,
          airTempF = airTempF,
          estimatedWaterTempF = estWater,
          conditionLabel = shortForecast,
          cloudCoverPercent = cloudCover,
          rainIntensity = rainIntensity,
          precipitationInHr = if (rainIntensity == "Heavy Rain") 0.25 else if (rainIntensity == "Light Rain") 0.05 else 0.0,
          windSpeedMph = windSpeedMph,
          windGustsMph = windGustsMph,
          windDirection = windDir,
          windAdvisory = windAdvisory,
          waveHeightFt = waveHeightFt,
          visibilityMiles = 10.0,
          pressureInHg = 29.92,
          pressureHpa = 1013.2,
          pressureTrend = "Steady",
          frontPhase = if (precipProb >= 40) "Before a Front" else "Stable Pattern",
          frontSummary = "National Weather Service hourly forecast ($shortForecast).",
          insights = insights,
          moonPhase = moon.first,
          moonIlluminationPercent = moon.second,
          majorBiteWindow = windows.firstOrNull()?.timeRange ?: "06:15 – 08:15 AM",
          biteRating = biteRating,
          biteScore = if (biteRating == "Prime") 82 else if (biteRating == "Caution") 55 else 74,
          biteWindows = windows,
          tideForecast = tide,
          solunarTable = solunar,
          dailyForecasts = SolunarCalculator.buildOffline10DayForecasts(longitude, nowMillis),
          isLive = true,
          fetchedAtMillis = nowMillis,
        )
      } catch (_: Exception) {
        null
      }
    }
}
