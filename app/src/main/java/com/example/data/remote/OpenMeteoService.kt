package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.roundToInt
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val current: CurrentWeatherDto? = null,
  val hourly: HourlyWeatherDto? = null,
  val daily: DailyWeatherDto? = null,
)

@JsonClass(generateAdapter = true)
data class CurrentWeatherDto(
  @Json(name = "temperature_2m") val temperature2m: Double = 64.0,
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 60,
  @Json(name = "precipitation") val precipitationIn: Double = 0.0,
  @Json(name = "weather_code") val weatherCode: Int = 1,
  @Json(name = "cloud_cover") val cloudCoverPercent: Int = 40,
  @Json(name = "surface_pressure") val surfacePressureHpa: Double = 1013.25,
  @Json(name = "wind_speed_10m") val windSpeedMph: Double = 6.0,
  @Json(name = "wind_direction_10m") val windDirectionDeg: Int = 225,
  @Json(name = "wind_gusts_10m") val windGustsMph: Double = 9.0,
)

@JsonClass(generateAdapter = true)
data class HourlyWeatherDto(
  @Json(name = "temperature_2m") val temperature2m: List<Double> = emptyList(),
  @Json(name = "surface_pressure") val surfacePressure: List<Double> = emptyList(),
  @Json(name = "precipitation") val precipitation: List<Double> = emptyList(),
  @Json(name = "cloud_cover") val cloudCover: List<Int> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DailyWeatherDto(
  @Json(name = "time") val time: List<String> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int> = emptyList(),
  @Json(name = "temperature_2m_max") val temperatureMax: List<Double> = emptyList(),
  @Json(name = "temperature_2m_min") val temperatureMin: List<Double> = emptyList(),
  @Json(name = "precipitation_sum") val precipitationSum: List<Double> = emptyList(),
  @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int> = emptyList(),
  @Json(name = "wind_speed_10m_max") val windSpeedMax: List<Double> = emptyList(),
  @Json(name = "wind_gusts_10m_max") val windGustsMax: List<Double> = emptyList(),
  @Json(name = "wind_direction_10m_dominant") val windDirectionDominant: List<Int> = emptyList(),
  @Json(name = "sunrise") val sunrise: List<String> = emptyList(),
  @Json(name = "sunset") val sunset: List<String> = emptyList(),
)

interface OpenMeteoApi {
  @GET("v1/forecast")
  suspend fun getForecast(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("current")
    current: String =
      "temperature_2m,relative_humidity_2m,precipitation,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
    @Query("hourly") hourly: String = "temperature_2m,surface_pressure,precipitation,cloud_cover",
    @Query("daily")
    daily: String =
      "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,sunrise,sunset",
    @Query("temperature_unit") temperatureUnit: String = "fahrenheit",
    @Query("wind_speed_unit") windSpeedUnit: String = "mph",
    @Query("precipitation_unit") precipitationUnit: String = "inch",
    @Query("past_days") pastDays: Int = 1,
    @Query("forecast_days") forecastDays: Int = 10,
    @Query("timezone") timezone: String = "auto",
  ): OpenMeteoResponse
}

data class WeatherInsight(
  val title: String,
  val detail: String,
  val impact: String, // "PRIME", "GOOD", "CAUTION", "SLOW"
)

data class BiteWindow(
  val label: String,
  val timeRange: String,
  val rating: String, // "Peak", "Strong", "Fair"
  val reason: String,
)

data class HourlyTidePoint(
  val hourOffset: Int,
  val clockLabel: String,
  val heightFt: Double,
)

data class TideForecast(
  val stage: String, // "Incoming (Rising)", "High Slack", "Outgoing (Ebbing)", "Low Slack"
  val heightFt: Double,
  val nextHighLabel: String,
  val nextLowLabel: String,
  val coefficientLabel: String,
  val tip: String,
  val hourlyPoints: List<HourlyTidePoint>,
)

data class SolunarTable(
  val dayRating: String, // "4/4 Peak", "3/4 Strong", "2/4 Fair"
  val sunrise: String,
  val sunset: String,
  val moonOverheadMajor: String,
  val moonUnderfootMajor: String,
  val moonriseMinor: String,
  val moonsetMinor: String,
)

data class DailyFishingForecast(
  val dayOffset: Int, // 0 = Today .. 9 = +9 days
  val shortDayLabel: String, // "Today", "Tomorrow", "Thu", ...
  val dateLabel: String, // "Nov 18", "Nov 19", ...
  val targetMillis: Long,
  val highTempF: Double,
  val lowTempF: Double,
  val estimatedWaterTempF: Double,
  val conditionLabel: String,
  val cloudCoverPercent: Int,
  val precipProbPercent: Int,
  val rainIntensity: String,
  val windSpeedMph: Double,
  val windGustsMph: Double,
  val windDirection: String,
  val windAdvisory: String,
  val pressureInHg: Double,
  val pressureTrend: String,
  val frontPhase: String,
  val moonPhase: String,
  val moonIlluminationPercent: Int,
  val biteScore: Int,
  val biteRating: String,
  val majorBiteWindow: String,
  val biteWindows: List<BiteWindow>,
  val tideForecast: TideForecast,
  val solunarTable: SolunarTable,
  val planningTip: String,
)

data class WeatherConditions(
  val locationLabel: String,
  val latitude: Double,
  val longitude: Double,
  val airTempF: Double,
  val estimatedWaterTempF: Double,
  val conditionLabel: String,
  val cloudCoverPercent: Int,
  val rainIntensity: String,
  val precipitationInHr: Double,
  val windSpeedMph: Double,
  val windGustsMph: Double,
  val windDirection: String,
  val windAdvisory: String,
  val waveHeightFt: Double,
  val visibilityMiles: Double,
  val pressureInHg: Double,
  val pressureHpa: Double,
  val pressureTrend: String, // "Falling", "Rising", "Steady"
  val frontPhase: String, // "Before a Front", "After Cold Front", "Gradual Warm-Up", "Heat / Temp Swing", "Stable Pattern"
  val frontSummary: String,
  val insights: List<WeatherInsight>,
  val moonPhase: String,
  val moonIlluminationPercent: Int,
  val majorBiteWindow: String,
  val biteRating: String,
  val biteScore: Int,
  val biteWindows: List<BiteWindow>,
  val tideForecast: TideForecast,
  val solunarTable: SolunarTable,
  val dailyForecasts: List<DailyFishingForecast> = emptyList(),
  val isLive: Boolean,
  val fetchedAtMillis: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class OpenMeteoGeocodingResponse(
  val results: List<GeocodingResultDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GeocodingResultDto(
  val name: String = "",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val admin1: String? = null,
  val country: String? = null,
)

interface OpenMeteoGeocodingApi {
  @GET("v1/search")
  suspend fun searchPlace(
    @Query("name") name: String,
    @Query("count") count: Int = 3,
    @Query("language") language: String = "en",
    @Query("format") format: String = "json",
  ): OpenMeteoGeocodingResponse
}

object OpenMeteoClient {
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()

  val api: OpenMeteoApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoApi::class.java)
  }

  val geocodingApi: OpenMeteoGeocodingApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://geocoding-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoGeocodingApi::class.java)
  }
}

