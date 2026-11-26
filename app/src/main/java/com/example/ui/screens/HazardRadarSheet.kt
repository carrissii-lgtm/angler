package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WeatherConditions
import com.example.ui.HazardAlertSettings
import com.example.ui.MapFocusTarget
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LaunchBearingInfo(
  val distanceMiles: Double,
  val bearingDegrees: Int,
  val cardinal: String,
)

fun computeBearingToLaunch(
  currentLat: Double,
  currentLon: Double,
  launchLat: Double,
  launchLon: Double,
): LaunchBearingInfo {
  val earthRadiusMiles = 3958.8
  val dLat = Math.toRadians(launchLat - currentLat)
  val dLon = Math.toRadians(launchLon - currentLon)
  val lat1 = Math.toRadians(currentLat)
  val lat2 = Math.toRadians(launchLat)

  val a = sin(dLat / 2) * sin(dLat / 2) +
    cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
  val c = 2 * atan2(sqrt(a), sqrt(1 - a))
  val distanceMiles = earthRadiusMiles * c

  val y = sin(dLon) * cos(lat2)
  val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
  val brng = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).roundToInt()

  val cardinals = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
  val idx = (((brng + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)
  return LaunchBearingInfo(distanceMiles, brng, cardinals[idx])
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HazardRadarSheet(
  weather: WeatherConditions,
  selectedChart: WaterBodyChart,
  mapFocusTarget: MapFocusTarget,
  gpsCoords: Pair<Double, Double>?,
  hazardSettings: HazardAlertSettings,
  radarOverlayEnabled: Boolean,
  onToggleRadarOverlay: () -> Unit,
  onUpdateThresholds: (lightningMiles: Int, gustKnots: Int) -> Unit,
  onMarkLaunchPoint: (label: String, lat: Double, lon: Double) -> Unit,
  onClearLaunchPoint: () -> Unit,
  onDismiss: () -> Unit,
) {
  val windKt = (weather.windSpeedMph * 0.868976).roundToInt()
  val gustKt = (weather.windGustsMph * 0.868976).roundToInt()
  val hasThunderForecast =
    weather.conditionLabel.contains("Thunder", true) ||
      weather.conditionLabel.contains("Storm", true) ||
      weather.conditionLabel.contains("Squall", true)
  val hasRainForecast =
    weather.conditionLabel.contains("Rain", true) ||
      weather.conditionLabel.contains("Shower", true) ||
      weather.conditionLabel.contains("Downpour", true)
  val gustTriggered = weather.isLive && gustKt >= hazardSettings.windGustThresholdKt
  val stormTriggered = weather.isLive && hasThunderForecast
  val alertActive = gustTriggered || stormTriggered

  val activeLat = gpsCoords?.first
  val activeLon = gpsCoords?.second
  val defaultRamp = selectedChart.boatRamps.firstOrNull()
  val targetRampLat =
    hazardSettings.launchLat
      ?: defaultRamp?.let { selectedChart.centerLat + (0.5 - it.relY) * 0.02 }
  val targetRampLon =
    hazardSettings.launchLon
      ?: defaultRamp?.let { selectedChart.centerLon + (it.relX - 0.5) * 0.02 }
  val targetRampLabel = hazardSettings.launchLabel ?: defaultRamp?.name

  val launchBearing =
    if (activeLat != null && activeLon != null && targetRampLat != null && targetRampLon != null) {
      computeBearingToLaunch(
        currentLat = activeLat,
        currentLon = activeLon,
        launchLat = targetRampLat,
        launchLon = targetRampLon,
      )
    } else {
      null
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("hazard_radar_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Thunderstorm,
            contentDescription = null,
            tint = if (alertActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = "Storm Watch & Return Bearing",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Forecast wind/storm watch & GPS return bearing (True North)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = "Close hazard radar")
        }
      }

      // Live Hazard Status Card
      Surface(
        color =
          if (alertActive) MaterialTheme.colorScheme.errorContainer
          else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val fg =
            if (alertActive) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onPrimaryContainer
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
                imageVector = if (alertActive) Icons.Rounded.WarningAmber else Icons.Rounded.Air,
                contentDescription = null,
                tint = fg,
              )
              Text(
                text =
                  when {
                    !weather.isLive -> "Cached / Offline Forecast"
                    alertActive -> "Small-Craft Weather Watch"
                    else -> "No Forecast Alerts"
                  },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
              )
            }
            FilterChip(
              selected = radarOverlayEnabled,
              onClick = onToggleRadarOverlay,
              label = { Text(if (radarOverlayEnabled) "Overlay On" else "Overlay Off") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          Text(
            text =
              "${if (weather.isLive) "Forecast Wind" else "Cached Wind"}: $windKt kt (${weather.windSpeedMph.roundToInt()} mph) ${weather.windDirection} • Gusts $gustKt kt • ${weather.conditionLabel}",
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
          )
          Text(
            text =
              when {
                !weather.isLive ->
                  "Live weather data unavailable offline. Monitor local sky and marine radio."
                stormTriggered ->
                  "Thunderstorms are in the forecast for this area. Use caution and check NOAA/NWS radar."
                hasRainForecast ->
                  "Rain showers in the forecast for this area • Monitor local conditions."
                gustTriggered ->
                  "Forecast wind gusts ($gustKt kt) exceed your ${hazardSettings.windGustThresholdKt} kt small-craft limit."
                else ->
                  "No thunderstorms or gusts above your threshold in the current forecast."
              },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
          )
        }
      }

      // Perimeter Threshold Controls (Lightning 5–30 mi, Wind Gust 10–35 kt)
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Hazard Alert Perimeters",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Lightning Radius", style = MaterialTheme.typography.bodyMedium)
            Text(
              "${hazardSettings.lightningPerimeterMiles} mi",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(
            value = hazardSettings.lightningPerimeterMiles.toFloat(),
            onValueChange = {
              onUpdateThresholds(it.roundToInt(), hazardSettings.windGustThresholdKt)
            },
            valueRange = 5f..30f,
            steps = 4,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Wind Gust Alert", style = MaterialTheme.typography.bodyMedium)
            Text(
              "${hazardSettings.windGustThresholdKt} kt",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(
            value = hazardSettings.windGustThresholdKt.toFloat(),
            onValueChange = {
              onUpdateThresholds(hazardSettings.lightningPerimeterMiles, it.roundToInt())
            },
            valueRange = 10f..35f,
            steps = 4,
          )
        }
      }

      // Live Magnetic Return Compass to Public Boat Ramp / Launch
      Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Explore,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Text(
              text = "Live Magnetic Return Compass",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }

          if (launchBearing != null && targetRampLabel != null) {
            val degStr = launchBearing.bearingDegrees.toString().padStart(3, '0')
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = targetRampLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                  Text(
                    text = "🧭 RAMP: $degStr° ${launchBearing.cardinal} • ${String.format("%.2f", launchBearing.distanceMiles)} MI",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                if (hazardSettings.launchLat != null) {
                  TextButton(onClick = onClearLaunchPoint, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Reset")
                  }
                }
              }
            }
          }

          Button(
            onClick = {
              val lat = gpsCoords?.first ?: mapFocusTarget.latitude
              val lon = gpsCoords?.second ?: mapFocusTarget.longitude
              val label = if (gpsCoords != null) "GPS Launch Point" else mapFocusTarget.label
              onMarkLaunchPoint(label, lat, lon)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mark_gps_launch_btn"),
          ) {
            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (gpsCoords != null) "Mark Current GPS as Launch" else "Mark Map Center as Launch")
          }

          if (selectedChart.boatRamps.isNotEmpty()) {
            Text(
              text = "Public Boat Ramps on ${selectedChart.name}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              selectedChart.boatRamps.forEach { ramp ->
                val rLat = selectedChart.centerLat + (0.5 - ramp.relY) * 0.02
                val rLon = selectedChart.centerLon + (ramp.relX - 0.5) * 0.02
                OutlinedButton(
                  onClick = { onMarkLaunchPoint(ramp.name, rLat, rLon) },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text(ramp.name)
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(18.dp))
    }
  }
}
