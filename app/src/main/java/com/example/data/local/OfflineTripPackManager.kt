package com.example.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.data.remote.BiteWindow
import com.example.data.remote.DailyFishingForecast
import com.example.data.remote.HourlyTidePoint
import com.example.data.remote.LocationFishSpecies
import com.example.data.remote.LocationRegulationSummary
import com.example.data.remote.LocationStockingReport
import com.example.data.remote.LocationWaterConditions
import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.SolunarTable
import com.example.data.remote.SpeciesRegulationRule
import com.example.data.remote.TideForecast
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.WeatherConditions
import com.example.data.remote.WeatherInsight
import com.example.ui.screens.EsriOceanContourBaseSource
import com.example.ui.screens.EsriSatelliteSource
import com.example.ui.screens.NoaaEncNauticalOverlaySource
import com.example.ui.screens.OpenSeaMapContourOverlaySource
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

private const val OFFLINE_TAG = "OfflineTripPackMgr"

data class OfflineTripPack(
  val id: String,
  val locationName: String,
  val latitude: Double,
  val longitude: Double,
  val radiusMiles: Double,
  val downloadedAtMillis: Long,
  val tilesDownloaded: Int,
  val tilesFailed: Int,
  val estimatedSizeKb: Long,
  val includesMarineCharts: Boolean,
  val intel: WaterBodyIntelligence,
  val weather: WeatherConditions,
)

data class TripPackDownloadProgress(
  val isDownloading: Boolean = false,
  val locationName: String = "",
  val stageLabel: String = "",
  val completedTiles: Int = 0,
  val totalTiles: Int = 0,
) {
  val fraction: Float
    get() =
      if (totalTiles <= 0) 0f
      else (completedTiles.toFloat() / totalTiles.toFloat()).coerceIn(0f, 1f)
}

data class PendingFishScan(
  val id: String,
  val localPhotoPath: String,
  val locationLabel: String,
  val latitude: Double,
  val longitude: Double,
  val weatherSummary: String,
  val capturedAtMillis: Long,
  val status: String = "PENDING", // "PENDING", "IDENTIFYING", "FAILED"
  val errorMessage: String = "",
)

class OfflineTripPackManager(private val appContext: Context) {

  private val packsDir: File by lazy {
    File(appContext.filesDir, "offline_trip_packs").apply { mkdirs() }
  }
  private val pendingDir: File by lazy {
    File(appContext.filesDir, "pending_fish_scans").apply { mkdirs() }
  }
  private val pendingPhotosDir: File by lazy {
    File(pendingDir, "photos").apply { mkdirs() }
  }
  private val pendingQueueFile: File by lazy { File(pendingDir, "queue.json") }
  private val lastKnownIntelFile: File by lazy { File(packsDir, "last_known_intel.json") }
  private val lastKnownWeatherFile: File by lazy { File(packsDir, "last_known_weather.json") }
  private val lastGoodOsmDir: File by lazy { File(appContext.filesDir, "last_good_osm").apply { mkdirs() } }
  private val lastGoodWeatherDir: File by lazy { File(appContext.filesDir, "last_good_weather").apply { mkdirs() } }
  private val migrationPrefs
    get() = appContext.getSharedPreferences("angleriq_cache_migration", Context.MODE_PRIVATE)

  private val connectivityJob = SupervisorJob()
  private val connectivityScope = CoroutineScope(connectivityJob + Dispatchers.Main.immediate)
  private var offlineConfirmJob: Job? = null