object SolunarCalculator {
  private const val DAY_MS = 86_400_000L

  fun offlineFallback(label: String, lat: Double, lon: Double): WeatherConditions {
    val nowMillis = System.currentTimeMillis()
    val moon = calculateMoonPhase(nowMillis)
    val windows = computeBiteWindows(moon.second, "Before a Front", 55, "None", 7.0)
    val tide = computeTideForecast(lon, moon.second, nowMillis)
    val solunar = computeSolunarTable(moon.second)
    val offline10Day = buildOffline10DayForecasts(lon, nowMillis)
    return WeatherConditions(
      locationLabel = label,
      latitude = lat,
      longitude = lon,
      airTempF = 64.0,
      estimatedWaterTempF = 59.5,
      conditionLabel = "Partly Cloudy (Offline)",
      cloudCoverPercent = 55,
      rainIntensity = "None",
      precipitationInHr = 0.0,
      windSpeedMph = 7.0,
      windGustsMph = 11.0,
      windDirection = "SW",
      windAdvisory = "Light wind pushing bait & oxygenated water toward windward shores.",
      waveHeightFt = 0.7,
      visibilityMiles = 9.5,
      pressureInHg = 29.96,
      pressureHpa = 1014.6,
      pressureTrend = "Falling",
      frontPhase = "Before a Front",
      frontSummary = "Pre-front barometer dip — fish often feed actively ahead of weather changes.",
      insights = listOf(
        WeatherInsight(
          "Before a Front (Active Bite)",
          "Barometric pressure is easing downward — fish often feed aggressively before a front arrives.",
          "PRIME",
        ),
        WeatherInsight(
          "Light Windward Push",
          "7 mph SW breeze pushes baitfish and oxygenated surface water onto downwind banks.",
          "GOOD",
        ),
      ),
      moonPhase = moon.first,
      moonIlluminationPercent = moon.second,
      majorBiteWindow = windows.firstOrNull()?.timeRange ?: "06:15 – 08:15 AM",
      biteRating = "Prime",
      biteScore = 84,
      biteWindows = windows,
      tideForecast = tide,
      solunarTable = solunar,
      dailyForecasts = offline10Day,
      isLive = false,
    )
  }

