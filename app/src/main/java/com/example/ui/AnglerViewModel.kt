package com.example.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.billing.BillingManager
import com.example.data.billing.BillingPlanOption
import com.example.data.billing.BillingUiState
import com.example.data.billing.ProFeature
import com.example.data.local.CastlineDatabase
import com.example.data.local.ChartplotterBrand
import com.example.data.local.ChartplotterSyncManager
import com.example.data.local.FishSpeciesEntity
import com.example.data.local.GpxWaypointParser
import com.example.data.local.ImportedSonarContourTrack
import com.example.data.local.OfflineTripPack
import com.example.data.local.LastGoodSpotCache
import com.example.data.local.OfflineTripPackManager
import com.example.data.local.PendingFishScan
import com.example.data.local.TripPackDownloadProgress
import com.example.data.local.VaultLockState
import com.example.data.local.ZeroKnowledgeVaultLock
import com.example.data.remote.CatchRecord
import com.example.data.remote.CommunityCatchPost
import com.example.data.remote.DiscoveredBleSonar
import com.example.data.remote.DiscoveredUsbSonar
import com.example.data.remote.GuideTrip
import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.OfflineCharts
import com.example.data.remote.OfflineWaterBodyIntelBuilder
import com.example.data.remote.SolunarCalculator
import com.example.data.remote.SpotIntelFallback
import com.example.data.remote.SonarEquipmentManager
import com.example.data.remote.SonarTransport
import com.example.data.remote.SonarUiState
import com.example.data.remote.TackleItem
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.WaypointPin
import com.example.data.remote.WeatherConditions
import com.example.data.remote.isCatchAndRelease
import com.example.data.repository.AnglerRepository
import com.example.data.repository.FishVisionContext
import com.example.data.repository.FishVisionIdentification
import com.example.data.repository.FishVisionRepository
import com.example.data.repository.FishingGuideAdvice
import com.example.data.repository.FishingGuideAiRepository
import com.example.data.repository.LOCAL_GUEST_UID
import com.example.data.repository.LureVisionIdentification
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>

  data class Success<T>(val data: T) : UiState<T>

  data class Error(val message: String) : UiState<Nothing>
}

sealed interface FishIdUiState {
  data object Idle : FishIdUiState

  data object Identifying : FishIdUiState

  data class Identified(
    val result: FishVisionIdentification,
    val matchedDatabaseSpecies: FishSpeciesEntity?,
    val photoUri: Uri,
  ) : FishIdUiState

  data class Error(val message: String) : FishIdUiState
}

data class FishScanHistoryItem(
  val id: String,
  val photoUri: Uri,
  val result: FishVisionIdentification,
  val matchedDatabaseSpecies: FishSpeciesEntity?,
  val locationLabel: String,
  val scannedAtMillis: Long = System.currentTimeMillis(),
)

data class GuideTurnItem(
  val id: String,
  val userQuery: String,
  val photoUri: Uri?,
  val advice: FishingGuideAdvice,
)

sealed interface VoiceGuideUiState {
  data object Idle : VoiceGuideUiState

  data object Thinking : VoiceGuideUiState

  data class Error(val message: String) : VoiceGuideUiState
}

data class AnglerBadge(
  val id: String,
  val title: String,
  val subtitle: String,
  val unlocked: Boolean,
)

data class PersonalAnalytics(
  val totalCatches: Int = 0,
  val speciesCount: Int = 0,
  val releasedCount: Int = 0,
  val keptCount: Int = 0,
  val releaseRatePercent: Int = 100,
  val todayKeptBySpecies: Map<String, Int> = emptyMap(),
  val earnedBadges: List<AnglerBadge> = emptyList(),
  val personalBestWeightLbs: Double? = null,
  val personalBestSpecies: String = "—",
  val averageWeightLbs: Double? = null,
  val catchPerHour: Double = 0.0,
  val bestWindDirection: String = "—",
  val topSpecies: String = "—",
  val topLure: String = "—",
  val deepCatches: Int = 0,
  val shallowCatches: Int = 0,
  val seaweedCatches: Int = 0,
  val cleanBottomCatches: Int = 0,
  val fishedWaypoints: Int = 0,
  val wantToFishWaypoints: Int = 0,
  val bestTempBand: String = "—",
  val bestTimeWindow: String = "—",
  val bestClarity: String = "—",
  val bestPressureTrend: String = "—",
  val actionableGameplan: String = "Log catches to unlock your personal weekend bite pattern.",
)

data class LureRecommendation(
  val item: TackleItem?,
  val title: String,
  val colorAdvice: String,
  val retrieveAdvice: String,
  val reason: String,
  val score: Int,
  val pastCatchesCount: Int = 0,
  val lowStock: Boolean = false,
)

data class TideCurrentStep(
  val hourOffset: Int,
  val timeLabel: String,
  val tideHeightFt: Double,
  val currentKnots: Double,
  val riverDischargeCfs: Int,
  val windShiftFt: Double,
  val isSlackWindow: Boolean,
  val flowDirection: String,
  val biteOutlook: String,
)

data class HazardAlertSettings(
  val lightningPerimeterMiles: Int = 15,
  val windGustThresholdKt: Int = 18,
  val launchLat: Double? = null,
  val launchLon: Double? = null,
  val launchLabel: String? = null,
) {
  val windGustThresholdMph: Double
    get() = windGustThresholdKt * 1.15078
}

data class CatchDraftPreFill(
  val speciesName: String = "",
  val lengthIn: String = "",
  val weightLbs: String = "",
  val lure: String = "",
  val locationName: String = "",
  val latitude: Double? = null,
  val longitude: Double? = null,
  val mapChartId: String = "clearwater_reservoir",
  val relX: Double = 0.5,
  val relY: Double = 0.5,
  val deepWater: Boolean = false,
  val depthFt: String = "",
  val hasSeaweed: Boolean = false,
  val structureType: String = "Open Water",
  val photoUri: Uri? = null,
)

data class MapFocusTarget(
  val label: String,
  val latitude: Double,
  val longitude: Double,
  val zoom: Double = 14.2,
  val version: Int = 0,
)

