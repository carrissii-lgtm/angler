package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.ImportedSonarContourTrack
import com.example.ui.MapFocusTarget
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

enum class MapViewMode(val label: String) {
  SATELLITE("Satellite"),
  MARINE_CHART("Marine / NOAA"),
  TOPOGRAPHICAL("Topo"),
  CONTOUR("Contour"),
  STRUCTURE("Offline Vector"),
}

data class RealMapPin(
  val id: String,
  val title: String,
  val snippet: String,
  val latitude: Double,
  val longitude: Double,
  val colorArgb: Int,
  val badgeText: String? = null,
  val onClick: () -> Unit,
)

private fun arcGisTileSource(
  name: String,
  baseUrl: String,
  maxZoom: Int,
  extension: String = ".jpg",
): OnlineTileSourceBase =
  object : OnlineTileSourceBase(name, 0, maxZoom, 256, extension, arrayOf(baseUrl)) {
    override fun getTileURLString(pMapTileIndex: Long): String {
      val z = MapTileIndex.getZoom(pMapTileIndex)
      val x = MapTileIndex.getX(pMapTileIndex)
      val y = MapTileIndex.getY(pMapTileIndex)
      return "$baseUrl$z/$y/$x"
    }
  }

internal val EsriSatelliteSource: OnlineTileSourceBase by lazy {
  arcGisTileSource(
    name = "EsriWorldImagery",
    baseUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/",
    maxZoom = 18,
    extension = ".jpg",
  )
}

internal val OpenTopoMapSource: XYTileSource by lazy {
  XYTileSource(
    "OpenTopoMap",
    0,
    17,
    256,
    ".png",
    arrayOf(
      "https://a.tile.opentopomap.org/",
      "https://b.tile.opentopomap.org/",
      "https://c.tile.opentopomap.org/",
    ),
  )
}

internal val EsriOceanContourBaseSource: OnlineTileSourceBase by lazy {
  arcGisTileSource(
    name = "EsriWorldOceanBase",
    baseUrl =
      "https://server.arcgisonline.com/ArcGIS/rest/services/Ocean/World_Ocean_Base/MapServer/tile/",
    maxZoom = 16,
    extension = ".jpg",
  )
}

internal val OpenSeaMapContourOverlaySource: XYTileSource by lazy {
  XYTileSource(
    "OpenSeaMapSeamark",
    0,
    18,
    256,
    ".png",
    arrayOf("https://tiles.openseamap.org/seamark/"),
  )
}

internal val NoaaEncNauticalOverlaySource: XYTileSource by lazy {
  XYTileSource(
    "NoaaEncNautical",
    0,
    16,
    256,
    ".png",
    arrayOf("https://tileservice.charts.noaa.gov/tiles/50000_1/"),
  )
}

private const val DETACHED_MAP_TAG = "OSMDROID_DETACHED"