  private val tileHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build()
  }

  private val connectivityManager =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(checkOnlineNow())
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private val _packs = MutableStateFlow<List<OfflineTripPack>>(emptyList())
  val packs: StateFlow<List<OfflineTripPack>> = _packs.asStateFlow()

  private val _pendingScans = MutableStateFlow<List<PendingFishScan>>(emptyList())
  val pendingScans: StateFlow<List<PendingFishScan>> = _pendingScans.asStateFlow()

  private var networkCallbackRegistered = false

  private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        reportConnectivity(checkOnlineNow())
      }

      override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        // Use the same rule as checkOnlineNow() (validated OR wifi/cell) and debounce drops.
        reportConnectivity(checkOnlineNow())
      }

      override fun onLost(network: Network) {
        reportConnectivity(checkOnlineNow())
      }
    }

  init {
    try {
      connectivityManager?.registerDefaultNetworkCallback(networkCallback)
      networkCallbackRegistered = true
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Could not register network callback", e)
    }
  }

  fun close() {
    offlineConfirmJob?.cancel()
    connectivityJob.cancel()
    if (networkCallbackRegistered) {
      try {
        connectivityManager?.unregisterNetworkCallback(networkCallback)
      } catch (_: Exception) {}
      networkCallbackRegistered = false
    }
  }

  /**
   * Going online is immediate. Going offline requires two failed checks ~2s apart
   * so a single flicker or slow request does not flip the app into "weak signal".
   */
  private fun reportConnectivity(online: Boolean) {
    if (online) {
      offlineConfirmJob?.cancel()
      _isOnline.value = true
      return
    }
    if (offlineConfirmJob?.isActive == true) return
    offlineConfirmJob =
      connectivityScope.launch {
        delay(2_000)
        if (checkOnlineNow()) {
          _isOnline.value = true
          return@launch
        }
        delay(2_000)
        _isOnline.value = checkOnlineNow()
      }
  }

  fun checkOnlineNow(): Boolean {
    return try {
      val cm = connectivityManager ?: return true
      val active = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(active) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
          caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
          caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    } catch (_: Exception) {
      true
    }
  }

  suspend fun hydrateFromDisk() =
    withContext(Dispatchers.IO) {
      configurePersistentTileStore()
      purgeLegacyGeminiIntelIfNeeded()
      _packs.value = loadAllPacksFromDisk()
      _pendingScans.value = loadPendingScansFromDisk()
    }

  /** First launch of v5: drop Gemini coastal Spot Intel lists only. Keep catches and user vault data. */
  fun purgeLegacyGeminiIntelIfNeeded() {
    if (migrationPrefs.getInt("legacy_intel_purge_version", 0) >= LastGoodSpotCache.PURGE_VERSION) return
    try {
      loadLastKnownIntel()?.let { intel ->
        if (!LastGoodSpotCache.isOsmQuality(intel)) {
          if (lastKnownIntelFile.exists()) lastKnownIntelFile.delete()
        }
      }
      loadAllPacksFromDisk().forEach { pack ->
        if (pack.intel.nearbyWaters.isNotEmpty() && !LastGoodSpotCache.isOsmQuality(pack.intel)) {
          val cleaned =
            pack.copy(
              intel =
                pack.intel.copy(
                  nearbyWaters = emptyList(),
                  nearbyWatersSource = "none",
                  nearbyWatersLookupNote = "Legacy AI water list cleared in v5. Refresh on a good signal to save OSM waters.",
                )
            )
          savePackToDisk(cleaned)
        }
      }
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Legacy Gemini intel purge failed", e)
    }
    migrationPrefs.edit().putInt("legacy_intel_purge_version", LastGoodSpotCache.PURGE_VERSION).apply()
  }

  fun configurePersistentTileStore() {
    val cfg = Configuration.getInstance()
    cfg.userAgentValue = appContext.packageName
    cfg.osmdroidBasePath = File(appContext.filesDir, "osmdroid").apply { mkdirs() }
    cfg.osmdroidTileCache = File(appContext.filesDir, "osmdroid_tiles").apply { mkdirs() }
  }

  fun getOfflineTileStoreSizeBytes(): Long {
    val persistentDir = File(appContext.filesDir, "osmdroid_tiles")
    return directorySizeBytes(persistentDir)
  }

  fun clearMapTileCache() {
    listOf(
      File(appContext.filesDir, "osmdroid_tiles"),
      File(appContext.cacheDir, "osmdroid_tiles"),
    ).forEach { dir ->
      if (dir.exists()) {
        dir.deleteRecursively()
        dir.mkdirs()
      }
    }
  }

  suspend fun downloadTripPack(
    locationName: String,
    latitude: Double,
    longitude: Double,
    radiusMiles: Double,
    includeMarineCharts: Boolean,
    intel: WaterBodyIntelligence,
    weather: WeatherConditions,
    onProgress: (TripPackDownloadProgress) -> Unit,
  ): OfflineTripPack =
    withContext(Dispatchers.IO) {
      configurePersistentTileStore()

      val sources: List<OnlineTileSourceBase> =
        if (includeMarineCharts) {
          listOf(
            EsriSatelliteSource,
            EsriOceanContourBaseSource,
            NoaaEncNauticalOverlaySource,
            OpenSeaMapContourOverlaySource,
          )
        } else {
          listOf(EsriSatelliteSource)
        }

      // Compute zoom 10..14 tile coordinates within bounded area (kept fast & reliable on mobile)
      val zoomRange =
        when {
          radiusMiles >= 9.0 -> 10..13
          else -> 11..14
        }
      val latDelta = radiusMiles / 69.0
      val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.2)
      val lonDelta = radiusMiles / (69.0 * cosLat)
      val minLat = (latitude - latDelta).coerceIn(-85.0, 85.0)
      val maxLat = (latitude + latDelta).coerceIn(-85.0, 85.0)
      val minLon = (longitude - lonDelta).coerceIn(-180.0, 180.0)
      val maxLon = (longitude + lonDelta).coerceIn(-180.0, 180.0)

      val tileTargets = mutableListOf<Triple<OnlineTileSourceBase, Long, String>>()
      for (z in zoomRange) {
        val (x1, y1) = latLonToTileXY(maxLat, minLon, z)
        val (x2, y2) = latLonToTileXY(minLat, maxLon, z)
        val minX = minOf(x1, x2)
        val maxX = maxOf(x1, x2)
        val minY = minOf(y1, y2)
        val maxY = maxOf(y1, y2)
        for (source in sources) {
          // Keep NOAA/Seamarks overlay zoom levels crisp while capping total tiles responsibly
          if ((source === NoaaEncNauticalOverlaySource || source === OpenSeaMapContourOverlaySource) && z > 13) {
            continue
          }
          for (x in minX..maxX) {
            for (y in minY..maxY) {
              val index = MapTileIndex.getTileIndex(z, x, y)
              val url = source.getTileURLString(index)
              tileTargets += Triple(source, index, url)
              if (tileTargets.size >= 260) break
            }
            if (tileTargets.size >= 260) break
          }
          if (tileTargets.size >= 260) break
        }
        if (tileTargets.size >= 260) break
      }

      val totalTiles = tileTargets.size
      onProgress(
        TripPackDownloadProgress(
          isDownloading = true,
          locationName = locationName,
          stageLabel = "Downloading satellite & chart tiles (0/$totalTiles)…",
          completedTiles = 0,
          totalTiles = totalTiles,
        )
      )

      var downloaded = 0
      var failed = 0
      var totalBytes = 0L
      val writer =
        try {
          SqlTileWriter()
        } catch (e: Exception) {
          Log.w(OFFLINE_TAG, "SqlTileWriter init warning", e)
          null
        }
      val expirationMillis = System.currentTimeMillis() + 90L * 24L * 3_600_000L

      try {
        tileTargets.forEachIndexed { idx, (source, tileIndex, url) ->
          ensureActive()
          val okBytes =
            try {
              val req =
                Request.Builder()
                  .url(url)
                  .header("User-Agent", "${appContext.packageName} OfflineTripPack")
                  .build()
              tileHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                  val bytes = resp.body?.bytes()
                  if (bytes != null && bytes.isNotEmpty()) {
                    writer?.saveFile(source, tileIndex, ByteArrayInputStream(bytes), expirationMillis)
                    bytes.size.toLong()
                  } else {
                    -1L
                  }
                } else {
                  -1L
                }
              }
            } catch (ce: CancellationException) {
              throw ce
            } catch (_: Exception) {
              -1L
            }

          if (okBytes > 0L) {
            downloaded++
            totalBytes += okBytes
          } else {
            failed++
          }

          if (idx % 4 == 0 || idx == tileTargets.lastIndex) {
            onProgress(
              TripPackDownloadProgress(
                isDownloading = true,
                locationName = locationName,
                stageLabel = "Caching map tiles (${idx + 1}/$totalTiles)…",
                completedTiles = idx + 1,
                totalTiles = totalTiles,
              )
            )
          }
        }
      } finally {
        try {
          writer?.onDetach()
        } catch (_: Exception) {}
      }

      onProgress(
        TripPackDownloadProgress(
          isDownloading = true,
          locationName = locationName,
          stageLabel = "Saving 10-day forecast, species & local regulations…",
          completedTiles = totalTiles,
          totalTiles = totalTiles,
        )
      )

      val existingId =
        _packs.value
          .firstOrNull {
            it.locationName.equals(locationName, ignoreCase = true) ||
              haversineMiles(it.latitude, it.longitude, latitude, longitude) <= 3.0
          }
          ?.id
      val packId = existingId ?: "pack_${UUID.randomUUID().toString().take(10)}"

      val offlineIntel =
        intel.copy(
          locationName = locationName,
          latitude = latitude,
          longitude = longitude,
          isPresetOffline = false,
          generatedAtMillis = System.currentTimeMillis(),
        )
      val offlineWeather = weather.copy(locationLabel = locationName, latitude = latitude, longitude = longitude)

      val pack =
        OfflineTripPack(
          id = packId,
          locationName = locationName,
          latitude = latitude,
          longitude = longitude,
          radiusMiles = radiusMiles,
          downloadedAtMillis = System.currentTimeMillis(),
          tilesDownloaded = downloaded,
          tilesFailed = failed,
          estimatedSizeKb = ((totalBytes / 1024L).coerceAtLeast(24L)),
          includesMarineCharts = includeMarineCharts,
          intel = offlineIntel,
          weather = offlineWeather,
        )

      savePackToDisk(pack)
      saveLastKnownSnapshot(offlineIntel, offlineWeather)
      _packs.value = loadAllPacksFromDisk()
      pack
    }

  fun deletePack(packId: String) {
    val file = File(packsDir, "$packId.json")
    if (file.exists()) file.delete()
    _packs.value = loadAllPacksFromDisk()
  }

  fun findBestMatchingPack(label: String, lat: Double, lon: Double): OfflineTripPack? {
    val all = _packs.value
    if (all.isEmpty()) return null
    val normalized = label.trim().lowercase()
    all.firstOrNull {
      val packName = it.locationName.trim().lowercase()
      packName == normalized ||
        (normalized.length >= 4 && (packName.contains(normalized) || normalized.contains(packName)))
    }?.let { return it }

    return all
      .map { it to haversineMiles(it.latitude, it.longitude, lat, lon) }
      .filter { it.second <= 25.0 }
      .minByOrNull { it.second }
      ?.first
  }

  fun saveLastKnownSnapshot(intel: WaterBodyIntelligence?, weather: WeatherConditions?) {
    try {
      if (intel != null && LastGoodSpotCache.isOsmQuality(intel)) {
        lastKnownIntelFile.writeText(intelToJson(intel).toString())
      }
      if (weather != null && weather.isLive) {
        lastKnownWeatherFile.writeText(weatherToJson(weather).toString())
      }
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Could not save last-known offline snapshot", e)
    }
  }

  fun loadLastKnownIntel(): WaterBodyIntelligence? {
    return try {
      if (!lastKnownIntelFile.exists()) return null
      jsonToIntel(JSONObject(lastKnownIntelFile.readText()))
    } catch (_: Exception) {
      null
    }
  }

  fun loadLastKnownWeather(): WeatherConditions? {
    return try {
      if (!lastKnownWeatherFile.exists()) return null
      jsonToWeather(JSONObject(lastKnownWeatherFile.readText()))
    } catch (_: Exception) {
      null
    }
  }

  fun saveLastGoodOsmIntel(lat: Double, lon: Double, intel: WaterBodyIntelligence) {
    if (!LastGoodSpotCache.isOsmQuality(intel)) return
    try {
      val file = File(lastGoodOsmDir, LastGoodSpotCache.areaKey(lat, lon) + ".json")
      file.writeText(intelToJson(intel).toString())
      saveLastKnownSnapshot(intel, null)
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Could not save last-good OSM waters", e)
    }
  }

  fun loadLastGoodOsmIntel(lat: Double, lon: Double): WaterBodyIntelligence? {
    return try {
      val file = File(lastGoodOsmDir, LastGoodSpotCache.areaKey(lat, lon) + ".json")
      if (file.exists()) {
        val intel = jsonToIntel(JSONObject(file.readText()))
        if (LastGoodSpotCache.isOsmQuality(intel)) return intel
      }
      val last = loadLastKnownIntel()
      if (LastGoodSpotCache.isOsmQuality(last) && last != null && LastGoodSpotCache.areaKey(last.latitude, last.longitude) == LastGoodSpotCache.areaKey(lat, lon)) {
        return last
      }
      null
    } catch (_: Exception) {
      null
    }
  }

  fun saveLastGoodWeather(lat: Double, lon: Double, weather: WeatherConditions) {
    if (!weather.isLive) return
    try {
      val file = File(lastGoodWeatherDir, LastGoodSpotCache.areaKey(lat, lon) + ".json")
      file.writeText(weatherToJson(weather).toString())
      saveLastKnownSnapshot(null, weather)
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Could not save last-good weather", e)
    }
  }

  fun loadLastGoodWeather(lat: Double, lon: Double): WeatherConditions? {
    return try {
      val file = File(lastGoodWeatherDir, LastGoodSpotCache.areaKey(lat, lon) + ".json")
      if (file.exists()) {
        val w = jsonToWeather(JSONObject(file.readText()))
        if (w.isLive) return w
      }
      val last = loadLastKnownWeather()
      if (last != null && last.isLive && LastGoodSpotCache.areaKey(last.latitude, last.longitude) == LastGoodSpotCache.areaKey(lat, lon)) {
        return last
      }
      null
    } catch (_: Exception) {
      null
    }
  }

  // --- Pending Offline AI Fish ID Queue ---

  suspend fun enqueuePendingFishScan(
    photoUri: Uri,
    locationLabel: String,
    latitude: Double,
    longitude: Double,
    weatherSummary: String,
  ): PendingFishScan? =
    withContext(Dispatchers.IO) {
      try {
        val scanId = "scan_${UUID.randomUUID().toString().take(10)}"
        val destFile = File(pendingPhotosDir, "$scanId.jpg")
        val copied =
          if (photoUri.scheme == "file" && photoUri.path != null) {
            File(photoUri.path!!).copyTo(destFile, overwrite = true)
            true
          } else {
            appContext.contentResolver.openInputStream(photoUri)?.use { input ->
              destFile.outputStream().use { output -> input.copyTo(output) }
              true
            } ?: false
          }
        if (!copied || !destFile.exists()) return@withContext null

        val scan =
          PendingFishScan(
            id = scanId,
            localPhotoPath = destFile.absolutePath,
            locationLabel = locationLabel,
            latitude = latitude,
            longitude = longitude,
            weatherSummary = weatherSummary,
            capturedAtMillis = System.currentTimeMillis(),
            status = "PENDING",
          )
        val updated = listOf(scan) + _pendingScans.value
        persistPendingScans(updated)
        _pendingScans.value = updated
        scan
      } catch (e: Exception) {
        Log.w(OFFLINE_TAG, "Failed to enqueue offline fish scan", e)
        null
      }
    }

  fun updatePendingScanStatus(scanId: String, status: String, errorMessage: String = "") {
    val updated =
      _pendingScans.value.map {
        if (it.id == scanId) it.copy(status = status, errorMessage = errorMessage) else it
      }
    persistPendingScans(updated)
    _pendingScans.value = updated
  }

  fun removePendingScan(scanId: String, deletePhotoFile: Boolean = false) {
    val target = _pendingScans.value.firstOrNull { it.id == scanId }
    if (deletePhotoFile && target != null) {
      try {
        File(target.localPhotoPath).delete()
      } catch (_: Exception) {}
    }
    val updated = _pendingScans.value.filterNot { it.id == scanId }
    persistPendingScans(updated)
    _pendingScans.value = updated
  }

  private fun persistPendingScans(scans: List<PendingFishScan>) {
    try {
      val arr = JSONArray()
      scans.forEach { s ->
        arr.put(
          JSONObject().apply {
            put("id", s.id)
            put("localPhotoPath", s.localPhotoPath)
            put("locationLabel", s.locationLabel)
            put("latitude", s.latitude)
            put("longitude", s.longitude)
            put("weatherSummary", s.weatherSummary)
            put("capturedAtMillis", s.capturedAtMillis)
            put("status", s.status)
            put("errorMessage", s.errorMessage)
          }
        )
      }
      pendingQueueFile.writeText(arr.toString())
    } catch (e: Exception) {
      Log.w(OFFLINE_TAG, "Could not persist pending fish scans", e)
    }
  }

  private fun loadPendingScansFromDisk(): List<PendingFishScan> {
    if (!pendingQueueFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(pendingQueueFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val path = o.optString("localPhotoPath")
          if (path.isBlank() || !File(path).exists()) continue
          add(
            PendingFishScan(
              id = o.optString("id"),
              localPhotoPath = path,
              locationLabel = o.optString("locationLabel", "Saved Spot"),
              latitude = o.optDouble("latitude", 0.0),
              longitude = o.optDouble("longitude", 0.0),
              weatherSummary = o.optString("weatherSummary"),
              capturedAtMillis = o.optLong("capturedAtMillis", System.currentTimeMillis()),
              status =
                o.optString("status", "PENDING").let {
                  if (it == "IDENTIFYING") "PENDING" else it
                },
              errorMessage = o.optString("errorMessage"),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun savePackToDisk(pack: OfflineTripPack) {
    val root =
      JSONObject().apply {
        put("id", pack.id)
        put("locationName", pack.locationName)
        put("latitude", pack.latitude)
        put("longitude", pack.longitude)
        put("radiusMiles", pack.radiusMiles)
        put("downloadedAtMillis", pack.downloadedAtMillis)
        put("tilesDownloaded", pack.tilesDownloaded)
        put("tilesFailed", pack.tilesFailed)
        put("estimatedSizeKb", pack.estimatedSizeKb)
        put("includesMarineCharts", pack.includesMarineCharts)
        put("intel", intelToJson(pack.intel))
        put("weather", weatherToJson(pack.weather))
      }
    File(packsDir, "${pack.id}.json").writeText(root.toString())
  }

  private fun loadAllPacksFromDisk(): List<OfflineTripPack> {
    val files =
      packsDir.listFiles { f ->
        f.isFile && f.name.startsWith("pack_") && f.name.endsWith(".json")
      } ?: return emptyList()
    return files
      .mapNotNull { file ->
        try {
          val o = JSONObject(file.readText())
          val intelObj = o.optJSONObject("intel") ?: return@mapNotNull null
          val weatherObj = o.optJSONObject("weather") ?: return@mapNotNull null
          OfflineTripPack(
            id = o.optString("id"),
            locationName = o.optString("locationName"),
            latitude = o.optDouble("latitude"),
            longitude = o.optDouble("longitude"),
            radiusMiles = o.optDouble("radiusMiles", 5.0),
            downloadedAtMillis = o.optLong("downloadedAtMillis"),
            tilesDownloaded = o.optInt("tilesDownloaded"),
            tilesFailed = o.optInt("tilesFailed"),
            estimatedSizeKb = o.optLong("estimatedSizeKb"),
            includesMarineCharts = o.optBoolean("includesMarineCharts", true),
            intel = jsonToIntel(intelObj),
            weather = jsonToWeather(weatherObj),
          )
        } catch (e: Exception) {
          Log.w(OFFLINE_TAG, "Skipping corrupt trip pack ${file.name}", e)
          null
        }
      }
      .sortedByDescending { it.downloadedAtMillis }
  }

  private fun latLonToTileXY(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
    val n = 2.0.pow(zoom.toDouble())
    val x = floor((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n.toInt() - 1)
    val latRad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    val y =
      floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n)
        .toInt()
        .coerceIn(0, n.toInt() - 1)
    return x to y
  }

  private fun haversineMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 3958.8
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a =
      sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2.0 * r * atan2(sqrt(a), sqrt(1.0 - a))
  }

  private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
  }

  // --- JSON Serializers for WaterBodyIntelligence & WeatherConditions ---

  private fun intelToJson(intel: WaterBodyIntelligence): JSONObject =
    JSONObject().apply {
      put("locationName", intel.locationName)
      put("regionLabel", intel.regionLabel)
      put("latitude", intel.latitude)
      put("longitude", intel.longitude)
      put("waterType", intel.waterType)
      put("hereSummary", intel.hereSummary)
      put("overview", intel.overview)
      put("marineChartNote", intel.marineChartNote)
      put("stockingStatusSummary", intel.stockingStatusSummary)
      put("isPresetOffline", intel.isPresetOffline)
      put("generatedAtMillis", intel.generatedAtMillis)
      put("nearbyWatersSource", intel.nearbyWatersSource)
      put("nearbyWatersLookupNote", intel.nearbyWatersLookupNote ?: "")
      put(
        "nearbyWaters",
        JSONArray().apply {
          intel.nearbyWaters.forEach { w ->
            put(
              JSONObject().apply {
                put("name", w.name)
                put("waterCategory", w.waterCategory)
                put("distanceLabel", w.distanceLabel)
                put("latitude", w.latitude)
                put("longitude", w.longitude)
                put("keySpecies", JSONArray(w.keySpecies))
                put("suggestedTackle", w.suggestedTackle)
                put("accessNote", w.accessNote)
                put("accessKind", w.accessKind)
              }
            )
          }
        },
      )
      put(
        "species",
        JSONArray().apply {
          intel.species.forEach { sp ->
            put(
              JSONObject().apply {
                put("speciesName", sp.speciesName)
                put("abundance", sp.abundance)
                put("activityRating", sp.activityRating)
                put("bestBiteWindow", sp.bestBiteWindow)
                put("holdingDepth", sp.holdingDepth)
                put("topTechnique", sp.topTechnique)
                put("suggestedRig", sp.suggestedRig)
              }
            )
          }
        },
      )
      put(
        "waterConditions",
        JSONObject().apply {
          val wc = intel.waterConditions
          put("waterType", wc.waterType)
          put("waterTempF", wc.waterTempF)
          put("clarity", wc.clarity)
          put("surfaceAndWave", wc.surfaceAndWave)
          put("flowOrTideSummary", wc.flowOrTideSummary)
          put("pressureAndFront", wc.pressureAndFront)
          put("bottomAndCover", wc.bottomAndCover)
          put("depthProfile", wc.depthProfile)
        },
      )
      intel.regulations?.let { reg ->
        put(
          "regulations",
          JSONObject().apply {
            put("agency", reg.agency)
            put("licenseNote", reg.licenseNote)
            put("seasonStatus", reg.seasonStatus)
            put("sanctuaryOrSpecialNote", reg.sanctuaryOrSpecialNote)
            put(
              "speciesRules",
              JSONArray().apply {
                reg.speciesRules.forEach { r ->
                  put(
                    JSONObject().apply {
                      put("speciesName", r.speciesName)
                      put("waterType", r.waterType)
                      put("minLengthIn", r.minLengthIn ?: JSONObject.NULL)
                      put("maxLengthIn", r.maxLengthIn ?: JSONObject.NULL)
                      put("slotProtected", r.slotProtected)
                      put("seasonOpen", r.seasonOpen)
                      put("dailyBagLimit", r.dailyBagLimit)
                      put("ruleSummary", r.ruleSummary)
                      put("specialException", r.specialException)
                    }
                  )
                }
              },
            )
          },
        )
      }
      put(
        "stockingReports",
        JSONArray().apply {
          intel.stockingReports.forEach { sr ->
            put(
              JSONObject().apply {
                put("agency", sr.agency)
                put("speciesStocked", sr.speciesStocked)
                put("quantityAndSize", sr.quantityAndSize)
                put("scheduleOrDate", sr.scheduleOrDate)
                put("dropLocation", sr.dropLocation)
                put("reportType", sr.reportType)
                put("notes", sr.notes)
              }
            )
          }
        },
      )
    }

  private fun jsonToIntel(o: JSONObject): WaterBodyIntelligence {
    val nearby =
      buildList {
        val arr = o.optJSONArray("nearbyWaters")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val w = arr.optJSONObject(i) ?: continue
            val spArr = w.optJSONArray("keySpecies")
            val spList =
              buildList {
                if (spArr != null) {
                  for (j in 0 until spArr.length()) {
                    val v = spArr.optString(j)
                    if (v.isNotBlank()) add(v)
                  }
                }
              }
            add(
              NearbyWaterBody(
                name = w.optString("name"),
                waterCategory = w.optString("waterCategory"),
                distanceLabel = w.optString("distanceLabel"),
                latitude = w.optDouble("latitude"),
                longitude = w.optDouble("longitude"),
                keySpecies = spList,
                suggestedTackle = w.optString("suggestedTackle"),
                accessNote = w.optString("accessNote"),
                accessKind = w.optString("accessKind", "unknown").ifBlank { "unknown" },
              )
            )
          }
        }
      }
    val species =
      buildList {
        val arr = o.optJSONArray("species")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            add(
              LocationFishSpecies(
                speciesName = s.optString("speciesName"),
                abundance = s.optString("abundance"),
                activityRating = s.optString("activityRating"),
                bestBiteWindow = s.optString("bestBiteWindow"),
                holdingDepth = s.optString("holdingDepth"),
                topTechnique = s.optString("topTechnique"),
                suggestedRig = s.optString("suggestedRig"),
              )
            )
          }
        }
      }
    val wcObj = o.optJSONObject("waterConditions")
    val waterConditions =
      LocationWaterConditions(
        waterType = wcObj?.optString("waterType") ?: o.optString("waterType", "Freshwater"),
        waterTempF = wcObj?.optDouble("waterTempF", 64.0) ?: 64.0,
        clarity = wcObj?.optString("clarity") ?: "Clear",
        surfaceAndWave = wcObj?.optString("surfaceAndWave") ?: "Light Ripple",
        flowOrTideSummary = wcObj?.optString("flowOrTideSummary") ?: "Normal",
        pressureAndFront = wcObj?.optString("pressureAndFront") ?: "Steady",
        bottomAndCover = wcObj?.optString("bottomAndCover") ?: "Mixed Cover",
        depthProfile = wcObj?.optString("depthProfile") ?: "5–35 ft",
      )
    val regObj = o.optJSONObject("regulations")
    val regulations =
      regObj?.let { r ->
        val rules =
          buildList {
            val rArr = r.optJSONArray("speciesRules")
            if (rArr != null) {
              for (i in 0 until rArr.length()) {
                val item = rArr.optJSONObject(i) ?: continue
                add(
                  SpeciesRegulationRule(
                    speciesName = item.optString("speciesName"),
                    waterType = item.optString("waterType", "Freshwater"),
                    minLengthIn =
                      if (item.isNull("minLengthIn")) null else item.optDouble("minLengthIn"),
                    maxLengthIn =
                      if (item.isNull("maxLengthIn")) null else item.optDouble("maxLengthIn"),
                    slotProtected = item.optBoolean("slotProtected", false),
                    seasonOpen = item.optBoolean("seasonOpen", true),
                    dailyBagLimit = item.optString("dailyBagLimit"),
                    ruleSummary = item.optString("ruleSummary"),
                    specialException = item.optString("specialException"),
                  )
                )
              }
            }
          }
        LocationRegulationSummary(
          agency = r.optString("agency"),
          licenseNote = r.optString("licenseNote"),
          seasonStatus = r.optString("seasonStatus"),
          sanctuaryOrSpecialNote = r.optString("sanctuaryOrSpecialNote"),
          speciesRules = rules,
        )
      }
    val stocking =
      buildList {
        val arr = o.optJSONArray("stockingReports")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val sr = arr.optJSONObject(i) ?: continue
            add(
              LocationStockingReport(
                agency = sr.optString("agency"),
                speciesStocked = sr.optString("speciesStocked"),
                quantityAndSize = sr.optString("quantityAndSize"),
                scheduleOrDate = sr.optString("scheduleOrDate"),
                dropLocation = sr.optString("dropLocation"),
                reportType = sr.optString("reportType"),
                notes = sr.optString("notes"),
              )
            )
          }
        }
      }
    return WaterBodyIntelligence(
      locationName = o.optString("locationName"),
      regionLabel = o.optString("regionLabel"),
      latitude = o.optDouble("latitude"),
      longitude = o.optDouble("longitude"),
      waterType = o.optString("waterType"),
      hereSummary = o.optString("hereSummary"),
      overview = o.optString("overview"),
      marineChartNote = o.optString("marineChartNote"),
      nearbyWaters = nearby,
      species = species,
      waterConditions = waterConditions,
      regulations = regulations,
      stockingStatusSummary = o.optString("stockingStatusSummary"),
      stockingReports = stocking,
      isPresetOffline = o.optBoolean("isPresetOffline", false),
      generatedAtMillis = o.optLong("generatedAtMillis", System.currentTimeMillis()),
      nearbyWatersSource = o.optString("nearbyWatersSource", ""),
      nearbyWatersLookupNote = o.optString("nearbyWatersLookupNote").takeIf { it.isNotBlank() },
    )
  }

  private fun biteWindowToJson(b: BiteWindow): JSONObject =
    JSONObject().apply {
      put("label", b.label)
      put("timeRange", b.timeRange)
      put("rating", b.rating)
      put("reason", b.reason)
    }

  private fun jsonToBiteWindow(o: JSONObject): BiteWindow =
    BiteWindow(
      label = o.optString("label"),
      timeRange = o.optString("timeRange"),
      rating = o.optString("rating"),
      reason = o.optString("reason"),
    )

  private fun tideToJson(t: TideForecast): JSONObject =
    JSONObject().apply {
      put("stage", t.stage)
      put("heightFt", t.heightFt)
      put("nextHighLabel", t.nextHighLabel)
      put("nextLowLabel", t.nextLowLabel)
      put("coefficientLabel", t.coefficientLabel)
      put("tip", t.tip)
      put(
        "hourlyPoints",
        JSONArray().apply {
          t.hourlyPoints.forEach { p ->
            put(
              JSONObject().apply {
                put("hourOffset", p.hourOffset)
                put("clockLabel", p.clockLabel)
                put("heightFt", p.heightFt)
              }
            )
          }
        },
      )
    }

  private fun jsonToTide(o: JSONObject): TideForecast {
    val pts =
      buildList {
        val arr = o.optJSONArray("hourlyPoints")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            add(
              HourlyTidePoint(
                hourOffset = p.optInt("hourOffset"),
                clockLabel = p.optString("clockLabel"),
                heightFt = p.optDouble("heightFt"),
              )
            )
          }
        }
      }
    return TideForecast(
      stage = o.optString("stage"),
      heightFt = o.optDouble("heightFt"),
      nextHighLabel = o.optString("nextHighLabel"),
      nextLowLabel = o.optString("nextLowLabel"),
      coefficientLabel = o.optString("coefficientLabel"),
      tip = o.optString("tip"),
      hourlyPoints = pts,
    )
  }

  private fun solunarToJson(s: SolunarTable): JSONObject =
    JSONObject().apply {
      put("dayRating", s.dayRating)
      put("sunrise", s.sunrise)
      put("sunset", s.sunset)
      put("moonOverheadMajor", s.moonOverheadMajor)
      put("moonUnderfootMajor", s.moonUnderfootMajor)
      put("moonriseMinor", s.moonriseMinor)
      put("moonsetMinor", s.moonsetMinor)
    }

  private fun jsonToSolunar(o: JSONObject): SolunarTable =
    SolunarTable(
      dayRating = o.optString("dayRating"),
      sunrise = o.optString("sunrise"),
      sunset = o.optString("sunset"),
      moonOverheadMajor = o.optString("moonOverheadMajor"),
      moonUnderfootMajor = o.optString("moonUnderfootMajor"),
      moonriseMinor = o.optString("moonriseMinor"),
      moonsetMinor = o.optString("moonsetMinor"),
    )

  private fun weatherToJson(w: WeatherConditions): JSONObject =
    JSONObject().apply {
      put("locationLabel", w.locationLabel)
      put("latitude", w.latitude)
      put("longitude", w.longitude)
      put("airTempF", w.airTempF)
      put("estimatedWaterTempF", w.estimatedWaterTempF)
      put("conditionLabel", w.conditionLabel)
      put("cloudCoverPercent", w.cloudCoverPercent)
      put("rainIntensity", w.rainIntensity)
      put("precipitationInHr", w.precipitationInHr)
      put("windSpeedMph", w.windSpeedMph)
      put("windGustsMph", w.windGustsMph)
      put("windDirection", w.windDirection)
      put("windAdvisory", w.windAdvisory)
      put("waveHeightFt", w.waveHeightFt)
      put("visibilityMiles", w.visibilityMiles)
      put("pressureInHg", w.pressureInHg)
      put("pressureHpa", w.pressureHpa)
      put("pressureTrend", w.pressureTrend)
      put("frontPhase", w.frontPhase)
      put("frontSummary", w.frontSummary)
      put("moonPhase", w.moonPhase)
      put("moonIlluminationPercent", w.moonIlluminationPercent)
      put("majorBiteWindow", w.majorBiteWindow)
      put("biteRating", w.biteRating)
      put("biteScore", w.biteScore)
      put("isLive", w.isLive)
      put("fetchedAtMillis", w.fetchedAtMillis)
      put(
        "insights",
        JSONArray().apply {
          w.insights.forEach { ins ->
            put(
              JSONObject().apply {
                put("title", ins.title)
                put("detail", ins.detail)
                put("impact", ins.impact)
              }
            )
          }
        },
      )
      put("biteWindows", JSONArray().apply { w.biteWindows.forEach { put(biteWindowToJson(it)) } })
      put("tideForecast", tideToJson(w.tideForecast))
      put("solunarTable", solunarToJson(w.solunarTable))
      put(
        "dailyForecasts",
        JSONArray().apply {
          w.dailyForecasts.forEach { d ->
            put(
              JSONObject().apply {
                put("dayOffset", d.dayOffset)
                put("shortDayLabel", d.shortDayLabel)
                put("dateLabel", d.dateLabel)
                put("targetMillis", d.targetMillis)
                put("highTempF", d.highTempF)
                put("lowTempF", d.lowTempF)
                put("estimatedWaterTempF", d.estimatedWaterTempF)
                put("conditionLabel", d.conditionLabel)
                put("cloudCoverPercent", d.cloudCoverPercent)
                put("precipProbPercent", d.precipProbPercent)
                put("rainIntensity", d.rainIntensity)
                put("windSpeedMph", d.windSpeedMph)
                put("windGustsMph", d.windGustsMph)
                put("windDirection", d.windDirection)
                put("windAdvisory", d.windAdvisory)
                put("pressureInHg", d.pressureInHg)
                put("pressureTrend", d.pressureTrend)
                put("frontPhase", d.frontPhase)
                put("moonPhase", d.moonPhase)
                put("moonIlluminationPercent", d.moonIlluminationPercent)
                put("biteScore", d.biteScore)
                put("biteRating", d.biteRating)
                put("majorBiteWindow", d.majorBiteWindow)
                put("biteWindows", JSONArray().apply { d.biteWindows.forEach { put(biteWindowToJson(it)) } })
                put("tideForecast", tideToJson(d.tideForecast))
                put("solunarTable", solunarToJson(d.solunarTable))
                put("planningTip", d.planningTip)
              }
            )
          }
        },
      )
    }

  private fun jsonToWeather(o: JSONObject): WeatherConditions {
    val insights =
      buildList {
        val arr = o.optJSONArray("insights")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val ins = arr.optJSONObject(i) ?: continue
            add(
              WeatherInsight(
                title = ins.optString("title"),
                detail = ins.optString("detail"),
                impact = ins.optString("impact"),
              )
            )
          }
        }
      }
    val biteWindows =
      buildList {
        val arr = o.optJSONArray("biteWindows")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val b = arr.optJSONObject(i) ?: continue
            add(jsonToBiteWindow(b))
          }
        }
      }
    val dailies =
      buildList {
        val arr = o.optJSONArray("dailyForecasts")
        if (arr != null) {
          for (i in 0 until arr.length()) {
            val d = arr.optJSONObject(i) ?: continue
            val dBites =
              buildList {
                val bArr = d.optJSONArray("biteWindows")
                if (bArr != null) {
                  for (j in 0 until bArr.length()) {
                    bArr.optJSONObject(j)?.let { add(jsonToBiteWindow(it)) }
                  }
                }
              }
            add(
              DailyFishingForecast(
                dayOffset = d.optInt("dayOffset"),
                shortDayLabel = d.optString("shortDayLabel"),
                dateLabel = d.optString("dateLabel"),
                targetMillis = d.optLong("targetMillis"),
                highTempF = d.optDouble("highTempF"),
                lowTempF = d.optDouble("lowTempF"),
                estimatedWaterTempF = d.optDouble("estimatedWaterTempF"),
                conditionLabel = d.optString("conditionLabel"),
                cloudCoverPercent = d.optInt("cloudCoverPercent"),
                precipProbPercent = d.optInt("precipProbPercent"),
                rainIntensity = d.optString("rainIntensity"),
                windSpeedMph = d.optDouble("windSpeedMph"),
                windGustsMph = d.optDouble("windGustsMph"),
                windDirection = d.optString("windDirection"),
                windAdvisory = d.optString("windAdvisory"),
                pressureInHg = d.optDouble("pressureInHg"),
                pressureTrend = d.optString("pressureTrend"),
                frontPhase = d.optString("frontPhase"),
                moonPhase = d.optString("moonPhase"),
                moonIlluminationPercent = d.optInt("moonIlluminationPercent"),
                biteScore = d.optInt("biteScore"),
                biteRating = d.optString("biteRating"),
                majorBiteWindow = d.optString("majorBiteWindow"),
                biteWindows = dBites,
                tideForecast = jsonToTide(d.optJSONObject("tideForecast") ?: JSONObject()),
                solunarTable = jsonToSolunar(d.optJSONObject("solunarTable") ?: JSONObject()),
                planningTip = d.optString("planningTip"),
              )
            )
          }
        }
      }
    return WeatherConditions(
      locationLabel = o.optString("locationLabel"),
      latitude = o.optDouble("latitude"),
      longitude = o.optDouble("longitude"),
      airTempF = o.optDouble("airTempF"),
      estimatedWaterTempF = o.optDouble("estimatedWaterTempF"),
      conditionLabel = o.optString("conditionLabel"),
      cloudCoverPercent = o.optInt("cloudCoverPercent"),
      rainIntensity = o.optString("rainIntensity"),
      precipitationInHr = o.optDouble("precipitationInHr"),
      windSpeedMph = o.optDouble("windSpeedMph"),
      windGustsMph = o.optDouble("windGustsMph"),
      windDirection = o.optString("windDirection"),
      windAdvisory = o.optString("windAdvisory"),
      waveHeightFt = o.optDouble("waveHeightFt"),
      visibilityMiles = o.optDouble("visibilityMiles"),
      pressureInHg = o.optDouble("pressureInHg"),
      pressureHpa = o.optDouble("pressureHpa"),
      pressureTrend = o.optString("pressureTrend"),
      frontPhase = o.optString("frontPhase"),
      frontSummary = o.optString("frontSummary"),
      insights = insights,
      moonPhase = o.optString("moonPhase"),
      moonIlluminationPercent = o.optInt("moonIlluminationPercent"),
      majorBiteWindow = o.optString("majorBiteWindow"),
      biteRating = o.optString("biteRating"),
      biteScore = o.optInt("biteScore"),
      biteWindows = biteWindows,
      tideForecast = jsonToTide(o.optJSONObject("tideForecast") ?: JSONObject()),
      solunarTable = jsonToSolunar(o.optJSONObject("solunarTable") ?: JSONObject()),
      dailyForecasts = dailies,
      isLive = o.optBoolean("isLive", false),
      fetchedAtMillis = o.optLong("fetchedAtMillis", 0L).takeIf { it > 0L } ?: System.currentTimeMillis(),
    )
  }
}