  fun fromApiResponse(
    label: String,
    response: OpenMeteoResponse,
  ): WeatherConditions {
    val current = response.current ?: return offlineFallback(label, response.latitude, response.longitude)
    val pressureHpa = (current.surfacePressureHpa * 10.0).roundToInt() / 10.0
    val pressureInHg = ((pressureHpa * 0.02953) * 100.0).roundToInt() / 100.0

    val hourlyPressures = response.hourly?.surfacePressure.orEmpty()
    val hourlyTemps = response.hourly?.temperature2m.orEmpty()
    val hourlyPrecip = response.hourly?.precipitation.orEmpty()

    val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val nowIdx =
      if (hourlyPressures.size >= 48) (24 + currentHour).coerceIn(0, hourlyPressures.lastIndex)
      else (hourlyPressures.size / 2).coerceAtLeast(0)

    val pressureDelta6h =
      if (hourlyPressures.size > nowIdx && nowIdx >= 6) {
        hourlyPressures[nowIdx] - hourlyPressures[nowIdx - 6]
      } else 0.0

    val upcomingPressureDelta6h =
      if (hourlyPressures.size > nowIdx + 6) {
        hourlyPressures[nowIdx + 6] - hourlyPressures[nowIdx]
      } else 0.0

    val upcomingRain6h =
      if (hourlyPrecip.size > nowIdx + 6) {
        hourlyPrecip.subList(nowIdx, nowIdx + 6).sum()
      } else 0.0

    val tempDelta24h =
      if (hourlyTemps.size > nowIdx && nowIdx >= 24) {
        hourlyTemps[nowIdx] - hourlyTemps[nowIdx - 24]
      } else 0.0

    val tempSwing12h =
      if (hourlyTemps.size > nowIdx && nowIdx >= 12) {
        val slice = hourlyTemps.subList(nowIdx - 12, nowIdx + 1)
        (slice.maxOrNull() ?: current.temperature2m) - (slice.minOrNull() ?: current.temperature2m)
      } else 0.0

    val pressureTrend =
      when {
        pressureDelta6h <= -1.2 || upcomingPressureDelta6h <= -1.5 -> "Falling"
        pressureDelta6h >= 1.5 -> "Rising"
        else -> "Steady"
      }

    val (frontPhase, frontSummary) =
      when {
        pressureDelta6h <= -1.2 || (upcomingPressureDelta6h <= -1.5 && upcomingRain6h > 0.02) ->
          "Before a Front" to
            "Barometric pressure is falling ahead of an approaching front — fish frequently feed actively before conditions shift."
        pressureDelta6h >= 1.5 && tempDelta24h <= -5.0 ->
          "After Cold Front" to
            "Post-cold-front rise in pressure & drop in temp — fish often slow down and slide deeper. Slow your presentation."
        current.temperature2m >= 90.0 || tempSwing12h >= 16.0 ->
          "Heat / Temp Swing" to
            "Extreme heat or sudden temperature swing can slow the bite; focus on deeper shade or low-light windows."
        tempDelta24h in 4.0..12.0 && pressureTrend != "Rising" ->
          "Gradual Warm-Up" to
            "Gradual warm-up after cooler weather — rising water temps awaken shallow feeding activity."
        else ->
          "Stable Pattern" to
            "Steady barometric pressure ($pressureInHg inHg) keeps fish in predictable seasonal depth zones."
      }

    val insights = mutableListOf<WeatherInsight>()
    when (frontPhase) {
      "Before a Front" ->
        insights += WeatherInsight(
          "Before a Front — Feeding Window",
          frontSummary,
          "PRIME",
        )
      "After Cold Front" ->
        insights += WeatherInsight(
          "After Sharp Cold Front",
          frontSummary,
          "SLOW",
        )
      "Gradual Warm-Up" ->
        insights += WeatherInsight(
          "Gradual Warm-Up",
          frontSummary,
          "PRIME",
        )
      "Heat / Temp Swing" ->
        insights += WeatherInsight(
          "Heat / Temperature Swing",
          frontSummary,
          "SLOW",
        )
      else ->
        insights += WeatherInsight(
          "Steady Barometer ($pressureInHg inHg)",
          frontSummary,
          "GOOD",
        )
    }

    // Cloud cover insight
    if (current.cloudCoverPercent >= 60) {
      insights += WeatherInsight(
        "Cloudy Skies (${current.cloudCoverPercent}% Cover)",
        "Lower light penetration keeps fish comfortable feeding in shallow water longer than just sunrise and sunset.",
        "PRIME",
      )
    } else if (current.cloudCoverPercent <= 20) {
      insights += WeatherInsight(
        "Bright Sun (${current.cloudCoverPercent}% Cover)",
        "High light pushes shallow fish tighter to shade, weeds, timber, or deeper ledges.",
        "GOOD",
      )
    }

    // Wind insight (exhaustive branches)
    val windAdvisory =
      when {
        current.windSpeedMph >= 18.0 || current.windGustsMph >= 26.0 -> {
          insights += WeatherInsight(
            "Strong / Unsafe Wind (${current.windSpeedMph.roundToInt()} mph, gusts ${current.windGustsMph.roundToInt()} mph)",
            "High wind makes casting difficult and open water unsafe — fish sheltered coves or banks.",
            "CAUTION",
          )
          "Strong gusts — open water unsafe; seek sheltered lee shores."
        }
        current.windSpeedMph >= 12.0 -> {
          insights += WeatherInsight(
            "Moderate / Choppy Wind (${current.windSpeedMph.roundToInt()} mph ${degreesToCardinal(current.windDirectionDeg)})",
            "Noticeable chop on open water — use heavier jigs/spinnerbaits and watch small-craft drift.",
            "GOOD",
          )
          "Moderate choppy wind (12–18 mph) — exercise caution on open water."
        }
        current.windSpeedMph >= 4.0 -> {
          insights += WeatherInsight(
            "Light Wind (${current.windSpeedMph.roundToInt()} mph ${degreesToCardinal(current.windDirectionDeg)})",
            "Light breeze pushes baitfish and oxygenated water toward the windward shoreline.",
            "GOOD",
          )
          "Light windward push — target banks receiving the breeze."
        }
        else -> {
          "Calm surface (< 4 mph) — use lighter line and subtle presentations."
        }
      }

    // Rain insight
    val rainIntensity =
      when {
        current.precipitationIn >= 0.20 || current.weatherCode in listOf(65, 82, 95, 96, 99) -> {
          insights += WeatherInsight(
            "Heavy Rain / Storm Risk",
            "Heavy rain can turn water muddy, drop surface temp rapidly, and create dangerous currents.",
            "CAUTION",
          )
          "Heavy Rain"
        }
        current.precipitationIn > 0.0 || current.weatherCode in listOf(51, 53, 55, 61, 63, 80, 81) -> {
          insights += WeatherInsight(
            "Light Rain (${current.precipitationIn} in/hr)",
            "Light rain washes terrestrial insects into the water and breaks surface glare — great shallow bite.",
            "PRIME",
          )
          "Light Rain"
        }
        else -> "None"
      }

    val nowMillis = System.currentTimeMillis()
    val moon = calculateMoonPhase(nowMillis)
    val estWater = ((current.temperature2m * 0.68 + 18.0) * 10.0).roundToInt() / 10.0

    val biteRating =
      when {
        rainIntensity == "Heavy Rain" || current.windSpeedMph >= 20.0 -> "Caution"
        frontPhase == "Before a Front" || frontPhase == "Gradual Warm-Up" -> "Prime"
        frontPhase == "After Cold Front" || frontPhase == "Heat / Temp Swing" -> "Slow"
        current.cloudCoverPercent >= 60 || rainIntensity == "Light Rain" -> "Prime"
        else -> "Good"
      }

    val cal = Calendar.getInstance()
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val windows =
      computeBiteWindows(
        moonIllum = moon.second,
        frontPhase = frontPhase,
        cloudCoverPercent = current.cloudCoverPercent,
        rainIntensity = rainIntensity,
        windSpeedMph = current.windSpeedMph,
      )
    val tide = computeTideForecast(response.longitude, moon.second, nowMillis)
    val todayDailyIdx = findTodayDailyIndex(response.daily, nowMillis)
    val todaySunrise = formatIsoSunTime(response.daily?.sunrise?.getOrNull(todayDailyIdx), "6:28 AM")
    val todaySunset = formatIsoSunTime(response.daily?.sunset?.getOrNull(todayDailyIdx), "5:14 PM")
    val solunar =
      computeSolunarTable(
        moonIllum = moon.second,
        dayOffset = 0,
        sunriseClock = todaySunrise,
        sunsetClock = todaySunset,
      )
    val waveHeightFt =
      (((current.windSpeedMph * 0.095 + current.windGustsMph * 0.025).coerceIn(0.2, 9.5)) * 10.0)
        .roundToInt() / 10.0
    val visibilityMiles =
      when {
        rainIntensity == "Heavy Rain" -> 2.5
        current.weatherCode in listOf(45, 48) -> 1.5
        rainIntensity == "Light Rain" -> 6.0
        else -> 10.0
      }
    val biteScore =
      computeBiteScore(
        frontPhase = frontPhase,
        pressureTrend = pressureTrend,
        cloudCoverPercent = current.cloudCoverPercent,
        rainIntensity = rainIntensity,
        windSpeedMph = current.windSpeedMph,
        moonIllum = moon.second,
      )

    val window =
      when {
        hour < 10 -> windows.getOrNull(0)?.timeRange ?: "06:00 – 08:30 AM"
        hour < 16 -> windows.getOrNull(1)?.timeRange ?: "12:15 – 02:15 PM"
        else -> windows.getOrNull(2)?.timeRange ?: "05:30 – 07:45 PM"
      }

    val liveDailyForecasts =
      buildLive10DayForecasts(
        response = response,
        current = current,
        todayDailyIdx = todayDailyIdx,
        nowMillis = nowMillis,
        baseWaterTempF = estWater,
        day0FrontPhase = frontPhase,
        day0PressureTrend = pressureTrend,
        day0PressureInHg = pressureInHg,
        day0BiteScore = biteScore,
        day0BiteRating = biteRating,
        day0Windows = windows,
        day0Tide = tide,
        day0Solunar = solunar,
        day0WindAdvisory = windAdvisory,
      )

    return WeatherConditions(
      locationLabel = label,
      latitude = response.latitude,
      longitude = response.longitude,
      airTempF = (current.temperature2m * 10.0).roundToInt() / 10.0,
      estimatedWaterTempF = estWater,
      conditionLabel = mapWmoCode(current.weatherCode),
      cloudCoverPercent = current.cloudCoverPercent,
      rainIntensity = rainIntensity,
      precipitationInHr = current.precipitationIn,
      windSpeedMph = (current.windSpeedMph * 10.0).roundToInt() / 10.0,
      windGustsMph = (current.windGustsMph * 10.0).roundToInt() / 10.0,
      windDirection = degreesToCardinal(current.windDirectionDeg),
      windAdvisory = windAdvisory,
      waveHeightFt = waveHeightFt,
      visibilityMiles = visibilityMiles,
      pressureInHg = pressureInHg,
      pressureHpa = pressureHpa,
      pressureTrend = pressureTrend,
      frontPhase = frontPhase,
      frontSummary = frontSummary,
      insights = insights,
      moonPhase = moon.first,
      moonIlluminationPercent = moon.second,
      majorBiteWindow = window,
      biteRating = biteRating,
      biteScore = biteScore,
      biteWindows = windows,
      tideForecast = tide,
      solunarTable = solunar,
      dailyForecasts = liveDailyForecasts,
      isLive = true,
    )
  }