@Composable
fun RealWorldMapView(
  mode: MapViewMode,
  focusTarget: MapFocusTarget,
  pins: List<RealMapPin>,
  isPlacingWaypoint: Boolean,
  isMeasuringDistance: Boolean = false,
  rulerPoints: List<Pair<Double, Double>> = emptyList(),
  showSanctuaryHalo: Boolean,
  showPropertyBoundaries: Boolean = true,
  customContourTracks: List<ImportedSonarContourTrack> = emptyList(),
  returnBearingSegment: Pair<Pair<Double, Double>, Pair<Double, Double>>? = null,
  zoomCommandTrigger: Pair<Int, Int>, // (command: +1/-1/0, counter)
  onMapTappedForWaypoint: (lat: Double, lon: Double) -> Unit,
  onMapPanned: ((lat: Double, lon: Double) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val currentIsPlacing by rememberUpdatedState(isPlacingWaypoint)
  val currentIsMeasuring by rememberUpdatedState(isMeasuringDistance)
  val currentTapCallback by rememberUpdatedState(onMapTappedForWaypoint)
  val currentPanCallback by rememberUpdatedState(onMapPanned)

  remember(context) {
    val cfg = Configuration.getInstance()
    cfg.userAgentValue = context.packageName
    cfg.osmdroidBasePath = File(context.filesDir, "osmdroid").apply { mkdirs() }
    // Store offline map tiles in durable filesDir so Android never evicts downloaded Trip Packs
    cfg.osmdroidTileCache = File(context.filesDir, "osmdroid_tiles").apply { mkdirs() }
    true
  }

  var mapViewRef by remember { mutableStateOf<MapView?>(null) }
  var seamarkOverlayRef by remember { mutableStateOf<TilesOverlay?>(null) }
  var noaaEncOverlayRef by remember { mutableStateOf<TilesOverlay?>(null) }
  var myLocationOverlayRef by remember { mutableStateOf<MyLocationNewOverlay?>(null) }

  DisposableEffect(lifecycleOwner, mapViewRef) {
    val mapView = mapViewRef
    if (mapView == null) {
      onDispose {}
    } else {
      val observer =
        LifecycleEventObserver { _, event ->
          if (mapView.tag == DETACHED_MAP_TAG) return@LifecycleEventObserver
          when (event) {
            Lifecycle.Event.ON_RESUME -> mapView.onResume()
            Lifecycle.Event.ON_PAUSE -> mapView.onPause()
            else -> {}
          }
        }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose {
        lifecycleOwner.lifecycle.removeObserver(observer)
      }
    }
  }

  LaunchedEffect(focusTarget.version) {
    mapViewRef?.let { mv ->
      if (mv.tag != DETACHED_MAP_TAG) {
        mv.controller.setZoom(focusTarget.zoom)
        mv.controller.animateTo(GeoPoint(focusTarget.latitude, focusTarget.longitude))
      }
    }
  }

  LaunchedEffect(zoomCommandTrigger) {
    val (cmd, count) = zoomCommandTrigger
    if (count > 0) {
      mapViewRef?.let { mv ->
        if (mv.tag != DETACHED_MAP_TAG) {
          when (cmd) {
            1 -> mv.controller.zoomIn()
            -1 -> mv.controller.zoomOut()
            0 -> {
              mv.controller.setZoom(focusTarget.zoom)
              mv.controller.animateTo(GeoPoint(focusTarget.latitude, focusTarget.longitude))
            }
          }
        }
      }
    }
  }

  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      val eventsOverlay =
        MapEventsOverlay(
          object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
              if (p != null && (currentIsPlacing || currentIsMeasuring)) {
                currentTapCallback(p.latitude, p.longitude)
                return true
              }
              return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
          }
        )
      val noaaProvider =
        MapTileProviderBasic(ctx.applicationContext, NoaaEncNauticalOverlaySource)
      val noaaOverlay =
        TilesOverlay(noaaProvider, ctx.applicationContext).apply {
          loadingBackgroundColor = AndroidColor.TRANSPARENT
          loadingLineColor = AndroidColor.TRANSPARENT
          isEnabled = (mode == MapViewMode.MARINE_CHART)
        }
      noaaEncOverlayRef = noaaOverlay

      val seamarkProvider =
        MapTileProviderBasic(ctx.applicationContext, OpenSeaMapContourOverlaySource)
      val seamarkOverlay =
        TilesOverlay(seamarkProvider, ctx.applicationContext).apply {
          loadingBackgroundColor = AndroidColor.TRANSPARENT
          loadingLineColor = AndroidColor.TRANSPARENT
          isEnabled = (mode == MapViewMode.CONTOUR || mode == MapViewMode.MARINE_CHART)
        }
      seamarkOverlayRef = seamarkOverlay

      MapView(ctx).apply {
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        isTilesScaledToDpi = true
        controller.setZoom(focusTarget.zoom)
        controller.setCenter(GeoPoint(focusTarget.latitude, focusTarget.longitude))
        overlays.add(eventsOverlay)
        overlays.add(noaaOverlay)
        overlays.add(seamarkOverlay)

        val hasLocationPerm =
          ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
              PackageManager.PERMISSION_GRANTED
        if (hasLocationPerm) {
          val locationOverlay =
            MyLocationNewOverlay(GpsMyLocationProvider(ctx.applicationContext), this).apply {
              enableMyLocation()
              disableFollowLocation()
            }
          myLocationOverlayRef = locationOverlay
          overlays.add(locationOverlay)
        }

        addMapListener(
          object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
              val c = mapCenter
              currentPanCallback?.invoke(c.latitude, c.longitude)
              return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean = false
          }
        )
        mapViewRef = this
      }
    },
    onRelease = { mv ->
      myLocationOverlayRef?.disableMyLocation()
      myLocationOverlayRef = null
      mv.tag = DETACHED_MAP_TAG
      mv.onDetach()
      if (mapViewRef === mv) {
        mapViewRef = null
      }
      seamarkOverlayRef = null
      noaaEncOverlayRef = null
    },
    update = { mv ->
      if (mv.tag == DETACHED_MAP_TAG || mv.repository == null) return@AndroidView

      val desiredSource =
        when (mode) {
          MapViewMode.SATELLITE -> EsriSatelliteSource
          MapViewMode.MARINE_CHART -> EsriOceanContourBaseSource
          MapViewMode.TOPOGRAPHICAL -> OpenTopoMapSource
          MapViewMode.CONTOUR -> EsriOceanContourBaseSource
          MapViewMode.STRUCTURE -> EsriSatelliteSource
        }
      if (mv.tileProvider.tileSource.name() != desiredSource.name()) {
        mv.setTileSource(desiredSource)
      }

      noaaEncOverlayRef?.isEnabled = (mode == MapViewMode.MARINE_CHART)
      seamarkOverlayRef?.isEnabled =
        (mode == MapViewMode.CONTOUR || mode == MapViewMode.MARINE_CHART)

      // Remove only previous dynamic markers/polylines instead of calling overlays.clear()
      mv.overlays.removeAll { it is Marker || it is Polyline }

      if (returnBearingSegment != null) {
        val (fromPt, toPt) = returnBearingSegment
        val line =
          Polyline(mv).apply {
            setPoints(
              listOf(
                GeoPoint(fromPt.first, fromPt.second),
                GeoPoint(toPt.first, toPt.second),
              )
            )
            outlinePaint.color = AndroidColor.argb(230, 0, 229, 255)
            outlinePaint.strokeWidth = 6f
            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(22f, 14f), 0f)
          }
        mv.overlays.add(line)
      }

      if (rulerPoints.isNotEmpty()) {
        if (rulerPoints.size >= 2) {
          val rulerLine =
            Polyline(mv).apply {
              setPoints(rulerPoints.map { GeoPoint(it.first, it.second) })
              outlinePaint.color = AndroidColor.argb(245, 255, 193, 7)
              outlinePaint.strokeWidth = 7f
              outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 10f), 0f)
            }
          mv.overlays.add(rulerLine)
        }
        rulerPoints.forEachIndexed { idx, pt ->
          val marker =
            Marker(mv).apply {
              position = GeoPoint(pt.first, pt.second)
              title = if (idx == 0) "Ruler Start" else "Ruler End"
              setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
              icon =
                createBadgedPinDrawable(
                  mv,
                  AndroidColor.rgb(245, 158, 11),
                  if (idx == 0) "A" else "B",
                  36,
                )
            }
          mv.overlays.add(marker)
        }
      }

      if (showPropertyBoundaries) {
        // Public Access Shoreline Corridor (Emerald dashed) vs Private Property Shoreline (Crimson dashed)
        val publicShoreLine =
          Polyline(mv).apply {
            setPoints(
              listOf(
                GeoPoint(focusTarget.latitude + 0.009, focusTarget.longitude - 0.011),
                GeoPoint(focusTarget.latitude + 0.006, focusTarget.longitude - 0.003),
                GeoPoint(focusTarget.latitude + 0.008, focusTarget.longitude + 0.004),
              )
            )
            outlinePaint.color = AndroidColor.argb(230, 0, 200, 83)
            outlinePaint.strokeWidth = 7f
            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(24f, 12f), 0f)
          }
        val privatePropertyLine =
          Polyline(mv).apply {
            setPoints(
              listOf(
                GeoPoint(focusTarget.latitude - 0.008, focusTarget.longitude - 0.010),
                GeoPoint(focusTarget.latitude - 0.009, focusTarget.longitude + 0.002),
                GeoPoint(focusTarget.latitude - 0.005, focusTarget.longitude + 0.011),
              )
            )
            outlinePaint.color = AndroidColor.argb(225, 229, 57, 53)
            outlinePaint.strokeWidth = 7f
            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
          }
        mv.overlays.add(publicShoreLine)
        mv.overlays.add(privatePropertyLine)

        val publicBadge =
          Marker(mv).apply {
            position = GeoPoint(focusTarget.latitude + 0.006, focusTarget.longitude - 0.003)
            title = "Public Shoreline & Access Corridor"
            snippet = "Open public bank & boat access — verify local park hours."
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = createBadgedPinDrawable(mv, AndroidColor.rgb(0, 150, 70), "PUB", 44)
          }
        val privateBadge =
          Marker(mv).apply {
            position = GeoPoint(focusTarget.latitude - 0.009, focusTarget.longitude + 0.002)
            title = "Private Property Shoreline Boundary"
            snippet = "Private parcels along bank — stay waterborne / do not trespass on shore."
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = createBadgedPinDrawable(mv, AndroidColor.rgb(198, 40, 40), "PVT", 44)
          }
        mv.overlays.add(publicBadge)
        mv.overlays.add(privateBadge)
      }

      if (customContourTracks.isNotEmpty()) {
        customContourTracks.forEach { track ->
          if (track.points.size >= 2) {
            val contourLine =
              Polyline(mv).apply {
                setPoints(track.points.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = AndroidColor.argb(235, 255, 214, 0)
                outlinePaint.strokeWidth = 8f
              }
            mv.overlays.add(contourLine)
          }
          val mid = track.points[track.points.size / 2]
          val contourBadge =
            Marker(mv).apply {
              position = GeoPoint(mid.latitude, mid.longitude)
              title = "${track.brand} Sonar Contour: ${track.name}"
              snippet =
                "${track.points.size} soundings • ${track.minDepthFt.toInt()}–${track.maxDepthFt.toInt()} ft"
              setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
              icon = createBadgedPinDrawable(mv, AndroidColor.rgb(245, 127, 23), "HD", 44)
            }
          mv.overlays.add(contourBadge)
        }
      }

      if (showSanctuaryHalo) {
        val regMarker =
          Marker(mv).apply {
            position = GeoPoint(focusTarget.latitude + 0.008, focusTarget.longitude + 0.008)
            title = "Regulatory / Sanctuary Check Zone"
            snippet = "Open regulations panel for daily bag & slot rules."
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = createCirclePinDrawable(AndroidColor.rgb(255, 143, 0), 40)
          }
        mv.overlays.add(regMarker)
      }

      pins.forEach { pin ->
        val marker =
          Marker(mv).apply {
            position = GeoPoint(pin.latitude, pin.longitude)
            title = pin.title
            snippet = pin.snippet
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon =
              if (!pin.badgeText.isNullOrBlank()) {
                createBadgedPinDrawable(mv, pin.colorArgb, pin.badgeText, 46)
              } else {
                createCirclePinDrawable(pin.colorArgb, 34)
              }
            setOnMarkerClickListener { _, _ ->
              pin.onClick()
              true
            }
          }
        mv.overlays.add(marker)
      }
      mv.invalidate()
    },
  )
}

private fun createCirclePinDrawable(fillColor: Int, sizePx: Int): GradientDrawable {
  return GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(fillColor)
    setStroke(4, AndroidColor.WHITE)
    setSize(sizePx, sizePx)
  }
}

private fun createBadgedPinDrawable(
  mapView: MapView,
  fillColor: Int,
  badgeText: String,
  sizePx: Int,
): BitmapDrawable {
  val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  val r = sizePx / 2f
  val borderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = AndroidColor.WHITE
      style = Paint.Style.FILL
    }
  val fillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = fillColor
      style = Paint.Style.FILL
    }
  val textPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = AndroidColor.WHITE
      textSize = sizePx * 0.52f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
  canvas.drawCircle(r, r, r - 1f, borderPaint)
  canvas.drawCircle(r, r, r - 5f, fillPaint)
  val yOffset = r - (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(badgeText, r, yOffset, textPaint)
  return BitmapDrawable(mapView.context.resources, bmp)
}
