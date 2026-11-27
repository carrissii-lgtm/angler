package com.example.data.remote

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * National Weather Service (api.weather.gov) client for US waters.
 * Free, public-domain US government data with no non-commercial restriction.
 */
object NwsWeatherService {
  private const val USER_AGENT = "Angler Command/1.0 (carrissii@gmail.com)"
  private const val DAY_MS = 86_400_000L

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()

  private val stationClient =
    client
      .newBuilder()
      .connectTimeout(4, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .build()

  private fun isWithinUsBounds(lat: Double, lon: Double): Boolean =
    lat in 18.0..72.0 && lon in -179.0..-65.0

  internal fun parseWindMph(raw: String?): Double {
    if (raw.isNullOrBlank()) return 5.0
    val nums = Regex("\\d+").findAll(raw).mapNotNull { it.value.toDoubleOrNull() }.toList()
    return when {
      nums.isEmpty() -> 5.0
      nums.size == 1 -> nums.first()
      else -> nums.average()
    }
  }

  internal fun parseWindMaxMph(raw: String?): Double {
    if (raw.isNullOrBlank()) return 5.0
    val nums = Regex("\\d+").findAll(raw).mapNotNull { it.value.toDoubleOrNull() }.toList()
    return nums.maxOrNull() ?: 5.0
  }

  private fun executeGet(httpClient: OkHttpClient, url: String): String? {
    return try {
      val req =
        Request.Builder()
          .url(url)
          .header("User-Agent", USER_AGENT)
          .header("Accept", "application/geo+json")
          .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) null else resp.body?.string()
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun fetchStationObservationsOrNull(stationsUrl: String?): String? {
    if (stationsUrl.isNullOrBlank()) return null
    val stationsBody = executeGet(stationClient, stationsUrl) ?: return null
    return try {
      val features = JSONObject(stationsBody).optJSONArray("features") ?: return null
      if (features.length() == 0) return null
      val firstStation = features.optJSONObject(0) ?: return null
      val stationIdUrl =
        firstStation.optString("id").takeIf { it.startsWith("http") }
          ?: firstStation
            .optJSONObject("properties")
            ?.optString("stationIdentifier")
            ?.takeIf { it.isNotBlank() }
            ?.let { "https://api.weather.gov/stations/$it" }
          ?: return null
      executeGet(stationClient, "${stationIdUrl.trimEnd('/')}/observations?limit=6")
    } catch (_: Exception) {
      null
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
          "https://api.weather.gov/points/${String.format(Locale.US, "%.4f,%.4f", latitude, longitude)}"
        val pointsBody = executeGet(client, pointsUrl) ?: return@withContext null
        val props = JSONObject(pointsBody).optJSONObject("properties") ?: return@withContext null
        val forecastHourlyUrl =
          props.optString("forecastHourly").takeIf { it.isNotBlank() } ?: return@withContext null
        val forecastUrl = props.optString("forecast").takeIf { it.isNotBlank() }
        val stationsUrl = props.optString("observationStations").takeIf { it.isNotBlank() }

        val (hourlyBody, forecastBody, observationsBody) =
          coroutineScope {
            val hourlyDeferred = async { executeGet(client, forecastHourlyUrl) }
            val forecastDeferred = async { forecastUrl?.let { executeGet(client, it) } }
            val obsDeferred = async { fetchStationObservationsOrNull(stationsUrl) }
            Triple(hourlyDeferred.await(), forecastDeferred.await(), obsDeferred.await())
          }

        if (hourlyBody.isNullOrBlank()) return@withContext null
        parseNwsWeather(
          locationLabel = locationLabel,
          latitude = latitude,
          longitude = longitude,
          hourlyJson = hourlyBody,
          forecastJson = forecastBody,
          observationsJson = observationsBody,
          nowMillis = System.currentTimeMillis(),
        )
      } catch (_: Exception) {
        null
      }
    }

  private data class NwsHalfDayPeriod(
    val name: String,
    val startTime: String,
    val isDaytime: Boolean,
    val tempF: Double,
    val windAvgMph: Double,
    val windMaxMph: Double,
    val windDir: String,
    val precipProb: Int,
    val shortForecast: String,
  )

  private data class RawDailySpec(
    val highTempF: Double,
    val lowTempF: Double,
    val windSpeedMph: Double,
    val windGustsMph: Double,
    val windDir: String,
    val precipProb: Int,
    val shortForecast: String,
  )

  private data class ParsedPressure(
    val pressureInHg: Double,
    val pressureHpa: Double,
    val trendFromObs: String?,
  )

  internal fun parseNwsWeather(
    locationLabel: String,
    latitude: Double,
    longitude: Double,
    hourlyJson: String,
    forecastJson: String?,
    observationsJson: String? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): WeatherConditions? {
    val hourlyPeriods =
      JSONObject(hourlyJson).optJSONObject("properties")?.optJSONArray("periods")
        ?: return null
    if (hourlyPeriods.length() == 0) return null

    val current = hourlyPeriods.getJSONObject(0)
    val airTempF = current.optDouble("temperature", 65.0)
    val shortForecast = current.optString("shortForecast", "Partly Cloudy").ifBlank { "Partly Cloudy" }
    val windSpeedMph = parseWindMph(current.optString("windSpeed"))
    val windPeakMph = parseWindMaxMph(current.optString("windSpeed"))
    val windGustsMph = max(windPeakMph * 1.25, windSpeedMph * 1.35).coerceAtLeast(windSpeedMph + 2.0)
    val windDir = current.optString("windDirection", "SW").ifBlank { "SW" }
    val precipProb = readPrecipProb(current)
    val cloudCover = estimateCloudCover(shortForecast)
    val rainIntensity = estimateRainIntensity(shortForecast, precipProb)

    // Inspect upcoming 12-24h hourly periods for short-term temp & precip trend
    val currentIsoDate = current.optString("startTime").take(10)
    var sameDayHourlyMax = airTempF
    var sameDayHourlyMin = airTempF
    var maxPrecipNext12h = precipProb
    val hourlySliceCount = min(24, hourlyPeriods.length())
    for (i in 0 until hourlySliceCount) {
      val hp = hourlyPeriods.optJSONObject(i) ?: continue
      val t = hp.optDouble("temperature", airTempF)
      val p = readPrecipProb(hp)
      if (i < 12) maxPrecipNext12h = max(maxPrecipNext12h, p)
      val hDate = hp.optString("startTime").take(10)
      if (currentIsoDate.isNotBlank() && hDate == currentIsoDate) {
        sameDayHourlyMax = max(sameDayHourlyMax, t)
        sameDayHourlyMin = min(sameDayHourlyMin, t)
      } else if (i < 14) {
        sameDayHourlyMax = max(sameDayHourlyMax, t)
      }
    }

    val halfDays = parseForecastHalfDays(forecastJson)
    val realDailySpecs =
      buildRealDailySpecs(
        halfDays = halfDays,
        airTempF = airTempF,
        sameDayHourlyMax = sameDayHourlyMax,
        sameDayHourlyMin = sameDayHourlyMin,
        fallbackWindMph = windSpeedMph,
        fallbackGustsMph = windGustsMph,
        fallbackWindDir = windDir,
        fallbackPrecipProb = maxPrecipNext12h,
        fallbackShortForecast = shortForecast,
        hourlyPeriods = hourlyPeriods,
      )

    val parsedPressure = parseStationPressure(observationsJson)
    val day0Spec = realDailySpecs.firstOrNull()
    val day1Spec = realDailySpecs.getOrNull(1)
    val day1WarmingDelta = (day1Spec?.highTempF ?: airTempF) - (day0Spec?.highTempF ?: airTempF)

    val pressureTrend =
      parsedPressure?.trendFromObs
        ?: when {
          maxPrecipNext12h >= 45 || (day1WarmingDelta >= 4.0 && (day1Spec?.precipProb ?: 0) >= 35) ->
            "Falling"
          (day0Spec?.highTempF ?: airTempF) <= 58.0 &&
            (windDir.startsWith("N", ignoreCase = true) || windDir.equals("NW", ignoreCase = true)) &&
            cloudCover <= 40 -> "Rising"
          else -> "Steady"
        }

    val defaultHpa =
      when (pressureTrend) {
        "Falling" -> 1011.2
        "Rising" -> 1018.6
        else -> 1014.8
      }
    val pressureHpa = parsedPressure?.pressureHpa ?: defaultHpa
    val pressureInHg =
      parsedPressure?.pressureInHg ?: (((pressureHpa * 0.02953) * 100.0).roundToInt() / 100.0)

    val todayHigh = day0Spec?.highTempF ?: sameDayHourlyMax
    val todayLow = day0Spec?.lowTempF ?: sameDayHourlyMin

    val (frontPhase, frontSummary) =
      when {
        pressureTrend == "Falling" ||
          maxPrecipNext12h >= 45 ||
          (day1WarmingDelta >= 4.0 && (day1Spec?.precipProb ?: 0) >= 35) ->
          "Before a Front" to
            "Approaching weather shift ($shortForecast, ${todayHigh.roundToInt()}°/${todayLow.roundToInt()}°F) — fish feed actively ahead of frontal changes."
        (todayHigh <= 60.0 && (pressureTrend == "Rising" || windDir.startsWith("N", true)) && day1WarmingDelta < 5.0) ->
          "After Cold Front" to
            "Cool post-front pattern (${todayHigh.roundToInt()}°/${todayLow.roundToInt()}°F, $pressureInHg inHg) — slow down finesse presentations near deeper cover."
        day1WarmingDelta >= 4.5 ->
          "Gradual Warm-Up" to
            "Warming trend underway (${todayHigh.roundToInt()}°F today → ${day1Spec?.highTempF?.roundToInt()}°F tomorrow) — shallow flats and banks wake up."
        todayHigh >= 90.0 || (todayHigh - todayLow) >= 25.0 ->
          "Heat / Temp Swing" to
            "Wide temperature swing (${todayHigh.roundToInt()}°/${todayLow.roundToInt()}°F) — target dawn/dusk windows and shaded structure."
        else ->
          "Stable Pattern" to
            "NWS forecast: $shortForecast (${todayHigh.roundToInt()}°/${todayLow.roundToInt()}°F, $pressureInHg inHg $pressureTrend)."
      }

    val moon = SolunarCalculator.calculateMoonPhase(nowMillis)
    val estWater = ((airTempF * 0.68 + 18.0) * 10.0).roundToInt() / 10.0
    val windAdvisory = buildWindAdvisory(windSpeedMph, windGustsMph, windDir)
    val waveHeightFt =
      (((windSpeedMph * 0.095 + windGustsMph * 0.025).coerceIn(0.2, 9.5)) * 10.0).roundToInt() / 10.0

    val biteScore =
      SolunarCalculator.computeBiteScore(
        frontPhase = frontPhase,
        pressureTrend = pressureTrend,
        cloudCoverPercent = cloudCover,
        rainIntensity = rainIntensity,
        windSpeedMph = windSpeedMph,
        moonIllum = moon.second,
      )
    val biteRating =
      when {
        rainIntensity == "Heavy Rain" || windSpeedMph >= 20.0 -> "Caution"
        biteScore >= 78 -> "Prime"
        biteScore < 52 -> "Slow"
        else -> "Good"
      }

    val windows =
      SolunarCalculator.computeBiteWindows(
        moonIllum = moon.second,
        frontPhase = frontPhase,
        cloudCoverPercent = cloudCover,
        rainIntensity = rainIntensity,
        windSpeedMph = windSpeedMph,
      )
    val tide = SolunarCalculator.computeTideForecast(longitude, moon.second, nowMillis)
    val solunar = SolunarCalculator.computeSolunarTable(moon.second)

    val dailyForecasts =
      buildNws10DayForecasts(
        realSpecs = realDailySpecs,
        longitude = longitude,
        nowMillis = nowMillis,
        baseAirTempF = airTempF,
        baseWaterTempF = estWater,
        day0PressureInHg = pressureInHg,
        day0PressureTrend = pressureTrend,
        day0FrontPhase = frontPhase,
        day0BiteScore = biteScore,
        day0BiteRating = biteRating,
        day0Windows = windows,
        day0Tide = tide,
        day0Solunar = solunar,
        day0WindAdvisory = windAdvisory,
      )

    val insights = buildList {
      add(
        WeatherInsight(
          title = "NWS Live: $shortForecast (${todayHigh.roundToInt()}° / ${todayLow.roundToInt()}°F)",
          detail =
            "Now ${airTempF.roundToInt()}°F • Baro $pressureInHg inHg ($pressureTrend) • Wind ${windSpeedMph.roundToInt()} mph $windDir • Precip $precipProb%.",
          impact =
            when (biteRating) {
              "Prime" -> "PRIME"
              "Caution" -> "CAUTION"
              "Slow" -> "SLOW"
              else -> "GOOD"
            },
        )
      )
      if (day1Spec != null && kotlin.math.abs(day1WarmingDelta) >= 4.0) {
        val dirWord = if (day1WarmingDelta > 0) "Warming" else "Cooling"
        add(
          WeatherInsight(
            title = "$dirWord Trend Ahead",
            detail =
              "Tomorrow shifts to ${day1Spec.highTempF.roundToInt()}°/${day1Spec.lowTempF.roundToInt()}°F (${day1Spec.shortForecast}).",
            impact = if (day1WarmingDelta > 0) "PRIME" else "CAUTION",
          )
        )
      }
    }

    return WeatherConditions(
      locationLabel = locationLabel,
      latitude = latitude,
      longitude = longitude,
      airTempF = (airTempF * 10.0).roundToInt() / 10.0,
      estimatedWaterTempF = estWater,
      conditionLabel = shortForecast,
      cloudCoverPercent = cloudCover,
      rainIntensity = rainIntensity,
      precipitationInHr =
        when (rainIntensity) {
          "Heavy Rain" -> 0.25
          "Light Rain" -> 0.05
          else -> 0.0
        },
      windSpeedMph = (windSpeedMph * 10.0).roundToInt() / 10.0,
      windGustsMph = (windGustsMph * 10.0).roundToInt() / 10.0,
      windDirection = windDir,
      windAdvisory = windAdvisory,
      waveHeightFt = waveHeightFt,
      visibilityMiles = if (rainIntensity == "Heavy Rain") 3.0 else if (shortForecast.contains("Fog", true)) 2.0 else 10.0,
      pressureInHg = pressureInHg,
      pressureHpa = pressureHpa,
      pressureTrend = pressureTrend,
      frontPhase = frontPhase,
      frontSummary = frontSummary,
      insights = insights,
      moonPhase = moon.first,
      moonIlluminationPercent = moon.second,
      majorBiteWindow = windows.firstOrNull()?.timeRange ?: "6:15 AM – 8:15 AM",
      biteRating = biteRating,
      biteScore = biteScore,
      biteWindows = windows,
      tideForecast = tide,
      solunarTable = solunar,
      dailyForecasts = dailyForecasts,
      isLive = true,
      fetchedAtMillis = nowMillis,
    )
  }

  private fun parseForecastHalfDays(forecastJson: String?): List<NwsHalfDayPeriod> {
    if (forecastJson.isNullOrBlank()) return emptyList()
    return try {
      val periods =
        JSONObject(forecastJson).optJSONObject("properties")?.optJSONArray("periods")
          ?: return emptyList()
      buildList {
        for (i in 0 until periods.length()) {
          val p = periods.optJSONObject(i) ?: continue
          add(
            NwsHalfDayPeriod(
              name = p.optString("name"),
              startTime = p.optString("startTime"),
              isDaytime = p.optBoolean("isDaytime", i % 2 == 0),
              tempF = p.optDouble("temperature", 65.0),
              windAvgMph = parseWindMph(p.optString("windSpeed")),
              windMaxMph = parseWindMaxMph(p.optString("windSpeed")),
              windDir = p.optString("windDirection", "SW").ifBlank { "SW" },
              precipProb = readPrecipProb(p),
              shortForecast = p.optString("shortForecast", "Partly Cloudy").ifBlank { "Partly Cloudy" },
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun buildRealDailySpecs(
    halfDays: List<NwsHalfDayPeriod>,
    airTempF: Double,
    sameDayHourlyMax: Double,
    sameDayHourlyMin: Double,
    fallbackWindMph: Double,
    fallbackGustsMph: Double,
    fallbackWindDir: String,
    fallbackPrecipProb: Int,
    fallbackShortForecast: String,
    hourlyPeriods: JSONArray,
  ): List<RawDailySpec> {
    if (halfDays.isNotEmpty()) {
      val specs = mutableListOf<RawDailySpec>()
      var idx = 0
      if (!halfDays[0].isDaytime) {
        // Evening / overnight launch: periods[0] is Tonight's low; pair with today's daytime high
        val tonight = halfDays[0]
        val high = max(max(airTempF, sameDayHourlyMax), tonight.tempF)
        val low = min(min(airTempF, sameDayHourlyMin), tonight.tempF)
        val gusts = max(tonight.windMaxMph * 1.25, fallbackGustsMph).coerceAtLeast(tonight.windAvgMph + 2.0)
        specs +=
          RawDailySpec(
            highTempF = high,
            lowTempF = low,
            windSpeedMph = max(fallbackWindMph, tonight.windAvgMph),
            windGustsMph = gusts,
            windDir = tonight.windDir.ifBlank { fallbackWindDir },
            precipProb = max(fallbackPrecipProb, tonight.precipProb),
            shortForecast = tonight.shortForecast.ifBlank { fallbackShortForecast },
          )
        idx = 1
      }
      while (idx < halfDays.size && specs.size < 8) {
        val first = halfDays[idx]
        val second = halfDays.getOrNull(idx + 1)
        if (first.isDaytime && second != null && !second.isDaytime) {
          val high = max(first.tempF, second.tempF)
          val low = min(first.tempF, second.tempF)
          val wind = max(first.windAvgMph, second.windAvgMph)
          val peak = max(first.windMaxMph, second.windMaxMph)
          specs +=
            RawDailySpec(
              highTempF = high,
              lowTempF = low,
              windSpeedMph = wind,
              windGustsMph = (peak * 1.28).coerceAtLeast(wind + 3.0),
              windDir = first.windDir,
              precipProb = max(first.precipProb, second.precipProb),
              shortForecast = first.shortForecast,
            )
          idx += 2
        } else {
          val high = if (first.isDaytime) first.tempF else first.tempF + 10.0
          val low = if (first.isDaytime) first.tempF - 12.0 else first.tempF
          specs +=
            RawDailySpec(
              highTempF = max(high, low),
              lowTempF = min(high, low),
              windSpeedMph = first.windAvgMph,
              windGustsMph = (first.windMaxMph * 1.28).coerceAtLeast(first.windAvgMph + 3.0),
              windDir = first.windDir,
              precipProb = first.precipProb,
              shortForecast = first.shortForecast,
            )
          idx += 1
        }
      }
      if (specs.isNotEmpty()) return specs
    }

    // Fallback when properties.forecast was unavailable: group 156h hourly periods by local YYYY-MM-DD
    val byDate = linkedMapOf<String, MutableList<JSONObject>>()
    for (i in 0 until hourlyPeriods.length()) {
      val hp = hourlyPeriods.optJSONObject(i) ?: continue
      val dateKey = hp.optString("startTime").take(10).ifBlank { "day_${i / 24}" }
      byDate.getOrPut(dateKey) { mutableListOf() }.add(hp)
    }
    return byDate.values.take(7).map { list ->
      val temps = list.map { it.optDouble("temperature", airTempF) }
      val high = temps.maxOrNull() ?: sameDayHourlyMax
      val low = temps.minOrNull() ?: sameDayHourlyMin
      val mid = list.getOrNull(list.size / 2) ?: list.first()
      val winds = list.map { parseWindMph(it.optString("windSpeed")) }
      val windMax = winds.maxOrNull() ?: fallbackWindMph
      val precip = list.maxOfOrNull { readPrecipProb(it) } ?: fallbackPrecipProb
      RawDailySpec(
        highTempF = high,
        lowTempF = low,
        windSpeedMph = windMax,
        windGustsMph = (windMax * 1.32).coerceAtLeast(windMax + 3.0),
        windDir = mid.optString("windDirection", fallbackWindDir).ifBlank { fallbackWindDir },
        precipProb = precip,
        shortForecast = mid.optString("shortForecast", fallbackShortForecast).ifBlank { fallbackShortForecast },
      )
    }
  }

  private fun buildNws10DayForecasts(
    realSpecs: List<RawDailySpec>,
    longitude: Double,
    nowMillis: Long,
    baseAirTempF: Double,
    baseWaterTempF: Double,
    day0PressureInHg: Double,
    day0PressureTrend: String,
    day0FrontPhase: String,
    day0BiteScore: Int,
    day0BiteRating: String,
    day0Windows: List<BiteWindow>,
    day0Tide: TideForecast,
    day0Solunar: SolunarTable,
    day0WindAdvisory: String,
  ): List<DailyFishingForecast> {
    val dayNameFmt = SimpleDateFormat("EEE", Locale.US)
    val dateFmt = SimpleDateFormat("MMM d", Locale.US)

    // Extend days beyond NWS's 7-day window (days 7..9) smoothly from the final real NWS day
    val full10Specs = ArrayList<RawDailySpec>(10)
    realSpecs.take(10).forEach { full10Specs.add(it) }
    if (full10Specs.isNotEmpty()) {
      val anchorIdx = full10Specs.lastIndex
      val anchor = full10Specs[anchorIdx]
      val prev = full10Specs.getOrNull((anchorIdx - 1).coerceAtLeast(0)) ?: anchor
      val gentleHighStep = ((anchor.highTempF - prev.highTempF) * 0.35).coerceIn(-1.5, 1.5)
      val gentleLowStep = ((anchor.lowTempF - prev.lowTempF) * 0.35).coerceIn(-1.5, 1.5)
      while (full10Specs.size < 10) {
        val extraSteps = full10Specs.size - anchorIdx
        val damp = 1.0 / (extraSteps + 0.5)
        val extHigh = anchor.highTempF + gentleHighStep * extraSteps * damp
        val extLow = min(extHigh - 6.0, anchor.lowTempF + gentleLowStep * extraSteps * damp)
        val extPrecip = (anchor.precipProb * 0.8 + 20.0 * 0.2).roundToInt().coerceIn(10, 65)
        val extWind = (anchor.windSpeedMph * 0.85 + 8.0 * 0.15).coerceIn(4.0, 22.0)
        full10Specs.add(
          RawDailySpec(
            highTempF = extHigh,
            lowTempF = extLow,
            windSpeedMph = extWind,
            windGustsMph = (extWind * 1.32).coerceAtLeast(extWind + 3.0),
            windDir = anchor.windDir,
            precipProb = extPrecip,
            shortForecast = anchor.shortForecast,
          )
        )
      }
    }

    return (0 until full10Specs.size).map { dayOffset ->
      val spec = full10Specs[dayOffset]
      val prevSpec = full10Specs.getOrNull((dayOffset - 1).coerceAtLeast(0)) ?: spec
      val targetMillis = nowMillis + dayOffset * DAY_MS
      val shortLabel =
        when (dayOffset) {
          0 -> "Today"
          1 -> "Tomorrow"
          else -> dayNameFmt.format(Date(targetMillis))
        }
      val dateLabel = dateFmt.format(Date(targetMillis))
      val avgTemp = (spec.highTempF + spec.lowTempF) / 2.0
      val prevAvgTemp = (prevSpec.highTempF + prevSpec.lowTempF) / 2.0
      val estWater =
        ((baseWaterTempF + (avgTemp - baseAirTempF) * 0.35) * 10.0).roundToInt() / 10.0

      val cloudCover = estimateCloudCover(spec.shortForecast)
      val rainIntensity = estimateRainIntensity(spec.shortForecast, spec.precipProb)
      val highShift = spec.highTempF - prevSpec.highTempF
      val avgShift = avgTemp - prevAvgTemp

      val dayPressureTrend =
        if (dayOffset == 0) {
          day0PressureTrend
        } else {
          when {
            spec.precipProb >= 50 || (highShift >= 3.0 && spec.precipProb >= 35) -> "Falling"
            highShift <= -6.0 -> "Rising"
            else -> "Steady"
          }
        }

      val dayPressureInHg =
        if (dayOffset == 0) {
          day0PressureInHg
        } else {
          val offsetInHg =
            when (dayPressureTrend) {
              "Falling" -> -0.09
              "Rising" -> 0.12
              else -> 0.0
            }
          (((day0PressureInHg + offsetInHg).coerceIn(29.55, 30.45)) * 100.0).roundToInt() / 100.0
        }

      val dayFrontPhase =
        if (dayOffset == 0) {
          day0FrontPhase
        } else {
          when {
            dayPressureTrend == "Falling" ||
              spec.precipProb >= 50 ||
              spec.shortForecast.contains("Thunder", true) ||
              spec.shortForecast.contains("Storm", true) -> "Before a Front"
            highShift <= -6.0 || avgShift <= -5.0 -> "After Cold Front"
            spec.highTempF >= 90.0 || (spec.highTempF - spec.lowTempF) >= 25.0 -> "Heat / Temp Swing"
            highShift >= 3.5 || avgShift >= 3.0 -> "Gradual Warm-Up"
            else -> "Stable Pattern"
          }
        }

      val windAdv =
        if (dayOffset == 0) day0WindAdvisory
        else buildWindAdvisory(spec.windSpeedMph, spec.windGustsMph, spec.windDir)

      val moon = SolunarCalculator.calculateMoonPhase(targetMillis)
      val windows =
        if (dayOffset == 0) day0Windows
        else SolunarCalculator.computeBiteWindows(moon.second, dayFrontPhase, cloudCover, rainIntensity, spec.windSpeedMph)
      val tide =
        if (dayOffset == 0) day0Tide
        else SolunarCalculator.computeTideForecast(longitude, moon.second, targetMillis)
      val solunar =
        if (dayOffset == 0) day0Solunar
        else SolunarCalculator.computeSolunarTable(moon.second, dayOffset = dayOffset)
      val biteScore =
        if (dayOffset == 0) day0BiteScore
        else
          SolunarCalculator.computeBiteScore(
            frontPhase = dayFrontPhase,
            pressureTrend = dayPressureTrend,
            cloudCoverPercent = cloudCover,
            rainIntensity = rainIntensity,
            windSpeedMph = spec.windSpeedMph,
            moonIllum = moon.second,
          )
      val biteRating =
        if (dayOffset == 0) day0BiteRating
        else {
          when {
            rainIntensity == "Heavy Rain" || spec.windSpeedMph >= 20.0 -> "Caution"
            biteScore >= 78 -> "Prime"
            biteScore < 52 -> "Slow"
            else -> "Good"
          }
        }
      val majorWindow = windows.firstOrNull()?.timeRange ?: solunar.moonOverheadMajor

      DailyFishingForecast(
        dayOffset = dayOffset,
        shortDayLabel = shortLabel,
        dateLabel = dateLabel,
        targetMillis = targetMillis,
        highTempF = (spec.highTempF * 10.0).roundToInt() / 10.0,
        lowTempF = (spec.lowTempF * 10.0).roundToInt() / 10.0,
        estimatedWaterTempF = estWater,
        conditionLabel = spec.shortForecast,
        cloudCoverPercent = cloudCover,
        precipProbPercent = spec.precipProb,
        rainIntensity = rainIntensity,
        windSpeedMph = (spec.windSpeedMph * 10.0).roundToInt() / 10.0,
        windGustsMph = (spec.windGustsMph * 10.0).roundToInt() / 10.0,
        windDirection = spec.windDir,
        windAdvisory = windAdv,
        pressureInHg = dayPressureInHg,
        pressureTrend = dayPressureTrend,
        frontPhase = dayFrontPhase,
        moonPhase = moon.first,
        moonIlluminationPercent = moon.second,
        biteScore = biteScore,
        biteRating = biteRating,
        majorBiteWindow = majorWindow,
        biteWindows = windows,
        tideForecast = tide,
        solunarTable = solunar,
        planningTip =
          SolunarCalculator.buildDailyPlanningTip(
            frontPhase = dayFrontPhase,
            rainIntensity = rainIntensity,
            windMax = spec.windSpeedMph,
            windDir = spec.windDir,
            cloudCover = cloudCover,
            majorWindow = majorWindow,
          ),
      )
    }
  }

  private fun parseStationPressure(observationsJson: String?): ParsedPressure? {
    if (observationsJson.isNullOrBlank()) return null
    return try {
      val root = JSONObject(observationsJson)
      val hpaReadings = mutableListOf<Double>()
      val features = root.optJSONArray("features")
      if (features != null && features.length() > 0) {
        for (i in 0 until features.length()) {
          val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
          extractPressureHpa(props)?.let { hpaReadings += it }
        }
      } else {
        root.optJSONObject("properties")?.let { props ->
          extractPressureHpa(props)?.let { hpaReadings += it }
        }
      }
      if (hpaReadings.isEmpty()) return null
      val latestHpa = (hpaReadings.first() * 10.0).roundToInt() / 10.0
      val latestInHg = (((latestHpa * 0.02953) * 100.0).roundToInt() / 100.0)
      val trend =
        if (hpaReadings.size >= 2) {
          val delta = hpaReadings.first() - hpaReadings.last()
          when {
            delta <= -1.2 -> "Falling"
            delta >= 1.5 -> "Rising"
            else -> "Steady"
          }
        } else {
          null
        }
      ParsedPressure(pressureInHg = latestInHg, pressureHpa = latestHpa, trendFromObs = trend)
    } catch (_: Exception) {
      null
    }
  }

  private fun extractPressureHpa(props: JSONObject): Double? {
    val baroPa =
      props.optJSONObject("barometricPressure")?.takeIf { !it.isNull("value") }?.optDouble("value", Double.NaN)
    val seaPa =
      props.optJSONObject("seaLevelPressure")?.takeIf { !it.isNull("value") }?.optDouble("value", Double.NaN)
    val rawPa = baroPa?.takeIf { !it.isNaN() } ?: seaPa?.takeIf { !it.isNaN() } ?: return null
    val hpa = if (rawPa > 2000.0) rawPa / 100.0 else rawPa
    return hpa.takeIf { it in 870.0..1085.0 }
  }

  private fun readPrecipProb(periodObj: JSONObject): Int {
    val pop = periodObj.optJSONObject("probabilityOfPrecipitation") ?: return 0
    if (pop.isNull("value")) return 0
    return pop.optInt("value", 0).coerceIn(0, 100)
  }

  private fun estimateCloudCover(shortForecast: String): Int =
    when {
      shortForecast.contains("Clear", true) || shortForecast.contains("Sunny", true) && !shortForecast.contains("Partly", true) && !shortForecast.contains("Mostly Cloudy", true) ->
        if (shortForecast.contains("Mostly Sunny", true) || shortForecast.contains("Mostly Clear", true)) 25 else 10
      shortForecast.contains("Partly", true) -> 45
      shortForecast.contains("Mostly Cloudy", true) -> 75
      shortForecast.contains("Cloudy", true) ||
        shortForecast.contains("Overcast", true) ||
        shortForecast.contains("Rain", true) ||
        shortForecast.contains("Storm", true) ||
        shortForecast.contains("Fog", true) -> 88
      else -> 55
    }

  private fun estimateRainIntensity(shortForecast: String, precipProb: Int): String =
    when {
      shortForecast.contains("Thunder", true) ||
        shortForecast.contains("Heavy", true) ||
        shortForecast.contains("Severe", true) -> "Heavy Rain"
      shortForecast.contains("Rain", true) ||
        shortForecast.contains("Shower", true) ||
        shortForecast.contains("Drizzle", true) ||
        precipProb >= 55 -> "Light Rain"
      else -> "None"
    }

  private fun buildWindAdvisory(windSpeedMph: Double, windGustsMph: Double, windDir: String): String =
    when {
      windSpeedMph >= 18.0 || windGustsMph >= 26.0 ->
        "Strong ${windSpeedMph.roundToInt()} mph $windDir gusts — open water unsafe; seek sheltered lee shores."
      windSpeedMph >= 12.0 ->
        "Moderate choppy wind (${windSpeedMph.roundToInt()} mph $windDir) — exercise caution on open water."
      windSpeedMph >= 4.0 ->
        "Light ${windSpeedMph.roundToInt()} mph $windDir breeze — target banks receiving the windward push."
      else -> "Calm surface (< 4 mph) — use lighter line and subtle presentations."
    }
}