  private fun findTodayDailyIndex(daily: DailyWeatherDto?, nowMillis: Long): Int {
    if (daily == null || daily.time.isEmpty()) return 1
    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
    val exact = daily.time.indexOf(todayIso)
    return when {
      exact >= 0 -> exact
      daily.time.size >= 11 -> 1
      else -> 0
    }
  }

  private fun buildLive10DayForecasts(
    response: OpenMeteoResponse,
    current: CurrentWeatherDto,
    todayDailyIdx: Int,
    nowMillis: Long,
    baseWaterTempF: Double,
    day0FrontPhase: String,
    day0PressureTrend: String,
    day0PressureInHg: Double,
    day0BiteScore: Int,
    day0BiteRating: String,
    day0Windows: List<BiteWindow>,
    day0Tide: TideForecast,
    day0Solunar: SolunarTable,
    day0WindAdvisory: String,
  ): List<DailyFishingForecast> {
    val daily = response.daily
    val hourlyPressures = response.hourly?.surfacePressure.orEmpty()
    val hourlyClouds = response.hourly?.cloudCover.orEmpty()
    val hourlyTemps = response.hourly?.temperature2m.orEmpty()
    val dayNameFmt = SimpleDateFormat("EEE", Locale.US)
    val dateFmt = SimpleDateFormat("MMM d", Locale.US)

    return (0 until 10).map { dayOffset ->
      val dIdx = todayDailyIdx + dayOffset
      val targetMillis = nowMillis + dayOffset * DAY_MS
      val shortLabel =
        when (dayOffset) {
          0 -> "Today"
          1 -> "Tomorrow"
          else -> dayNameFmt.format(Date(targetMillis))
        }
      val dateLabel = dateFmt.format(Date(targetMillis))

      val hStart = (dIdx * 24).coerceAtLeast(0)
      val hEnd = ((dIdx + 1) * 24).coerceAtLeast(hStart)
      val dayTemps =
        if (hStart < hourlyTemps.size) {
          hourlyTemps.subList(hStart, hEnd.coerceAtMost(hourlyTemps.size))
        } else {
          emptyList()
        }
      val highTemp =
        daily?.temperatureMax?.getOrNull(dIdx)
          ?: dayTemps.maxOrNull()
          ?: (current.temperature2m + 5.0)
      val lowTemp =
        daily?.temperatureMin?.getOrNull(dIdx)
          ?: dayTemps.minOrNull()
          ?: (current.temperature2m - 7.0)
      val avgTemp = (highTemp + lowTemp) / 2.0
      val estWater =
        ((baseWaterTempF + (avgTemp - current.temperature2m) * 0.35) * 10.0).roundToInt() / 10.0

      val wmoCode = daily?.weatherCode?.getOrNull(dIdx) ?: current.weatherCode
      val precipProb = daily?.precipitationProbabilityMax?.getOrNull(dIdx) ?: 10
      val precipSum = daily?.precipitationSum?.getOrNull(dIdx) ?: 0.0
      val windMax = daily?.windSpeedMax?.getOrNull(dIdx) ?: current.windSpeedMph
      val gustsMax = daily?.windGustsMax?.getOrNull(dIdx) ?: (windMax * 1.35)
      val windDeg = daily?.windDirectionDominant?.getOrNull(dIdx) ?: current.windDirectionDeg
      val windDir = degreesToCardinal(windDeg)

      val dayClouds =
        if (hStart < hourlyClouds.size) {
          val slice = hourlyClouds.subList(hStart, hEnd.coerceAtMost(hourlyClouds.size))
          val daytime = slice.drop(6).take(12).ifEmpty { slice }
          daytime.average().roundToInt().coerceIn(0, 100)
        } else {
          when {
            wmoCode >= 45 -> 85
            wmoCode == 3 -> 80
            wmoCode in 1..2 -> 45
            else -> 15
          }
        }

      val dayPressures =
        if (hStart < hourlyPressures.size) {
          hourlyPressures.subList(hStart, hEnd.coerceAtMost(hourlyPressures.size))
        } else {
          emptyList()
        }
      val avgPressureHpa =
        if (dayPressures.isNotEmpty()) dayPressures.average() else current.surfacePressureHpa
      val pressureInHg =
        if (dayOffset == 0) day0PressureInHg
        else (((avgPressureHpa * 0.02953) * 100.0).roundToInt()) / 100.0

      val prevDayAvgTemp =
        daily?.let {
          val pHigh = it.temperatureMax.getOrNull((dIdx - 1).coerceAtLeast(0))
          val pLow = it.temperatureMin.getOrNull((dIdx - 1).coerceAtLeast(0))
          if (pHigh != null && pLow != null) (pHigh + pLow) / 2.0 else null
        } ?: current.temperature2m

      val dayPressureTrend =
        if (dayOffset == 0) {
          day0PressureTrend
        } else if (dayPressures.size >= 16) {
          val delta = dayPressures.last() - dayPressures.first()
          when {
            delta <= -2.0 -> "Falling"
            delta >= 2.0 -> "Rising"
            else -> "Steady"
          }
        } else {
          if (precipProb >= 55) "Falling" else "Steady"
        }

      val dayFrontPhase =
        if (dayOffset == 0) {
          day0FrontPhase
        } else {
          val tempShift = avgTemp - prevDayAvgTemp
          when {
            dayPressureTrend == "Falling" || (precipProb >= 60 && wmoCode in listOf(61, 63, 65, 80, 81, 82, 95, 96, 99)) ->
              "Before a Front"
            dayPressureTrend == "Rising" && tempShift <= -4.5 -> "After Cold Front"
            highTemp >= 90.0 || (highTemp - lowTemp) >= 24.0 -> "Heat / Temp Swing"
            tempShift >= 3.5 && dayPressureTrend != "Rising" -> "Gradual Warm-Up"
            else -> "Stable Pattern"
          }
        }

      val rainIntensity =
        when {
          precipSum >= 0.45 || wmoCode in listOf(65, 82, 95, 96, 99) -> "Heavy Rain"
          precipSum >= 0.04 || precipProb >= 45 || wmoCode in listOf(51, 53, 55, 61, 63, 80, 81) ->
            "Light Rain"
          else -> "None"
        }

      val windAdvisory =
        if (dayOffset == 0) {
          day0WindAdvisory
        } else {
          when {
            windMax >= 18.0 || gustsMax >= 26.0 ->
              "Strong ${windMax.roundToInt()} mph $windDir wind (gusts ${gustsMax.roundToInt()} mph) — fish sheltered coves."
            windMax >= 12.0 ->
              "Moderate ${windMax.roundToInt()} mph $windDir chop — watch open-water drift."
            windMax >= 4.0 ->
              "Manageable ${windMax.roundToInt()} mph $windDir breeze pushing bait onto windward shores."
            else -> "Calm conditions (< 4 mph) — downsize line and finesse presentations."
          }
        }

      val moon = calculateMoonPhase(targetMillis)
      val sunriseStr = formatIsoSunTime(daily?.sunrise?.getOrNull(dIdx), "6:28 AM")
      val sunsetStr = formatIsoSunTime(daily?.sunset?.getOrNull(dIdx), "5:14 PM")
      val windows =
        if (dayOffset == 0) day0Windows
        else computeBiteWindows(moon.second, dayFrontPhase, dayClouds, rainIntensity, windMax)
      val tide =
        if (dayOffset == 0) day0Tide
        else computeTideForecast(response.longitude, moon.second, targetMillis)
      val solunar =
        if (dayOffset == 0) day0Solunar
        else
          computeSolunarTable(
            moonIllum = moon.second,
            dayOffset = dayOffset,
            sunriseClock = sunriseStr,
            sunsetClock = sunsetStr,
          )
      val biteScore =
        if (dayOffset == 0) day0BiteScore
        else computeBiteScore(dayFrontPhase, dayPressureTrend, dayClouds, rainIntensity, windMax, moon.second)
      val biteRating =
        if (dayOffset == 0) day0BiteRating
        else {
          when {
            rainIntensity == "Heavy Rain" || windMax >= 20.0 -> "Caution"
            biteScore >= 78 -> "Prime"
            biteScore < 52 -> "Slow"
            else -> "Good"
          }
        }

      DailyFishingForecast(
        dayOffset = dayOffset,
        shortDayLabel = shortLabel,
        dateLabel = dateLabel,
        targetMillis = targetMillis,
        highTempF = (highTemp * 10.0).roundToInt() / 10.0,
        lowTempF = (lowTemp * 10.0).roundToInt() / 10.0,
        estimatedWaterTempF = estWater,
        conditionLabel = mapWmoCode(wmoCode),
        cloudCoverPercent = dayClouds,
        precipProbPercent = precipProb,
        rainIntensity = rainIntensity,
        windSpeedMph = (windMax * 10.0).roundToInt() / 10.0,
        windGustsMph = (gustsMax * 10.0).roundToInt() / 10.0,
        windDirection = windDir,
        windAdvisory = windAdvisory,
        pressureInHg = pressureInHg,
        pressureTrend = dayPressureTrend,
        frontPhase = dayFrontPhase,
        moonPhase = moon.first,
        moonIlluminationPercent = moon.second,
        biteScore = biteScore,
        biteRating = biteRating,
        majorBiteWindow = windows.firstOrNull()?.timeRange ?: solunar.moonOverheadMajor,
        biteWindows = windows,
        tideForecast = tide,
        solunarTable = solunar,
        planningTip =
          buildDailyPlanningTip(
            frontPhase = dayFrontPhase,
            rainIntensity = rainIntensity,
            windMax = windMax,
            windDir = windDir,
            cloudCover = dayClouds,
            majorWindow = windows.firstOrNull()?.timeRange ?: solunar.moonOverheadMajor,
          ),
      )
    }
  }

