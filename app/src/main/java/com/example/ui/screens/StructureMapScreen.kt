package com.example.ui.screens

import com.example.BuildConfig

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.billing.ProFeature
import com.example.data.local.ImportedSonarContourTrack
import com.example.data.remote.BoatRampAccess
import com.example.data.remote.frontBiteHud
import com.example.data.remote.mapHeaderWeatherLine
import com.example.data.remote.BuiltInStructure
import com.example.data.remote.CatchRecord
import com.example.data.remote.CommunityCatchPost
import com.example.data.local.LastGoodSpotCache
import com.example.data.remote.OfflineCharts
import com.example.data.remote.QuietWaterIntel
import com.example.data.remote.SonarConnectionStatus
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaypointPin
import com.example.ui.AnglerViewModel
import com.example.ui.CatchDraftPreFill
import com.example.ui.UiState
import com.example.ui.components.PredictiveTextField
import com.example.ui.components.WaterConditionPills
import com.example.ui.components.formatCatchDate
import com.example.ui.components.formatCoords
import com.example.ui.components.launchMapDirections
import com.example.ui.theme.DepthAbyss
import com.example.ui.theme.DepthDeep
import com.example.ui.theme.DepthMid
import com.example.ui.theme.DepthShallow
import com.example.ui.theme.ShorePine
import com.example.ui.theme.ShoreSand
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DepthPalette(val label: String) {
  OCEANIC("Oceanic"),
  THERMAL("Thermal"),
  SONAR("Sonar HD"),
}

private sealed interface MapSelection {
  data class BuiltIn(val structure: BuiltInStructure) : MapSelection

  data class BoatRamp(val ramp: BoatRampAccess) : MapSelection

  data class QuietWater(val intel: QuietWaterIntel) : MapSelection

  data class UserWaypoint(val pin: WaypointPin) : MapSelection

  data class PersonalCatch(val catchRecord: CatchRecord) : MapSelection

