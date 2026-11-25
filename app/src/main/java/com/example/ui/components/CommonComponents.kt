package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.DailyFishingForecast
import com.example.data.remote.WeatherConditions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatCatchDate(millis: Long): String {
  if (millis <= 0L) return "Just now"
  val sdf = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
  return sdf.format(Date(millis))
}

fun formatShortDate(millis: Long): String {
  if (millis <= 0L) return "Today"
  val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
  return sdf.format(Date(millis))
}

fun formatCoords(lat: Double?, lon: Double?): String {
  if (lat == null || lon == null) return "Coords not set"
  return String.format(Locale.US, "%.4f, %.4f", lat, lon)
}

fun launchMapDirections(
  context: Context,
  latitude: Double?,
  longitude: Double?,
  label: String,
) {
  val encodedLabel = Uri.encode(label.ifBlank { "Fishing Spot" })
  val candidates =
    if (latitude != null && longitude != null) {
      val latLon = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
      listOf(
        Uri.parse("google.navigation:q=$latLon"),
        Uri.parse("geo:$latLon?q=$latLon($encodedLabel)"),
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latLon"),
      )
    } else {
      listOf(
        Uri.parse("geo:0,0?q=$encodedLabel"),
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encodedLabel"),
      )
    }

  for (uri in candidates) {
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (intent.resolveActivity(context.packageManager) != null) {
      try {
        context.startActivity(intent)
        return
      } catch (_: Exception) {
        // Try next candidate
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaterConditionPills(
  deepWater: Boolean,
  depthFt: Int? = null,
  hasSeaweed: Boolean,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val depthLabel =
      when {
        deepWater && depthFt != null && depthFt > 0 -> "Deep • ${depthFt} ft"
        deepWater -> "Deep Water"
        !deepWater && depthFt != null && depthFt > 0 -> "Shallow • ${depthFt} ft"
        else -> "Shallow Water"
      }
    InfoPill(
      icon = Icons.Rounded.Water,
      text = depthLabel,
      containerColor =
        if (deepWater) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
      contentColor =
        if (deepWater) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSecondaryContainer,
    )
    InfoPill(
      icon = Icons.Rounded.Grass,
      text = if (hasSeaweed) "Seaweed Bottom" else "Clean Bottom",
      containerColor =
        if (hasSeaweed) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
      contentColor =
        if (hasSeaweed) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RigDetailsBlock(
  rod: String,
  reel: String,
  line: String,
  lure: String,
  modifier: Modifier = Modifier,
) {
  val parts =
    listOfNotNull(
      lure.takeIf { it.isNotBlank() }?.let { "Lure: $it" },
      rod.takeIf { it.isNotBlank() }?.let { "Rod: $it" },
      reel.takeIf { it.isNotBlank() }?.let { "Reel: $it" },
      line.takeIf { it.isNotBlank() }?.let { "Line: $it" },
    )
  if (parts.isEmpty()) return
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Phishing,
        contentDescription = "Rig setup",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        parts.forEach { entry ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = entry,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun SquallAndTelemetryCard(
  weather: WeatherConditions,
  selectedDayOffset: Int = 0,
  onSelectDay: ((Int) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  var internalOffset by remember { mutableIntStateOf(0) }
  val activeOffset = if (onSelectDay != null) selectedDayOffset else internalOffset
  val selectDay: (Int) -> Unit = { idx ->
    if (onSelectDay != null) onSelectDay(idx) else internalOffset = idx
  }

  val forecasts = weather.dailyForecasts
  val selectedForecast: DailyFishingForecast? =
    forecasts.getOrNull(activeOffset.coerceIn(0, (forecasts.size - 1).coerceAtLeast(0)))
  val isFuturePlan = activeOffset > 0 && selectedForecast != null

  val activeCondition =
    if (isFuturePlan) selectedForecast!!.conditionLabel else weather.conditionLabel
  val activeWindSpeed =
    if (isFuturePlan) selectedForecast!!.windSpeedMph else weather.windSpeedMph
  val activeWindGusts =
    if (isFuturePlan) selectedForecast!!.windGustsMph else weather.windGustsMph
  val activeWindDir =
    if (isFuturePlan) selectedForecast!!.windDirection else weather.windDirection
  val activeBiteRating =
    if (isFuturePlan) selectedForecast!!.biteRating else weather.biteRating
  val activeBiteScore =
    if (isFuturePlan) selectedForecast!!.biteScore else weather.biteScore
  val activePressureInHg =
    if (isFuturePlan) selectedForecast!!.pressureInHg else weather.pressureInHg
  val activePressureTrend =
    if (isFuturePlan) selectedForecast!!.pressureTrend else weather.pressureTrend
  val activeFrontPhase =
    if (isFuturePlan) selectedForecast!!.frontPhase else weather.frontPhase
  val activeMoonIllum =
    if (isFuturePlan) selectedForecast!!.moonIlluminationPercent else weather.moonIlluminationPercent
  val activeMajorWindow =
    if (isFuturePlan) selectedForecast!!.majorBiteWindow else weather.majorBiteWindow
  val activeTide =
    if (isFuturePlan) selectedForecast!!.tideForecast else weather.tideForecast

  val hasHazard =
    activeWindSpeed >= 18.0 ||
      activeWindGusts >= 26.0 ||
      activeCondition.contains("Thunder", true) ||
      activeCondition.contains("Storm", true) ||
      activeCondition.contains("Heavy", true)

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (hasHazard) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Marine weather alert",
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              if (isFuturePlan) {
                "${selectedForecast!!.shortDayLabel}: $activeCondition • Gusts ${activeWindGusts.roundToInt()} mph $activeWindDir"
              } else {
                "Advisory: $activeCondition • Gusts ${activeWindGusts.roundToInt()} mph $activeWindDir"
              },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surface,
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
      tonalElevation = 1.dp,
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
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (isFuturePlan) {
                  "${weather.locationLabel} • ${selectedForecast!!.shortDayLabel}"
                } else {
                  weather.locationLabel
                },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (isFuturePlan) {
                  "${selectedForecast!!.dateLabel} • $activeCondition • ${selectedForecast.precipProbPercent}% rain"
                } else {
                  "$activeCondition • ${if (weather.isLive) "Live" else "Offline"} • $activeFrontPhase"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(8.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isFuturePlan) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50),
                modifier = Modifier.clickable { selectDay(0) },
              ) {
                Text(
                  text = "Today",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }
            Surface(
              color =
                when (activeBiteRating) {
                  "Prime" -> MaterialTheme.colorScheme.primaryContainer
                  "Caution", "Slow" -> MaterialTheme.colorScheme.errorContainer
                  else -> MaterialTheme.colorScheme.secondaryContainer
                },
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = "$activeBiteScore • $activeBiteRating",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color =
                  when (activeBiteRating) {
                    "Prime" -> MaterialTheme.colorScheme.onPrimaryContainer
                    "Caution", "Slow" -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                  },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }

        if (forecasts.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            forecasts.forEach { day ->
              val selected = day.dayOffset == activeOffset
              val dotColor =
                when (day.biteRating) {
                  "Prime" -> MaterialTheme.colorScheme.tertiary
                  "Caution", "Slow" -> MaterialTheme.colorScheme.error
                  else -> MaterialTheme.colorScheme.primary
                }
              Surface(
                color =
                  if (selected) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
                border =
                  if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                  else null,
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .clickable { selectDay(day.dayOffset) }
                    .testTag("planner_day_chip_${day.dayOffset}"),
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = if (day.dayOffset == 1) "Tmrw" else day.shortDayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color =
                      if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .size(6.dp)
                          .clip(CircleShape)
                          .background(dotColor)
                    )
                    Text(
                      text = "${day.highTempF.roundToInt()}°",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color =
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            icon = Icons.Rounded.Thermostat,
            label = if (isFuturePlan) "High/Low • Water" else "Air • Water",
            value =
              if (isFuturePlan) {
                "${selectedForecast!!.highTempF.roundToInt()}°/${selectedForecast.lowTempF.roundToInt()}° • ~${selectedForecast.estimatedWaterTempF.roundToInt()}°"
              } else {
                "${weather.airTempF.roundToInt()}° / ${weather.estimatedWaterTempF.roundToInt()}°F"
              },
            modifier = Modifier.weight(1f),
          )
          TelemetryTile(
            icon = Icons.Rounded.Speed,
            label = "Barometer",
            value = "$activePressureInHg • $activePressureTrend",
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            icon = Icons.Rounded.Air,
            label = if (isFuturePlan) "Peak Wind" else "Wind",
            value = "${activeWindSpeed.roundToInt()} mph $activeWindDir",
            modifier = Modifier.weight(1f),
          )
          TelemetryTile(
            icon = Icons.Rounded.NightlightRound,
            label = "Peak • Moon $activeMoonIllum%",
            value = "$activeMajorWindow • Hi ${activeTide.nextHighLabel.substringBefore(" (")}",
            modifier = Modifier.weight(1f),
          )
        }

        if (selectedForecast != null) {
          Row(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.TipsAndUpdates,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = selectedForecast.planningTip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryTile(
  icon: ImageVector,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Column {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = value,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun InfoPill(
  icon: ImageVector,
  text: String,
  containerColor: Color,
  contentColor: Color,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(50),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

/**
 * Unified, streamlined screen header used across primary tabs for consistent typography,
 * alignment, and breathing room without oversized banners.
 */
@Composable
fun AnglerScreenHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (trailing != null) {
      Spacer(Modifier.width(8.dp))
      trailing()
    }
  }
}

/**
 * Compact 1-row live marine/weather telemetry strip that expands on demand instead of
 * pushing primary content below the fold.
 */
@Composable
fun CompactConditionsStrip(
  weather: WeatherConditions,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasHazard =
    weather.windSpeedMph >= 18.0 ||
      weather.windGustsMph >= 26.0 ||
      weather.conditionLabel.contains("Thunder", true) ||
      weather.conditionLabel.contains("Storm", true)
  Surface(
    color =
      if (hasHazard) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
      else MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(16.dp),
    border =
      BorderStroke(
        0.5.dp,
        if (hasHazard) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
      ),
    tonalElevation = 1.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable { onToggleExpand() },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = if (hasHazard) Icons.Rounded.WarningAmber else Icons.Rounded.WbSunny,
        contentDescription = null,
        tint =
          if (hasHazard) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            "${weather.airTempF.roundToInt()}°F • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection} • ${weather.tideForecast.stage.substringBefore(" ")}",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color =
            if (hasHazard) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${weather.locationLabel} • ${weather.pressureTrend} • Tap for 10-day forecast",
          style = MaterialTheme.typography.labelSmall,
          color =
            if (hasHazard) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Surface(
        color =
          when (weather.biteRating) {
            "Prime" -> MaterialTheme.colorScheme.primaryContainer
            "Caution", "Slow" -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
          },
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "Bite ${weather.biteScore}",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color =
            when (weather.biteRating) {
              "Prime" -> MaterialTheme.colorScheme.onPrimaryContainer
              "Caution", "Slow" -> MaterialTheme.colorScheme.onErrorContainer
              else -> MaterialTheme.colorScheme.onSecondaryContainer
            },
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
      Icon(
        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = if (expanded) "Collapse forecast" else "Expand forecast",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