  internal fun buildOffline10DayForecasts(lon: Double, baseMillis: Long): List<DailyFishingForecast> {
    val dayNameFmt = SimpleDateFormat("EEE", Locale.US)
    val dateFmt = SimpleDateFormat("MMM d", Locale.US)
    val patternCycle =
      listOf(
        Triple("Partly Cloudy", "Before a Front", "Falling"),
        Triple("Light / Moderate Rain", "Before a Front", "Falling"),
        Triple("Clear Sky", "After Cold Front", "Rising"),
        Triple("Partly Cloudy", "Stable Pattern", "Steady"),
        Triple("Partly Cloudy", "Gradual Warm-Up", "Steady"),
      )

    return (0 until 10).map { dayOffset ->
      val targetMillis = baseMillis + dayOffset * DAY_MS
      val shortLabel =
        when (dayOffset) {
          0 -> "Today"
          1 -> "Tomorrow"
          else -> dayNameFmt.format(Date(targetMillis))
        }
      val dateLabel = dateFmt.format(Date(targetMillis))
      val (cond, front, trend) = patternCycle[dayOffset % patternCycle.size]
      val highTemp = 66.0 + ((dayOffset * 3) % 9) - 3
      val lowTemp = highTemp - 14.0
      val estWater = ((59.5 + (dayOffset * 0.4)) * 10.0).roundToInt() / 10.0
      val cloudCover = if (cond.contains("Rain")) 80 else if (cond.contains("Clear")) 20 else 55
      val rainIntensity = if (cond.contains("Rain")) "Light Rain" else "None"
      val windSpeed = 6.0 + ((dayOffset * 2) % 9)
      val windDir = listOf("SW", "S", "NW", "SE", "W")[dayOffset % 5]
      val moon = calculateMoonPhase(targetMillis)
      val windows = computeBiteWindows(moon.second, front, cloudCover, rainIntensity, windSpeed)
      val tide = computeTideForecast(lon, moon.second, targetMillis)
      val solunar = computeSolunarTable(moon.second, dayOffset = dayOffset)
      val biteScore = computeBiteScore(front, trend, cloudCover, rainIntensity, windSpeed, moon.second)
      val biteRating =
        when {
          biteScore >= 78 -> "Prime"
          biteScore < 52 -> "Slow"
          else -> "Good"
        }

      DailyFishingForecast(
        dayOffset = dayOffset,
        shortDayLabel = shortLabel,
        dateLabel = dateLabel,
        targetMillis = targetMillis,
        highTempF = highTemp,
        lowTempF = lowTemp,
        estimatedWaterTempF = estWater,
        conditionLabel = "$cond (Offline)",
        cloudCoverPercent = cloudCover,
        precipProbPercent = if (rainIntensity == "Light Rain") 60 else 15,
        rainIntensity = rainIntensity,
        windSpeedMph = windSpeed,
        windGustsMph = windSpeed + 4.0,
        windDirection = windDir,
        windAdvisory = "Estimated $windSpeed mph $windDir breeze — forecast updates automatically when online.",
        pressureInHg = 29.96 + (if (trend == "Rising") 0.14 else if (trend == "Falling") -0.10 else 0.02),
        pressureTrend = trend,
        frontPhase = front,
        moonPhase = moon.first,
        moonIlluminationPercent = moon.second,
        biteScore = biteScore,
        biteRating = biteRating,
        majorBiteWindow = windows.firstOrNull()?.timeRange ?: "6:15 – 8:15 AM",
        biteWindows = windows,
        tideForecast = tide,
        solunarTable = solunar,
        planningTip = buildDailyPlanningTip(front, rainIntensity, windSpeed, windDir, cloudCover, windows.firstOrNull()?.timeRange ?: "Dawn"),
      )
    }
  }