  data class CommunityReport(val post: CommunityCatchPost) : MapSelection
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StructureMapScreen(
  viewModel: AnglerViewModel,
  onNavigateToLogCatch: (CatchDraftPreFill) -> Unit,
) {
  val context = LocalContext.current
  val selectedChart by viewModel.selectedChart.collectAsStateWithLifecycle()
  val mapFocusTarget by viewModel.mapFocusTarget.collectAsStateWithLifecycle()
  val isSearchingMap by viewModel.isSearchingMap.collectAsStateWithLifecycle()
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val waterBodyIntelState by viewModel.waterBodyIntelState.collectAsStateWithLifecycle()
  val selectedPlanDayIndex by viewModel.selectedPlanDayIndex.collectAsStateWithLifecycle()
  val hazardSettings by viewModel.hazardSettings.collectAsStateWithLifecycle()
  val waypointsState by viewModel.waypointsState.collectAsStateWithLifecycle()
  val catchesState by viewModel.catchesState.collectAsStateWithLifecycle()
  val communityState by viewModel.communityState.collectAsStateWithLifecycle()
  val isLocationPrivate by viewModel.isLocationPrivate.collectAsStateWithLifecycle()
  val sonarState by viewModel.sonarState.collectAsStateWithLifecycle()
  val analytics by viewModel.analytics.collectAsStateWithLifecycle()
  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val offlineTripPacks by viewModel.offlineTripPacks.collectAsStateWithLifecycle()
  val tripPackProgress by viewModel.tripPackProgress.collectAsStateWithLifecycle()
  val pendingFishScans by viewModel.pendingFishScans.collectAsStateWithLifecycle()
  val pendingCloudSyncCount by viewModel.pendingCloudSyncCount.collectAsStateWithLifecycle()
  val vaultLockState by viewModel.vaultLockState.collectAsStateWithLifecycle()
  val importedContourTracks by viewModel.importedContourTracks.collectAsStateWithLifecycle()

  val allUserWaypoints = (waypointsState as? UiState.Success)?.data.orEmpty()
  val allUserCatches = (catchesState as? UiState.Success)?.data.orEmpty()
  val allCommunityPosts = (communityState as? UiState.Success)?.data.orEmpty()

  val userWaypoints =
    remember(allUserWaypoints, selectedChart.id) {
      val forChart = allUserWaypoints.filter { it.mapChartId == selectedChart.id }
      if (forChart.isNotEmpty()) forChart else allUserWaypoints
    }
  val userCatches = allUserCatches.filter { it.mapChartId == selectedChart.id }
  val communityPosts = allCommunityPosts.filter { it.mapChartId == selectedChart.id }

  // Default to real-world satellite map when online for hyper-local awareness, with offline vector fallback
  var mapMode by remember {
    mutableStateOf(if (isOnline) MapViewMode.HYBRID else MapViewMode.STRUCTURE)
  }
  var selectedNearbyWater by remember { mutableStateOf<com.example.data.remote.NearbyWaterBody?>(null) }
  var showSearchBar by remember { mutableStateOf(false) }
  var searchPlaceText by remember { mutableStateOf("") }
  var pannedCenter by remember { mutableStateOf<Pair<Double, Double>?>(null) }
  var zoom by remember { mutableFloatStateOf(1f) }
  var panOffset by remember { mutableStateOf(Offset.Zero) }
  var palette by remember { mutableStateOf(DepthPalette.OCEANIC) }
  var realMapZoomCmd by remember { mutableStateOf(0 to 0) }

  var showContours by remember { mutableStateOf(true) }
  var showPropertyBoundaries by remember { mutableStateOf(true) }
  var showWaypoints by remember { mutableStateOf(true) }
  var showBoatRamps by remember { mutableStateOf(true) }
  var showQuietWater by remember { mutableStateOf(true) }
  var showStormRadar by remember { mutableStateOf(false) }
  var showMyCatches by remember { mutableStateOf(true) }
  var showCommunity by remember { mutableStateOf(true) }
  var showRegulations by remember { mutableStateOf(false) }
  var dismissedRegAlertKey by remember { mutableStateOf<String?>(null) }
  var showHazardSheet by remember { mutableStateOf(false) }
  var showWaterBodyIntel by remember { mutableStateOf(false) }
  var showSonarSheet by remember { mutableStateOf(false) }
  var showOfflinePacksSheet by remember { mutableStateOf(false) }
  var showWeatherDashboard by remember { mutableStateOf(false) }
  var showVaultLockSheet by remember { mutableStateOf(false) }
  var showLayersSheet by remember { mutableStateOf(false) }
  var showHazardSlidersInLayers by remember { mutableStateOf(false) }
  var showTidePanel by remember { mutableStateOf(false) }
  var tideStepIndex by remember { mutableIntStateOf(0) }

  var isPlacingWaypoint by remember { mutableStateOf(false) }
  var isMeasuringDistance by remember { mutableStateOf(false) }
  var rulerPoints by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
  var pendingPlacementRel by remember { mutableStateOf<Pair<Float, Float>?>(null) }
  var pendingPlacementCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
  var showAddWaypointDialog by remember { mutableStateOf(false) }
  var activeSelection by remember { mutableStateOf<MapSelection?>(null) }

  val tideSteps =
    remember(selectedChart.id, selectedPlanDayIndex) {
      viewModel.computeTideCurrentTimeline(selectedChart, selectedPlanDayIndex)
    }
  LaunchedEffect(selectedPlanDayIndex, tideSteps.size) {
    tideStepIndex = tideStepIndex.coerceIn(0, (tideSteps.size - 1).coerceAtLeast(0))
  }

  val gpxImportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.importGpxWaypoints(context, uri)
      }
    }

  val mapGpsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      if (
        results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      ) {
        viewModel.focusMapOnGps(context)
      }
    }

  val realMapPins =
    remember(
      selectedChart.id,
      waterBodyIntelState,
      allUserWaypoints,
      allUserCatches,
      allCommunityPosts,
      showWaypoints,
      showBoatRamps,
      showQuietWater,
      showMyCatches,
      showCommunity,
      showPropertyBoundaries,
    ) {
      buildList {
        val dynamicIntel = (waterBodyIntelState as? UiState.Success)?.data
        if (dynamicIntel != null && !dynamicIntel.isPresetOffline && dynamicIntel.nearbyWaters.isNotEmpty()) {
          dynamicIntel.nearbyWaters.forEachIndexed { idx, water ->
            val kind = water.accessKind.lowercase()
            val showAccess = showPropertyBoundaries && kind in setOf("public", "private")
            val badgeText = LastGoodSpotCache.typeBadge(water.waterCategory)
            val accessTick =
              when {
                showAccess && kind == "public" -> "PUB"
                showAccess && kind == "private" -> "PVT"
                else -> null
              }
            val pinColor = LastGoodSpotCache.pinColorArgb(water.waterCategory, water.accessKind, showAccess)
            val accessBit = water.accessNote.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
            val speciesPreview = water.keySpecies.take(3).joinToString(", ")
            val snippet =
              buildString {
                append(water.waterCategory)
                if (water.distanceLabel.isNotBlank()) append(" • ${water.distanceLabel}")
                append(accessBit)
                if (speciesPreview.isNotBlank()) append(" • $speciesPreview")
              }
            add(
              RealMapPin(
                id = "nearby_${idx}_${water.name}",
                title = water.name,
                snippet = snippet,
                latitude = water.latitude,
                longitude = water.longitude,
                colorArgb = pinColor,
                badgeText = badgeText,
                labelUnderPin = water.name,
                accessTick = accessTick,
                onClick = { selectedNearbyWater = water },
              )
            )
          }
        }
        if (showWaypoints) {
          OfflineCharts.charts.forEach { chart ->
            chart.builtInStructures.forEach { st ->
              val stLat = chart.centerLat + (0.5 - st.relY) * 0.02
              val stLon = chart.centerLon + (st.relX - 0.5) * 0.02
              add(
                RealMapPin(
                  id = "st_${st.id}",
                  title = st.name,
                  snippet = "${st.structureType} • ${st.depthFt} ft",
                  latitude = stLat,
                  longitude = stLon,
                  colorArgb = AndroidColor.rgb(14, 77, 92),
                  onClick = { activeSelection = MapSelection.BuiltIn(st) },
                )
              )
            }
          }
          allUserWaypoints.forEach { wp ->
            val pinColor =
              when (wp.waypointKind) {
                "FISHED" -> AndroidColor.rgb(46, 111, 94)
                "WANT_TO_FISH" -> AndroidColor.rgb(217, 107, 39)
                else -> AndroidColor.rgb(14, 77, 92)
              }
            add(
              RealMapPin(
                id = "wp_${wp.id}",
                title = wp.name,
                snippet = "${wp.structureType} • ${wp.depthFt} ft",
                latitude = wp.latitude,
                longitude = wp.longitude,
                colorArgb = pinColor,
                onClick = { activeSelection = MapSelection.UserWaypoint(wp) },
              )
            )
          }
        }
        if (showBoatRamps) {
          OfflineCharts.charts.forEach { chart ->
            chart.boatRamps.forEach { ramp ->
              val rLat = chart.centerLat + (0.5 - ramp.relY) * 0.02
              val rLon = chart.centerLon + (ramp.relX - 0.5) * 0.02
              add(
                RealMapPin(
                  id = "ramp_${ramp.id}",
                  title = ramp.name,
                  snippet = ramp.accessType,
                  latitude = rLat,
                  longitude = rLon,
                  colorArgb = AndroidColor.rgb(0, 137, 123),
                  badgeText = "R",
                  onClick = { activeSelection = MapSelection.BoatRamp(ramp) },
                )
              )
            }
          }
        }
        if (showQuietWater) {
          OfflineCharts.charts.forEach { chart ->
            chart.quietWaterIntel.forEach { intel ->
              val qLat = chart.centerLat + (0.5 - intel.relY) * 0.02
              val qLon = chart.centerLon + (intel.relX - 0.5) * 0.02
              val qColor =
                when (intel.intelType) {
                  "STOCKING" -> AndroidColor.rgb(2, 136, 209)
                  "BIO_SURVEY" -> AndroidColor.rgb(67, 160, 71)
                  else -> AndroidColor.rgb(141, 110, 99)
                }
              add(
                RealMapPin(
                  id = "qw_${intel.id}",
                  title = intel.title,
                  snippet = intel.speciesOrTarget,
                  latitude = qLat,
                  longitude = qLon,
                  colorArgb = qColor,
                  onClick = { activeSelection = MapSelection.QuietWater(intel) },
                )
              )
            }
          }
        }
        if (showMyCatches) {
          allUserCatches.forEach { c ->
            val lat = c.latitude
            val lon = c.longitude
            if (lat != null && lon != null) {
              add(
                RealMapPin(
                  id = "catch_${c.id}",
                  title = "Catch: ${c.speciesName}",
                  snippet = c.locationName,
                  latitude = lat,
                  longitude = lon,
                  colorArgb = AndroidColor.rgb(229, 57, 53),
                  onClick = { activeSelection = MapSelection.PersonalCatch(c) },
                )
              )
            }
          }
        }
        if (showCommunity) {
          allCommunityPosts.forEach { post ->
            val lat = post.fuzzedLat
            val lon = post.fuzzedLon
            if (lat != null && lon != null) {
              add(
                RealMapPin(
                  id = "comm_${post.id}",
                  title = "${post.anglerName}: ${post.speciesName}",
                  snippet = post.regionLabel,
                  latitude = lat,
                  longitude = lon,
                  colorArgb = AndroidColor.rgb(126, 87, 194),
                  onClick = { activeSelection = MapSelection.CommunityReport(post) },
                )
              )
            }
          }
        }
      }
    }

  // Active Launch / Public Boat Ramp & Live Return Compass Coordinates
  val gpsNow = viewModel.resolveGpsCoordinates(context)
  val curLat = gpsNow?.first ?: mapFocusTarget.latitude
  val curLon = gpsNow?.second ?: mapFocusTarget.longitude
  val defaultRamp = selectedChart.boatRamps.firstOrNull()
  val targetRampLat =
    hazardSettings.launchLat
      ?: defaultRamp?.let { selectedChart.centerLat + (0.5 - it.relY) * 0.02 }
  val targetRampLon =
    hazardSettings.launchLon
      ?: defaultRamp?.let { selectedChart.centerLon + (it.relX - 0.5) * 0.02 }
  val activeRampRel: Pair<Float, Float>? =
    if (hazardSettings.launchLat != null && hazardSettings.launchLon != null) {
      val rx = (0.5 + (hazardSettings.launchLon!! - selectedChart.centerLon) / 0.02).toFloat()
      val ry = (0.5 - (hazardSettings.launchLat!! - selectedChart.centerLat) / 0.02).toFloat()
      rx.coerceIn(0.05f, 0.95f) to ry.coerceIn(0.05f, 0.95f)
    } else {
      defaultRamp?.let { it.relX to it.relY }
    }
  val returnBearing =
    if (targetRampLat != null && targetRampLon != null) {
      computeBearingToLaunch(
        currentLat = curLat,
        currentLon = curLon,
        launchLat = targetRampLat,
        launchLon = targetRampLon,
      )
    } else {
      null
    }

  Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (mapMode == MapViewMode.STRUCTURE) {
      // Offline Bathymetric Structure Chart Canvas
      Canvas(
        modifier =
          Modifier.fillMaxSize()
            .testTag("bathymetric_map_canvas")
            .pointerInput(Unit) {
              detectTransformGestures { _, pan, gestureZoom, _ ->
                val nextZoom = (zoom * gestureZoom).coerceIn(0.85f, 3.2f)
                zoom = nextZoom
                val maxPan = 420f * nextZoom
                panOffset =
                  Offset(
                    x = (panOffset.x + pan.x).coerceIn(-maxPan, maxPan),
                    y = (panOffset.y + pan.y).coerceIn(-maxPan, maxPan),
                  )
              }
            }
            .pointerInput(
              selectedChart.id,
              isPlacingWaypoint,
              userWaypoints,
              userCatches,
              communityPosts,
              zoom,
              panOffset,
            ) {
              detectTapGestures { tapOffset ->
                val relX =
                  ((tapOffset.x - panOffset.x - size.width * (1f - zoom) / 2f) /
                      (size.width * zoom))
                    .coerceIn(0.03f, 0.97f)
                val relY =
                  ((tapOffset.y - panOffset.y - size.height * (1f - zoom) / 2f) /
                      (size.height * zoom))
                    .coerceIn(0.05f, 0.95f)

                if (isPlacingWaypoint) {
                  pendingPlacementRel = relX to relY
                  pendingPlacementCoords = null
                  isPlacingWaypoint = false
                  showAddWaypointDialog = true
                  return@detectTapGestures
                }

                // Hit-test nearest marker within threshold
                val threshold = 0.065f / zoom.coerceAtLeast(1f)
                val candidates = mutableListOf<Pair<Float, MapSelection>>()

                if (showWaypoints) {
                  selectedChart.builtInStructures.forEach { st ->
                    candidates += hypot(st.relX - relX, st.relY - relY) to MapSelection.BuiltIn(st)
                  }
                  userWaypoints.forEach { wp ->
                    candidates +=
                      hypot(wp.relX.toFloat() - relX, wp.relY.toFloat() - relY) to
                        MapSelection.UserWaypoint(wp)
                  }
                }
                if (showBoatRamps) {
                  selectedChart.boatRamps.forEach { ramp ->
                    candidates += hypot(ramp.relX - relX, ramp.relY - relY) to MapSelection.BoatRamp(ramp)
                  }
                }
                if (showQuietWater) {
                  selectedChart.quietWaterIntel.forEach { intel ->
                    candidates += hypot(intel.relX - relX, intel.relY - relY) to MapSelection.QuietWater(intel)
                  }
                }
                if (showMyCatches) {
                  userCatches.forEach { c ->
                    candidates +=
                      hypot(c.relX.toFloat() - relX, c.relY.toFloat() - relY) to
                        MapSelection.PersonalCatch(c)
                  }
                }
                if (showCommunity) {
                  communityPosts.forEach { post ->
                    candidates +=
                      hypot(post.relX.toFloat() - relX, post.relY.toFloat() - relY) to
                        MapSelection.CommunityReport(post)
                  }
                }
                val nearest = candidates.minByOrNull { it.first }
                if (nearest != null && nearest.first <= threshold) {
                  activeSelection = nearest.second
                }
              }
            }
      ) {
        drawOfflineBathymetricChart(
          chart = selectedChart,
          palette = palette,
          zoom = zoom,
          pan = panOffset,
          showContours = showContours,
          showPropertyBoundaries = showPropertyBoundaries,
          showSanctuary = showRegulations,
          showStormRadar = showStormRadar,
          showWaypoints = showWaypoints,
          showBoatRamps = showBoatRamps,
          showQuietWater = showQuietWater,
          showMyCatches = showMyCatches,
          showCommunity = showCommunity,
          activeRampRel = activeRampRel,
          userWaypoints = userWaypoints,
          userCatches = userCatches,
          communityPosts = communityPosts,
          customContourTracks = importedContourTracks,
        )
      }
    } else {
      RealWorldMapView(
        mode = mapMode,
        focusTarget = mapFocusTarget,
        pins = realMapPins,
        isPlacingWaypoint = isPlacingWaypoint,
        isMeasuringDistance = isMeasuringDistance,
        rulerPoints = rulerPoints,
        showSanctuaryHalo = showRegulations,
        showPropertyBoundaries = showPropertyBoundaries,
        customContourTracks = importedContourTracks,
        returnBearingSegment =
          if (showBoatRamps && targetRampLat != null && targetRampLon != null) {
            (curLat to curLon) to (targetRampLat to targetRampLon)
          } else {
            null
          },
        zoomCommandTrigger = realMapZoomCmd,
        onMapTappedForWaypoint = { lat, lon ->
          if (isMeasuringDistance) {
            rulerPoints =
              if (rulerPoints.size >= 2) listOf(lat to lon) else rulerPoints + (lat to lon)
          } else {
            pendingPlacementRel = 0.5f to 0.5f
            pendingPlacementCoords = lat to lon
            isPlacingWaypoint = false
            showAddWaypointDialog = true
          }
        },
        onMapPanned = { lat, lon ->
          if (hypot(lat - mapFocusTarget.latitude, lon - mapFocusTarget.longitude) > 0.02) {
            pannedCenter = lat to lon
          } else {
            pannedCenter = null
          }
        },
        modifier = Modifier.fillMaxSize().testTag("real_world_map_view"),
      )
    }

    // Minimal Single Top Floating Pill (Zero extra stacked bars)
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
        shape = if (showSearchBar) RoundedCornerShape(20.dp) else RoundedCornerShape(50),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val activeDayPlan =
              weather.dailyForecasts.getOrNull(
                selectedPlanDayIndex.coerceIn(0, (weather.dailyForecasts.size - 1).coerceAtLeast(0))
              )
            Column(
              modifier =
                Modifier
                  .weight(1f)
                  .clickable { showWeatherDashboard = true }
                  .padding(vertical = 2.dp)
                  .testTag("map_header_forecast_toggle")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                if (isLocationPrivate) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Location privacy active",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                  )
                }
                if (!isOnline) {
                  Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(50),
                    onClick = { showOfflinePacksSheet = true },
                    modifier = Modifier.testTag("map_offline_status_pill"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = "Offline Field Mode",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(11.dp),
                      )
                      Text(
                        text = "Offline",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                      )
                    }
                  }
                }
                Text(
                  text = if (mapMode == MapViewMode.STRUCTURE) "${selectedChart.name} (Vector)" else mapFocusTarget.label,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text =
                  if (selectedPlanDayIndex > 0 && activeDayPlan != null) {
                    "${activeDayPlan.shortDayLabel} ${activeDayPlan.highTempF.roundToInt()}° • Bite ${activeDayPlan.biteScore} • Tide & Solunar"
                  } else {
                    val privacyTag = if (isLocationPrivate) " • Zero-Leak" else ""
                    "${weather.mapHeaderWeatherLine()}$privacyTag"
                  },
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (selectedPlanDayIndex > 0) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (vaultLockState.isPinConfigured) {
              IconButton(
                onClick = { viewModel.lockVaultNow() },
                modifier = Modifier.testTag("map_quick_lock_vault_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Lock,
                  contentDescription = "Lock Zero-Knowledge Vault now",
                  tint = MaterialTheme.colorScheme.tertiary,
                )
              }
            }
            IconButton(
              onClick = { showSearchBar = !showSearchBar },
              modifier = Modifier.testTag("map_toggle_search_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search lake or place",
                tint =
                  if (showSearchBar) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = { showLayersSheet = true },
              modifier = Modifier.testTag("map_layers_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Layers,
                contentDescription = "Map layers, styles, rules, and radar",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          if (showSearchBar) {
            val mapPlaceSuggestions =
              remember(allUserWaypoints, allUserCatches) {
                OfflineCharts.charts.map { it.name } +
                  allUserWaypoints.map { it.name } +
                  allUserCatches.map { it.locationName } +
                  listOf(
                    "Houston, Texas",
                    "Philadelphia, Pennsylvania",
                    "Lake Fork, Texas",
                    "Lake Okeechobee, Florida",
                    "Lake Tahoe, California",
                    "Chesapeake Bay, Maryland",
                  )
              }
            PredictiveTextField(
              value = searchPlaceText,
              onValueChange = { searchPlaceText = it },
              suggestions = mapPlaceSuggestions,
              label = { Text("Search spot, lake, or river") },
              placeholder = { Text("e.g., Lake Conroe, Buffalo Bayou, Galveston Bay…") },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              extraTrailingIcon = {
                if (isSearchingMap) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else if (searchPlaceText.isNotBlank()) {
                  TextButton(
                    onClick = {
                      viewModel.searchAndFocusMapLocation(context, searchPlaceText)
                      showSearchBar = false
                    }
                  ) {
                    Text("Go")
                  }
                }
              },
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions =
                KeyboardActions(
                  onSearch = {
                    if (searchPlaceText.isNotBlank()) {
                      viewModel.searchAndFocusMapLocation(context, searchPlaceText)
                      showSearchBar = false
                    }
                  }
                ),
              showSuggestionsWhenEmptyAndFocused = true,
              onSuggestionSelected = { chosen ->
                viewModel.searchAndFocusMapLocation(context, chosen)
                showSearchBar = false
              },
              textFieldModifier = Modifier.testTag("map_search_input"),
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      // Crisp Front Bite HUD Strip: WHEN (Peak Bite Window) + HOW (Condition Bite Pace) at a glance
      if (!showSearchBar) {
        val biteHud = remember(weather, selectedPlanDayIndex) { weather.frontBiteHud(selectedPlanDayIndex) }
        val hudBadgeColor =
          when (biteHud.biteRating) {
            "Prime" -> MaterialTheme.colorScheme.tertiary
            "Caution", "Slow" -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
          }
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
          tonalElevation = 2.dp,
          modifier =
            Modifier.fillMaxWidth()
              .clickable { showWeatherDashboard = true }
              .testTag("front_bite_hud_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              color = hudBadgeColor.copy(alpha = 0.16f),
              shape = RoundedCornerShape(10.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bolt,
                  contentDescription = null,
                  tint = hudBadgeColor,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "${biteHud.biteScore}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = hudBadgeColor,
                )
              }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Schedule,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = "Peak Window: ${biteHud.peakWindowTime}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = biteHud.bitePaceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
              onClick = {
                onNavigateToLogCatch(
                  CatchDraftPreFill(
                    locationName = mapFocusTarget.label,
                    latitude = curLat,
                    longitude = curLon,
                    mapChartId = selectedChart.id,
                  )
                )
              },
              modifier = Modifier.testTag("front_hud_quick_log_btn"),
            ) {
              Text(
                text = "+ Log",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }

      val targetPan = pannedCenter
      if (targetPan != null && mapMode != MapViewMode.STRUCTURE) {
        FilledTonalButton(
          onClick = {
            viewModel.loadIntelForCoordinates(context, targetPan.first, targetPan.second)
            pannedCenter = null
          },
          modifier = Modifier.align(Alignment.CenterHorizontally).testTag("search_this_area_btn"),
        ) {
          Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Search This Area", style = MaterialTheme.typography.labelMedium)
        }
      }

      if (isPlacingWaypoint) {
        Surface(
          color = MaterialTheme.colorScheme.secondary,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Tap anywhere on the map to drop a waypoint",
              color = MaterialTheme.colorScheme.onSecondary,
              style = MaterialTheme.typography.labelLarge,
            )
            TextButton(onClick = { isPlacingWaypoint = false }) {
              Text("Cancel", color = MaterialTheme.colorScheme.onSecondary)
            }
          }
        }
      }
    }

    // Compact Map Utility Rail (GPS, Zoom + / -)
    Column(
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 2.dp,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          IconButton(
            onClick = {
              val fineOk =
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                  PackageManager.PERMISSION_GRANTED
              val coarseOk =
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                  PackageManager.PERMISSION_GRANTED
              if (fineOk || coarseOk) {
                viewModel.focusMapOnGps(context)
              } else {
                mapGpsLauncher.launch(
                  arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                  )
                )
              }
            },
            modifier = Modifier.testTag("map_center_gps_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MyLocation,
              contentDescription = "Center map on my GPS",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          HorizontalDivider(
            modifier = Modifier.size(width = 22.dp, height = 0.5.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
          )
          IconButton(
            onClick = {
              if (mapMode == MapViewMode.STRUCTURE) {
                zoom = (zoom + 0.35f).coerceAtMost(3.2f)
              } else {
                realMapZoomCmd = 1 to (realMapZoomCmd.second + 1)
              }
            }
          ) {
            Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
          }
          IconButton(
            onClick = {
              if (mapMode == MapViewMode.STRUCTURE) {
                zoom = (zoom - 0.35f).coerceAtLeast(0.85f)
              } else {
                realMapZoomCmd = -1 to (realMapZoomCmd.second + 1)
              }
            }
          ) {
            Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
          }
          HorizontalDivider(
            modifier = Modifier.size(width = 22.dp, height = 0.5.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
          )
          IconButton(
            onClick = {
              if (isMeasuringDistance) {
                isMeasuringDistance = false
                rulerPoints = emptyList()
              } else {
                isPlacingWaypoint = false
                isMeasuringDistance = true
              }
            },
            modifier = Modifier.testTag("map_ruler_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Straighten,
              contentDescription = "Measure distance on map",
              tint =
                if (isMeasuringDistance) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // Distance Ruler + Live GPS Coordinate HUD (visible when ruler active)
    if (isMeasuringDistance) {
      val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
      val activePt = rulerPoints.lastOrNull() ?: (curLat to curLon)
      val coordText = String.format("%.5f, %.5f", activePt.first, activePt.second)
      val distLabel =
        if (rulerPoints.size == 2) {
          val (a, b) = rulerPoints[0] to rulerPoints[1]
          val r = 6371000.0
          val dLat = Math.toRadians(b.first - a.first)
          val dLon = Math.toRadians(b.second - a.second)
          val h =
            kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
              kotlin.math.cos(Math.toRadians(a.first)) *
                kotlin.math.cos(Math.toRadians(b.first)) *
                kotlin.math.sin(dLon / 2) *
                kotlin.math.sin(dLon / 2)
          val meters = 2 * r * kotlin.math.atan2(kotlin.math.sqrt(h), kotlin.math.sqrt(1 - h))
          val feet = meters * 3.28084
          val miles = meters / 1609.344
          if (miles >= 0.25) String.format("%.2f mi (%.0f yd)", miles, feet / 3.0)
          else String.format("%.0f ft (%.0f yd)", feet, feet / 3.0)
        } else if (rulerPoints.size == 1) {
          "Tap 2nd point on water to measure"
        } else {
          "Tap 2 points on map to measure distance"
        }

      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        tonalElevation = 4.dp,
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 96.dp)
            .fillMaxWidth()
            .testTag("map_ruler_hud"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = distLabel,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "GPS: $coordText",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              clipboard.setText(androidx.compose.ui.text.AnnotatedString(coordText))
              Toast.makeText(context, "Copied GPS: $coordText", Toast.LENGTH_SHORT).show()
            }
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = "Copy GPS coordinates",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          androidx.compose.material3.TextButton(
            onClick = {
              isMeasuringDistance = false
              rulerPoints = emptyList()
            }
          ) {
            Text("Done")
          }
        }
      }
    }

    // Sleek Bottom Action Dock + Live Ramp Return HUD Pill + Doppler Alert + 10-Day Tide Drawer
    val gustKt = (weather.windGustsMph * 0.868976).roundToInt()
    val hasStormCell =
      weather.conditionLabel.contains("Thunder", true) ||
        weather.conditionLabel.contains("Storm", true) ||
        weather.conditionLabel.contains("Squall", true) ||
        weather.conditionLabel.contains("Rain", true)
    val estimatedStrikeDistanceMi =
      when {
        weather.conditionLabel.contains("Thunder", true) || weather.conditionLabel.contains("Storm", true) -> 6
        weather.conditionLabel.contains("Rain", true) || weather.conditionLabel.contains("Shower", true) -> 19
        else -> null
      }
    val gustTriggered = gustKt >= hazardSettings.windGustThresholdKt
    val lightningTriggered =
      estimatedStrikeDistanceMi != null &&
        estimatedStrikeDistanceMi <= hazardSettings.lightningPerimeterMiles
    val dopplerHazardActive = gustTriggered || lightningTriggered

    Column(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (dopplerHazardActive || (showStormRadar && hasStormCell)) {
        val alertBannerText =
          when {
            lightningTriggered ->
              "Squall & Lightning Alert: Strike ~$estimatedStrikeDistanceMi mi out (≤ ${hazardSettings.lightningPerimeterMiles} mi perimeter)"
            gustTriggered ->
              "Small-Craft Gust Alert: Gusts $gustKt kt ≥ ${hazardSettings.windGustThresholdKt} kt threshold"
            else ->
              "Doppler Squall Cell ~$estimatedStrikeDistanceMi mi • Gusts $gustKt kt (Alert ${hazardSettings.windGustThresholdKt} kt)"
          }
        Surface(
          color =
            if (dopplerHazardActive) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.tertiaryContainer,
          shape = RoundedCornerShape(14.dp),
          border =
            BorderStroke(
              0.5.dp,
              if (dopplerHazardActive) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                viewModel.requireProFeature(ProFeature.HAZARD_RADAR_ALERTS) { showHazardSheet = true }
              }
              .testTag("doppler_radar_alert_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector =
                if (dopplerHazardActive) Icons.Rounded.WarningAmber else Icons.Rounded.Thunderstorm,
              contentDescription = "Doppler hazard alert",
              tint =
                if (dopplerHazardActive) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = alertBannerText,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color =
                if (dopplerHazardActive) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "Radar",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              color =
                if (dopplerHazardActive) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }

      // Automated GPS-Triggered Seasonal Closure Alert (surfaces automatically only on active closures to keep map clean)
      val activeIntel = (waterBodyIntelState as? UiState.Success)?.data
      val activeIntelRegs = activeIntel?.regulations
      val activeRegKey = "${mapFocusTarget.label}_${selectedChart.id}"
      val activeAgency =
        activeIntelRegs?.agency?.takeIf { it.isNotBlank() }
          ?: selectedChart.regulations.regionAgency
      val activeRules =
        activeIntelRegs?.speciesRules.orEmpty().ifEmpty { selectedChart.speciesRules }
      val closedRules = activeRules.filter { !it.seasonOpen }
      val bagSlotSummary =
        activeRules.firstOrNull { it.seasonOpen }?.let { "${it.speciesName}: ${it.ruleSummary}" }
          ?: activeIntelRegs?.seasonStatus?.takeIf { it.isNotBlank() }
          ?: selectedChart.regulations.slotLimitNote
      if (dismissedRegAlertKey != activeRegKey && closedRules.isNotEmpty()) {
        val alertHeadline =
          "Closure Alert ($activeAgency): ${closedRules.joinToString { it.speciesName }} C&R / Closed • $bagSlotSummary"
        Surface(
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
          modifier =
            Modifier.fillMaxWidth()
              .clickable { showRegulations = true }
              .testTag("gps_regulation_alert_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Gavel,
              contentDescription = "GPS State Regulation Alert",
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = alertHeadline,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onErrorContainer,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { dismissedRegAlertKey = activeRegKey },
              modifier = Modifier.size(28.dp).testTag("dismiss_gps_reg_alert_btn"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss regulation alert",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }

      // Streamlined Contextual Quick Pills (3 core pills + live-only telemetry)
      Row(
        modifier = Modifier.align(Alignment.Start).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val spotIntelLabel =
          when (val st = waterBodyIntelState) {
            is UiState.Loading -> "Spot Intel…"
            is UiState.Error -> "Spot Intel"
            is UiState.Success -> {
              val waterCount = st.data.nearbyWaters.size
              if (waterCount == 0) "Spot Intel"
              else "Spot Intel • $waterCount ${if (waterCount == 1) "water" else "waters"}"
            }
          }
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
          shape = RoundedCornerShape(50),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
          tonalElevation = 2.dp,
          modifier =
            Modifier.heightIn(min = 42.dp)
              .clickable { showWeatherDashboard = true }
              .testTag("map_weather_solunar_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.WbSunny,
              contentDescription = "Open Weather, Tide and Solunar Dashboard",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = "Bite ${weather.biteScore} • Tide",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
          shape = RoundedCornerShape(50),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
          tonalElevation = 2.dp,
          modifier =
            Modifier.heightIn(min = 42.dp)
              .clickable {
                viewModel.requireProFeature(ProFeature.SPOT_INTEL_AND_STOCKING) {
                  showWaterBodyIntel = true
                }
              }
              .testTag("map_spot_intel_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            if (waterBodyIntelState is UiState.Loading) {
              CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Phishing,
                contentDescription = "Water body species, bite times and stocking reports",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(15.dp),
              )
            }
            Text(
              text = spotIntelLabel,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }

        Surface(
          color =
            if (mapMode == MapViewMode.STRUCTURE) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.95f)
            else MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
          shape = RoundedCornerShape(50),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
          tonalElevation = 2.dp,
          modifier =
            Modifier.heightIn(min = 42.dp)
              .clickable {
                mapMode =
                  if (mapMode == MapViewMode.STRUCTURE) MapViewMode.HYBRID
                  else MapViewMode.STRUCTURE
              }
              .testTag("map_offline_vector_toggle_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Map,
              contentDescription = "Toggle Offline Vector Map",
              tint =
                if (mapMode == MapViewMode.STRUCTURE) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text =
                when (mapMode) {
                  MapViewMode.STRUCTURE -> "Vector"
                  MapViewMode.HYBRID -> "Hybrid"
                  MapViewMode.SATELLITE -> "Satellite"
                  MapViewMode.MARINE_CHART -> "Marine"
                  MapViewMode.TOPOGRAPHICAL -> "Topo"
                  MapViewMode.CONTOUR -> "Contour"
                },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color =
                if (mapMode == MapViewMode.STRUCTURE) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        if (sonarState.status == SonarConnectionStatus.CONNECTED) {
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.96f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
            tonalElevation = 2.dp,
            modifier =
              Modifier.heightIn(min = 42.dp)
                .clickable { showSonarSheet = true }
                .testTag("map_live_sonar_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Sensors,
                contentDescription = "Connected sonar telemetry",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(15.dp),
              )
              val depthLbl = sonarState.reading.depthFt?.let { String.format("%.1f ft", it) } ?: "Live"
              val tempLbl = sonarState.reading.waterTempF?.let { " • ${String.format("%.1f", it)}°F" }.orEmpty()
              Text(
                text = "Sonar $depthLbl$tempLbl",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
          }
        }

        if (returnBearing != null) {
          val brgPadded = returnBearing.bearingDegrees.toString().padStart(3, '0')
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
            tonalElevation = 2.dp,
            modifier =
              Modifier.heightIn(min = 42.dp)
                .clickable {
                  viewModel.requireProFeature(ProFeature.HAZARD_RADAR_ALERTS) { showHazardSheet = true }
                }
                .testTag("launch_compass_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Explore,
                contentDescription = "Return bearing to ramp",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text = "Ramp $brgPadded° ${returnBearing.cardinal} • ${String.format("%.1f", returnBearing.distanceMiles)} mi",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
      if (showTidePanel && tideSteps.isNotEmpty()) {
        val currentStep = tideSteps[tideStepIndex.coerceIn(0, tideSteps.lastIndex)]
        val plannedDay =
          weather.dailyForecasts.getOrNull(
            selectedPlanDayIndex.coerceIn(0, (weather.dailyForecasts.size - 1).coerceAtLeast(0))
          )
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
          tonalElevation = 4.dp,
          modifier = Modifier.fillMaxWidth().testTag("map_10day_planner_panel"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  if (plannedDay != null) {
                    "${plannedDay.shortDayLabel}, ${plannedDay.dateLabel} • ${currentStep.timeLabel}"
                  } else {
                    "Tide & Current • ${currentStep.timeLabel}"
                  },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { viewModel.selectPlanDay((selectedPlanDayIndex - 1).coerceAtLeast(0)) },
                  enabled = selectedPlanDayIndex > 0,
                  modifier = Modifier.size(36.dp).testTag("map_plan_prev_day"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous day",
                  )
                }
                IconButton(
                  onClick = {
                    val maxDay = (weather.dailyForecasts.lastIndex).coerceAtLeast(9)
                    viewModel.selectPlanDay((selectedPlanDayIndex + 1).coerceAtMost(maxDay))
                  },
                  enabled = selectedPlanDayIndex < (weather.dailyForecasts.lastIndex).coerceAtLeast(9),
                  modifier = Modifier.size(36.dp).testTag("map_plan_next_day"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next day",
                  )
                }
                IconButton(
                  onClick = { showTidePanel = false },
                  modifier = Modifier.size(36.dp),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "Close tide & trip planner")
                }
              }
            }

            if (weather.dailyForecasts.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                weather.dailyForecasts.forEach { day ->
                  val selected = day.dayOffset == selectedPlanDayIndex
                  val dotColor =
                    when (day.biteRating) {
                      "Prime" -> MaterialTheme.colorScheme.tertiary
                      "Caution", "Slow" -> MaterialTheme.colorScheme.error
                      else -> MaterialTheme.colorScheme.primary
                    }
                  Surface(
                    color =
                      if (selected) MaterialTheme.colorScheme.primaryContainer
                      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    border =
                      if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier =
                      Modifier
                        .heightIn(min = 42.dp)
                        .clickable { viewModel.selectPlanDay(day.dayOffset) }
                        .testTag("map_plan_day_${day.dayOffset}"),
                  ) {
                    Column(
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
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
                          modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor)
                        )
                        Text(
                          text = "${day.highTempF.roundToInt()}°",
                          style = MaterialTheme.typography.labelSmall,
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

            val tideSign = if (currentStep.tideHeightFt >= 0) "+" else ""
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                  Text(
                    text = "Tide Height",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = "$tideSign${currentStep.tideHeightFt} ft",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                  Text(
                    text = currentStep.flowDirection,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${currentStep.currentKnots} kt",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                  Text(
                    text = "USGS Flow",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = "${currentStep.riverDischargeCfs} CFS",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
            }
            val windShiftSign = if (currentStep.windShiftFt >= 0) "+" else ""
            Text(
              text =
                "${currentStep.biteOutlook} • Wind Surge $windShiftSign${currentStep.windShiftFt} ft${plannedDay?.let { " • Peak ${it.majorBiteWindow}" } ?: ""}",
              style = MaterialTheme.typography.labelSmall,
              color =
                if (currentStep.isSlackWindow) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Slider(
              value = tideStepIndex.toFloat(),
              onValueChange = { tideStepIndex = it.roundToInt().coerceIn(0, tideSteps.lastIndex) },
              valueRange = 0f..tideSteps.lastIndex.toFloat(),
              steps = (tideSteps.size - 2).coerceAtLeast(0),
            )
          }
        }
      }

      // Unified Floating Action Capsule Dock
      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilledTonalButton(
            onClick = {
              viewModel.quickOneTapLogCatch(
                context = context,
                useChartCenter = mapMode == MapViewMode.STRUCTURE,
              )
            },
            shape = RoundedCornerShape(22.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
              ),
            modifier = Modifier.heightIn(min = 48.dp).testTag("map_one_tap_catch_button"),
          ) {
            Icon(Icons.Rounded.Bolt, contentDescription = "1-Tap Catch auto-tagged", modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(3.dp))
            Text("1-Tap", fontWeight = FontWeight.Bold, maxLines = 1)
          }
          Button(
            onClick = {
              val gpsCoords = viewModel.resolveGpsCoordinates(context)
              onNavigateToLogCatch(
                CatchDraftPreFill(
                  locationName =
                    if (mapMode == MapViewMode.STRUCTURE) selectedChart.name
                    else mapFocusTarget.label,
                  latitude = gpsCoords?.first ?: mapFocusTarget.latitude,
                  longitude = gpsCoords?.second ?: mapFocusTarget.longitude,
                  mapChartId = selectedChart.id,
                )
              )
            },
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("map_quick_log_catch_button"),
          ) {
            Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Log Catch", fontWeight = FontWeight.SemiBold, maxLines = 1)
          }
          FilledTonalButton(
            onClick = { isPlacingWaypoint = true },
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("map_drop_pin_button"),
          ) {
            Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text("Pin", fontWeight = FontWeight.SemiBold, maxLines = 1)
          }
        }
      }
    }

    // Streamlined Map Style, Tools Grid & Layers Sheet
    if (showLayersSheet) {
      ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 20.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Map & Tools",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Surface(
              onClick = {
                showLayersSheet = false
                viewModel.openProPaywall()
              },
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
              modifier = Modifier.testTag("map_pro_paywall_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  Icons.Rounded.WorkspacePremium,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = "Pro",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }

          // Quick Tools 3-Column Icon Grid (replaces 11-chip horizontal scroll)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MapToolGridTile(
                icon = Icons.Rounded.WbSunny,
                label = "Weather & Tide",
                highlighted = showWeatherDashboard,
                modifier = Modifier.weight(1f).testTag("map_weather_dashboard_button"),
                onClick = {
                  showLayersSheet = false
                  showWeatherDashboard = true
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.Sensors,
                label = if (sonarState.status == SonarConnectionStatus.CONNECTED) "Sonar Live" else "Sonar & Plotter",
                highlighted = sonarState.status == SonarConnectionStatus.CONNECTED,
                modifier = Modifier.weight(1f).testTag("map_sonar_connect_button"),
                onClick = {
                  showLayersSheet = false
                  showSonarSheet = true
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.Gavel,
                label = "Rules & Ruler",
                highlighted = showRegulations,
                modifier = Modifier.weight(1f).testTag("map_regulations_button"),
                onClick = {
                  showRegulations = true
                  showLayersSheet = false
                },
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MapToolGridTile(
                icon = Icons.Rounded.Phishing,
                label = "Spot Intel",
                highlighted = showWaterBodyIntel,
                modifier = Modifier.weight(1f).testTag("map_waterbody_intel_button"),
                onClick = {
                  showLayersSheet = false
                  viewModel.requireProFeature(ProFeature.SPOT_INTEL_AND_STOCKING) {
                    showWaterBodyIntel = true
                  }
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.CloudDownload,
                label = if (offlineTripPacks.isNotEmpty()) "Recon Maps (${offlineTripPacks.size})" else "Recon Maps",
                highlighted = offlineTripPacks.isNotEmpty() || tripPackProgress.isDownloading,
                modifier = Modifier.weight(1f).testTag("map_offline_trip_packs_btn"),
                onClick = {
                  showLayersSheet = false
                  showOfflinePacksSheet = true
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.Thunderstorm,
                label = "Storm & Ramp",
                highlighted = showHazardSheet,
                modifier = Modifier.weight(1f).testTag("map_hazard_radar_button"),
                onClick = {
                  showLayersSheet = false
                  viewModel.requireProFeature(ProFeature.HAZARD_RADAR_ALERTS) { showHazardSheet = true }
                },
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MapToolGridTile(
                icon = Icons.Rounded.FileUpload,
                label = "Import GPX",
                highlighted = false,
                modifier = Modifier.weight(1f).testTag("map_import_gpx_btn"),
                onClick = {
                  showLayersSheet = false
                  gpxImportLauncher.launch(arrayOf("*/*"))
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.IosShare,
                label = "Export GPX",
                highlighted = false,
                modifier = Modifier.weight(1f).testTag("map_export_gpx_btn"),
                onClick = {
                  showLayersSheet = false
                  val uri = viewModel.exportWaypointsToGpx(context)
                  if (uri != null) {
                    val shareIntent =
                      Intent(Intent.ACTION_SEND).apply {
                        type = "application/gpx+xml"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Blackout Pins Export (.gpx)")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                    context.startActivity(Intent.createChooser(shareIntent, "Export Blackout Pins (.gpx)"))
                  }
                },
              )
              MapToolGridTile(
                icon = Icons.Rounded.Waves,
                label = "Tide Scrubber",
                highlighted = showTidePanel,
                modifier = Modifier.weight(1f).testTag("map_tide_button"),
                onClick = {
                  showLayersSheet = false
                  showTidePanel = !showTidePanel
                },
              )
            }
          }

          // Unified Privacy & Vault Mode Card
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("map_location_privacy_card"),
          ) {
            Column {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Vault Mode",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Column {
                    Text(
                      text = "Vault Mode (Local Storage)",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text =
                        if (isLocationPrivate) "Blackout Pins stay 100% local • Zero spot burning"
                        else "Tap to enable Vault Mode & keep coordinates strictly local",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Switch(
                  checked = isLocationPrivate,
                  onCheckedChange = { viewModel.setLocationPrivate(it) },
                  modifier = Modifier.testTag("map_location_privacy_switch"),
                )
              }
              HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
              )
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      showLayersSheet = false
                      showVaultLockSheet = true
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("map_zk_vault_lock_card"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Zero-Knowledge Vault Lock",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Column {
                    Text(
                      text = "Vault PIN & Biometric Lock",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text =
                        if (vaultLockState.isPinConfigured) "Armed on-device"
                        else "Lock secret spots behind device PIN",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Text(
                  text = if (vaultLockState.isPinConfigured) "Manage" else "Set PIN",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }

          // Map Style Section
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Map Style",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              MapViewMode.entries.forEach { modeOption ->
                val shortLabel =
                  when (modeOption) {
                    MapViewMode.SATELLITE -> "Satellite"
                    MapViewMode.HYBRID -> "Hybrid (roads & labels)"
                    MapViewMode.MARINE_CHART -> "Marine / NOAA"
                    MapViewMode.TOPOGRAPHICAL -> "Topo"
                    MapViewMode.CONTOUR -> "Contour"
                    MapViewMode.STRUCTURE -> "Offline Vector"
                  }
                FilterChip(
                  selected = mapMode == modeOption,
                  onClick = { mapMode = modeOption },
                  label = { Text(shortLabel) },
                  modifier = Modifier.heightIn(min = 42.dp).testTag("map_mode_${modeOption.name.lowercase()}"),
                )
              }
            }
          }

          // Visible Overlays Section (clean wrapped FlowRow)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Overlays & Pins",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(
                selected = showContours,
                onClick = { showContours = !showContours },
                label = {
                  Text(
                    if (importedContourTracks.isNotEmpty())
                      "Contours + ${importedContourTracks.size} HD"
                    else "Contours"
                  )
                },
              )
              FilterChip(
                selected = showPropertyBoundaries,
                onClick = { showPropertyBoundaries = !showPropertyBoundaries },
                label = { Text("Public / Private") },
                modifier = Modifier.testTag("layer_public_private_boundaries"),
              )
              FilterChip(
                selected = showBoatRamps,
                onClick = { showBoatRamps = !showBoatRamps },
                label = { Text("Ramps (${selectedChart.boatRamps.size})") },
              )
              FilterChip(
                selected = showQuietWater,
                onClick = { showQuietWater = !showQuietWater },
                label = { Text("Quiet Water") },
              )
              FilterChip(
                selected = showStormRadar,
                onClick = { showStormRadar = !showStormRadar },
                label = { Text("Storm Radar") },
              )
              FilterChip(
                selected = showWaypoints,
                onClick = { showWaypoints = !showWaypoints },
                label = { Text("Blackout Pins (${userWaypoints.size + selectedChart.builtInStructures.size})") },
              )
              FilterChip(
                selected = showMyCatches,
                onClick = { showMyCatches = !showMyCatches },
                label = { Text("My Catches (${userCatches.size})") },
              )
              FilterChip(
                selected = showCommunity,
                onClick = { showCommunity = !showCommunity },
                label = { Text("Community (${communityPosts.size})") },
              )
              FilterChip(
                selected = false,
                onClick = {
                  showLayersSheet = false
                  pendingPlacementRel = 0.5f to 0.5f
                  pendingPlacementCoords = mapFocusTarget.latitude to mapFocusTarget.longitude
                  showAddWaypointDialog = true
                },
                leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Drop Blackout Pin") },
                modifier = Modifier.testTag("map_exact_coords_button"),
              )
            }
          }

          // Preset Waters & Depth Shading
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Preset Waters",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OfflineCharts.charts.forEach { chart ->
                FilterChip(
                  selected = chart.id == selectedChart.id,
                  onClick = {
                    viewModel.selectChart(chart)
                    zoom = 1f
                    panOffset = Offset.Zero
                  },
                  label = { Text(chart.name) },
                )
              }
            }
            if (mapMode == MapViewMode.STRUCTURE) {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                DepthPalette.entries.forEach { p ->
                  FilterChip(
                    selected = palette == p,
                    onClick = { palette = p },
                    label = { Text(p.label) },
                  )
                }
              }
            }
          }

          // Collapsible Squall & Hazard Perimeters
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("layers_hazard_perimeters_card"),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { showHazardSlidersInLayers = !showHazardSlidersInLayers },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Hazard Alert Perimeters",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "Lightning ${hazardSettings.lightningPerimeterMiles} mi • Wind Gusts ${hazardSettings.windGustThresholdKt} kt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector =
                    if (showHazardSlidersInLayers) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                  contentDescription = "Toggle hazard alert sliders",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              AnimatedVisibility(visible = showHazardSlidersInLayers) {
                Column(
                  modifier = Modifier.padding(top = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text("Lightning Radius", style = MaterialTheme.typography.bodySmall)
                    Text(
                      "${hazardSettings.lightningPerimeterMiles} mi",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Slider(
                    value = hazardSettings.lightningPerimeterMiles.toFloat(),
                    onValueChange = {
                      viewModel.updateHazardThresholds(it.roundToInt(), hazardSettings.windGustThresholdKt)
                    },
                    valueRange = 5f..30f,
                    steps = 4,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text("Wind Gust Alert", style = MaterialTheme.typography.bodySmall)
                    Text(
                      "${hazardSettings.windGustThresholdKt} kt",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Slider(
                    value = hazardSettings.windGustThresholdKt.toFloat(),
                    onValueChange = {
                      viewModel.updateHazardThresholds(hazardSettings.lightningPerimeterMiles, it.roundToInt())
                    },
                    valueRange = 10f..35f,
                    steps = 4,
                  )
                }
              }
            }
          }

          // Compact Wrapped Legend
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Legend",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              LegendDot(Color(0xFF0E4D5C), "Structure")
              LegendDot(Color(0xFF00C853), "Public Shore")
              LegendDot(Color(0xFFE53935), "Private Land")
              LegendDot(Color(0xFFFFD600), "Sonar HD")
              LegendDot(Color(0xFF00897B), "Boat Ramp")
              LegendDot(Color(0xFF0288D1), "Stocking")
              LegendDot(Color(0xFF2E6F5E), "Fished")
              LegendDot(Color(0xFFD96B27), "Target")
              LegendDot(Color(0xFF7E57C2), "Community")
            }
          }
          Text(
            text = "Angler Command v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("map_build_version_label"),
          )
          Text(
            text = "Map tiles © Esri, Maxar, Earthstar Geographics. Hybrid roads & labels © Esri.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(16.dp))
        }
      }
    }

    // Add Waypoint / Exact Location Dialog
    if (showAddWaypointDialog) {
      val rel = pendingPlacementRel ?: (0.5f to 0.5f)
      AddWaypointDialog(
        chart = selectedChart,
        initialRelX = rel.first,
        initialRelY = rel.second,
        initialLat = pendingPlacementCoords?.first,
        initialLon = pendingPlacementCoords?.second,
        onResolveGps = { viewModel.resolveGpsCoordinates(context) },
        onDismiss = {
          showAddWaypointDialog = false
          pendingPlacementCoords = null
        },
        onSave = { pin ->
          viewModel.saveWaypoint(pin) {
            showAddWaypointDialog = false
            pendingPlacementCoords = null
          }
        },
      )
    }

    // Selected Marker Inspector Bottom Sheet
    val selection = activeSelection
    if (selection != null) {
      ModalBottomSheet(onDismissRequest = { activeSelection = null }) {
        when (selection) {
          is MapSelection.BuiltIn -> {
            val st = selection.structure
            val stLat = selectedChart.centerLat + (0.5 - st.relY) * 0.02
            val stLon = selectedChart.centerLon + (st.relX - 0.5) * 0.02
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(st.name, style = MaterialTheme.typography.headlineSmall)
              Text(
                "${st.structureType} • Bottom: ${st.bottomComposition}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              WaterConditionPills(
                deepWater = st.deepWater,
                depthFt = st.depthFt,
                hasSeaweed = st.hasSeaweed,
              )
              Text(st.notes, style = MaterialTheme.typography.bodyLarge)
              Text(
                "Recommended Lures: ${st.recommendedLures}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    launchMapDirections(context, stLat, stLon, "${st.name} (${selectedChart.name})")
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pin_directions_button"),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions")
                }
                Button(
                  onClick = {
                    activeSelection = null
                    onNavigateToLogCatch(
                      CatchDraftPreFill(
                        locationName = "${st.name} • ${selectedChart.name}",
                        latitude = stLat,
                        longitude = stLon,
                        mapChartId = selectedChart.id,
                        relX = st.relX.toDouble(),
                        relY = st.relY.toDouble(),
                        deepWater = st.deepWater,
                        depthFt = st.depthFt.toString(),
                        hasSeaweed = st.hasSeaweed,
                        structureType = st.structureType,
                        lure = st.recommendedLures.substringBefore(","),
                      )
                    )
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Log Catch")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }

          is MapSelection.UserWaypoint -> {
            val wp = selection.pin
            var revealExactCoords by remember(wp.id) { mutableStateOf(!isLocationPrivate) }
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(wp.name, style = MaterialTheme.typography.headlineSmall)
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = wp.waypointKind.replace('_', ' '),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
              val coordLabel =
                if (revealExactCoords) formatCoords(wp.latitude, wp.longitude)
                else "Blackout Pin Masked (Vault Mode — Tap to Reveal)"
              Text(
                "${wp.structureType} • ${wp.bottomComposition} • $coordLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                  Modifier.clickable { revealExactCoords = !revealExactCoords }
                    .testTag("waypoint_coords_reveal_toggle"),
              )
              WaterConditionPills(
                deepWater = wp.deepWater,
                depthFt = wp.depthFt.toInt(),
                hasSeaweed = wp.hasSeaweed,
              )
              if (wp.notes.isNotBlank()) {
                Text(wp.notes, style = MaterialTheme.typography.bodyLarge)
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val nextKind =
                  if (wp.waypointKind == "WANT_TO_FISH") "FISHED" else "WANT_TO_FISH"
                OutlinedButton(
                  onClick = {
                    viewModel.toggleWaypointKind(wp.id, nextKind)
                    activeSelection = null
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(
                    if (nextKind == "FISHED") Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.size(6.dp))
                  Text(if (nextKind == "FISHED") "Mark Fished" else "Want to Fish")
                }
                IconButton(
                  onClick = {
                    viewModel.deleteWaypoint(wp.id)
                    activeSelection = null
                  },
                ) {
                  Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete waypoint",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { launchMapDirections(context, wp.latitude, wp.longitude, wp.name) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("waypoint_directions_button"),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions")
                }
                Button(
                  onClick = {
                    activeSelection = null
                    onNavigateToLogCatch(
                      CatchDraftPreFill(
                        locationName = wp.name,
                        latitude = wp.latitude,
                        longitude = wp.longitude,
                        mapChartId = wp.mapChartId,
                        relX = wp.relX,
                        relY = wp.relY,
                        deepWater = wp.deepWater,
                        depthFt = wp.depthFt.toString(),
                        hasSeaweed = wp.hasSeaweed,
                        structureType = wp.structureType,
                      )
                    )
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Log Catch")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }

          is MapSelection.PersonalCatch -> {
            val c = selection.catchRecord
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Your Catch: ${c.speciesName}", style = MaterialTheme.typography.headlineSmall)
              Text(
                "${c.locationName} • ${formatCatchDate(c.caughtAtMillis)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              WaterConditionPills(
                deepWater = c.deepWater,
                depthFt = c.depthFt?.toInt(),
                hasSeaweed = c.hasSeaweed,
              )
              if (c.lure.isNotBlank()) {
                Text("Lure: ${c.lure}", style = MaterialTheme.typography.bodyLarge)
              }
              if (c.latitude != null && c.longitude != null) {
                OutlinedButton(
                  onClick = {
                    launchMapDirections(context, c.latitude, c.longitude, c.locationName)
                  },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions to Catch Spot")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }

          is MapSelection.BoatRamp -> {
            val ramp = selection.ramp
            val rLat = selectedChart.centerLat + (0.5 - ramp.relY) * 0.02
            val rLon = selectedChart.centerLon + (ramp.relX - 0.5) * 0.02
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(ramp.name, style = MaterialTheme.typography.headlineSmall)
              Text(
                text = ramp.accessType,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
              Text(text = ramp.notes, style = MaterialTheme.typography.bodyLarge)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    launchMapDirections(context, rLat, rLon, ramp.name)
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions")
                }
                Button(
                  onClick = {
                    viewModel.setLaunchPoint(ramp.name, rLat, rLon)
                    activeSelection = null
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Set Launch Compass")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }

          is MapSelection.QuietWater -> {
            val intel = selection.intel
            val qLat = selectedChart.centerLat + (0.5 - intel.relY) * 0.02
            val qLon = selectedChart.centerLon + (intel.relX - 0.5) * 0.02
            val intelLabel =
              when (intel.intelType) {
                "STOCKING" -> "Fisheries Stocking Schedule"
                "BIO_SURVEY" -> "Biologist Electrofishing / Survey"
                else -> "Installed Fish Habitat"
              }
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = intelLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Text(intel.title, style = MaterialTheme.typography.headlineSmall)
              Text(
                text = "${intel.speciesOrTarget} • ${intel.scheduleOrDate} • ~${intel.depthFt} ft",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(text = intel.summary, style = MaterialTheme.typography.bodyLarge)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { launchMapDirections(context, qLat, qLon, intel.title) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions")
                }
                Button(
                  onClick = {
                    activeSelection = null
                    onNavigateToLogCatch(
                      CatchDraftPreFill(
                        locationName = "${intel.title} • ${selectedChart.name}",
                        latitude = qLat,
                        longitude = qLon,
                        mapChartId = selectedChart.id,
                        relX = intel.relX.toDouble(),
                        relY = intel.relY.toDouble(),
                        depthFt = intel.depthFt.toString(),
                        deepWater = intel.depthFt >= 18,
                      )
                    )
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Log Catch")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }

          is MapSelection.CommunityReport -> {
            val p = selection.post
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                "Community Report: ${p.speciesName}",
                style = MaterialTheme.typography.headlineSmall,
              )
              Text(
                "By ${p.anglerName} • ${p.regionLabel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              WaterConditionPills(deepWater = p.deepWater, hasSeaweed = p.hasSeaweed)
              if (p.lure.isNotBlank()) {
                Text("Lure: ${p.lure}", style = MaterialTheme.typography.bodyLarge)
              }
              if (p.notes.isNotBlank()) {
                Text(p.notes, style = MaterialTheme.typography.bodyMedium)
              }
              if (p.fuzzedLat != null && p.fuzzedLon != null) {
                OutlinedButton(
                  onClick = {
                    launchMapDirections(context, p.fuzzedLat, p.fuzzedLon, p.regionLabel)
                  },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Directions to General Area")
                }
              }
              Spacer(Modifier.height(16.dp))
            }
          }
        }
      }
    }

    if (showRegulations) {
      RegulationsCheckerSheet(
        selectedChart = selectedChart,
        activeLocationIntel = (waterBodyIntelState as? UiState.Success)?.data,
        todayKeptBySpecies = analytics.todayKeptBySpecies,
        onDismiss = { showRegulations = false },
      )
    }

    if (showSonarSheet) {
      SonarEquipmentSheet(
        sonarState = sonarState,
        fusedContextInsight = viewModel.buildFusedSonarInsight(),
        importedContourTracks = importedContourTracks,
        onImportChartplotterFile = { uri, brand ->
          viewModel.importChartplotterFile(context, uri, brand)
        },
        onClearImportedContours = viewModel::clearImportedContours,
        onConnectWifi = viewModel::connectWifiSonar,
        onStartBleScan = viewModel::startBleSonarScan,
        onConnectBle = viewModel::connectBleSonar,
        onScanUsb = viewModel::scanUsbSonar,
        onConnectUsb = viewModel::connectUsbSonar,
        onDisconnect = viewModel::disconnectSonar,
        onUseSonarForCatchLog = { depthFt, waterTempF ->
          showSonarSheet = false
          val gpsCoords = viewModel.resolveGpsCoordinates(context)
          onNavigateToLogCatch(
            CatchDraftPreFill(
              locationName =
                if (mapMode == MapViewMode.STRUCTURE) selectedChart.name
                else mapFocusTarget.label,
              latitude = gpsCoords?.first ?: mapFocusTarget.latitude,
              longitude = gpsCoords?.second ?: mapFocusTarget.longitude,
              mapChartId = selectedChart.id,
              deepWater = (depthFt ?: 0.0) >= 18.0,
              depthFt = depthFt?.roundToInt()?.toString().orEmpty(),
            )
          )
        },
        onDismiss = { showSonarSheet = false },
      )
    }

    if (showHazardSheet) {
      HazardRadarSheet(
        weather = weather,
        selectedChart = selectedChart,
        mapFocusTarget = mapFocusTarget,
        gpsCoords = viewModel.resolveGpsCoordinates(context),
        hazardSettings = hazardSettings,
        radarOverlayEnabled = showStormRadar,
        onToggleRadarOverlay = { showStormRadar = !showStormRadar },
        onUpdateThresholds = viewModel::updateHazardThresholds,
        onMarkLaunchPoint = viewModel::setLaunchPoint,
        onClearLaunchPoint = viewModel::clearLaunchPoint,
        onDismiss = { showHazardSheet = false },
      )
    }

    selectedNearbyWater?.let { openedWater ->
      val liveWater =
        LastGoodSpotCache.enrichWaterFromLaterIntel(
          openedWater,
          (waterBodyIntelState as? UiState.Success)?.data,
        )
      ModalBottomSheet(onDismissRequest = { selectedNearbyWater = null }) {
        Column(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(liveWater.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Text(
            text =
              listOfNotNull(
                  liveWater.waterCategory.takeIf { it.isNotBlank() },
                  liveWater.distanceLabel.takeIf { it.isNotBlank() },
                )
                .joinToString(" • "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = LastGoodSpotCache.accessLabel(liveWater.accessKind),
            style = MaterialTheme.typography.bodyMedium,
          )
          if (liveWater.accessNote.isNotBlank() && liveWater.accessNote != LastGoodSpotCache.accessLabel(liveWater.accessKind)) {
            Text(liveWater.accessNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          if (liveWater.keySpecies.isNotEmpty() || liveWater.suggestedTackle.isNotBlank()) {
            if (liveWater.keySpecies.isNotEmpty()) {
              Text("Species: ${liveWater.keySpecies.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
            }
            if (liveWater.suggestedTackle.isNotBlank()) {
              Text("Tackle: ${liveWater.suggestedTackle}", style = MaterialTheme.typography.bodyMedium)
            }
          } else {
            Text(
              "Species and tackle notes will appear here once Spot Intel finishes (they never block this card).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { launchMapDirections(context, liveWater.latitude, liveWater.longitude, liveWater.name) },
              modifier = Modifier.weight(1f),
            ) { Text("Navigate") }
            Button(
              onClick = {
                val water = liveWater
                selectedNearbyWater = null
                onNavigateToLogCatch(
                  CatchDraftPreFill(
                    locationName = water.name,
                    latitude = water.latitude,
                    longitude = water.longitude,
                    mapChartId = selectedChart.id,
                    lure = water.suggestedTackle.substringBefore(",").trim(),
                    speciesName = water.keySpecies.firstOrNull().orEmpty(),
                    structureType = water.waterCategory,
                  )
                )
              },
              modifier = Modifier.weight(1f),
            ) { Text("Log catch here") }
          }
          Spacer(Modifier.height(12.dp))
        }
      }
    }

    if (showWaterBodyIntel) {
      val intelPlaceSuggestions =
        remember(allUserWaypoints, allUserCatches) {
          OfflineCharts.charts.map { it.name } +
            allUserWaypoints.map { it.name } +
            allUserCatches.map { it.locationName } +
            listOf(
              "Houston, Texas",
              "Philadelphia, Pennsylvania",
              "Chatfield Reservoir, Colorado",
              "South Platte River, Denver",
              "Lake Fork, Texas",
              "Lake Okeechobee, Florida",
              "Lake Tahoe, California",
              "Chesapeake Bay, Maryland",
            )
        }
      val isCurrentLocationPackSaved =
        offlineTripPacks.any {
          it.locationName.equals(mapFocusTarget.label, ignoreCase = true)
        }
      WaterBodyIntelSheet(
        intelState = waterBodyIntelState,
        weather = weather,
        selectedPlanDayIndex = selectedPlanDayIndex,
        isSearching = isSearchingMap,
        searchSuggestions = intelPlaceSuggestions,
        isOfflinePackSaved = isCurrentLocationPackSaved,
        isDownloadingPack = tripPackProgress.isDownloading,
        onSaveOfflineTripPack = {
          showWaterBodyIntel = false
          showOfflinePacksSheet = true
        },
        onSelectDay = viewModel::selectPlanDay,
        onSearchLocation = { query -> viewModel.searchAndFocusMapLocation(context, query) },
        onSelectNearbyWater = { water -> viewModel.focusNearbyWater(water) },
        onRefreshIntel = { viewModel.refreshActiveLocationIntel(forceRefresh = true) },
        onLogSpeciesCatch = { speciesName, topTechnique, locName, lat, lon ->
          showWaterBodyIntel = false
          onNavigateToLogCatch(
            CatchDraftPreFill(
              speciesName = speciesName,
              lure = topTechnique.substringBefore(",").trim(),
              locationName = locName,
              latitude = lat,
              longitude = lon,
              mapChartId = selectedChart.id,
            )
          )
        },
        onDismiss = { showWaterBodyIntel = false },
      )
    }

    if (showWeatherDashboard) {
      WeatherTideSolunarSheet(
        weather = weather,
        selectedDayIndex = selectedPlanDayIndex,
        isOnline = isOnline,
        sonarWaterTempF = sonarState.reading.waterTempF,
        onSelectDay = viewModel::selectPlanDay,
        onRefreshWeather = viewModel::refreshWeatherForActiveFocus,
        onDismiss = { showWeatherDashboard = false },
      )
    }

    if (showVaultLockSheet) {
      VaultLockSettingsSheet(
        lockState = vaultLockState,
        onConfigurePin = viewModel::configureVaultPin,
        onSetLockOnLaunch = viewModel::setVaultLockOnLaunch,
        onSetAllowDeviceCredential = viewModel::setVaultAllowDeviceCredential,
        onLockNow = viewModel::lockVaultNow,
        onDisableLock = viewModel::disableVaultLock,
        onDismiss = { showVaultLockSheet = false },
      )
    }

    if (showOfflinePacksSheet) {
      OfflineTripPackSheet(
        isOnline = isOnline,
        isLocationPrivate = isLocationPrivate,
        focusTarget = mapFocusTarget,
        savedPacks = offlineTripPacks,
        downloadProgress = tripPackProgress,
        pendingFishScans = pendingFishScans,
        pendingCloudSyncCount = pendingCloudSyncCount,
        tileCacheSizeMb = viewModel.getOfflineTileCacheSizeMb(),
        onDownloadPack = { label, lat, lon, radius, includeMarine ->
          viewModel.downloadOfflineTripPack(label, lat, lon, radius, includeMarine)
        },
        onCancelDownload = viewModel::cancelTripPackDownload,
        onLoadPackOffline = { pack ->
          viewModel.loadOfflineTripPack(pack)
          showOfflinePacksSheet = false
        },
        onDeletePack = viewModel::deleteOfflineTripPack,
        onSyncPendingScans = { viewModel.processPendingFishScans(context) },
        onClearTileCache = { viewModel.refreshOfflineMapCache(context) },
        onDismiss = { showOfflinePacksSheet = false },
      )
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
    Text(text = label, style = MaterialTheme.typography.labelSmall)
  }
}

@Composable
private fun AddWaypointDialog(
  chart: WaterBodyChart,
  initialRelX: Float,
  initialRelY: Float,
  initialLat: Double? = null,
  initialLon: Double? = null,
  onResolveGps: () -> Pair<Double, Double>?,
  onDismiss: () -> Unit,
  onSave: (WaypointPin) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var waypointKind by remember { mutableStateOf("WANT_TO_FISH") }
  var structureType by remember { mutableStateOf("Rocky Reef") }
  var bottomComp by remember { mutableStateOf("Rock & Gravel") }
  var depthText by remember { mutableStateOf("14") }
  var deepWater by remember { mutableStateOf(false) }
  var hasSeaweed by remember { mutableStateOf(false) }
  var latText by remember {
    mutableStateOf(
      String.format("%.5f", initialLat ?: (chart.centerLat + (0.5 - initialRelY) * 0.02))
    )
  }
  var lonText by remember {
    mutableStateOf(
      String.format("%.5f", initialLon ?: (chart.centerLon + (initialRelX - 0.5) * 0.02))
    )
  }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Blackout Pin") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PredictiveTextField(
          value = name,
          onValueChange = { name = it },
          suggestions =
            remember(chart.id) {
              chart.builtInStructures.map { it.name } +
                listOf(
                  "Main Point Drop-Off",
                  "Submerged Timber Pocket",
                  "Weed Edge Cut",
                  "Bridge Piling Eddy",
                  "Boat Ramp Creek Mouth",
                )
            },
          label = { Text("Blackout Pin Name") },
          showSuggestionsWhenEmptyAndFocused = true,
          textFieldModifier = Modifier.testTag("waypoint_name_input"),
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Blackout Pin Status", style = MaterialTheme.typography.labelMedium)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            "WANT_TO_FISH" to "Want to Fish",
            "FISHED" to "Fished",
            "STRUCTURE" to "Structure",
          ).forEach { (key, label) ->
            FilterChip(
              selected = waypointKind == key,
              onClick = { waypointKind = key },
              label = { Text(label) },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = latText,
            onValueChange = { latText = it },
            label = { Text("Latitude") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = lonText,
            onValueChange = { lonText = it },
            label = { Text("Longitude") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        TextButton(
          onClick = {
            onResolveGps()?.let { (lat, lon) ->
              latText = String.format("%.5f", lat)
              lonText = String.format("%.5f", lon)
            }
          }
        ) {
          Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.size(6.dp))
          Text("Use Device GPS Coordinates")
        }
        OutlinedTextField(
          value = depthText,
          onValueChange = { txt ->
            depthText = txt
            val d = txt.toIntOrNull() ?: 0
            deepWater = d >= 18
          },
          label = { Text("Depth (ft)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Deep Water?", style = MaterialTheme.typography.bodyLarge)
          Switch(checked = deepWater, onCheckedChange = { deepWater = it })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Seaweed on Ground?", style = MaterialTheme.typography.bodyLarge)
          Switch(checked = hasSeaweed, onCheckedChange = { hasSeaweed = it })
        }
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf("Rocky Reef", "Submerged Timber", "Weed Bed", "Drop-Off / Ledge", "Creek Channel")
            .forEach { st ->
              FilterChip(
                selected = structureType == st,
                onClick = {
                  structureType = st
                  bottomComp =
                    when (st) {
                      "Weed Bed" -> "Grass & Lily"
                      "Submerged Timber" -> "Timber & Brush"
                      else -> "Rock & Gravel"
                    }
                },
                label = { Text(st) },
              )
            }
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes (bottom, lures, fish marked)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val lat = latText.toDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: chart.centerLat
          val lon = lonText.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: chart.centerLon
          val depth = (depthText.toIntOrNull() ?: 12).coerceIn(0, 2000)
          onSave(
            WaypointPin(
              mapChartId = chart.id,
              name = name.ifBlank { "$structureType (${depth}ft)" },
              waypointKind = waypointKind,
              structureType = structureType,
              bottomComposition = bottomComp,
              depthFt = depth.toLong(),
              deepWater = deepWater,
              hasSeaweed = hasSeaweed,
              relX = initialRelX.toDouble(),
              relY = initialRelY.toDouble(),
              latitude = lat,
              longitude = lon,
              notes = notes,
            )
          )
        },
        modifier = Modifier.testTag("save_waypoint_button"),
      ) {
        Text("Save Waypoint")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

private fun DrawScope.drawOfflineBathymetricChart(
  chart: WaterBodyChart,
  palette: DepthPalette,
  zoom: Float,
  pan: Offset,
  showContours: Boolean,
  showPropertyBoundaries: Boolean,
  showSanctuary: Boolean,
  showStormRadar: Boolean,
  showWaypoints: Boolean,
  showBoatRamps: Boolean,
  showQuietWater: Boolean,
  showMyCatches: Boolean,
  showCommunity: Boolean,
  activeRampRel: Pair<Float, Float>?,
  userWaypoints: List<WaypointPin>,
  userCatches: List<CatchRecord>,
  communityPosts: List<CommunityCatchPost>,
  customContourTracks: List<ImportedSonarContourTrack> = emptyList(),
) {
  val (cShore, cShallow, cMid, cDeep, cAbyss) =
    when (palette) {
      DepthPalette.OCEANIC ->
        listOf(ShoreSand, DepthShallow, DepthMid, DepthDeep, DepthAbyss)
      DepthPalette.THERMAL ->
        listOf(
          Color(0xFFE7DFC8),
          Color(0xFF81D4FA),
          Color(0xFF4CAF50),
          Color(0xFFFFB300),
          Color(0xFFD84315),
        )
      DepthPalette.SONAR ->
        listOf(
          Color(0xFF263238),
          Color(0xFF00ACC1),
          Color(0xFF00838F),
          Color(0xFF004D60),
          Color(0xFF011F26),
        )
    }

  fun toScreen(rx: Float, ry: Float): Offset {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseX = rx * size.width
    val baseY = ry * size.height
    return Offset(
      x = cx + (baseX - cx) * zoom + pan.x,
      y = cy + (baseY - cy) * zoom + pan.y,
    )
  }

  // Background shoreline
  drawRect(color = cShore)

  // Pine shoreline bands
  drawRect(
    color = ShorePine.copy(alpha = 0.28f),
    topLeft = Offset.Zero,
    size = Size(size.width, size.height * 0.14f),
  )

  // Bathymetric basin ovals (outer shallow -> deep core)
  val waterBands =
    listOf(
      Triple(0.92f, 0.84f, cShallow),
      Triple(0.74f, 0.66f, cMid),
      Triple(0.52f, 0.45f, cDeep),
      Triple(0.28f, 0.24f, cAbyss),
    )

  waterBands.forEachIndexed { idx, (wRatio, hRatio, color) ->
    val w = size.width * wRatio * zoom
    val h = size.height * hRatio * zoom
    val center = toScreen(0.50f + (idx * 0.01f), 0.52f + (idx * 0.01f))
    drawOval(
      color = color,
      topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
      size = Size(w, h),
    )
    if (showContours) {
      drawOval(
        color = Color.White.copy(alpha = 0.35f),
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        style = Stroke(width = 2f),
      )
    }
  }

  // Creek channel / Drop-off dashed contour line
  if (showContours) {
    val channelPath =
      Path().apply {
        val p0 = toScreen(0.14f, 0.28f)
        val p1 = toScreen(0.38f, 0.48f)
        val p2 = toScreen(0.45f, 0.72f)
        val p3 = toScreen(0.84f, 0.78f)
        moveTo(p0.x, p0.y)
        quadraticTo(p1.x, p1.y, p2.x, p2.y)
        lineTo(p3.x, p3.y)
      }
    drawPath(
      path = channelPath,
      color = Color(0xFF90CAF9).copy(alpha = 0.65f),
      style =
        Stroke(
          width = 3.5f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
        ),
    )

    // Seaweed / Vegetation zones
    listOf(0.72f to 0.68f, 0.26f to 0.31f).forEach { (sx, sy) ->
      val center = toScreen(sx, sy)
      drawCircle(
        color = Color(0xFF4CAF50).copy(alpha = 0.30f),
        radius = 48f * zoom,
        center = center,
      )
      drawCircle(
        color = Color(0xFF81C784).copy(alpha = 0.75f),
        radius = 48f * zoom,
        center = center,
        style =
          Stroke(
            width = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
          ),
      )
    }
  }

  // Squall / Doppler Storm Perimeter Overlay
  if (showStormRadar) {
    val stormCenter = toScreen(0.66f, 0.26f)
    drawCircle(
      color = Color(0xFFFF5252).copy(alpha = 0.16f),
      radius = 120f * zoom,
      center = stormCenter,
    )
    drawCircle(
      color = Color(0xFFFFB300).copy(alpha = 0.65f),
      radius = 120f * zoom,
      center = stormCenter,
      style =
        Stroke(
          width = 3f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
        ),
    )
  }

  // Public vs. Private Shoreline Property Boundary Overlay
  if (showPropertyBoundaries) {
    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    // Public Access North/West Shoreline (Emerald)
    val pubStart = toScreen(0.08f, 0.17f)
    val pubMid = toScreen(0.32f, 0.13f)
    val pubEnd = toScreen(0.58f, 0.16f)
    val pubPath =
      Path().apply {
        moveTo(pubStart.x, pubStart.y)
        quadraticTo(pubMid.x, pubMid.y, pubEnd.x, pubEnd.y)
      }
    drawPath(
      path = pubPath,
      color = Color(0xFF00C853),
      style =
        Stroke(
          width = 6f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f),
        ),
    )
    labelPaint.color = AndroidColor.rgb(232, 245, 233)
    drawContext.canvas.nativeCanvas.drawText("PUBLIC ACCESS", pubMid.x, pubMid.y - 12f, labelPaint)

    // Private Property South/East Shoreline (Crimson)
    val pvtStart = toScreen(0.46f, 0.88f)
    val pvtMid = toScreen(0.74f, 0.85f)
    val pvtEnd = toScreen(0.92f, 0.72f)
    val pvtPath =
      Path().apply {
        moveTo(pvtStart.x, pvtStart.y)
        quadraticTo(pvtMid.x, pvtMid.y, pvtEnd.x, pvtEnd.y)
      }
    drawPath(
      path = pvtPath,
      color = Color(0xFFE53935),
      style =
        Stroke(
          width = 6f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
        ),
    )
    labelPaint.color = AndroidColor.rgb(255, 205, 210)
    drawContext.canvas.nativeCanvas.drawText("PRIVATE SHORE", pvtMid.x, pvtMid.y + 24f, labelPaint)
  }

  // Imported Custom Sonar Depth Contours (Garmin / Lowrance / Humminbird)
  if (showContours && customContourTracks.isNotEmpty()) {
    customContourTracks.forEach { track ->
      if (track.points.size >= 2) {
        val contourPath =
          Path().apply {
            track.points.forEachIndexed { idx, pt ->
              val scr = toScreen(pt.relX.toFloat(), pt.relY.toFloat())
              if (idx == 0) moveTo(scr.x, scr.y) else lineTo(scr.x, scr.y)
            }
          }
        drawPath(
          path = contourPath,
          color = Color(0xFFFFD600).copy(alpha = 0.90f),
          style = Stroke(width = 5f),
        )
        track.points.forEachIndexed { idx, pt ->
          if (idx % 6 == 0) {
            val scr = toScreen(pt.relX.toFloat(), pt.relY.toFloat())
            drawCircle(color = Color(0xFFFFAB00), radius = 6f, center = scr)
          }
        }
      }
    }
  }

  // Marine / Spawning Sanctuary Zone Overlay
  if (showSanctuary) {
    val zoneCenter = toScreen(0.78f, 0.30f)
    drawRect(
      color = Color(0xFFFFB300).copy(alpha = 0.22f),
      topLeft = Offset(zoneCenter.x - 75f * zoom, zoneCenter.y - 55f * zoom),
      size = Size(150f * zoom, 110f * zoom),
    )
    drawRect(
      color = Color(0xFFFF8F00),
      topLeft = Offset(zoneCenter.x - 75f * zoom, zoneCenter.y - 55f * zoom),
      size = Size(150f * zoom, 110f * zoom),
      style = Stroke(width = 3f),
    )
  }

  // Markers
  if (showWaypoints) {
    chart.builtInStructures.forEach { st ->
      val pt = toScreen(st.relX, st.relY)
      drawCircle(color = Color.White, radius = 14f, center = pt)
      drawCircle(color = Color(0xFF0E4D5C), radius = 10f, center = pt)
    }
    userWaypoints.forEach { wp ->
      val pt = toScreen(wp.relX.toFloat(), wp.relY.toFloat())
      val pinColor =
        when (wp.waypointKind) {
          "FISHED" -> Color(0xFF2E6F5E)
          "WANT_TO_FISH" -> Color(0xFFD96B27)
          else -> Color(0xFF0E4D5C)
        }
      drawCircle(color = Color.White, radius = 16f, center = pt)
      drawCircle(color = pinColor, radius = 12f, center = pt)
    }
  }

  // Dashed Return Compass Bearing Line from current position to active public boat ramp
  if (showBoatRamps && activeRampRel != null) {
    val userPt = toScreen(0.5f, 0.5f)
    val rampPt = toScreen(activeRampRel.first, activeRampRel.second)
    drawLine(
      color = Color(0xFF00E5FF),
      start = userPt,
      end = rampPt,
      strokeWidth = 4f,
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f),
    )
    drawCircle(color = Color.White, radius = 11f, center = userPt)
    drawCircle(color = Color(0xFF0288D1), radius = 7f, center = userPt)
  }

  if (showBoatRamps) {
    val rampLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val textYOffset = -(rampLabelPaint.descent() + rampLabelPaint.ascent()) / 2f
    chart.boatRamps.forEach { ramp ->
      val pt = toScreen(ramp.relX, ramp.relY)
      drawCircle(color = Color.White, radius = 20f, center = pt)
      drawCircle(color = Color(0xFF00897B), radius = 16f, center = pt)
      drawContext.canvas.nativeCanvas.drawText("R", pt.x, pt.y + textYOffset, rampLabelPaint)
    }
  }

  if (showQuietWater) {
    chart.quietWaterIntel.forEach { intel ->
      val pt = toScreen(intel.relX, intel.relY)
      val c =
        when (intel.intelType) {
          "STOCKING" -> Color(0xFF0288D1)
          "BIO_SURVEY" -> Color(0xFF43A047)
          else -> Color(0xFF8D6E63)
        }
      drawCircle(color = Color.White, radius = 14f, center = pt)
      drawCircle(color = c, radius = 10f, center = pt)
    }
  }

  if (showMyCatches) {
    userCatches.forEach { c ->
      val pt = toScreen(c.relX.toFloat(), c.relY.toFloat())
      drawCircle(color = Color.White, radius = 14f, center = pt)
      drawCircle(color = Color(0xFFE53935), radius = 10f, center = pt)
    }
  }

  if (showCommunity) {
    communityPosts.forEach { post ->
      val pt = toScreen(post.relX.toFloat(), post.relY.toFloat())
      drawCircle(color = Color.White, radius = 13f, center = pt)
      drawCircle(color = Color(0xFF7E57C2), radius = 9f, center = pt)
    }
  }
}

@Composable
private fun MapToolGridTile(
  icon: ImageVector,
  label: String,
  highlighted: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    color =
      if (highlighted) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    shape = RoundedCornerShape(14.dp),
    border =
      BorderStroke(
        0.5.dp,
        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
      ),
    modifier = modifier.heightIn(min = 66.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint =
          if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color =
          if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