class AnglerViewModel(
  private val appContext: Context,
  private val repository: AnglerRepository,
  private val visionRepository: FishVisionRepository,
  private val guideAiRepository: FishingGuideAiRepository,
  private val billingManager: BillingManager,
  private val sonarManager: SonarEquipmentManager,
  private val offlineManager: OfflineTripPackManager,
  val currentUserId: String,
  val currentUserName: String,
) : ViewModel() {

  private val vaultLock = ZeroKnowledgeVaultLock(appContext)
  val vaultLockState: StateFlow<VaultLockState> = vaultLock.state

  private val chartplotterSync = ChartplotterSyncManager(appContext)
  val importedContourTracks: StateFlow<List<ImportedSonarContourTrack>> =
    chartplotterSync.contourTracks

  fun importChartplotterFile(context: Context, uri: Uri, brand: ChartplotterBrand) {
    viewModelScope.launch {
      val result = chartplotterSync.importFile(context, uri, brand, _selectedChart.value)
      result.fold(
        onSuccess = { imported ->
          var savedPins = 0
          val localOnly = _isLocationPrivate.value
          imported.waypoints.forEach { pin ->
            val res = repository.addWaypoint(currentUserId, pin, keepLocalOnly = localOnly)
            if (res.isSuccess) savedPins++
          }
          val firstPt =
            imported.contourTrack?.points?.firstOrNull()?.let { it.latitude to it.longitude }
              ?: imported.waypoints.firstOrNull()?.let { it.latitude to it.longitude }
          if (firstPt != null) {
            isUsingPresetChart = false
            _mapFocusTarget.value =
              MapFocusTarget(
                label = imported.contourTrack?.name ?: imported.waypoints.first().name,
                latitude = firstPt.first,
                longitude = firstPt.second,
                zoom = 13.5,
                version = _mapFocusTarget.value.version + 1,
              )
          }
          val summaryParts = buildList {
            if (savedPins > 0) add("$savedPins waypoint${if (savedPins == 1) "" else "s"}")
            imported.contourTrack?.let { tr ->
              add("${tr.points.size} custom depth points (${tr.minDepthFt.roundToInt()}–${tr.maxDepthFt.roundToInt()} ft)")
            }
          }
          _statusBanner.value =
            "${brand.label} Sync Complete: imported ${summaryParts.joinToString(" + ")} offline."
        },
        onFailure = { err ->
          _actionError.value =
            err.localizedMessage ?: "Could not import ${brand.label} file. Select a GPX or CSV sonar log."
        },
      )
    }
  }

  fun clearImportedContours() {
    viewModelScope.launch {
      chartplotterSync.clearContourTracks()
      _statusBanner.value = "Cleared imported custom sonar depth contours."
    }
  }

  fun configureVaultPin(
    pin: String,
    lockOnLaunch: Boolean = true,
    allowDeviceCredential: Boolean = true,
  ): Boolean {
    val ok = vaultLock.configurePin(pin, lockOnLaunch, allowDeviceCredential)
    if (ok) {
      _statusBanner.value = "Zero-Knowledge Vault Lock enabled (device-only salted SHA-256 PIN)."
    }
    return ok
  }

  fun verifyVaultPinAndUnlock(pin: String): Boolean = vaultLock.verifyPinAndUnlock(pin)

  fun unlockVaultViaDeviceCredential() = vaultLock.unlockViaDeviceCredential()

  fun lockVaultNow() {
    vaultLock.lockNow()
  }

  fun setVaultLockOnLaunch(enabled: Boolean) = vaultLock.setLockOnLaunch(enabled)

  fun setVaultAllowDeviceCredential(enabled: Boolean) = vaultLock.setAllowDeviceCredential(enabled)

  fun disableVaultLock(currentPin: String): Boolean {
    val ok = vaultLock.disableLock(currentPin)
    if (ok) {
      _statusBanner.value = "Zero-Knowledge Vault Lock disabled."
    }
    return ok
  }

  fun clearVaultLockError() = vaultLock.clearError()

  private val privacyPrefs =
    appContext.getSharedPreferences("angleriq_privacy_prefs", Context.MODE_PRIVATE)

  // Zero-Leak Privacy defaults ON: spots never leave device & lookups coarsen GPS (~3.5 mi)
  private val _isLocationPrivate =
    MutableStateFlow(privacyPrefs.getBoolean("location_private_mode", true))
  val isLocationPrivate: StateFlow<Boolean> = _isLocationPrivate.asStateFlow()

  fun setLocationPrivate(enabled: Boolean) {
    privacyPrefs.edit().putBoolean("location_private_mode", enabled).apply()
    _isLocationPrivate.value = enabled
    _statusBanner.value =
      if (enabled) {
        "Zero-Leak Spot Privacy ON — pins stay 100% on-device & GPS is coarsened (~3.5 mi) for weather/AI."
      } else {
        "Location Privacy OFF — full precision GPS enabled for weather & optional cloud sync."
      }
  }

  private fun applyPrivacyCoords(lat: Double, lon: Double): Pair<Double, Double> {
    if (!_isLocationPrivate.value) return lat to lon
    val roundedLat = ((lat / 0.05).roundToInt() * 0.05).coerceIn(-90.0, 90.0)
    val roundedLon = ((lon / 0.05).roundToInt() * 0.05).coerceIn(-180.0, 180.0)
    return roundedLat to roundedLon
  }

  val sonarState: StateFlow<SonarUiState> = sonarManager.state

  fun connectWifiSonar(host: String, port: Int, transport: SonarTransport, label: String = "") {
    sonarManager.connectWifiNmea(host, port, transport, label)
  }

  fun startBleSonarScan() {
    sonarManager.startBleScan()
  }

  fun connectBleSonar(device: DiscoveredBleSonar) {
    sonarManager.connectBleDevice(device)
  }

  fun scanUsbSonar() {
    sonarManager.scanUsbDevices()
  }

  fun connectUsbSonar(device: DiscoveredUsbSonar) {
    sonarManager.connectUsbDevice(device)
  }

  fun disconnectSonar() {
    sonarManager.disconnect()
  }

  fun buildFusedSonarInsight(): String {
    val sonar = sonarState.value.reading
    val w = _weather.value
    val focus = _mapFocusTarget.value
    val pastCatches = (catchesState.value as? UiState.Success)?.data.orEmpty()
    val effectiveTemp = sonar.waterTempF ?: w.estimatedWaterTempF
    val depthNote =
      sonar.depthFt?.let { d ->
        val matchingDepth =
          pastCatches.count { c ->
            val cd = c.depthFt?.toDouble()
            cd != null && abs(cd - d) <= 6.0
          }
        "Live sonar depth ${String.format("%.1f", d)} ft" +
          if (matchingDepth > 0) " ($matchingDepth past catches in this depth band)" else ""
      } ?: "No transducer depth yet"
    val tempSource = if (sonar.waterTempF != null) "transducer" else "estimated"
    val topLure =
      pastCatches
        .filter { it.lure.isNotBlank() }
        .groupingBy { it.lure }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    return buildString {
      append("${focus.label}: $depthNote • Water ${effectiveTemp.roundToInt()}°F ($tempSource) • ${w.pressureInHg} inHg (${w.pressureTrend}) • ${w.windSpeedMph.roundToInt()} mph ${w.windDirection}.")
      if (!topLure.isNullOrBlank()) {
        append(" Top proven lure from your log: $topLure.")
      }
    }
  }

  val isOnline: StateFlow<Boolean> = offlineManager.isOnline
  val offlineTripPacks: StateFlow<List<OfflineTripPack>> = offlineManager.packs
  val pendingFishScans: StateFlow<List<PendingFishScan>> = offlineManager.pendingScans

  private val _tripPackProgress = MutableStateFlow(TripPackDownloadProgress())
  val tripPackProgress: StateFlow<TripPackDownloadProgress> = _tripPackProgress.asStateFlow()

  private val _pendingCloudSyncCount = MutableStateFlow(0)
  val pendingCloudSyncCount: StateFlow<Int> = _pendingCloudSyncCount.asStateFlow()

  private var tripPackDownloadJob: Job? = null
  private var isProcessingPendingScans = false

  fun getOfflineTileCacheSizeMb(): Double =
    offlineManager.getOfflineTileStoreSizeBytes() / (1024.0 * 1024.0)

  fun refreshOfflineMapCache(context: Context) {
    try {
      offlineManager.clearMapTileCache()
      _statusBanner.value = "Cached map tiles cleared — your saved Trip Pack forecasts & rules remain intact."
    } catch (_: Exception) {
      _actionError.value = "Could not clear offline tile cache."
    }
  }

  fun downloadOfflineTripPack(
    locationName: String,
    latitude: Double,
    longitude: Double,
    radiusMiles: Double = 5.0,
    includeMarineCharts: Boolean = true,
  ) {
    if (offlineManager.packs.value.isNotEmpty() && !canAccessFeature(ProFeature.OFFLINE_TRIP_PACKS)) {
      openProPaywall(ProFeature.OFFLINE_TRIP_PACKS)
      return
    }
    if (!offlineManager.checkOnlineNow()) {
      _actionError.value = "You're currently offline. Connect to Wi-Fi or cell service before downloading a new Trip Pack."
      return
    }
    tripPackDownloadJob?.cancel()
    tripPackDownloadJob =
      viewModelScope.launch {
        try {
          _tripPackProgress.value =
            TripPackDownloadProgress(
              isDownloading = true,
              locationName = locationName,
              stageLabel = "Fetching fresh 10-day weather & local regulations…",
              completedTiles = 0,
              totalTiles = 100,
            )

          val safeCoords = applyPrivacyCoords(latitude, longitude)
          val freshWeather =
            try {
              repository.fetchLiveWeather(locationName, safeCoords.first, safeCoords.second)
            } catch (_: Exception) {
              _weather.value
            }

          val existingIntel = (_waterBodyIntelState.value as? UiState.Success)?.data
          val packIntel =
            if (
              existingIntel != null &&
                !existingIntel.isPresetOffline &&
                existingIntel.locationName.equals(locationName, ignoreCase = true)
            ) {
              existingIntel
            } else {
              guideAiRepository
                .fetchLocationWaterBodyIntel(locationName, safeCoords.first, safeCoords.second, freshWeather)
                .getOrElse {
                  existingIntel
                    ?: OfflineWaterBodyIntelBuilder.fromPresetChart(
                      _selectedChart.value,
                      freshWeather,
                      _selectedPlanDayIndex.value,
                    )
                }
            }

          val savedPack =
            offlineManager.downloadTripPack(
              locationName = locationName,
              latitude = latitude,
              longitude = longitude,
              radiusMiles = radiusMiles,
              includeMarineCharts = includeMarineCharts,
              intel = packIntel,
              weather = freshWeather,
              onProgress = { progress -> _tripPackProgress.value = progress },
            )

          _tripPackProgress.value = TripPackDownloadProgress()
          _statusBanner.value =
            "Offline Trip Pack ready for ${savedPack.locationName} (${savedPack.tilesDownloaded} map tiles + weather, species & rules)."
        } catch (ce: CancellationException) {
          _tripPackProgress.value = TripPackDownloadProgress()
          _statusBanner.value = "Trip Pack download canceled."
          throw ce
        } catch (e: Exception) {
          _tripPackProgress.value = TripPackDownloadProgress()
          _actionError.value = e.localizedMessage ?: "Could not complete offline Trip Pack download."
        }
      }
  }

  fun cancelTripPackDownload() {
    tripPackDownloadJob?.cancel()
    _tripPackProgress.value = TripPackDownloadProgress()
  }

  fun loadOfflineTripPack(pack: OfflineTripPack) {
    activeIntelJob?.cancel()
    isUsingPresetChart = false
    _mapFocusTarget.value =
      MapFocusTarget(
        label = pack.locationName,
        latitude = pack.latitude,
        longitude = pack.longitude,
        zoom = 13.0,
        version = _mapFocusTarget.value.version + 1,
      )
    applyWeather(pack.weather, pack.latitude, pack.longitude)
    if (!(LastGoodSpotCache.isOsmQuality(displayedIntel()) && !LastGoodSpotCache.isOsmQuality(pack.intel))) {
      _waterBodyIntelState.value = UiState.Success(pack.intel)
    }
    _statusBanner.value =
      "Loaded Offline Trip Pack: ${pack.locationName} (${pack.tilesDownloaded} cached tiles + weather & rules)."
  }

  fun deleteOfflineTripPack(packId: String) {
    offlineManager.deletePack(packId)
    _statusBanner.value = "Removed saved Offline Trip Pack."
  }

  fun removePendingFishScan(scanId: String) {
    offlineManager.removePendingScan(scanId, deletePhotoFile = true)
  }

  fun processPendingFishScans(context: Context = appContext) {
    if (!canAccessFeature(ProFeature.AI_GUIDE_AND_VISION)) return
    if (isProcessingPendingScans) return
    val queued = offlineManager.pendingScans.value
    if (queued.isEmpty()) return
    if (!offlineManager.checkOnlineNow()) {
      _statusBanner.value = "Still offline — ${queued.size} fish photo(s) remain safely queued for AI ID."
      return
    }
    viewModelScope.launch {
      isProcessingPendingScans = true
      try {
        var identifiedCount = 0
        val speciesNames = fishSpecies.value.map { it.commonName }
        val pastCatches = (catchesState.value as? UiState.Success)?.data.orEmpty()
        val historySummary = buildFishingHistorySummary(pastCatches, _mapFocusTarget.value.label)

        for (scan in queued) {
          if (!offlineManager.checkOnlineNow()) break
          offlineManager.updatePendingScanStatus(scan.id, "IDENTIFYING")
          val fileUri = Uri.fromFile(java.io.File(scan.localPhotoPath))
          val localSpecies =
            offlineManager
              .findBestMatchingPack(scan.locationLabel, scan.latitude, scan.longitude)
              ?.intel
              ?.species
              ?.map { it.speciesName }
              .orEmpty()

          val result =
            visionRepository.identifyFishFromUri(
              context = context,
              photoUri = fileUri,
              knownSpeciesHint = speciesNames,
              visionContext =
                FishVisionContext(
                  locationLabel = scan.locationLabel,
                  latitude = scan.latitude,
                  longitude = scan.longitude,
                  localSpeciesHint = localSpecies,
                  weatherSummary = scan.weatherSummary,
                  fishingHistorySummary = historySummary,
                ),
            )
          result.fold(
            onSuccess = { id ->
              val matched =
                if (!id.isFishDetected) {
                  null
                } else {
                  fishSpecies.value.firstOrNull {
                    it.commonName.equals(id.speciesName, ignoreCase = true)
                  }
                    ?: fishSpecies.value.firstOrNull {
                      it.commonName.contains(id.speciesName, ignoreCase = true) ||
                        id.speciesName.contains(it.commonName, ignoreCase = true)
                    }
                }
              if (id.isFishDetected) {
                val scanItem =
                  FishScanHistoryItem(
                    id = "${System.currentTimeMillis()}_${id.speciesName}",
                    photoUri = fileUri,
                    result = id,
                    matchedDatabaseSpecies = matched,
                    locationLabel = scan.locationLabel,
                    scannedAtMillis = scan.capturedAtMillis,
                  )
                _fishScanHistory.value =
                  (listOf(scanItem) + _fishScanHistory.value.filterNot { it.photoUri == fileUri }).take(10)
                _fishIdState.value = FishIdUiState.Identified(id, matched, fileUri)
              }
              offlineManager.removePendingScan(scan.id, deletePhotoFile = false)
              identifiedCount++
            },
            onFailure = { err ->
              offlineManager.updatePendingScanStatus(
                scan.id,
                "FAILED",
                err.localizedMessage ?: "Retry when signal strengthens.",
              )
            },
          )
        }
        if (identifiedCount > 0) {
          _statusBanner.value =
            "Back online — AI identified $identifiedCount queued offline fish photo(s)!"
        }
      } finally {
        isProcessingPendingScans = false
      }
    }
  }

  val isSignedIn: Boolean
    get() = currentUserId != LOCAL_GUEST_UID

  val billingState: StateFlow<BillingUiState> = billingManager.state

  private val _isPaywallOpen = MutableStateFlow(false)
  val isPaywallOpen: StateFlow<Boolean> = _isPaywallOpen.asStateFlow()

  private val _paywallFeature = MutableStateFlow<ProFeature?>(null)
  val paywallFeature: StateFlow<ProFeature?> = _paywallFeature.asStateFlow()

  fun canAccessFeature(feature: ProFeature): Boolean = billingState.value.canAccess(feature)

  fun requireProFeature(feature: ProFeature, onAllowed: () -> Unit) {
    if (canAccessFeature(feature)) {
      onAllowed()
    } else {
      openProPaywall(feature)
    }
  }

  fun openProPaywall(feature: ProFeature? = null) {
    billingManager.clearFeedback()
    _paywallFeature.value = feature
    _isPaywallOpen.value = true
  }

  fun dismissProPaywall() {
    _isPaywallOpen.value = false
    _paywallFeature.value = null
  }

  fun setPaywallEnabled(enabled: Boolean) {
    billingManager.setPaywallEnabled(enabled)
  }

  fun purchasePlan(activity: Activity, plan: BillingPlanOption) {
    billingManager.launchPurchase(activity, plan)
  }

  fun restorePurchases() {
    billingManager.restorePurchases()
  }

  fun refreshBillingOnResume() {
    billingManager.refreshEntitlementsOnResume()
  }

  override fun onCleared() {
    super.onCleared()
    tripPackDownloadJob?.cancel()
    sonarManager.destroy()
    offlineManager.close()
  }

  private val _selectedChart = MutableStateFlow(OfflineCharts.charts.first())
  val selectedChart: StateFlow<WaterBodyChart> = _selectedChart.asStateFlow()

  private val _mapFocusTarget =
    MutableStateFlow(
      MapFocusTarget(
        label = OfflineCharts.charts.first().name,
        latitude = OfflineCharts.charts.first().centerLat,
        longitude = OfflineCharts.charts.first().centerLon,
        zoom = 14.2,
        version = 0,
      )
    )
  val mapFocusTarget: StateFlow<MapFocusTarget> = _mapFocusTarget.asStateFlow()

  private val _isSearchingMap = MutableStateFlow(false)
  val isSearchingMap: StateFlow<Boolean> = _isSearchingMap.asStateFlow()

  private val _weather =
    MutableStateFlow(
      SolunarCalculator.offlineFallback(
        OfflineCharts.charts.first().name,
        OfflineCharts.charts.first().centerLat,
        OfflineCharts.charts.first().centerLon,
      )
    )
  val weather: StateFlow<WeatherConditions> = _weather.asStateFlow()

  private val _isLoadingWeather = MutableStateFlow(false)
  val isLoadingWeather: StateFlow<Boolean> = _isLoadingWeather.asStateFlow()

  private val _selectedPlanDayIndex = MutableStateFlow(0)
  val selectedPlanDayIndex: StateFlow<Int> = _selectedPlanDayIndex.asStateFlow()

  private var isUsingPresetChart: Boolean = true
  private var hasAutoDetectedLocation: Boolean = false
  private var autoDetectJob: Job? = null

  private var activeIntelJob: Job? = null
  private val locationIntelCache = mutableMapOf<String, WaterBodyIntelligence>()

  private val _waterBodyIntelState =
    MutableStateFlow<UiState<WaterBodyIntelligence>>(
      UiState.Success(
        OfflineWaterBodyIntelBuilder.fromPresetChart(
          OfflineCharts.charts.first(),
          _weather.value,
          0,
        )
      )
    )
  val waterBodyIntelState: StateFlow<UiState<WaterBodyIntelligence>> =
    _waterBodyIntelState.asStateFlow()

  private val _hazardSettings = MutableStateFlow(HazardAlertSettings())
  val hazardSettings: StateFlow<HazardAlertSettings> = _hazardSettings.asStateFlow()

  private val _fishIdState = MutableStateFlow<FishIdUiState>(FishIdUiState.Idle)
  val fishIdState: StateFlow<FishIdUiState> = _fishIdState.asStateFlow()

  private val _fishScanHistory = MutableStateFlow<List<FishScanHistoryItem>>(emptyList())
  val fishScanHistory: StateFlow<List<FishScanHistoryItem>> = _fishScanHistory.asStateFlow()

  private val _voiceGuideState = MutableStateFlow<VoiceGuideUiState>(VoiceGuideUiState.Idle)
  val voiceGuideState: StateFlow<VoiceGuideUiState> = _voiceGuideState.asStateFlow()

  private val _guideHistory = MutableStateFlow<List<GuideTurnItem>>(emptyList())
  val guideHistory: StateFlow<List<GuideTurnItem>> = _guideHistory.asStateFlow()

  private val _actionError = MutableStateFlow<String?>(null)
  val actionError: StateFlow<String?> = _actionError.asStateFlow()

  private val _statusBanner = MutableStateFlow<String?>(null)
  val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

  private val _catchDraftPreFill = MutableStateFlow<CatchDraftPreFill?>(null)
  val catchDraftPreFill: StateFlow<CatchDraftPreFill?> = _catchDraftPreFill.asStateFlow()

  val fishSpecies: StateFlow<List<FishSpeciesEntity>> =
    repository
      .observeFishSpecies()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val catchesState: StateFlow<UiState<List<CatchRecord>>> =
    repository
      .observeCatches(currentUserId)
      .toUiStateFlow("Failed to load catch log")
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val waypointsState: StateFlow<UiState<List<WaypointPin>>> =
    repository
      .observeWaypoints(currentUserId)
      .toUiStateFlow("Failed to load waypoints")
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val tackleState: StateFlow<UiState<List<TackleItem>>> =
    repository
      .observeTackle(currentUserId)
      .toUiStateFlow("Failed to load tacklebox")
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val guideTripsState: StateFlow<UiState<List<GuideTrip>>> =
    repository
      .observeGuideTrips(currentUserId)
      .toUiStateFlow("Failed to load guide trips")
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val communityState: StateFlow<UiState<List<CommunityCatchPost>>> =
    repository
      .observeCommunityCatches(currentUserId)
      .toUiStateFlow("Failed to load community catches")
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val blockedUserIds: StateFlow<Set<String>> =
    repository
      .observeBlockedUserIds(currentUserId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

  val analytics: StateFlow<PersonalAnalytics> =
    combine(catchesState, waypointsState) { catchRes, wpRes ->
        val catches = (catchRes as? UiState.Success)?.data.orEmpty()
        val waypoints = (wpRes as? UiState.Success)?.data.orEmpty()
        computePersonalAnalytics(catches, waypoints)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PersonalAnalytics())

  init {
    billingManager.setUserUid(if (isSignedIn) currentUserId else null)
    // Zero-stall cold start: hydrate offline packs/cache on IO while Offline Vector renders immediately (<0.2s)
    viewModelScope.launch {
      offlineManager.hydrateFromDisk()
      chartplotterSync.hydrateFromDisk()
      if (!offlineManager.checkOnlineNow()) {
        val (cachedWeather, cachedIntel) =
          withContext(Dispatchers.IO) {
            offlineManager.loadLastKnownWeather() to offlineManager.loadLastKnownIntel()
          }
        cachedWeather?.let { applyWeather(it) }
        if (LastGoodSpotCache.isOsmQuality(cachedIntel) || LastGoodSpotCache.shouldReplaceDisplayed(displayedIntel(), cachedIntel)) {
          cachedIntel?.let { _waterBodyIntelState.value = UiState.Success(it) }
        }
      } else {
        refreshWeatherForChart(_selectedChart.value)
      }
    }
    // Auto-sync queued offline AI fish scans and cloud records when signal returns
    viewModelScope.launch {
      var wasOnline = offlineManager.isOnline.value
      offlineManager.isOnline.collect { onlineNow ->
        if (onlineNow && !wasOnline) {
          val queuedSync = _pendingCloudSyncCount.value
          if (queuedSync > 0) {
            _pendingCloudSyncCount.value = 0
            _statusBanner.value = "Signal restored — syncing $queuedSync offline record(s) to cloud."
          }
          if (offlineManager.pendingScans.value.isNotEmpty()) {
            processPendingFishScans(appContext)
          }
          refreshWeatherForActiveFocus()
        }
        wasOnline = onlineNow
      }
    }
  }

  fun clearMessages() {
    _actionError.value = null
    _statusBanner.value = null
  }

  fun selectPlanDay(dayOffset: Int) {
    val maxDay = (_weather.value.dailyForecasts.lastIndex).coerceAtLeast(9)
    val clamped = dayOffset.coerceIn(0, maxDay)
    if (clamped >= 3 && !canAccessFeature(ProFeature.EXTENDED_10_DAY_PLANNER)) {
      openProPaywall(ProFeature.EXTENDED_10_DAY_PLANNER)
      return
    }
    _selectedPlanDayIndex.value = clamped
    if (isUsingPresetChart) {
      _waterBodyIntelState.value =
        UiState.Success(
          OfflineWaterBodyIntelBuilder.fromPresetChart(_selectedChart.value, _weather.value, clamped)
        )
    }
  }

  fun updateHazardThresholds(lightningMiles: Int, gustKnots: Int) {
    _hazardSettings.value =
      _hazardSettings.value.copy(
        lightningPerimeterMiles = lightningMiles.coerceIn(5, 30),
        windGustThresholdKt = gustKnots.coerceIn(10, 35),
      )
  }

  fun setLaunchPoint(label: String, lat: Double, lon: Double) {
    _hazardSettings.value =
      _hazardSettings.value.copy(launchLabel = label, launchLat = lat, launchLon = lon)
    _statusBanner.value = "Launch ramp locked: $label"
  }

  fun clearLaunchPoint() {
    _hazardSettings.value =
      _hazardSettings.value.copy(launchLabel = null, launchLat = null, launchLon = null)
  }

  fun selectChart(chart: WaterBodyChart) {
    isUsingPresetChart = true
    activeIntelJob?.cancel()
    _selectedChart.value = chart
    _mapFocusTarget.value =
      MapFocusTarget(
        label = chart.name,
        latitude = chart.centerLat,
        longitude = chart.centerLon,
        zoom = 14.2,
        version = _mapFocusTarget.value.version + 1,
      )
    _waterBodyIntelState.value =
      UiState.Success(
        OfflineWaterBodyIntelBuilder.fromPresetChart(chart, _weather.value, _selectedPlanDayIndex.value)
      )
    refreshWeatherForChart(chart)
  }

  fun searchAndFocusMapLocation(context: Context, query: String) {
    val clean = query.trim()
    if (clean.isBlank()) return
    val matchedPreset =
      OfflineCharts.charts.firstOrNull {
        it.name.equals(clean, ignoreCase = true) || it.name.contains(clean, ignoreCase = true)
      }
    if (matchedPreset != null) {
      selectChart(matchedPreset)
      _statusBanner.value = "Loaded ${matchedPreset.name} chart, species & stocking intel"
      return
    }
    viewModelScope.launch {
      _isSearchingMap.value = true
      val resolved = guideAiRepository.resolvePlaceCoordinatesPublic(context, clean)
      if (resolved != null) {
        val (label, lat, lon) = resolved
        isUsingPresetChart = false
        _mapFocusTarget.value =
          MapFocusTarget(
            label = label,
            latitude = lat,
            longitude = lon,
            zoom = 14.0,
            version = _mapFocusTarget.value.version + 1,
          )
        val liveWeather = repository.fetchLiveWeather(label, lat, lon)
        applyWeather(liveWeather, lat, lon)
        _statusBanner.value = "Loaded nearby waters, species & tackle for $label"
        fetchDynamicWaterBodyIntel(label, lat, lon, liveWeather, forceRefresh = false)
      } else {
        _actionError.value = "Could not find coordinates for '$clean'. Try adding city/state."
      }
      _isSearchingMap.value = false
    }
  }

  fun retryAutoDetectIfNeeded(context: Context) {
    if (hasAutoDetectedLocation) return
    autoDetectUserLocationOnLaunch(context)
  }

  fun autoDetectUserLocationOnLaunch(context: Context) {
    if (hasAutoDetectedLocation) return
    if (autoDetectJob?.isActive == true) return
    // Do not set hasAutoDetectedLocation until a fix is actually obtained,
    // so a later permission grant or GPS fix can retry.
    autoDetectJob =
      viewModelScope.launch {
        var rawCoords: Pair<Double, Double>? = null
        for (attempt in 0 until 3) {
          rawCoords = repository.resolveFreshLocation(context)
          if (rawCoords != null) break
          if (attempt < 2) delay(2_000)
        }
        val resolved = rawCoords
        if (resolved == null) {
          // Leave the flag false so ON_RESUME / a later permission grant can try again.
          return@launch
        }
        hasAutoDetectedLocation = true
        val coords = applyPrivacyCoords(resolved.first, resolved.second)
        isUsingPresetChart = false
        _isLoadingWeather.value = true
        val geoLabel =
          guideAiRepository.reverseGeocodeLabel(context, coords.first, coords.second)
            ?: if (_isLocationPrivate.value) "Private Local Area"
            else "Current Location (${String.format("%.2f, %.2f", coords.first, coords.second)})"
        _mapFocusTarget.value =
          MapFocusTarget(
            label = geoLabel,
            latitude = coords.first,
            longitude = coords.second,
            zoom = 14.0,
            version = _mapFocusTarget.value.version + 1,
          )
        // Hydrate cached Spot Intel from disk in 0s right away before waiting on network
        fetchDynamicWaterBodyIntel(geoLabel, coords.first, coords.second, _weather.value, forceRefresh = false)
        val liveWeather = repository.fetchLiveWeather(geoLabel, coords.first, coords.second)
        applyWeather(liveWeather)
        _isLoadingWeather.value = false
        _statusBanner.value = "Located in $geoLabel — loading local waters, fish & tackle"
        fetchDynamicWaterBodyIntel(geoLabel, coords.first, coords.second, liveWeather, forceRefresh = false)
      }
  }

  fun focusNearbyWater(water: NearbyWaterBody) {
    viewModelScope.launch {
      isUsingPresetChart = false
      _isLoadingWeather.value = true
      _mapFocusTarget.value =
        MapFocusTarget(
          label = water.name,
          latitude = water.latitude,
          longitude = water.longitude,
          zoom = 14.5,
          version = _mapFocusTarget.value.version + 1,
        )
      val liveWeather = repository.fetchLiveWeather(water.name, water.latitude, water.longitude)
      applyWeather(liveWeather)
      _isLoadingWeather.value = false
      _statusBanner.value = "Loaded ${water.name} — species & suggested tackle"
      fetchDynamicWaterBodyIntel(water.name, water.latitude, water.longitude, liveWeather, forceRefresh = false)
    }
  }

  fun focusMapOnGps(context: Context) {
    viewModelScope.launch {
      _isLoadingWeather.value = true
      val rawCoords = repository.resolveFreshLocation(context)
      if (rawCoords == null) {
        _isLoadingWeather.value = false
        _actionError.value = "No GPS fix yet. Move outdoors or search a city or water body."
        return@launch
      }
      val coords = applyPrivacyCoords(rawCoords.first, rawCoords.second)
      hasAutoDetectedLocation = true
      isUsingPresetChart = false
      val geoLabel =
        guideAiRepository.reverseGeocodeLabel(context, coords.first, coords.second)
          ?: if (_isLocationPrivate.value) "Private Local Area"
          else "Current GPS (${String.format("%.2f, %.2f", coords.first, coords.second)})"
      _mapFocusTarget.value =
        MapFocusTarget(
          label = geoLabel,
          latitude = coords.first,
          longitude = coords.second,
          zoom = 14.2,
          version = _mapFocusTarget.value.version + 1,
        )
      fetchDynamicWaterBodyIntel(geoLabel, coords.first, coords.second, _weather.value, forceRefresh = false)
      val liveWeather = repository.fetchLiveWeather(geoLabel, coords.first, coords.second)
      applyWeather(liveWeather)
      _isLoadingWeather.value = false
      _statusBanner.value =
        if (_isLocationPrivate.value) "Centered on $geoLabel (Privacy Mode Active)"
        else "Centered on $geoLabel — loading nearby waters & tackle"
      fetchDynamicWaterBodyIntel(geoLabel, coords.first, coords.second, liveWeather, forceRefresh = false)
    }
  }

  fun loadIntelForCoordinates(context: Context, lat: Double, lon: Double) {
    viewModelScope.launch {
      _isSearchingMap.value = true
      isUsingPresetChart = false
      val geoLabel =
        guideAiRepository.reverseGeocodeLabel(context, lat, lon)
          ?: String.format("%.3f, %.3f", lat, lon)
      _mapFocusTarget.value =
        MapFocusTarget(
          label = geoLabel,
          latitude = lat,
          longitude = lon,
          zoom = _mapFocusTarget.value.zoom.coerceAtLeast(13.8),
          version = _mapFocusTarget.value.version + 1,
        )
      fetchDynamicWaterBodyIntel(geoLabel, lat, lon, _weather.value, forceRefresh = false)
      val liveWeather = repository.fetchLiveWeather(geoLabel, lat, lon)
      applyWeather(liveWeather)
      _statusBanner.value = "Loaded nearby waters, species & tackle for $geoLabel"
      fetchDynamicWaterBodyIntel(geoLabel, lat, lon, liveWeather, forceRefresh = false)
      _isSearchingMap.value = false
    }
  }

  fun refreshActiveLocationIntel(forceRefresh: Boolean = true) {
    val focus = _mapFocusTarget.value
    if (isUsingPresetChart && !forceRefresh) {
      _waterBodyIntelState.value =
        UiState.Success(
          OfflineWaterBodyIntelBuilder.fromPresetChart(
            _selectedChart.value,
            _weather.value,
            _selectedPlanDayIndex.value,
          )
        )
      return
    }
    fetchDynamicWaterBodyIntel(
      label = focus.label,
      lat = focus.latitude,
      lon = focus.longitude,
      weather = _weather.value,
      forceRefresh = forceRefresh,
    )
  }

  private fun displayedIntel(): WaterBodyIntelligence? =
    (_waterBodyIntelState.value as? UiState.Success)?.data

  private fun applyWeather(incoming: WeatherConditions, lat: Double = incoming.latitude, lon: Double = incoming.longitude) {
    val disk = offlineManager.loadLastGoodWeather(lat, lon)
    val chosen = LastGoodSpotCache.pickWeather(_weather.value, incoming, disk)
    _weather.value = chosen
    if (chosen.isLive) {
      offlineManager.saveLastGoodWeather(chosen.latitude, chosen.longitude, chosen)
    }
  }

  private fun applyIntelIfBetter(
    candidate: WaterBodyIntelligence,
    cacheKey: String,
    banner: String? = null,
  ): Boolean {
    val current = displayedIntel()
    if (!LastGoodSpotCache.shouldReplaceDisplayed(current, candidate)) {
      if (LastGoodSpotCache.isOsmQuality(current)) {
        _statusBanner.value = banner ?: "Couldn't refresh — still showing last good nearby waters."
      }
      return false
    }
    locationIntelCache[cacheKey] = candidate
    _waterBodyIntelState.value = UiState.Success(candidate)
    if (LastGoodSpotCache.isOsmQuality(candidate)) {
      offlineManager.saveLastGoodOsmIntel(candidate.latitude, candidate.longitude, candidate)
    }
    banner?.let { _statusBanner.value = it }
    return true
  }

  private fun lastGoodOsmFallback(label: String, lat: Double, lon: Double): WaterBodyIntelligence? {
    offlineManager.loadLastGoodOsmIntel(lat, lon)?.let { return it }
    val pack = offlineManager.findBestMatchingPack(label, lat, lon)
    if (pack != null && LastGoodSpotCache.isOsmQuality(pack.intel)) return pack.intel
    val last = offlineManager.loadLastKnownIntel()
    if (LastGoodSpotCache.isOsmQuality(last)) return last
    return null
  }

  private fun fetchDynamicWaterBodyIntel(
    label: String,
    lat: Double,
    lon: Double,
    weather: WeatherConditions,
    forceRefresh: Boolean,
  ) {
    val cacheKey = "${label.lowercase().trim()}_${String.format("%.2f,%.2f", lat, lon)}"
    if (!forceRefresh) {
      locationIntelCache[cacheKey]?.let { cached ->
        if (LastGoodSpotCache.shouldReplaceDisplayed(displayedIntel(), cached) || LastGoodSpotCache.isOsmQuality(cached)) {
          if (LastGoodSpotCache.shouldReplaceDisplayed(displayedIntel(), cached)) {
            _waterBodyIntelState.value = UiState.Success(cached)
          }
          // If the in-memory cache already has OSM waters + species, return in 0s.
          if (LastGoodSpotCache.isOsmQuality(cached) && cached.species.isNotEmpty()) return
        }
      }
      // Check persistent disk cache BEFORE launching any 10-15s network fetch so Spot Intel opens in 0s!
      lastGoodOsmFallback(label, lat, lon)?.let { diskCached ->
        val matchesArea =
          LastGoodSpotCache.areaKey(diskCached.latitude, diskCached.longitude) ==
            LastGoodSpotCache.areaKey(lat, lon) ||
            hypot(diskCached.latitude - lat, diskCached.longitude - lon) <= 0.35 ||
            diskCached.locationName.equals(label, ignoreCase = true)
        if (matchesArea && LastGoodSpotCache.isOsmQuality(diskCached)) {
          locationIntelCache[cacheKey] = diskCached
          _waterBodyIntelState.value = UiState.Success(diskCached)
          if (diskCached.species.isNotEmpty()) return
        }
      }
    }
    activeIntelJob?.cancel()
    activeIntelJob =
      viewModelScope.launch {
        var online = offlineManager.checkOnlineNow()
        if (!online) {
          delay(2_000)
          online = offlineManager.checkOnlineNow()
        }
        if (!online) {
          if (LastGoodSpotCache.isOsmQuality(displayedIntel())) {
            _statusBanner.value = "Signal dropped — still showing last good nearby waters."
            return@launch
          }
          lastGoodOsmFallback(label, lat, lon)?.let { cached ->
            applyIntelIfBetter(cached, cacheKey, "Offline — showing last good nearby waters for this area.")
            return@launch
          }
        }
        // Keep the last good OSM pins visible while a refresh is in flight.
        if (!LastGoodSpotCache.isOsmQuality(displayedIntel())) {
          _waterBodyIntelState.value = UiState.Loading
        }
        val result =
          guideAiRepository.fetchLocationWaterBodyIntel(label, lat, lon, weather) { partial ->
            applyIntelIfBetter(partial, cacheKey)
          }
        result.fold(
          onSuccess = { intel ->
            applyIntelIfBetter(intel, cacheKey, intel.nearbyWatersLookupNote?.takeIf { it.isNotBlank() })
          },
          onFailure = { err ->
            if (LastGoodSpotCache.isOsmQuality(displayedIntel())) {
              _statusBanner.value = SpotIntelFallback.SPECIES_NOTES_UNAVAILABLE
              return@fold
            }
            lastGoodOsmFallback(label, lat, lon)?.let { cached ->
              val noted =
                cached.copy(
                  nearbyWatersLookupNote =
                    cached.nearbyWatersLookupNote ?: SpotIntelFallback.noteForGeminiFailure(hasOsmWaters = true),
                )
              applyIntelIfBetter(
                noted,
                cacheKey,
                SpotIntelFallback.SPECIES_NOTES_UNAVAILABLE,
              )
              return@fold
            }
            // Never block Nearby Waters with a red App Check / Gemini card.
            applyIntelIfBetter(
              SpotIntelFallback.softIntel(
                locationLabel = label,
                lat = lat,
                lon = lon,
                weather = weather,
                waters = emptyList(),
                note = SpotIntelFallback.noteForGeminiFailure(
                  hasOsmWaters = false,
                  osmLookupError = err.localizedMessage,
                ),
              ),
              cacheKey,
            )
          },
        )
      }
  }

  fun refreshWeatherForChart(chart: WaterBodyChart = _selectedChart.value) {
    viewModelScope.launch {
      _isLoadingWeather.value = true
      val liveWeather = repository.fetchLiveWeather(chart.name, chart.centerLat, chart.centerLon)
      // Do not overwrite GPS/search weather if the user already left this preset chart
      // while the default-chart request was still in flight.
      if (isUsingPresetChart && _selectedChart.value.id == chart.id) {
        applyWeather(liveWeather, chart.centerLat, chart.centerLon)
        _waterBodyIntelState.value =
          UiState.Success(
            OfflineWaterBodyIntelBuilder.fromPresetChart(chart, liveWeather, _selectedPlanDayIndex.value)
          )
      }
      _isLoadingWeather.value = false
    }
  }

  fun refreshWeatherForActiveFocus() {
    val focus = _mapFocusTarget.value
    viewModelScope.launch {
      _isLoadingWeather.value = true
      val safeCoords = applyPrivacyCoords(focus.latitude, focus.longitude)
      val liveWeather = repository.fetchLiveWeather(focus.label, safeCoords.first, safeCoords.second)
      applyWeather(liveWeather, safeCoords.first, safeCoords.second)
      _isLoadingWeather.value = false
      if (isUsingPresetChart) {
        _waterBodyIntelState.value =
          UiState.Success(
            OfflineWaterBodyIntelBuilder.fromPresetChart(_selectedChart.value, _weather.value, _selectedPlanDayIndex.value)
          )
      }
      _statusBanner.value =
        if (_weather.value.isLive) "Updated live weather, tide & solunar for ${focus.label}."
        else "Offline — showing cached/astronomical tide & solunar for ${focus.label}."
    }
  }

  fun refreshWeatherWithGps(context: Context) {
    val coords = repository.resolveCoarseLocation(context)
    if (coords == null) {
      _actionError.value = "Location unavailable. Showing selected water body forecast."
      refreshWeatherForChart(_selectedChart.value)
      return
    }
    focusMapOnGps(context)
  }

  fun resolveGpsCoordinates(context: Context): Pair<Double, Double>? =
    repository.resolveCoarseLocation(context)

  fun setCatchPreFill(preFill: CatchDraftPreFill?) {
    _catchDraftPreFill.value = preFill
  }

  private fun buildFishingHistorySummary(pastCatches: List<CatchRecord>, locationLabel: String): String {
    if (pastCatches.isEmpty()) {
      return "No catches logged yet in the angler's vault."
    }
    val speciesCounts =
      pastCatches
        .groupingBy { it.speciesName }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(5)
        .joinToString(", ") { "${it.key} (${it.value})" }
    val pb = pastCatches.filter { it.weightLbs != null }.maxByOrNull { it.weightLbs ?: 0.0 }
    val topLures =
      pastCatches
        .map { it.lure.trim() }
        .filter { it.isNotBlank() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(3)
        .joinToString(", ") { it.key }
    val localCatchesCount =
      pastCatches.count {
        it.locationName.contains(locationLabel.substringBefore(","), ignoreCase = true)
      }
    return buildString {
      append("${pastCatches.size} total logged catches")
      if (localCatchesCount > 0) append(" ($localCatchesCount near $locationLabel)")
      append("; top species: $speciesCounts")
      pb?.let { append("; PB ${it.speciesName} ${it.weightLbs} lb") }
      if (topLures.isNotBlank()) append("; proven lures: $topLures")
    }
  }

  fun identifyFishPhoto(context: Context, uri: Uri) {
    if (!canAccessFeature(ProFeature.AI_GUIDE_AND_VISION)) {
      openProPaywall(ProFeature.AI_GUIDE_AND_VISION)
      return
    }
    viewModelScope.launch {
      val speciesNames = fishSpecies.value.map { it.commonName }
      val focus = _mapFocusTarget.value
      val liveWeather = _weather.value
      val localSpecies =
        (_waterBodyIntelState.value as? UiState.Success)?.data?.species?.map { it.speciesName }.orEmpty()
      val pastCatches = (catchesState.value as? UiState.Success)?.data.orEmpty()

      val sonarReading = sonarState.value.reading
      val effectiveWaterTemp = sonarReading.waterTempF ?: liveWeather.estimatedWaterTempF
      val sonarSuffix =
        buildString {
          sonarReading.depthFt?.let { append(", Live Sonar Depth ${String.format("%.1f", it)} ft") }
          sonarReading.waterTempF?.let { append(", Transducer Temp ${String.format("%.1f", it)}°F") }
        }
      val safeCoords = applyPrivacyCoords(focus.latitude, focus.longitude)

      val weatherSummary =
        "Air ${liveWeather.airTempF.roundToInt()}°F, Water ${effectiveWaterTemp.roundToInt()}°F, " +
          "${liveWeather.conditionLabel}, Wind ${liveWeather.windSpeedMph.roundToInt()} mph ${liveWeather.windDirection}, " +
          "Pressure ${liveWeather.pressureInHg} inHg (${liveWeather.pressureTrend}, ${liveWeather.frontPhase}), " +
          "Moon ${liveWeather.moonPhase}, Bite Score ${liveWeather.biteScore}/100$sonarSuffix"

      // If offline right now, queue photo durably for automatic AI ID once signal returns
      if (!offlineManager.checkOnlineNow()) {
        val queued =
          offlineManager.enqueuePendingFishScan(
            photoUri = uri,
            locationLabel = focus.label,
            latitude = safeCoords.first,
            longitude = safeCoords.second,
            weatherSummary = weatherSummary,
          )
        _fishIdState.value = FishIdUiState.Idle
        if (queued != null) {
          _statusBanner.value =
            "Offline — fish photo saved to Pending AI ID Queue. It will auto-identify when signal returns."
        } else {
          _actionError.value = "Could not queue offline photo. Use the Offline Visual Trait Matcher below."
        }
        return@launch
      }

      _fishIdState.value = FishIdUiState.Identifying
      val historySummary = buildFishingHistorySummary(pastCatches, focus.label)

      val result =
        visionRepository.identifyFishFromUri(
          context = context,
          photoUri = uri,
          knownSpeciesHint = speciesNames,
          visionContext =
            FishVisionContext(
              locationLabel = focus.label,
              latitude = safeCoords.first,
              longitude = safeCoords.second,
              localSpeciesHint = localSpecies,
              weatherSummary = weatherSummary,
              fishingHistorySummary = historySummary,
            ),
        )
      result.fold(
        onSuccess = { id ->
          val matched =
            if (!id.isFishDetected) {
              null
            } else {
              fishSpecies.value.firstOrNull {
                it.commonName.equals(id.speciesName, ignoreCase = true)
              }
                ?: fishSpecies.value.firstOrNull {
                  it.commonName.contains(id.speciesName, ignoreCase = true) ||
                    id.speciesName.contains(it.commonName, ignoreCase = true)
                }
            }
          _fishIdState.value = FishIdUiState.Identified(id, matched, uri)
          if (id.isFishDetected) {
            val scanItem =
              FishScanHistoryItem(
                id = "${System.currentTimeMillis()}_${id.speciesName}",
                photoUri = uri,
                result = id,
                matchedDatabaseSpecies = matched,
                locationLabel = focus.label,
              )
            _fishScanHistory.value =
              (listOf(scanItem) + _fishScanHistory.value.filterNot { it.photoUri == uri }).take(10)
          }
        },
        onFailure = { err ->
          val likelyNetwork =
            !offlineManager.checkOnlineNow() ||
              err is java.io.IOException ||
              (err.localizedMessage?.contains("Unable to resolve host", ignoreCase = true) == true) ||
              (err.localizedMessage?.contains("network", ignoreCase = true) == true) ||
              (err.localizedMessage?.contains("timeout", ignoreCase = true) == true)
          if (likelyNetwork) {
            offlineManager.enqueuePendingFishScan(
              photoUri = uri,
              locationLabel = focus.label,
              latitude = safeCoords.first,
              longitude = safeCoords.second,
              weatherSummary = weatherSummary,
            )
            _fishIdState.value = FishIdUiState.Idle
            _statusBanner.value =
              "Weak signal — photo saved to Pending AI ID Queue for automatic identification once reconnected."
          } else {
            _fishIdState.value =
              FishIdUiState.Error(err.localizedMessage ?: "Failed to identify fish from photo.")
          }
        },
      )
    }
  }

  fun selectPreviousFishScan(item: FishScanHistoryItem) {
    _fishIdState.value =
      FishIdUiState.Identified(
        result = item.result,
        matchedDatabaseSpecies = item.matchedDatabaseSpecies,
        photoUri = item.photoUri,
      )
  }

  fun resetFishId() {
    _fishIdState.value = FishIdUiState.Idle
  }

  fun askVoiceFishingGuide(
    context: Context,
    query: String,
    attachedPhotoUri: Uri? = null,
    onAdviceReady: (FishingGuideAdvice) -> Unit = {},
  ) {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return
    viewModelScope.launch {
      _voiceGuideState.value = VoiceGuideUiState.Thinking
      val rawGps = repository.resolveCoarseLocation(context)
      val gps = rawGps?.let { applyPrivacyCoords(it.first, it.second) }
      val tackle = (tackleState.value as? UiState.Success)?.data.orEmpty()
      val catches = (catchesState.value as? UiState.Success)?.data.orEmpty()
      val community = (communityState.value as? UiState.Success)?.data.orEmpty()

      val result =
        guideAiRepository.askGuide(
          context = context,
          userQuery = trimmed,
          currentWeather = _weather.value,
          selectedChart = _selectedChart.value,
          gpsCoords = gps,
          ownedTackle = tackle,
          recentCatches = catches,
          communityReports = community,
          attachedPhotoUri = attachedPhotoUri,
        )
      result.fold(
        onSuccess = { advice ->
          val item =
            GuideTurnItem(
              id = "${System.currentTimeMillis()}_${_guideHistory.value.size}",
              userQuery = trimmed,
              photoUri = attachedPhotoUri,
              advice = advice,
            )
          _guideHistory.value = listOf(item) + _guideHistory.value
          _voiceGuideState.value = VoiceGuideUiState.Idle
          onAdviceReady(advice)
        },
        onFailure = { err ->
          _voiceGuideState.value =
            VoiceGuideUiState.Error(
              err.localizedMessage ?: "Failed to reach AnglerIQ AI Guide. Please try again."
            )
        },
      )
    }
  }

  fun dismissVoiceGuideError() {
    _voiceGuideState.value = VoiceGuideUiState.Idle
  }

  fun saveCatch(
    context: Context,
    record: CatchRecord,
    pickedPhotoUri: Uri?,
    fuzzCommunityCoords: Boolean,
    onError: (String) -> Unit = {},
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      val localPath =
        if (pickedPhotoUri != null) repository.copyPhotoToLocalStorage(context, pickedPhotoUri)
        else record.localPhotoPath

      val effectiveShare = record.sharedToCommunity && isSignedIn && !_isLocationPrivate.value
      val effectiveFuzz = fuzzCommunityCoords || _isLocationPrivate.value
      val res =
        repository.addCatch(
          userId = currentUserId,
          record = record.copy(localPhotoPath = localPath, sharedToCommunity = effectiveShare),
          anglerDisplayName = currentUserName,
          fuzzCommunityCoords = effectiveFuzz,
        )
      res.fold(
        onSuccess = {
          if (isSignedIn && !offlineManager.checkOnlineNow()) {
            _pendingCloudSyncCount.value = _pendingCloudSyncCount.value + 1
            _statusBanner.value = "Saved offline — queued to auto-sync once cell signal returns."
          } else {
            _statusBanner.value =
              if (effectiveShare) "Catch saved & shared poach-proof to Community."
              else "Catch saved to your private local vault."
          }
          onDone()
        },
        onFailure = { e ->
          val msg = e.localizedMessage ?: "Could not save catch."
          _actionError.value = msg
          onError(msg)
        },
      )
    }
  }

  fun deleteCatch(catchId: String) {
    viewModelScope.launch {
      repository.deleteCatch(currentUserId, catchId).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not delete catch."
      }
    }
  }

  fun saveWaypoint(pin: WaypointPin, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      val localOnly = _isLocationPrivate.value
      repository.addWaypoint(currentUserId, pin, keepLocalOnly = localOnly).fold(
        onSuccess = {
          if (localOnly) {
            _statusBanner.value = "Waypoint '${pin.name}' saved strictly on-device (Zero-Leak Vault)."
          } else if (isSignedIn && !offlineManager.checkOnlineNow()) {
            _pendingCloudSyncCount.value = _pendingCloudSyncCount.value + 1
            _statusBanner.value = "Waypoint '${pin.name}' saved offline — queued for cloud sync."
          } else {
            _statusBanner.value = "Waypoint '${pin.name}' saved offline & synced."
          }
          onDone()
        },
        onFailure = { e -> _actionError.value = e.localizedMessage ?: "Could not save waypoint." },
      )
    }
  }

  fun toggleWaypointKind(waypointId: String, nextKind: String) {
    viewModelScope.launch {
      repository.updateWaypointStatus(currentUserId, waypointId, nextKind).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not update waypoint."
      }
    }
  }

  fun quickOneTapLogCatch(
    context: Context,
    speciesName: String? = null,
    useChartCenter: Boolean = false,
  ) {
    viewModelScope.launch {
      val rawGps = repository.resolveCoarseLocation(context)
      val focus = _mapFocusTarget.value
      val chart = _selectedChart.value
      val rawLat =
        if (useChartCenter) chart.centerLat else rawGps?.first ?: focus.latitude
      val rawLon =
        if (useChartCenter) chart.centerLon else rawGps?.second ?: focus.longitude
      val safeCoords = applyPrivacyCoords(rawLat, rawLon)

      val liveWeather = _weather.value
      val sonar = sonarState.value.reading
      val waterTempF = sonar.waterTempF ?: liveWeather.estimatedWaterTempF
      val depthFtLong = sonar.depthFt?.roundToInt()?.toLong()
      val deepWater = (sonar.depthFt ?: 0.0) >= 18.0

      val inferredSpecies =
        speciesName?.takeIf { it.isNotBlank() }
          ?: (_waterBodyIntelState.value as? UiState.Success)?.data?.species?.firstOrNull()?.speciesName
          ?: (catchesState.value as? UiState.Success)?.data?.firstOrNull()?.speciesName
          ?: "Quick Catch"

      val locationLabel =
        if (useChartCenter) chart.name
        else if (_isLocationPrivate.value) "Private Vault Spot"
        else focus.label

      val relX = (0.5 + (safeCoords.second - chart.centerLon) / 0.02).coerceIn(0.08, 0.92)
      val relY = (0.5 - (safeCoords.first - chart.centerLat) / 0.02).coerceIn(0.08, 0.92)
      val autoNotes =
        buildString {
          append("[C&R] 1-Tap Auto-Tagged: ")
          append("${liveWeather.conditionLabel}, Air ${liveWeather.airTempF.roundToInt()}°F, ")
          append("Water ${waterTempF.roundToInt()}°F")
          if (sonar.waterTempF != null) append(" (Sonar)")
          depthFtLong?.let { append(", Depth ${it} ft") }
          append(", Baro ${liveWeather.pressureInHg} inHg (${liveWeather.pressureTrend}), ")
          append("Wind ${liveWeather.windSpeedMph.roundToInt()} mph ${liveWeather.windDirection}, ")
          append("Tide ${liveWeather.tideForecast.stage}, Moon ${liveWeather.moonPhase}")
        }

      val record =
        CatchRecord(
          speciesName = inferredSpecies,
          locationName = locationLabel,
          latitude = safeCoords.first,
          longitude = safeCoords.second,
          mapChartId = chart.id,
          relX = relX,
          relY = relY,
          deepWater = deepWater,
          depthFt = depthFtLong,
          waterTempF = waterTempF,
          weatherCondition = liveWeather.conditionLabel,
          airTempF = liveWeather.airTempF,
          windSpeedMph = liveWeather.windSpeedMph,
          windDirection = liveWeather.windDirection,
          pressureInHg = liveWeather.pressureInHg,
          pressureTrend = liveWeather.pressureTrend,
          moonPhase = liveWeather.moonPhase,
          notes = autoNotes,
          sharedToCommunity = false,
          caughtAtMillis = System.currentTimeMillis(),
        )

      repository
        .addCatch(
          userId = currentUserId,
          record = record,
          anglerDisplayName = currentUserName,
          fuzzCommunityCoords = true,
        )
        .fold(
          onSuccess = {
            if (isSignedIn && !offlineManager.checkOnlineNow()) {
              _pendingCloudSyncCount.value = _pendingCloudSyncCount.value + 1
            }
            _statusBanner.value =
              "1-Tap Logged: $inferredSpecies (${waterTempF.roundToInt()}°F water • ${liveWeather.pressureInHg} inHg • ${liveWeather.tideForecast.stage})"
          },
          onFailure = { e ->
            _actionError.value = e.localizedMessage ?: "Could not log 1-tap catch."
          },
        )
    }
  }

  fun importGpxWaypoints(context: Context, uri: Uri) {
    viewModelScope.launch {
      val displayName =
        uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "GPX File" } ?: "GPX File"
      val parsed = GpxWaypointParser.parseFromUri(context, uri, _selectedChart.value, displayName)
      parsed.fold(
        onSuccess = { importRes ->
          if (importRes.waypoints.isEmpty()) {
            _actionError.value =
              "No valid GPX waypoints (<wpt> or <rtept>) found in '$displayName'."
            return@fold
          }
          var savedCount = 0
          val localOnly = _isLocationPrivate.value
          importRes.waypoints.forEach { pin ->
            val res = repository.addWaypoint(currentUserId, pin, keepLocalOnly = localOnly)
            if (res.isSuccess) savedCount++
          }
          val first = importRes.waypoints.first()
          isUsingPresetChart = false
          _mapFocusTarget.value =
            MapFocusTarget(
              label = first.name,
              latitude = first.latitude,
              longitude = first.longitude,
              zoom = 13.0,
              version = _mapFocusTarget.value.version + 1,
            )
          if (isSignedIn && !offlineManager.checkOnlineNow() && savedCount > 0) {
            _pendingCloudSyncCount.value = _pendingCloudSyncCount.value + savedCount
          }
          _statusBanner.value =
            "Imported $savedCount GPX waypoint${if (savedCount == 1) "" else "s"} to your offline vault."
        },
        onFailure = { err ->
          _actionError.value =
            err.localizedMessage ?: "Could not parse GPX file. Verify it is valid GPX XML."
        },
      )
    }
  }

  private val processedTripPayloads = mutableSetOf<String>()

  fun importDesktopTripPlan(context: Context, payloadOrLink: String) {
    val key = payloadOrLink.trim()
    if (key.isBlank() || !processedTripPayloads.add(key)) return
    viewModelScope.launch {
      try {
        val raw = payloadOrLink.trim()
        val jsonText =
          when {
            raw.startsWith("angleriq://", ignoreCase = true) -> {
              val dataParam = android.net.Uri.parse(raw).getQueryParameter("data")
                ?: throw IllegalArgumentException("Missing trip data parameter.")
              String(
                android.util.Base64.decode(
                  dataParam,
                  android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                ),
                Charsets.UTF_8,
              )
            }
            raw.startsWith("{") -> raw
            else ->
              String(
                android.util.Base64.decode(
                  raw,
                  android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                ),
                Charsets.UTF_8,
              )
          }
        val obj = org.json.JSONObject(jsonText)
        val tripName = obj.optString("tripName", "Desktop Trip").ifBlank { "Desktop Trip" }
        val spotsArr = obj.optJSONArray("spots") ?: org.json.JSONArray()
        val baitsArr = obj.optJSONArray("baits") ?: org.json.JSONArray()
        val baitsList = (0 until baitsArr.length()).mapNotNull { baitsArr.optString(it).takeIf { b -> b.isNotBlank() } }
        val baitSuffix = if (baitsList.isNotEmpty()) " | Baits: ${baitsList.joinToString(", ")}" else ""

        var savedCount = 0
        var firstLat: Double? = obj.optDouble("targetLat").takeIf { !it.isNaN() }
        var firstLon: Double? = obj.optDouble("targetLon").takeIf { !it.isNaN() }
        val localOnly = _isLocationPrivate.value

        for (i in 0 until spotsArr.length().coerceAtMost(50)) {
          val s = spotsArr.optJSONObject(i) ?: continue
          val lat = s.optDouble("lat")
          val lon = s.optDouble("lon")
          if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
          if (firstLat == null) firstLat = lat
          if (firstLon == null) firstLon = lon
          val category = s.optString("category", "Spot")
          val name = s.optString("name", "Spot ${i + 1}").ifBlank { "Spot ${i + 1}" }
          val notes = s.optString("notes", "")
          val pin =
            WaypointPin(
              id = "dt_${System.currentTimeMillis()}_$i",
              mapChartId = _selectedChart.value.id,
              name = "[$category] $name",
              notes = "$notes$baitSuffix".trim(),
              latitude = lat,
              longitude = lon,
            )
          val res = repository.addWaypoint(currentUserId, pin, keepLocalOnly = localOnly)
          if (res.isSuccess) savedCount++
        }

        if (firstLat != null && firstLon != null) {
          isUsingPresetChart = false
          _mapFocusTarget.value =
            MapFocusTarget(
              label = tripName,
              latitude = firstLat,
              longitude = firstLon,
              zoom = 13.0,
              version = _mapFocusTarget.value.version + 1,
            )
          val liveWeather = repository.fetchLiveWeather(tripName, firstLat, firstLon)
          applyWeather(liveWeather, firstLat, firstLon)
          fetchDynamicWaterBodyIntel(tripName, firstLat, firstLon, liveWeather, forceRefresh = false)
        }
        _statusBanner.value =
          "Synced '$tripName' from desktop ($savedCount spot${if (savedCount == 1) "" else "s"})$baitSuffix"
      } catch (e: Exception) {
        _actionError.value =
          "Could not import desktop trip plan: ${e.localizedMessage ?: "Invalid format"}"
      }
    }
  }

  fun exportWaypointsToGpx(context: Context): Uri? {
    val allPins = (waypointsState.value as? UiState.Success)?.data.orEmpty()
    if (allPins.isEmpty()) {
      _actionError.value = "Drop or import at least one waypoint before exporting GPX."
      return null
    }
    val uri = GpxWaypointParser.exportWaypointsToGpxUri(context, allPins)
    if (uri == null) {
      _actionError.value = "Could not build GPX export file."
    }
    return uri
  }

  fun deleteWaypoint(waypointId: String) {
    viewModelScope.launch {
      repository.deleteWaypoint(currentUserId, waypointId).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not delete waypoint."
      }
    }
  }

  suspend fun identifyLurePhoto(context: Context, uri: Uri): Result<LureVisionIdentification> {
    if (!canAccessFeature(ProFeature.AI_GUIDE_AND_VISION)) {
      openProPaywall(ProFeature.AI_GUIDE_AND_VISION)
      return Result.failure(IllegalStateException("AnglerIQ Pro required for AI Lure Vision."))
    }
    return guideAiRepository.identifyLureFromUri(context, uri)
  }

  fun saveTackle(item: TackleItem, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      repository.addTackle(currentUserId, item).fold(
        onSuccess = {
          _statusBanner.value = "Added ${item.name} to Tacklebox."
          onDone()
        },
        onFailure = { e -> _actionError.value = e.localizedMessage ?: "Could not add tackle." },
      )
    }
  }

  fun updateTackleQuantity(tackleId: String, newQty: Long) {
    viewModelScope.launch {
      repository.updateTackleQuantity(currentUserId, tackleId, newQty).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not update stock count."
      }
    }
  }

  fun deleteTackle(tackleId: String) {
    viewModelScope.launch {
      repository.deleteTackle(currentUserId, tackleId).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not remove tackle item."
      }
    }
  }

  fun saveGuideTrip(trip: GuideTrip, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      repository.addGuideTrip(currentUserId, trip).fold(
        onSuccess = {
          _statusBanner.value = "Charter / Guide trip saved."
          onDone()
        },
        onFailure = { e -> _actionError.value = e.localizedMessage ?: "Could not save trip." },
      )
    }
  }

  fun deleteGuideTrip(tripId: String) {
    viewModelScope.launch {
      repository.deleteGuideTrip(currentUserId, tripId).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not delete guide trip."
      }
    }
  }

  fun toggleCommunityLike(post: CommunityCatchPost) {
    viewModelScope.launch {
      repository.toggleCommunityLike(post).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not update like."
      }
    }
  }

  fun deleteCommunityPost(postId: String) {
    viewModelScope.launch {
      repository.deleteCommunityPost(postId).onFailure { e ->
        _actionError.value = e.localizedMessage ?: "Could not remove community post."
      }
    }
  }

  fun blockUser(blockedUid: String) {
    viewModelScope.launch {
      repository.blockUser(blockedUid).fold(
        onSuccess = { _statusBanner.value = "User blocked. Their posts are now hidden." },
        onFailure = { e -> _actionError.value = e.localizedMessage ?: "Could not block user." },
      )
    }
  }

  fun reportContent(
    targetType: String,
    targetId: String,
    targetAuthorId: String? = null,
    reason: String,
  ) {
    viewModelScope.launch {
      repository.reportContent(targetType, targetId, targetAuthorId, reason).fold(
        onSuccess = { _statusBanner.value = "Report submitted for review. Thank you." },
        onFailure = { e -> _actionError.value = e.localizedMessage ?: "Could not submit report." },
      )
    }
  }

  fun deleteAccountAndData(
    onDeleted: () -> Unit,
    onRequireReauth: () -> Unit,
  ) {
    viewModelScope.launch {
      repository.deleteAccountAndCloudData().fold(
        onSuccess = {
          _statusBanner.value = "Your account and cloud data have been deleted."
          onDeleted()
        },
        onFailure = { e ->
          val msg = e.localizedMessage ?: ""
          if (msg.contains("recent", ignoreCase = true) ||
            e is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
          ) {
            onRequireReauth()
          } else {
            _actionError.value = msg.ifBlank { "Could not delete account right now." }
          }
        },
      )
    }
  }

  fun computeTideCurrentTimeline(
    chart: WaterBodyChart,
    dayOffset: Int = 0,
  ): List<TideCurrentStep> {
    val clampedDay = dayOffset.coerceIn(0, 9)
    val targetMillis = System.currentTimeMillis() + clampedDay * 86_400_000L
    val (_, moonIllum) = SolunarCalculator.calculateMoonPhase(targetMillis)
    val springBoost = if (moonIllum >= 80 || moonIllum <= 18) 1.28 else 0.96
    val lunarCycleHours = 12.42
    val phaseOffsetHours = ((chart.centerLon % 30.0) / 30.0) * 2.0
    val baseLatFactor = abs(chart.centerLat % 3.0)
    val windMph = _weather.value.dailyForecasts.getOrNull(clampedDay)?.windSpeedMph ?: _weather.value.windSpeedMph
    val windShiftBase = ((windMph - 6.0) * 0.04).coerceIn(-0.4, 0.9)

    val hours = if (clampedDay == 0) (0..12 step 2) else (4..22 step 2)
    return hours.map { hr ->
      val elapsedHours =
        if (clampedDay == 0) {
          hr.toDouble()
        } else {
          val cal = java.util.Calendar.getInstance()
          val currentHourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY)
          (clampedDay * 24.0) + (hr - currentHourOfDay)
        }
      val rad = ((elapsedHours + phaseOffsetHours) / (lunarCycleHours / 2.0)) * PI + baseLatFactor
      val windShift = ((windShiftBase * sin(rad + 0.3)) * 10.0).roundToInt() / 10.0
      val height = ((2.4 * springBoost * sin(rad) + 3.0 + windShift) * 10.0).roundToInt() / 10.0
      val knots =
        ((abs(sin(rad + 0.6)) * (if (chart.tidalWater) 2.3 * springBoost else 0.8)) * 10.0)
          .roundToInt() / 10.0
      val baseCfs = if (chart.tidalWater) 450 else 1350
      val riverCfs = (baseCfs + (knots * 820) + (sin(rad) * 280)).roundToInt().coerceAtLeast(180)
      val isSlack = knots < 0.55
      val flow =
        if (!chart.tidalWater) {
          if (sin(rad) >= 0) "Dam Release / Eddy" else "Gentle Basin Drift"
        } else {
          if (sin(rad + 0.4) >= 0) "Incoming Flood" else "Outgoing Ebb"
        }
      val outlook =
        when {
          knots in 0.6..1.8 -> "Peak Feeding Current"
          knots > 1.8 -> "Strong Velocity — Fish Seams"
          else -> "Slack Transition Window"
        }
      val label =
        if (clampedDay == 0) {
          if (hr == 0) "Now" else "+${hr}h"
        } else {
          val h12 = if (hr % 12 == 0) 12 else hr % 12
          val amPm = if (hr >= 12) "PM" else "AM"
          "$h12:00 $amPm"
        }
      TideCurrentStep(
        hourOffset = hr,
        timeLabel = label,
        tideHeightFt = height.coerceAtLeast(0.2),
        currentKnots = knots,
        riverDischargeCfs = riverCfs,
        windShiftFt = windShift,
        isSlackWindow = isSlack,
        flowDirection = flow,
        biteOutlook = outlook,
      )
    }
  }

  fun recommendLures(
    tackleItems: List<TackleItem>,
    waterClarity: String,
    deepWater: Boolean,
    hasSeaweed: Boolean,
    weatherCond: WeatherConditions,
    pastCatches: List<CatchRecord> = emptyList(),
    waterIntel: WaterBodyIntelligence? = null,
  ): List<LureRecommendation> {
    val targetDepthKey = if (deepWater) "DEEP" else "SHALLOW"
    val clarityKey = waterClarity.uppercase()
    val overcastOrLowLight =
      weatherCond.cloudCoverPercent >= 60 ||
        weatherCond.conditionLabel.contains("Cloud", true) ||
        weatherCond.conditionLabel.contains("Overcast", true) ||
        weatherCond.conditionLabel.contains("Rain", true) ||
        weatherCond.conditionLabel.contains("Fog", true)
    val postFrontCold =
      weatherCond.frontPhase.contains("After", true) || weatherCond.pressureTrend == "Rising"
    val windy = weatherCond.windSpeedMph >= 10.0
    val waterTempF = waterIntel?.waterConditions?.waterTempF
    val coldWater = waterTempF != null && waterTempF < 56.0
    val waterLabel = waterIntel?.locationName ?: weatherCond.locationLabel
    val skyLabel =
      if (overcastOrLowLight) "cloudy/low-light (${weatherCond.cloudCoverPercent}% clouds)"
      else "bright sky (${weatherCond.cloudCoverPercent}% clouds)"

    val colorAdvice =
      when {
        clarityKey == "MURKY" -> "Chartreuse, Black/Blue, or Gold flash for high silhouette"
        clarityKey == "STAINED" && overcastOrLowLight ->
          "Chartreuse/White, Dark Copper, or Black/Blue"
        clarityKey == "STAINED" -> "Chartreuse/Shad, Red Craw, or Gold-backed patterns"
        clarityKey == "CLEAR" && !overcastOrLowLight ->
          "Translucent Ghost Shad, Watermelon Red, or Natural Silver"
        else -> "Natural Green Pumpkin, Pearl White, or Olive"
      }

    val retrieveAdvice =
      when {
        postFrontCold || coldWater ->
          "Slow drag with 3–5s pauses near bottom structure"
        windy ->
          "Steady medium retrieve along wind-blown banks and points"
        deepWater -> "Slow hop and contour-drag along channel drop-offs"
        else -> "Twitch-pause cadence along shallow cover and shade lines"
      }

    val scoredOwned =
      tackleItems.map { item ->
        var score = 45
        val reasons = mutableListOf<String>()
        if (item.targetDepth == targetDepthKey || item.targetDepth == "MID") {
          score += 20
          reasons += if (deepWater) "reaches deep structure" else "stays in shallow strike zone"
        }
        if (hasSeaweed && item.weedless) {
          score += 22
          reasons += "weedless in grass"
        } else if (hasSeaweed && !item.weedless) {
          score -= 14
        }
        if (item.clarityMatch == clarityKey || item.clarityMatch == "ALL") {
          score += 10
          reasons += "fits $waterClarity water"
        }
        val matchingCatches =
          pastCatches.filter { c ->
            c.lure.isNotBlank() &&
              (c.lure.contains(item.name, ignoreCase = true) ||
                item.name.contains(c.lure, ignoreCase = true) ||
                c.lure.contains(item.category, ignoreCase = true))
          }
        val exactEnvCatches =
          matchingCatches.count {
            it.deepWater == deepWater && it.waterClarity.equals(waterClarity, ignoreCase = true)
          }
        if (matchingCatches.isNotEmpty()) {
          score += (matchingCatches.size * 4 + exactEnvCatches * 6).coerceAtMost(22)
          reasons += "${matchingCatches.size} logged catch${if (matchingCatches.size > 1) "es" else ""}"
        }
        LureRecommendation(
          item = item,
          title = "${item.name} (${item.colorPattern})",
          colorAdvice = colorAdvice,
          retrieveAdvice = retrieveAdvice,
          reason =
            if (reasons.isEmpty()) "Matches $waterLabel ($skyLabel, $waterClarity water)"
            else reasons.joinToString(" • ").replaceFirstChar { it.uppercase() },
          score = score.coerceIn(10, 99),
          pastCatchesCount = matchingCatches.size,
          lowStock = item.quantity <= 1L,
        )
      }.sortedByDescending { it.score }

    val curatedTop5 = buildList {
      if (hasSeaweed) {
        add(
          LureRecommendation(
            item = null,
            title = if (deepWater) "1/2 oz Heavy Punch Rig / Texas-Rigged Craw" else "Weedless Hollow Frog / Weightless Stickbait",
            colorAdvice =
              if (clarityKey == "CLEAR") "Watermelon Seed or Natural Frog"
              else "Black/Blue or Chartreuse Belly",
            retrieveAdvice =
              if (deepWater) "Punch through thick grass mats and shake on bottom for 3s"
              else "Walk-the-dog over vegetation pockets with 1–2s pauses in open holes",
            reason = "Weedless profile built for grass/seaweed in $waterClarity water under $skyLabel",
            score = 96,
          )
        )
      }
      add(
        LureRecommendation(
          item = null,
          title =
            if (clarityKey == "STAINED" || clarityKey == "MURKY") "3/8 oz Double-Willow Spinnerbait"
            else "1/2 oz Swim Jig + Paddle-Tail Trailer",
          colorAdvice =
            if (clarityKey == "CLEAR") "Translucent Shad or Sexy Shad"
            else "Chartreuse/White with Gold/Nickel blades",
          retrieveAdvice =
            if (windy) "Burn just under the surface along wind-blown shorelines and riprap"
            else "Slow-roll past timber, docks, and depth transitions keeping blades thumping",
          reason =
            "Strong flash & vibration for $waterClarity water and ${weatherCond.windSpeedMph.roundToInt()} mph ${weatherCond.windDirection} wind at $waterLabel",
          score = if (windy || clarityKey != "CLEAR") 95 else 89,
        )
      )
      add(
        LureRecommendation(
          item = null,
          title =
            if (deepWater) "3/8–1/2 oz Football Jig + Craw Trailer"
            else "1/4 oz Bladed Jig (ChatterBait) + Shad Trailer",
          colorAdvice =
            if (overcastOrLowLight || clarityKey != "CLEAR") "Black/Blue, Green Pumpkin Orange, or Fire Craw"
            else "Green Pumpkin Shad or Pearl",
          retrieveAdvice =
            if (deepWater) "Cast to channel ledges/points, drag slowly keeping constant bottom contact"
            else "Steady retrieve ticking tops of submerged brush/grass; pop free on snags",
          reason =
            "Adapts to ${weatherCond.frontPhase.lowercase()} (${weatherCond.pressureTrend.lowercase()} pressure) and $skyLabel",
          score = 93,
        )
      )
      add(
        LureRecommendation(
          item = null,
          title =
            if (postFrontCold || coldWater) "Suspending Jerkbait (3.5–4.5 in)"
            else "Squarebill Crankbait (1.5 / 2.5)",
          colorAdvice =
            if (clarityKey == "CLEAR") "Pro Blue, Ghost Minnow, or Chrome"
            else "Chartreuse Black Back or Red Craw",
          retrieveAdvice =
            if (postFrontCold || coldWater) "Twitch-twitch-pause for 4–8 seconds over 6–12 ft staging points"
            else "Deflect off rocks, stumps, and seawalls; pause briefly right after deflection",
          reason =
            if (postFrontCold || coldWater) "Triggers sluggish fish in post-front/cooler water under $skyLabel"
            else "Deflection triggers reaction strikes in $waterClarity water",
          score = 91,
        )
      )
      add(
        LureRecommendation(
          item = null,
          title =
            if (deepWater) "Drop-Shot Rig (3/16–1/4 oz) + 4\" Finesse Worm"
            else "Wacky-Rigged 5\" Stickbait or Ned Rig (1/10 oz)",
          colorAdvice =
            if (clarityKey == "CLEAR") "Morning Dawn, Watermelon, or Aaron's Magic"
            else "Black/Blue Flake or Junebug",
          retrieveAdvice =
            "Cast to isolated cover/docks or sonar marks; let fall on slack line and shake gently in place",
          reason = "High-percentage finesse cleanup bait when fish pressure up in $waterLabel",
          score = 88,
        )
      )
      if (!hasSeaweed) {
        add(
          LureRecommendation(
            item = null,
            title = "3/8 oz Texas-Rigged Creature Bait or Shakey Head",
            colorAdvice = colorAdvice,
            retrieveAdvice = "Pitch to dock pilings, laydowns, and rocky banks; hop 6 inches at a time",
            reason = "Covers bottom structure cleanly in $waterClarity water (${weatherCond.conditionLabel})",
            score = 86,
          )
        )
      }
    }

    val combined = mutableListOf<LureRecommendation>()
    combined.addAll(scoredOwned.take(5))
    for (candidate in curatedTop5) {
      if (combined.size >= 5) break
      val alreadyIncluded =
        combined.any { existing ->
          existing.title.contains(candidate.title.substringBefore(" ("), ignoreCase = true)
        }
      if (!alreadyIncluded) {
        combined.add(candidate)
      }
    }
    return combined.take(5)
  }

  private fun computePersonalAnalytics(
    catches: List<CatchRecord>,
    waypoints: List<WaypointPin>,
  ): PersonalAnalytics {
    val weights = catches.mapNotNull { it.weightLbs }
    val pbCatch = catches.filter { it.weightLbs != null }.maxByOrNull { it.weightLbs ?: 0.0 }
    val topSpecies =
      catches.groupingBy { it.speciesName }.eachCount().maxByOrNull { it.value }?.key ?: "—"
    val topLure =
      catches
        .filter { it.lure.isNotBlank() }
        .groupingBy { it.lure }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    val tempBands =
      catches
        .mapNotNull { it.waterTempF }
        .map { temp ->
          when {
            temp < 55.0 -> "Cold (<55°F)"
            temp < 68.0 -> "Cool (55–67°F)"
            temp < 78.0 -> "Prime (68–77°F)"
            else -> "Warm (78°F+)"
          }
        }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    val bestTimeWindow =
      catches
        .filter { it.caughtAtMillis > 0L }
        .map { rec ->
          val cal = java.util.Calendar.getInstance().apply { timeInMillis = rec.caughtAtMillis }
          when (cal.get(java.util.Calendar.HOUR_OF_DAY)) {
            in 5..9 -> "Dawn (5–9 AM)"
            in 10..15 -> "Midday (10 AM–3 PM)"
            in 16..20 -> "Dusk (4–8 PM)"
            else -> "Night"
          }
        }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    val bestClarity =
      catches
        .filter { it.waterClarity.isNotBlank() }
        .groupingBy { it.waterClarity }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    val bestPressure =
      catches
        .filter { it.pressureTrend.isNotBlank() }
        .groupingBy { it.pressureTrend }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    val bestWindDir =
      catches
        .filter { it.windDirection.isNotBlank() }
        .groupingBy { it.windDirection }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: "—"

    // Estimate standalone Catch Per Hour (FISH / HR) from fishing session clusters (4h gap = new session, min 1h/session)
    val catchPerHour =
      if (catches.isEmpty()) {
        0.0
      } else {
        val sortedTimes = catches.map { it.caughtAtMillis }.filter { it > 0L }.sorted()
        var totalHours = 0.0
        if (sortedTimes.isEmpty()) {
          totalHours = catches.size * 1.5
        } else {
          var sessionStart = sortedTimes.first()
          var sessionEnd = sortedTimes.first()
          for (i in 1 until sortedTimes.size) {
            val t = sortedTimes[i]
            if (t - sessionEnd <= 4 * 3_600_000L) {
              sessionEnd = t
            } else {
              totalHours += ((sessionEnd - sessionStart) / 3_600_000.0).coerceAtLeast(1.0)
              sessionStart = t
              sessionEnd = t
            }
          }
          totalHours += ((sessionEnd - sessionStart) / 3_600_000.0).coerceAtLeast(1.0)
        }
        ((catches.size / totalHours.coerceAtLeast(1.0)) * 100.0).roundToInt() / 100.0
      }

    val gameplan =
      if (catches.isEmpty()) {
        "Log catches to unlock your personal weekend bite pattern — no sonar puck needed."
      } else {
        val depthLabel = if (catches.count { it.deepWater } >= catches.size / 2) "deep drop-offs" else "shallow cover"
        val lureText = if (topLure != "—") topLure else "your confidence bait"
        "Target $topSpecies in $depthLabel ($bestClarity water, $bestWindDir wind) during $bestTimeWindow using $lureText."
      }

    val releasedCount = catches.count { it.isCatchAndRelease() }
    val keptCount = catches.size - releasedCount
    val releaseRate = if (catches.isEmpty()) 100 else ((releasedCount * 100.0) / catches.size).roundToInt()

    val startOfToday =
      java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }.timeInMillis
    val todayKeptBySpecies =
      catches
        .filter { !it.isCatchAndRelease() && it.caughtAtMillis >= startOfToday }
        .groupingBy { it.speciesName.trim() }
        .eachCount()

    val distinctSpecies = catches.map { it.speciesName.trim() }.filter { it.isNotBlank() }.distinct().size
    val photoVerifiedCount = catches.count { !it.localPhotoPath.isNullOrBlank() }
    val earnedBadges =
      listOf(
        AnglerBadge(
          id = "first_catch",
          title = "First Cast Logged",
          subtitle = "Record your first catch in the digital diary",
          unlocked = catches.isNotEmpty(),
        ),
        AnglerBadge(
          id = "conservationist",
          title = "Catch & Release Steward",
          subtitle = "Log 3+ released catches (80%+ release rate)",
          unlocked = releasedCount >= 3 && releaseRate >= 80,
        ),
        AnglerBadge(
          id = "species_explorer",
          title = "Multi-Species Explorer",
          subtitle = "Catch 3+ different fish species",
          unlocked = distinctSpecies >= 3,
        ),
        AnglerBadge(
          id = "trophy_hunter",
          title = "Trophy Class",
          subtitle = "Land a catch 5.0 lbs+ or 20 in+",
          unlocked = catches.any { (it.weightLbs ?: 0.0) >= 5.0 || (it.lengthIn ?: 0.0) >= 20.0 },
        ),
        AnglerBadge(
          id = "photo_verified",
          title = "AI Verified Angler",
          subtitle = "Log a photo-documented catch",
          unlocked = photoVerifiedCount >= 1,
        ),
        AnglerBadge(
          id = "structure_scout",
          title = "Structure Scout",
          subtitle = "Pin 2+ fishing waypoints on the map",
          unlocked = waypoints.size >= 2,
        ),
      )

    return PersonalAnalytics(
      totalCatches = catches.size,
      speciesCount = distinctSpecies,
      releasedCount = releasedCount,
      keptCount = keptCount,
      releaseRatePercent = releaseRate,
      todayKeptBySpecies = todayKeptBySpecies,
      earnedBadges = earnedBadges,
      personalBestWeightLbs = pbCatch?.weightLbs,
      personalBestSpecies = pbCatch?.speciesName ?: "—",
      averageWeightLbs =
        if (weights.isNotEmpty()) ((weights.average() * 10.0).roundToInt() / 10.0) else null,
      catchPerHour = catchPerHour,
      bestWindDirection = bestWindDir,
      topSpecies = topSpecies,
      topLure = topLure,
      deepCatches = catches.count { it.deepWater },
      shallowCatches = catches.count { !it.deepWater },
      seaweedCatches = catches.count { it.hasSeaweed },
      cleanBottomCatches = catches.count { !it.hasSeaweed },
      fishedWaypoints = waypoints.count { it.waypointKind == "FISHED" },
      wantToFishWaypoints = waypoints.count { it.waypointKind == "WANT_TO_FISH" },
      bestTempBand = tempBands,
      bestTimeWindow = bestTimeWindow,
      bestClarity = bestClarity,
      bestPressureTrend = bestPressure,
      actionableGameplan = gameplan,
    )
  }

  fun createCatchesExportUri(context: Context, catches: List<CatchRecord>, format: String): Uri? {
    return try {
      val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
      val ext = if (format.equals("JSON", ignoreCase = true)) "json" else "csv"
      val file = java.io.File(dir, "angleriq_vault_export_${System.currentTimeMillis()}.$ext")
      if (ext == "json") {
        val arr = org.json.JSONArray()
        catches.forEach { c ->
          arr.put(
            org.json.JSONObject().apply {
              put("speciesName", c.speciesName)
              put("weightLbs", c.weightLbs ?: org.json.JSONObject.NULL)
              put("lengthIn", c.lengthIn ?: org.json.JSONObject.NULL)
              put("locationName", c.locationName)
              put("latitude", c.latitude ?: org.json.JSONObject.NULL)
              put("longitude", c.longitude ?: org.json.JSONObject.NULL)
              put("lure", c.lure)
              put("rod", c.rod)
              put("reel", c.reel)
              put("line", c.line)
              put("deepWater", c.deepWater)
              put("depthFt", c.depthFt ?: org.json.JSONObject.NULL)
              put("hasSeaweed", c.hasSeaweed)
              put("waterClarity", c.waterClarity)
              put("waterTempF", c.waterTempF ?: org.json.JSONObject.NULL)
              put("windSpeedMph", c.windSpeedMph ?: org.json.JSONObject.NULL)
              put("windDirection", c.windDirection)
              put("pressureInHg", c.pressureInHg ?: org.json.JSONObject.NULL)
              put("pressureTrend", c.pressureTrend)
              put("moonPhase", c.moonPhase)
              put("sharedToCommunity", c.sharedToCommunity)
              put("caughtAtMillis", c.caughtAtMillis)
              put("notes", c.notes)
            }
          )
        }
        file.writeText(arr.toString(2))
      } else {
        fun esc(v: String): String = "\"${v.replace("\"", "\"\"")}\""
        val header =
          "species,weight_lbs,length_in,location,lat,lon,lure,deep_water,depth_ft,seaweed,clarity,water_temp_f,wind_mph,wind_dir,pressure_inhg,pressure_trend,moon_phase,vault_private,caught_at_ms,notes"
        val rows =
          catches.map { c ->
            listOf(
              esc(c.speciesName),
              c.weightLbs?.toString().orEmpty(),
              c.lengthIn?.toString().orEmpty(),
              esc(c.locationName),
              c.latitude?.toString().orEmpty(),
              c.longitude?.toString().orEmpty(),
              esc(c.lure),
              c.deepWater.toString(),
              c.depthFt?.toString().orEmpty(),
              c.hasSeaweed.toString(),
              esc(c.waterClarity),
              c.waterTempF?.toString().orEmpty(),
              c.windSpeedMph?.toString().orEmpty(),
              esc(c.windDirection),
              c.pressureInHg?.toString().orEmpty(),
              esc(c.pressureTrend),
              esc(c.moonPhase),
              (!c.sharedToCommunity).toString(),
              c.caughtAtMillis.toString(),
              esc(c.notes),
            ).joinToString(",")
          }
        file.writeText((listOf(header) + rows).joinToString("\n"))
      }
      androidx.core.content.FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
      )
    } catch (e: Exception) {
      Log.w(TAG, "Export failed", e)
      _actionError.value = "Could not create $format export file."
      null
    }
  }

  private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): Flow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallbackMessage, rootError)
        emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
      }

  companion object {
    private const val TAG = "AnglerVM"

    fun provideFactory(
      currentUserId: String,
      currentUserName: String,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val app =
          checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
            "APPLICATION_KEY missing from CreationExtras"
          }
        val dbId = app.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(dbId)
        val localDb = CastlineDatabase.getInstance(app)
        AnglerViewModel(
          appContext = app.applicationContext,
          repository = AnglerRepository(firestore, localDb),
          visionRepository = FishVisionRepository(),
          guideAiRepository = FishingGuideAiRepository(),
          billingManager = BillingManager.getInstance(app),
          sonarManager = SonarEquipmentManager(app.applicationContext),
          offlineManager = OfflineTripPackManager(app.applicationContext),
          currentUserId = currentUserId,
          currentUserName = currentUserName,
        )
      }
    }
  }
}