  internal fun buildDailyPlanningTip(
    frontPhase: String,
    rainIntensity: String,
    windMax: Double,
    windDir: String,
    cloudCover: Int,
    majorWindow: String,
  ): String =
    when {
      rainIntensity == "Heavy Rain" || windMax >= 20.0 ->
        "Rough open water (${windMax.roundToInt()} mph $windDir). Plan sheltered leeward coves & slower bottom rigs."
      frontPhase == "Before a Front" ->
        "Prime pre-front feed! Hit shallow points & weed edges early around $majorWindow with moving baits."
      frontPhase == "After Cold Front" ->
        "Post-front slowdown. Downsize line, probe deeper channel drops, and soak finesse plastics slowly."
      frontPhase == "Gradual Warm-Up" ->
        "Warming shallow flats activate cruising fish — target north-facing banks during $majorWindow."
      cloudCover >= 60 ->
        "Overcast cover extends shallow bite windows past midday. Work topwaters, spinnerbaits, and swimbaits."
      else ->
        "Balanced pattern — focus dawn/dusk ($majorWindow) along wind-kissed points and drop-offs."
    }

  internal fun computeBiteScore(
    frontPhase: String,
    pressureTrend: String,
    cloudCoverPercent: Int,
    rainIntensity: String,
    windSpeedMph: Double,
    moonIllum: Int,
  ): Int {
    var score = 62
    score +=
      when (frontPhase) {
        "Before a Front" -> 20
        "Gradual Warm-Up" -> 16
        "After Cold Front" -> -22
        "Heat / Temp Swing" -> -16
        else -> 4
      }
    score +=
      when (pressureTrend) {
        "Falling" -> 8
        "Rising" -> -6
        else -> 3
      }
    if (cloudCoverPercent >= 60) score += 8
    when (rainIntensity) {
      "Light Rain" -> score += 8
      "Heavy Rain" -> score -= 20
    }
    if (windSpeedMph in 4.0..12.0) score += 6
    if (windSpeedMph >= 18.0) score -= 18
    if (moonIllum >= 80 || moonIllum <= 15) score += 6
    return score.coerceIn(15, 98)
  }

  fun computeBiteWindows(
    moonIllum: Int,
    frontPhase: String,
    cloudCoverPercent: Int,
    rainIntensity: String,
    windSpeedMph: Double,
  ): List<BiteWindow> {
    val shiftMin = (moonIllum * 0.45).roundToInt()
    val dawnStart = formatClock(5, 45 + shiftMin)
    val dawnEnd = formatClock(7, 45 + shiftMin)
    val middayStart = formatClock(11, 30 + (shiftMin / 2))
    val middayEnd = formatClock(13, 30 + (shiftMin / 2))
    val duskStart = formatClock(17, 15 + shiftMin)
    val duskEnd = formatClock(19, 30 + shiftMin)

    val morningRating =
      if (frontPhase == "Before a Front" || cloudCoverPercent >= 60 || rainIntensity == "Light Rain") {
        "Peak"
      } else if (frontPhase == "After Cold Front") {
        "Fair"
      } else {
        "Strong"
      }

    val middayRating =
      when {
        cloudCoverPercent >= 65 || frontPhase == "Before a Front" -> "Strong"
        frontPhase == "After Cold Front" || frontPhase == "Heat / Temp Swing" -> "Fair"
        else -> "Good"
      }

    val duskRating =
      when {
        windSpeedMph >= 20.0 || rainIntensity == "Heavy Rain" -> "Fair"
        frontPhase == "Gradual Warm-Up" || frontPhase == "Before a Front" -> "Peak"
        else -> "Strong"
      }

    return listOf(
      BiteWindow(
        label = "Major Dawn Window",
        timeRange = "$dawnStart – $dawnEnd",
        rating = morningRating,
        reason =
          if (cloudCoverPercent >= 60) {
            "Low light + overcast keeps bait & predators shallow well past sunrise."
          } else {
            "Prime low-light feeding surge along shallow flats & weed edges."
          },
      ),
      BiteWindow(
        label = "Midday Solunar Window",
        timeRange = "$middayStart – $middayEnd",
        rating = middayRating,
        reason =
          if (frontPhase == "Before a Front") {
            "Pre-front pressure dip triggers midday feeding along points & drops."
          } else {
            "Solar transit & windward drift activate structure-oriented fish."
          },
      ),
      BiteWindow(
        label = "Major Dusk Window",
        timeRange = "$duskStart – $duskEnd",
        rating = duskRating,
        reason =
          if (rainIntensity == "Light Rain") {
            "Cooling dusk + light rain washes insects into surface feeding lanes."
          } else {
            "Evening shade & shoreline cooling draw baitfish into shallow structure."
          },
      ),
    )
  }

