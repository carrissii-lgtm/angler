package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.HourlyTidePoint
import com.example.data.remote.WeatherConditions
import kotlin.math.roundToInt

/**
 * No-Login Weather, Tide & Solunar Dashboard.
 * Accessible directly from the Map header or tools with zero account or paywall friction,
 * and seamlessly falls back to cached/offline astronomical calculations when off-grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherTideSolunarSheet(
  weather: WeatherConditions,
  selectedDayIndex: Int,
  isOnline: Boolean,
  sonarWaterTempF: Double?,
  onSelectDay: (Int) -> Unit,
  onRefreshWeather: () -> Unit,
  onDismiss: () -> Unit,
) {
  val selectedDay =
    weather.dailyForecasts.getOrNull(
      selectedDayIndex.coerceIn(0, (weather.dailyForecasts.size - 1).coerceAtLeast(0))
    )
  val isToday = selectedDayIndex == 0 || selectedDay == null
  val activeTide = if (isToday) weather.tideForecast else selectedDay.tideForecast
  val activeSolunar = if (isToday) weather.solunarTable else selectedDay.solunarTable
  val activeBiteWindows = if (isToday) weather.biteWindows else selectedDay.biteWindows
  val activeBiteScore = if (isToday) weather.biteScore else selectedDay.biteScore
  val activeBiteRating = if (isToday) weather.biteRating else selectedDay.biteRating
  val activeMoonPhase = if (isToday) weather.moonPhase else selectedDay.moonPhase
  val activeMoonIllum = if (isToday) weather.moonIlluminationPercent else selectedDay.moonIlluminationPercent
  val activePressureInHg = if (isToday) weather.pressureInHg else selectedDay.pressureInHg
  val activePressureTrend = if (isToday) weather.pressureTrend else selectedDay.pressureTrend
  val activeFrontPhase = if (isToday) weather.frontPhase else selectedDay.frontPhase
  val activeWindMph = if (isToday) weather.windSpeedMph else selectedDay.windSpeedMph
  val activeGustsMph = if (isToday) weather.windGustsMph else selectedDay.windGustsMph
  val activeWindDir = if (isToday) weather.windDirection else selectedDay.windDirection
  val activeWaterTemp =
    if (isToday && sonarWaterTempF != null) sonarWaterTempF
    else if (isToday) weather.estimatedWaterTempF
    else selectedDay.estimatedWaterTempF

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 10.dp)
          .testTag("weather_tide_solunar_dashboard"),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "Weather, Tide & Solunar",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Surface(
              color =
                if (weather.isLive && isOnline) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.tertiaryContainer,
              shape = RoundedCornerShape(50),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                if (!weather.isLive || !isOnline) {
                  Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
                Text(
                  text = if (weather.isLive && isOnline) "Live • No Login" else "Offline Cache",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (weather.isLive && isOnline) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
            }
          }
          Text(
            text = "${weather.locationLabel} • ${if (isToday) weather.conditionLabel else selectedDay.conditionLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = onRefreshWeather,
          modifier = Modifier.testTag("dashboard_refresh_weather_btn"),
        ) {
          Icon(
            Icons.Rounded.Refresh,
            contentDescription = "Refresh live weather and tide",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // 10-Day Selector Strip
      if (weather.dailyForecasts.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          weather.dailyForecasts.forEach { day ->
            val selected = day.dayOffset == selectedDayIndex
            val ratingColor =
              when (day.biteRating) {
                "Prime" -> MaterialTheme.colorScheme.tertiary
                "Caution", "Slow" -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.primary
              }
            Surface(
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              shape = RoundedCornerShape(14.dp),
              border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
              modifier =
                Modifier.heightIn(min = 52.dp)
                  .clickable { onSelectDay(day.dayOffset) }
                  .testTag("dashboard_day_chip_${day.dayOffset}"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = if (day.dayOffset == 1) "Tmrw" else day.shortDayLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ratingColor))
                  Text(
                    text = "${day.highTempF.roundToInt()}° / ${day.lowTempF.roundToInt()}°",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Text(
                  text = "Bite ${day.biteScore}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Bite Score & Front Summary Hero Card
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = "$activeFrontPhase • $activeBiteRating Bite",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = if (isToday) weather.frontSummary else selectedDay.planningTip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
            modifier = Modifier.padding(start = 12.dp).size(56.dp),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Text(
                text = "$activeBiteScore",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Text(
                text = "BITE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      // Peak Bite Windows — placed immediately below Bite Score Hero Card
      if (activeBiteWindows.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Best Bite Windows",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          activeBiteWindows.forEach { window ->
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  Icons.Rounded.Schedule,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(window.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                      text = window.rating,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(window.timeRange, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                  Text(
                    window.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      // Solunar Feeding Windows — right after Best Bite Windows, above 2x2 Telemetry & Tide Curve
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.WbSunny,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Solunar Feeding Windows",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          SolunarRow("Sunrise / Sunset", "${activeSolunar.sunrise}  •  ${activeSolunar.sunset}")
          SolunarRow("Major (Moon Overhead)", activeSolunar.moonOverheadMajor, highlight = true)
          SolunarRow("Major (Moon Underfoot)", activeSolunar.moonUnderfootMajor, highlight = true)
          SolunarRow("Minor (Moonrise)", activeSolunar.moonriseMinor)
          SolunarRow("Minor (Moonset)", activeSolunar.moonsetMinor)
        }
      }

      // 2x2 Telemetry Cards
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DashboardMetricTile(
          icon = Icons.Rounded.Thermostat,
          label = "Air & Water Temp",
          primary =
            if (isToday) "${weather.airTempF.roundToInt()}°F / ${activeWaterTemp.roundToInt()}°F"
            else "${selectedDay.highTempF.roundToInt()}° / ${activeWaterTemp.roundToInt()}°F",
          secondary =
            if (isToday && sonarWaterTempF != null) "Live Sonar Transducer"
            else if (isToday && selectedDay != null)
              "Today ${selectedDay.highTempF.roundToInt()}°/${selectedDay.lowTempF.roundToInt()}°F • Est. water"
            else "Est. surface water temp",
          modifier = Modifier.weight(1f),
        )
        DashboardMetricTile(
          icon = Icons.Rounded.Compress,
          label = "Barometer",
          primary = "${activePressureInHg} inHg",
          secondary = "$activePressureTrend • $activeFrontPhase",
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DashboardMetricTile(
          icon = Icons.Rounded.Air,
          label = "Wind & Gusts",
          primary = "${activeWindMph.roundToInt()} mph $activeWindDir",
          secondary = "Gusts ${activeGustsMph.roundToInt()} mph • Est. Chop ~${weather.waveHeightFt} ft",
          modifier = Modifier.weight(1f),
        )
        DashboardMetricTile(
          icon = Icons.Rounded.Bedtime,
          label = "Moon & Solunar",
          primary = activeMoonPhase,
          secondary = "$activeMoonIllum% illum • ${activeSolunar.dayRating}",
          modifier = Modifier.weight(1f),
        )
      }

      // 24-Hour Tide Curve Card
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Rounded.Waves,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "24-Hour Tide Curve (Est.)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = "${activeTide.stage} • ${activeTide.heightFt} ft",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          if (activeTide.hourlyPoints.size >= 2) {
            TideWaveChart(
              points = activeTide.hourlyPoints,
              lineColor = MaterialTheme.colorScheme.primary,
              fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
              gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
              modifier = Modifier.fillMaxWidth().height(124.dp),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              listOf(0, 6, 12, 18, 23).forEach { idx ->
                activeTide.hourlyPoints.getOrNull(idx)?.let { pt ->
                  Text(
                    text = if (idx == 0) "Now" else pt.clockLabel.replace(":00 ", ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Next High Tide", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(activeTide.nextHighLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              }
            }
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Next Low Tide", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(activeTide.nextLowLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              }
            }
          }
          Text(
            text = "${activeTide.coefficientLabel} — ${activeTide.tip}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Weather Insights
      if (isToday && weather.insights.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Actionable Field Conditions",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          weather.insights.forEach { insight ->
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  Icons.Rounded.WaterDrop,
                  contentDescription = null,
                  tint =
                    when (insight.impact) {
                      "PRIME" -> MaterialTheme.colorScheme.tertiary
                      "CAUTION" -> MaterialTheme.colorScheme.error
                      else -> MaterialTheme.colorScheme.primary
                    },
                  modifier = Modifier.size(18.dp),
                )
                Column {
                  Text(insight.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                  Text(
                    insight.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun DashboardMetricTile(
  icon: ImageVector,
  label: String,
  primary: String,
  secondary: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = primary,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = secondary,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SolunarRow(label: String, value: String, highlight: Boolean = false) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
      color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun TideWaveChart(
  points: List<HourlyTidePoint>,
  lineColor: Color,
  fillColor: Color,
  gridColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val maxFt = (points.maxOfOrNull { it.heightFt } ?: 6.0).coerceAtLeast(1.0)
    val minFt = (points.minOfOrNull { it.heightFt } ?: 0.0).coerceAtMost(maxFt - 0.5)
    val range = (maxFt - minFt).coerceAtLeast(0.5)
    val topPad = 14.dp.toPx()
    val bottomPad = 10.dp.toPx()
    val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(24f)

    // Subtle horizontal grid lines
    for (i in 0..2) {
      val y = topPad + (usableHeight * i / 2f)
      drawLine(color = gridColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }

    val coords =
      points.mapIndexed { idx, pt ->
        val x = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * size.width
        val norm = ((pt.heightFt - minFt) / range).toFloat().coerceIn(0f, 1f)
        val y = topPad + (1f - norm) * usableHeight
        Offset(x, y)
      }

    val linePath =
      Path().apply {
        moveTo(coords.first().x, coords.first().y)
        for (i in 1 until coords.size) {
          val prev = coords[i - 1]
          val curr = coords[i]
          val midX = (prev.x + curr.x) / 2f
          cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
        }
      }

    val fillPath =
      Path().apply {
        addPath(linePath)
        lineTo(coords.last().x, size.height)
        lineTo(coords.first().x, size.height)
        close()
      }

    drawPath(
      path = fillPath,
      brush = Brush.verticalGradient(colors = listOf(fillColor, Color.Transparent)),
    )
    drawPath(
      path = linePath,
      color = lineColor,
      style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
    )

    // Highlight "Now" point
    val nowPt = coords.first()
    drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = nowPt)
    drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = nowPt)
  }
}