  fun computeTideForecast(
    lon: Double,
    moonIllum: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): TideForecast {
    // Semi-diurnal harmonic lunar tide cycle (12.42h period) adjusted by longitude phase
    val lunarCycleHours = 12.42
    val phaseOffsetHours = ((lon % 30.0) / 30.0) * 2.0
    val hoursSinceEpoch = nowMillis / 3_600_000.0 + phaseOffsetHours
    val cyclePos = ((hoursSinceEpoch % lunarCycleHours) + lunarCycleHours) % lunarCycleHours
    val rad = (cyclePos / lunarCycleHours) * 2.0 * Math.PI
    val springBoost = if (moonIllum >= 80 || moonIllum <= 18) 1.35 else 0.95
    val heightFt = (((3.2 + 2.4 * springBoost * cos(rad)) * 10.0).roundToInt()) / 10.0
    val slope = -kotlin.math.sin(rad)

    val stage =
      when {
        slope > 0.25 -> "Incoming (Rising)"
        slope < -0.25 -> "Outgoing (Ebbing)"
        cos(rad) >= 0 -> "High Slack"
        else -> "Low Slack"
      }

    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val curHour = cal.get(Calendar.HOUR_OF_DAY)
    val curMin = cal.get(Calendar.MINUTE)
    val hoursToHigh = ((lunarCycleHours - cyclePos) % lunarCycleHours)
    val hoursToLow = (((lunarCycleHours / 2.0) - cyclePos + lunarCycleHours) % lunarCycleHours)

    val highClock = addHoursToClock(curHour, curMin, hoursToHigh)
    val lowClock = addHoursToClock(curHour, curMin, hoursToLow)

    val coeff = (55 + (springBoost - 0.95) * 85).roundToInt().coerceIn(40, 105)
    val tip =
      when (stage) {
        "Incoming (Rising)" ->
          "Rising tide floods shallow marshes, oyster bars & flats — work shorelines and grass edges."
        "Outgoing (Ebbing)" ->
          "Falling water funnels bait out of creek mouths & channels — ambush points fire best."
        "High Slack" ->
          "Peak tide slows current; fish tight to shaded docks, mangroves & deep structure."
        else ->
          "Low slack isolates fish in deep pockets & holes ahead of the next push."
      }

    val hourlyPoints =
      (0 until 24).map { offset ->
        val hPos = hoursSinceEpoch + offset
        val cPos = ((hPos % lunarCycleHours) + lunarCycleHours) % lunarCycleHours
        val hRad = (cPos / lunarCycleHours) * 2.0 * Math.PI
        val hFt = (((3.2 + 2.4 * springBoost * cos(hRad)) * 10.0).roundToInt()) / 10.0
        HourlyTidePoint(
          hourOffset = offset,
          clockLabel = addHoursToClock(curHour, 0, offset.toDouble()),
          heightFt = hFt.coerceAtLeast(0.2),
        )
      }

    return TideForecast(
      stage = stage,
      heightFt = heightFt.coerceAtLeast(0.2),
      nextHighLabel = "$highClock (${String.format(Locale.US, "%.1f", 3.2 + 2.4 * springBoost)} ft)",
      nextLowLabel = "$lowClock (${String.format(Locale.US, "%.1f", (3.2 - 2.4 * springBoost).coerceAtLeast(0.2))} ft)",
      coefficientLabel = if (springBoost > 1.1) "Spring Tide ($coeff)" else "Neap Tide ($coeff)",
      tip = tip,
      hourlyPoints = hourlyPoints,
    )
  }

  fun computeSolunarTable(
    moonIllum: Int,
    dayOffset: Int = 0,
    sunriseClock: String = "6:28 AM",
    sunsetClock: String = "5:14 PM",
  ): SolunarTable {
    val shift = (moonIllum * 0.5).roundToInt() + (dayOffset * 50)
    val rating =
      when {
        moonIllum >= 82 || moonIllum <= 15 -> "4/4 Peak Solunar"
        moonIllum in 40..62 -> "3/4 Strong Solunar"
        else -> "2/4 Moderate Solunar"
      }
    return SolunarTable(
      dayRating = rating,
      sunrise = sunriseClock,
      sunset = sunsetClock,
      moonOverheadMajor = "${formatClock(11, 20 + shift)} – ${formatClock(13, 20 + shift)}",
      moonUnderfootMajor = "${formatClock(23, 40 + shift)} – ${formatClock(1, 40 + shift)}",
      moonriseMinor = "${formatClock(5, 10 + shift)} – ${formatClock(6, 15 + shift)}",
      moonsetMinor = "${formatClock(17, 35 + shift)} – ${formatClock(18, 40 + shift)}",
    )
  }

  private fun formatIsoSunTime(iso: String?, fallback: String): String {
    if (iso.isNullOrBlank()) return fallback
    val tIdx = iso.indexOf('T')
    if (tIdx < 0 || tIdx + 5 > iso.length) return fallback
    val parts = iso.substring(tIdx + 1).split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return fallback
    val m = parts.getOrNull(1)?.take(2)?.toIntOrNull() ?: return fallback
    return formatClock(h, m)
  }

  private fun formatClock(hour24: Int, totalMinutes: Int): String {
    val total = hour24 * 60 + totalMinutes
    val dayMinutes = ((total % 1440) + 1440) % 1440
    val h24 = dayMinutes / 60
    val mins = dayMinutes % 60
    val amPm = if (h24 >= 12) "PM" else "AM"
    val h12 = when {
      h24 == 0 -> 12
      h24 > 12 -> h24 - 12
      else -> h24
    }
    return String.format(Locale.US, "%d:%02d %s", h12, mins, amPm)
  }

  private fun addHoursToClock(curHour: Int, curMin: Int, addHours: Double): String {
    val addMins = (addHours * 60.0).roundToInt()
    return formatClock(curHour, curMin + addMins)
  }

  fun calculateMoonPhase(nowMillis: Long = System.currentTimeMillis()): Pair<String, Int> {
    val refMillis = 947182440000L
    val synodicMs = 29.53058867 * 86_400_000.0
    val phase = (((nowMillis - refMillis) % synodicMs) + synodicMs) % synodicMs / synodicMs
    val illumination = (((1.0 - cos(2.0 * Math.PI * phase)) / 2.0) * 100.0).roundToInt()
    val label =
      when {
        phase < 0.0625 || phase >= 0.9375 -> "New Moon"
        phase < 0.1875 -> "Waxing Crescent"
        phase < 0.3125 -> "First Quarter"
        phase < 0.4375 -> "Waxing Gibbous"
        phase < 0.5625 -> "Full Moon"
        phase < 0.6875 -> "Waning Gibbous"
        phase < 0.8125 -> "Last Quarter"
        else -> "Waning Crescent"
      }
    return label to illumination
  }

  private fun degreesToCardinal(deg: Int): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = (((deg % 360) + 360) % 360 / 45.0).roundToInt() % 8
    return dirs[idx]
  }

  private fun mapWmoCode(code: Int): String =
    when (code) {
      0 -> "Clear Sky"
      1, 2 -> "Partly Cloudy"
      3 -> "Overcast"
      45, 48 -> "Morning Fog"
      51, 53, 55 -> "Light Drizzle"
      61, 63 -> "Light / Moderate Rain"
      65 -> "Heavy Rain"
      71, 73, 75 -> "Snow"
      80, 81 -> "Rain Showers"
      82 -> "Heavy Downpour"
      95, 96, 99 -> "Thunderstorm"
      else -> "Partly Cloudy"
    }
}

fun WeatherConditions.mapHeaderWeatherLine(): String {
  val core = "${airTempF.roundToInt()}°F • ${windSpeedMph.roundToInt()} mph $windDirection"
  if (!isLive) return "$core • Offline"
  val stamp = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(fetchedAtMillis))
  return "$core • as of $stamp"
}

data class FrontBiteHudInfo(
  val peakWindowTime: String,
  val bitePaceLabel: String,
  val biteScore: Int,
  val biteRating: String,
)

fun WeatherConditions.frontBiteHud(
  selectedDayIndex: Int = 0,
  currentHourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
): FrontBiteHudInfo {
  val plannedDay =
    if (selectedDayIndex > 0) dailyForecasts.getOrNull(selectedDayIndex) else null
  val windows = plannedDay?.biteWindows?.ifEmpty { biteWindows } ?: biteWindows
  val chosenWindow =
    if (plannedDay != null) {
      windows.firstOrNull { it.rating.equals("Peak", ignoreCase = true) }?.timeRange
        ?: windows.firstOrNull()?.timeRange
        ?: plannedDay.majorBiteWindow
    } else {
      val upcomingIdx =
        when {
          currentHourOfDay < 10 -> 0
          currentHourOfDay < 15 -> 1
          else -> 2
        }
      val upcoming = windows.getOrNull(upcomingIdx)
      val peak = windows.firstOrNull { it.rating.equals("Peak", ignoreCase = true) }
      (upcoming?.takeIf { it.rating != "Fair" } ?: peak ?: upcoming)?.timeRange ?: majorBiteWindow
    }

  val refAir = plannedDay?.highTempF ?: airTempF
  val refWater = plannedDay?.estimatedWaterTempF ?: estimatedWaterTempF
  val refFront = plannedDay?.frontPhase ?: frontPhase
  val refCloud = plannedDay?.cloudCoverPercent ?: cloudCoverPercent
  val refRain = plannedDay?.rainIntensity ?: rainIntensity
  val refWind = plannedDay?.windSpeedMph ?: windSpeedMph
  val refScore = plannedDay?.biteScore ?: biteScore
  val refRating = plannedDay?.biteRating ?: biteRating

  val pace =
    when {
      refRain == "Heavy Rain" || refWind >= 20.0 ->
        "Rough • Sheltered Slow Bottom Bite"
      refFront.contains("After Cold", ignoreCase = true) || refAir < 54.0 || refWater < 55.0 ->
        "Cold • Slow Finesse Bite"
      refFront.contains("Before a Front", ignoreCase = true) ->
        "Warming Pre-Front • Fast Aggressive Bite"
      refFront.contains("Warm-Up", ignoreCase = true) ->
        "Warming • Fast Aggressive Bite"
      refFront.contains("Heat", ignoreCase = true) || refAir >= 90.0 ->
        "Hot • Deep Shade & Low-Light Bite"
      refCloud >= 60 || refRain == "Light Rain" ->
        "Overcast • Active Moving-Bait Bite"
      else ->
        "Steady • Dawn/Dusk Reaction Bite"
    }

  return FrontBiteHudInfo(
    peakWindowTime = chosenWindow,
    bitePaceLabel = pace,
    biteScore = refScore,
    biteRating = refRating,
  )
}

/** In-memory current-weather cache. One cell at a time; 15-minute TTL. */
object LiveWeatherCache {
  const val TTL_MS = 15 * 60 * 1000L

  data class Entry(val key: String, val storedAtMillis: Long, val weather: WeatherConditions)

  @Volatile private var entry: Entry? = null

  fun key(lat: Double, lon: Double): String {
    val cellLat = (lat / 0.05).roundToInt() * 0.05
    val cellLon = (lon / 0.05).roundToInt() * 0.05
    return String.format(Locale.US, "%.2f,%.2f", cellLat, cellLon)
  }

  fun get(lat: Double, lon: Double, nowMillis: Long): WeatherConditions? {
    val k = key(lat, lon)
    val e = entry ?: return null
    if (e.key != k) return null
    if (nowMillis - e.storedAtMillis >= TTL_MS) return null
    return e.weather
  }

  /** Last live reading for this cell, even if the 15-minute TTL has expired. */
  fun peek(lat: Double, lon: Double): WeatherConditions? {
    val k = key(lat, lon)
    val e = entry ?: return null
    if (e.key != k) return null
    return e.weather.takeIf { it.isLive }
  }

  fun put(lat: Double, lon: Double, weather: WeatherConditions, nowMillis: Long) {
    entry = Entry(key(lat, lon), nowMillis, weather)
  }

  fun clear() {
    entry = null
  }
}
