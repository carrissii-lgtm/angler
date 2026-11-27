package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Sensors
import com.example.data.remote.CatchRecord
import com.example.data.remote.OfflineCharts
import com.example.data.remote.parseDailyBagLimitCount
import com.example.ui.AnglerViewModel
import com.example.ui.CatchDraftPreFill
import com.example.ui.FishIdUiState
import com.example.ui.UiState
import com.example.ui.components.PredictiveTextField
import com.example.ui.components.formatCatchDate
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogCatchDialog(
  viewModel: AnglerViewModel,
  preFill: CatchDraftPreFill?,
  onRequestCameraPermission: (((Boolean) -> Unit) -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val selectedChart by viewModel.selectedChart.collectAsStateWithLifecycle()
  val waterBodyIntelState by viewModel.waterBodyIntelState.collectAsStateWithLifecycle()
  val speciesList by viewModel.fishSpecies.collectAsStateWithLifecycle()
  val fishIdState by viewModel.fishIdState.collectAsStateWithLifecycle()
  val catchesState by viewModel.catchesState.collectAsStateWithLifecycle()
  val waypointsState by viewModel.waypointsState.collectAsStateWithLifecycle()
  val tackleState by viewModel.tackleState.collectAsStateWithLifecycle()
  val isLocationPrivate by viewModel.isLocationPrivate.collectAsStateWithLifecycle()
  val sonarState by viewModel.sonarState.collectAsStateWithLifecycle()
  val analytics by viewModel.analytics.collectAsStateWithLifecycle()

  val pastCatches = (catchesState as? UiState.Success)?.data.orEmpty()
  val savedWaypoints = (waypointsState as? UiState.Success)?.data.orEmpty()
  val ownedTackle = (tackleState as? UiState.Success)?.data.orEmpty()
  val activeLocationIntel = (waterBodyIntelState as? UiState.Success)?.data

  val quickSpeciesPills =
    remember(pastCatches, selectedChart.id, activeLocationIntel) {
      val fromIntel = activeLocationIntel?.species?.map { it.speciesName }.orEmpty()
      val fromCatches = pastCatches.map { it.speciesName }.filter { it.isNotBlank() }
      val fromChart = selectedChart.speciesRules.map { it.speciesName }
      val fallback = listOf("Largemouth Bass", "Smallmouth Bass", "Rainbow Trout", "Walleye", "Crappie", "Red Drum (Redfish)")
      (fromIntel + fromCatches + fromChart + fallback).distinct().take(6)
    }

  val speciesSuggestions =
    remember(pastCatches, speciesList, activeLocationIntel) {
      activeLocationIntel?.species?.map { it.speciesName }.orEmpty() +
        pastCatches.map { it.speciesName } +
        speciesList.map { it.commonName }
    }
  val locationSuggestions =
    remember(pastCatches, savedWaypoints, selectedChart, activeLocationIntel) {
      listOfNotNull(activeLocationIntel?.locationName, selectedChart.name) +
        savedWaypoints.map { it.name } +
        pastCatches.map { it.locationName } +
        OfflineCharts.charts.flatMap { ch -> listOf(ch.name) + ch.builtInStructures.map { "${it.name} • ${ch.name}" } }
    }
  val rodSuggestions =
    remember(pastCatches) {
      pastCatches.map { it.rod } +
        listOf("7'2\" MH Baitcaster", "7'0\" M Spinning", "6'6\" UL Trout", "9'0\" 5wt Fly Rod")
    }
  val reelSuggestions =
    remember(pastCatches) {
      pastCatches.map { it.reel } +
        listOf("2500 Spinning", "3000 Saltwater Spin", "7.3:1 Baitcaster", "1000 Ultralight")
    }
  val lineSuggestions =
    remember(pastCatches) {
      pastCatches.map { it.line } +
        listOf("12lb Fluorocarbon", "20lb Braid + 12lb Leader", "8lb Monofilament", "15lb Braid")
    }
  val lureSuggestions =
    remember(pastCatches, ownedTackle, selectedChart) {
      ownedTackle.map { it.name } +
        pastCatches.map { it.lure } +
        selectedChart.builtInStructures.flatMap { it.recommendedLures.split(",").map { s -> s.trim() } } +
        listOf("Ned Rig", "Texas-Rigged Senko", "Chatterbait", "Spinnerbait", "Topwater Frog", "Inline Spinner")
    }

  var pickedPhotoUri by remember { mutableStateOf(preFill?.photoUri) }
  var speciesName by remember { mutableStateOf(preFill?.speciesName ?: "") }
  var weightText by remember { mutableStateOf(preFill?.weightLbs ?: "") }
  var lengthText by remember { mutableStateOf(preFill?.lengthIn ?: "") }
  var locationName by remember {
    mutableStateOf(preFill?.locationName?.ifBlank { selectedChart.name } ?: selectedChart.name)
  }
  var latText by remember {
    mutableStateOf((preFill?.latitude ?: selectedChart.centerLat).toString())
  }
  var lonText by remember {
    mutableStateOf((preFill?.longitude ?: selectedChart.centerLon).toString())
  }
  var caughtAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  // Rig Details (Optional)
  var rod by remember { mutableStateOf("") }
  var reel by remember { mutableStateOf("") }
  var line by remember { mutableStateOf("") }
  var lure by remember { mutableStateOf(preFill?.lure ?: "") }

  // Basic Water Info (auto-seeded from connected Sonar when live reading exists)
  val liveSonarDepthFt = sonarState.reading.depthFt?.roundToInt()
  val liveSonarTempF = sonarState.reading.waterTempF
  var deepWater by remember {
    mutableStateOf(
      preFill?.deepWater ?: ((liveSonarDepthFt ?: 0) >= 18)
    )
  }
  var depthFtText by remember {
    mutableStateOf(
      preFill?.depthFt?.ifBlank { liveSonarDepthFt?.toString().orEmpty() }
        ?: liveSonarDepthFt?.toString().orEmpty()
    )
  }
  var hasSeaweed by remember { mutableStateOf(preFill?.hasSeaweed ?: false) }
  var waterClarity by remember { mutableStateOf("Clear") }
  var waterTempText by remember {
    mutableStateOf(
      (liveSonarTempF ?: weather.estimatedWaterTempF).roundToInt().toString()
    )
  }
  var structureType by remember { mutableStateOf(preFill?.structureType ?: "Open Water") }
  var notes by remember { mutableStateOf("") }

  // Sustainability: Digital Catch & Release record by default
  var isReleased by remember { mutableStateOf(true) }

  // Feature #2: Zero-Leak Vault Privacy by Default (opt-in only, disabled when Private Location Mode is ON)
  var shareToCommunity by remember { mutableStateOf(false) }
  var fuzzCoords by remember { mutableStateOf(true) }
  var showFullDetails by remember { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }

  val effectiveShareToCommunity = shareToCommunity && viewModel.isSignedIn && !isLocationPrivate

  val matchedRegRule =
    remember(speciesName, activeLocationIntel, selectedChart) {
      val query = speciesName.trim()
      if (query.isBlank()) {
        null
      } else {
        val locationRules = activeLocationIntel?.regulations?.speciesRules.orEmpty()
        val allRules = locationRules + OfflineCharts.allRegulationRulesForChart(selectedChart)
        allRules.firstOrNull { it.speciesName.equals(query, ignoreCase = true) }
          ?: allRules.firstOrNull {
            it.speciesName.contains(query, ignoreCase = true) ||
              query.contains(it.speciesName, ignoreCase = true)
          }
      }
    }

  // Silent background GPS + weather capture if permission already granted (Wet-Hand auto telemetry)
  LaunchedEffect(Unit) {
    if (preFill?.latitude == null || preFill.longitude == null) {
      val gps = viewModel.resolveGpsCoordinates(context)
      if (gps != null) {
        latText = String.format(java.util.Locale.US, "%.5f", gps.first)
        lonText = String.format(java.util.Locale.US, "%.5f", gps.second)
      }
    }
  }

  // Apply Gemini Vision photo analysis results automatically
  LaunchedEffect(fishIdState) {
    val identified = fishIdState as? FishIdUiState.Identified ?: return@LaunchedEffect
    if (identified.photoUri == pickedPhotoUri) {
      speciesName = identified.matchedDatabaseSpecies?.commonName ?: identified.result.speciesName
      identified.result.estimatedLengthIn?.let { lengthText = String.format(java.util.Locale.US, "%.1f", it) }
      identified.result.estimatedWeightLbs?.let { weightText = String.format(java.util.Locale.US, "%.1f", it) }
      if (identified.result.detectedLure.isNotBlank()) {
        lure = identified.result.detectedLure
      }
    }
  }

  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var showCameraXCapture by remember { mutableStateOf(false) }
  var permissionFeedback by remember { mutableStateOf<String?>(null) }
  var isVoiceListening by remember { mutableStateOf(false) }
  var voiceTranscriptPreview by remember { mutableStateOf<String?>(null) }

  fun applyVoiceTranscript(spoken: String) {
    val clean = spoken.trim()
    if (clean.isBlank()) return
    voiceTranscriptPreview = clean
    val lower = clean.lowercase()

    val allKnownSpecies =
      (quickSpeciesPills + speciesSuggestions).filter { it.isNotBlank() }.distinct()
        .sortedByDescending { it.length }
    val matchedSpecies =
      allKnownSpecies.firstOrNull { lower.contains(it.lowercase()) }
        ?: listOf(
            "largemouth",
            "smallmouth",
            "spotted bass",
            "striped bass",
            "rainbow trout",
            "brown trout",
            "walleye",
            "crappie",
            "redfish",
            "red drum",
            "speckled trout",
            "snook",
            "tarpon",
            "catfish",
            "muskie",
            "northern pike",
            "bluegill",
          )
          .firstOrNull { lower.contains(it) }
          ?.replaceFirstChar { it.uppercase() }
    if (!matchedSpecies.isNullOrBlank()) {
      speciesName = matchedSpecies
    }

    Regex("""(\d+(?:\.\d+)?)\s*(?:lb|lbs|pound|pounds)""")
      .find(lower)
      ?.groupValues
      ?.getOrNull(1)
      ?.let { weightText = it }

    Regex("""(\d+(?:\.\d+)?)\s*(?:in|inch|inches)""")
      .find(lower)
      ?.groupValues
      ?.getOrNull(1)
      ?.let { lengthText = it }

    Regex("""(\d+(?:\.\d+)?)\s*(?:ft|foot|feet)""")
      .find(lower)
      ?.groupValues
      ?.getOrNull(1)
      ?.let { dStr ->
        depthFtText = dStr
        val dVal = dStr.toDoubleOrNull() ?: 0.0
        deepWater = dVal >= 18.0
      }

    if (lower.contains("deep")) deepWater = true
    if (lower.contains("shallow")) deepWater = false
    if (lower.contains("weed") || lower.contains("grass") || lower.contains("kelp")) {
      hasSeaweed = true
    }

    val matchedLure =
      lureSuggestions
        .filter { it.isNotBlank() }
        .distinct()
        .sortedByDescending { it.length }
        .firstOrNull { lower.contains(it.lowercase()) }
    if (!matchedLure.isNullOrBlank()) {
      lure = matchedLure
    }
    notes = if (notes.isBlank()) clean else "$notes • $clean"
  }

  val fallbackSpeechLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
      isVoiceListening = false
      val spoken =
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
      if (spoken.isNotBlank()) {
        applyVoiceTranscript(spoken)
      }
    }

  val speechRecognizer =
    remember(context) {
      if (SpeechRecognizer.isRecognitionAvailable(context)) {
        SpeechRecognizer.createSpeechRecognizer(context)
      } else {
        null
      }
    }

  DisposableEffect(speechRecognizer) {
    speechRecognizer?.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
          isVoiceListening = true
          permissionFeedback = null
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
          isVoiceListening = false
        }

        override fun onError(error: Int) {
          isVoiceListening = false
          if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            permissionFeedback =
              "Couldn't catch that speech cleanly. Try saying e.g. '4.5 pound Largemouth Bass on Chatterbait'."
          }
        }

        override fun onResults(results: Bundle?) {
          isVoiceListening = false
          val spoken =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
          if (spoken.isNotBlank()) {
            applyVoiceTranscript(spoken)
          }
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val partial =
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
          if (!partial.isNullOrBlank()) {
            voiceTranscriptPreview = partial
          }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
      }
    )
    onDispose {
      speechRecognizer?.destroy()
    }
  }

  fun startVoiceCatchListening() {
    if (speechRecognizer != null) {
      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          putExtra(RecognizerIntent.EXTRA_PROMPT, "Say species, weight & lure (e.g. 4 lb Bass on Ned Rig)")
        }
      isVoiceListening = true
      speechRecognizer.startListening(intent)
    } else {
      val fallbackIntent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_PROMPT, "Say species, weight & lure")
        }
      if (fallbackIntent.resolveActivity(context.packageManager) != null) {
        isVoiceListening = true
        fallbackSpeechLauncher.launch(fallbackIntent)
      } else {
        permissionFeedback =
          "Voice recognition is unavailable on this device. Tap a 1-thumb species chip below."
      }
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        permissionFeedback = null
        startVoiceCatchListening()
      } else {
        permissionFeedback =
          "Microphone permission was denied. Allow Microphone in Settings for hands-free Voice Log."
      }
    }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pickedPhotoUri = uri
        permissionFeedback = null
      }
    }

  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
      if (captured) {
        pendingCameraUri?.let { pickedPhotoUri = it }
        permissionFeedback = null
      }
    }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        permissionFeedback = null
        showCameraXCapture = true
      } else {
        permissionFeedback =
          "Camera permission was denied. Allow Camera in Settings to snap catches directly, or choose from Gallery."
      }
    }

  val locationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
      val coarseGranted = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      if (fineGranted || coarseGranted) {
        permissionFeedback = null
        val coords = viewModel.resolveGpsCoordinates(context)
        if (coords != null) {
          latText = String.format("%.5f", coords.first)
          lonText = String.format("%.5f", coords.second)
        } else {
          permissionFeedback =
            "Location permission granted, though no recent GPS fix is cached yet. You can enter coordinates manually."
        }
        viewModel.refreshWeatherWithGps(context)
      } else {
        permissionFeedback =
          "Location permission was denied. Allow Location in Settings to auto-fill catch GPS and live weather, or enter coordinates manually."
      }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Wet-Hand Quick Log") },
          navigationIcon = {
            IconButton(onClick = onDismiss) {
              Icon(Icons.Rounded.Close, contentDescription = "Close log catch")
            }
          },
          actions = {
            Surface(
              color =
                if (!effectiveShareToCommunity) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
              modifier = Modifier.padding(end = 12.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector =
                    if (!effectiveShareToCommunity) Icons.Rounded.Lock else Icons.Rounded.Public,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text =
                    when {
                      isLocationPrivate -> "Location Private"
                      !effectiveShareToCommunity -> "Vault Private"
                      else -> "Fuzz Share"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          },
        )
      }
    ) { innerPadding ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (permissionFeedback != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("permission_feedback_banner"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Rounded.WarningAmber,
                  contentDescription = "Permission notice",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = permissionFeedback.orEmpty(),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
              }
              OutlinedButton(
                onClick = {
                  val settingsIntent =
                    Intent(
                      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                      Uri.fromParts("package", context.packageName, null),
                    )
                  if (settingsIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(settingsIntent)
                  }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("open_app_settings_btn"),
              ) {
                Text("Open App Settings")
              }
            }
          }
        }

        // Auto-Captured Background Telemetry Pill (Masks GPS in Private Location Mode + Shows Live Sonar)
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val gpsDisplay =
              if (isLocationPrivate) "Private Location (~3.5 mi fuzz)"
              else "${latText.take(7)}, ${lonText.take(8)}"
            Text(
              text =
                "Auto Telemetry: $gpsDisplay • ${weather.pressureInHg} inHg (${weather.pressureTrend}) • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection} • ${weather.moonPhase}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val liveReading = sonarState.reading
            if (liveReading.depthFt != null || liveReading.waterTempF != null) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  Icons.Rounded.Sensors,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(14.dp),
                )
                val sonarParts =
                  buildList<String> {
                    liveReading.depthFt?.let { add("Depth ${String.format("%.1f", it)} ft") }
                    liveReading.waterTempF?.let { add("Water ${String.format("%.1f", it)}°F") }
                    add("via ${sonarState.connectedDeviceLabel.ifBlank { "Connected Sonar" }}")
                  }.joinToString(" • ")
                Text(
                  text = "Live Sonar Auto-Filled: $sonarParts",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        // Oversized Wet-Hand Photo & Vision AI Block
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (pickedPhotoUri != null) {
              AsyncImage(
                model = pickedPhotoUri,
                contentDescription = "Selected catch photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  val cameraGranted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                      PackageManager.PERMISSION_GRANTED
                  if (cameraGranted) {
                    permissionFeedback = null
                    showCameraXCapture = true
                  } else if (onRequestCameraPermission != null) {
                    onRequestCameraPermission { granted ->
                      if (granted) {
                        permissionFeedback = null
                        showCameraXCapture = true
                      } else {
                        permissionFeedback =
                          "Camera permission was denied. Allow Camera in Settings to snap catches directly, or choose from Gallery."
                      }
                    }
                  } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                  }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1.3f).heightIn(min = 60.dp).testTag("take_catch_photo_btn"),
              ) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text("Snap Photo", fontWeight = FontWeight.Bold)
              }
              OutlinedButton(
                onClick = {
                  photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(0.95f).heightIn(min = 60.dp).testTag("pick_catch_photo_btn"),
              ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gallery")
              }
            }
            FilledTonalButton(
              onClick = {
                if (isVoiceListening) {
                  speechRecognizer?.stopListening()
                  isVoiceListening = false
                } else {
                  val micOk =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                      PackageManager.PERMISSION_GRANTED
                  if (micOk) {
                    startVoiceCatchListening()
                  } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                }
              },
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor =
                    if (isVoiceListening) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("voice_log_catch_btn"),
            ) {
              Icon(
                imageVector = if (isVoiceListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                contentDescription = "Voice log catch",
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text =
                  if (isVoiceListening) "Listening… Say species, lbs & lure"
                  else "🎙 Voice Log Catch",
                fontWeight = FontWeight.Bold,
              )
            }
            if (!voiceTranscriptPreview.isNullOrBlank()) {
              Text(
                text = "Heard: \"${voiceTranscriptPreview}\"",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
              )
            }
            if (pickedPhotoUri != null) {
              val hasVisionAccess =
                viewModel.canAccessFeature(com.example.data.billing.ProFeature.AI_GUIDE_AND_VISION)
              FilledTonalButton(
                onClick = { pickedPhotoUri?.let { viewModel.identifyFishPhoto(context, it) } },
                enabled = fishIdState !is FishIdUiState.Identifying,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("vision_autofill_btn"),
              ) {
                if (fishIdState is FishIdUiState.Identifying) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                  Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                  if (hasVisionAccess) "1-Tap AI Vision Scan (Species & Weight)"
                  else "AI Vision Scan (Pro)"
                )
              }
            }
            if (fishIdState is FishIdUiState.Error) {
              Text(
                text = (fishIdState as FishIdUiState.Error).message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }

        // One-Thumb Species Quick-Pick Chips + Predictive Input
        Text(
          text = "1-Thumb Species Tag *",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          quickSpeciesPills.forEach { sp ->
            FilterChip(
              selected = speciesName.equals(sp, ignoreCase = true),
              onClick = { speciesName = sp },
              label = { Text(sp, style = MaterialTheme.typography.labelLarge) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
        PredictiveTextField(
          value = speciesName,
          onValueChange = { speciesName = it },
          suggestions = speciesSuggestions,
          label = { Text("Or Type Species *") },
          placeholder = { Text("e.g., Largemouth Bass") },
          showSuggestionsWhenEmptyAndFocused = true,
          textFieldModifier = Modifier.testTag("catch_species_input"),
          modifier = Modifier.fillMaxWidth(),
        )

        // One-Thumb Weight Stepper + Presets
        val currentWeight = weightText.toDoubleOrNull() ?: 0.0
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "One-Thumb Weight & Length",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              FilledTonalButton(
                onClick = {
                  val next = ((currentWeight - 0.5).coerceAtLeast(0.5) * 10.0).roundToInt() / 10.0
                  weightText = next.toString()
                },
                modifier = Modifier.heightIn(min = 54.dp),
              ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease weight")
                Text("0.5")
              }
              OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = it },
                label = { Text("Weight (lbs)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              FilledTonalButton(
                onClick = {
                  val next = (((if (currentWeight <= 0.0) 1.5 else currentWeight + 0.5)) * 10.0).roundToInt() / 10.0
                  weightText = next.toString()
                },
                modifier = Modifier.heightIn(min = 54.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase weight")
                Text("0.5")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf("1.0", "2.0", "3.5", "5.0", "8.0").forEach { preset ->
                FilterChip(
                  selected = weightText == preset,
                  onClick = { weightText = preset },
                  label = { Text("$preset lb") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
            OutlinedTextField(
              value = lengthText,
              onValueChange = { lengthText = it },
              label = { Text("Length (in)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        // Sustainability: Digital Catch & Release Record + Live Daily Catch Limit Reminder
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth().testTag("catch_sustainability_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Rounded.Gavel,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Disposition & Catch Limit Reminder",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = isReleased,
                onClick = { isReleased = true },
                leadingIcon = {
                  if (isReleased) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                  }
                },
                label = { Text("Catch & Release") },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("catch_disposition_released_chip"),
              )
              FilterChip(
                selected = !isReleased,
                onClick = { isReleased = false },
                label = { Text("Kept (Harvest)") },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("catch_disposition_kept_chip"),
              )
            }

            if (matchedRegRule != null) {
              val keptToday =
                analytics.todayKeptBySpecies.entries
                  .firstOrNull {
                    it.key.equals(matchedRegRule.speciesName, ignoreCase = true) ||
                      it.key.equals(speciesName.trim(), ignoreCase = true)
                  }
                  ?.value ?: 0
              val bagMax = parseDailyBagLimitCount(matchedRegRule.dailyBagLimit)
              val lengthVal = lengthText.toDoubleOrNull()
              val lengthCheck = lengthVal?.let { matchedRegRule.evaluateLength(it) }
              val limitReached = bagMax != null && keptToday >= bagMax
              val isSizeWarning =
                lengthCheck != null &&
                  (lengthCheck.first.contains("UNDER") ||
                    lengthCheck.first.contains("OVER") ||
                    lengthCheck.first.contains("PROTECTED") ||
                    lengthCheck.first.contains("CLOSED"))
              val showAlertColor = (!isReleased && (limitReached || isSizeWarning || !matchedRegRule.seasonOpen))

              Surface(
                color =
                  if (showAlertColor) MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("catch_limit_reminder_banner"),
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  val titleColor =
                    if (showAlertColor) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer
                  Text(
                    text =
                      "${matchedRegRule.speciesName} • Bag: ${matchedRegRule.dailyBagLimit}" +
                        if (bagMax != null) " (Kept today: $keptToday/$bagMax)" else " (Kept today: $keptToday)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                  )
                  Text(
                    text = matchedRegRule.ruleSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = titleColor,
                  )
                  if (lengthCheck != null) {
                    Text(
                      text = "Length Check (${lengthVal}\"): ${lengthCheck.first} — ${lengthCheck.second}",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = titleColor,
                    )
                  }
                  if (!isReleased && limitReached) {
                    Text(
                      text = "Daily bag limit reached for ${matchedRegRule.speciesName}. Switch to Catch & Release.",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                  }
                }
              }
            }
          }
        }

        if (viewModel.isSignedIn && !isLocationPrivate) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().testTag("quick_share_club_toggle_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Share to Anglers Club",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "3–5 mi GPS fuzzing + 100% EXIF GPS metadata scrubbed from fish photo",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = shareToCommunity,
                onCheckedChange = { shareToCommunity = it },
                modifier = Modifier.testTag("quick_share_community_switch"),
              )
            }
          }
        }

        // Giant Wet-Hand 1-Tap Save Button
        Button(
          onClick = {
            if (speciesName.isBlank() || locationName.isBlank()) return@Button
            isSaving = true
            val dispositionPrefix = if (isReleased) "[C&R]" else "[KEPT]"
            val cleanUserNotes = notes.trim().removePrefix("[C&R]").removePrefix("[KEPT]").trim()
            val encodedNotes =
              if (cleanUserNotes.isBlank()) dispositionPrefix else "$dispositionPrefix $cleanUserNotes"
            val record =
              CatchRecord(
                speciesName = speciesName.trim(),
                weightLbs = weightText.replace(',', '.').toDoubleOrNull(),
                lengthIn = lengthText.replace(',', '.').toDoubleOrNull(),
                locationName = locationName.trim(),
                latitude = latText.replace(',', '.').toDoubleOrNull(),
                longitude = lonText.replace(',', '.').toDoubleOrNull(),
                mapChartId = preFill?.mapChartId ?: selectedChart.id,
                relX = preFill?.relX ?: 0.5,
                relY = preFill?.relY ?: 0.5,
                rod = rod.trim(),
                reel = reel.trim(),
                line = line.trim(),
                lure = lure.trim(),
                deepWater = deepWater,
                depthFt = depthFtText.toLongOrNull(),
                hasSeaweed = hasSeaweed,
                waterTempF = waterTempText.toDoubleOrNull(),
                waterClarity = waterClarity,
                structureType = structureType,
                weatherCondition = weather.conditionLabel,
                airTempF = weather.airTempF,
                windSpeedMph = weather.windSpeedMph,
                windDirection = weather.windDirection,
                pressureInHg = weather.pressureInHg,
                pressureTrend = weather.pressureTrend,
                moonPhase = weather.moonPhase,
                notes = encodedNotes,
                sharedToCommunity = effectiveShareToCommunity,
                caughtAtMillis = caughtAtMillis,
              )
            viewModel.saveCatch(
              context = context,
              record = record,
              pickedPhotoUri = pickedPhotoUri,
              fuzzCommunityCoords = fuzzCoords || isLocationPrivate,
              onError = { isSaving = false },
            ) {
              isSaving = false
              onDismiss()
            }
          },
          enabled = !isSaving && speciesName.isNotBlank() && locationName.isNotBlank(),
          shape = RoundedCornerShape(18.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("save_catch_button"),
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(10.dp))
          }
          Text(
            text =
              if (effectiveShareToCommunity) "Save & Fuzz-Share Catch"
              else if (isReleased) "1-Tap Save Catch & Release"
              else "1-Tap Save Kept Catch",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        // Expandable Rig, Location, Water & Opt-In Privacy Section
        OutlinedButton(
          onClick = { showFullDetails = !showFullDetails },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("toggle_full_catch_details_btn"),
        ) {
          Icon(
            imageVector = if (showFullDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
          )
          Spacer(Modifier.width(6.dp))
          Text(
            if (showFullDetails) "Hide Rig, Water & Privacy Options"
            else "More: Location, Rig, Water & Community Share"
          )
        }

        AnimatedVisibility(visible = showFullDetails) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PredictiveTextField(
              value = locationName,
              onValueChange = { locationName = it },
              suggestions = locationSuggestions,
              label = { Text("Location *") },
              showSuggestionsWhenEmptyAndFocused = true,
              textFieldModifier = Modifier.testTag("catch_location_input"),
              modifier = Modifier.fillMaxWidth(),
            )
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
            OutlinedButton(
              onClick = {
                val fineGranted =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                val coarseGranted =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (fineGranted || coarseGranted) {
                  permissionFeedback = null
                  val coords = viewModel.resolveGpsCoordinates(context)
                  if (coords != null) {
                    latText = String.format("%.5f", coords.first)
                    lonText = String.format("%.5f", coords.second)
                  } else {
                    permissionFeedback =
                      "Location permission is enabled, though no recent GPS fix is cached yet."
                  }
                  viewModel.refreshWeatherWithGps(context)
                } else {
                  locationPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_FINE_LOCATION,
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gps_weather_btn"),
            ) {
              Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Refresh GPS & Live Weather")
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Date: ${formatCatchDate(caughtAtMillis)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                  selected = System.currentTimeMillis() - caughtAtMillis < 3600_000L,
                  onClick = { caughtAtMillis = System.currentTimeMillis() },
                  label = { Text("Now") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                  selected = System.currentTimeMillis() - caughtAtMillis in 7200_000L..129_600_000L,
                  onClick = { caughtAtMillis = System.currentTimeMillis() - 86_400_000L },
                  label = { Text("Yesterday") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            // Optional Rig Details
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Rig Details (Optional)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  PredictiveTextField(
                    value = rod,
                    onValueChange = { rod = it },
                    suggestions = rodSuggestions,
                    label = { Text("Rod") },
                    placeholder = { Text("7'2\" MH") },
                    showSuggestionsWhenEmptyAndFocused = true,
                    textFieldModifier = Modifier.testTag("rig_rod_input"),
                    modifier = Modifier.weight(1f),
                  )
                  PredictiveTextField(
                    value = reel,
                    onValueChange = { reel = it },
                    suggestions = reelSuggestions,
                    label = { Text("Reel") },
                    placeholder = { Text("2500 Spin") },
                    showSuggestionsWhenEmptyAndFocused = true,
                    textFieldModifier = Modifier.testTag("rig_reel_input"),
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  PredictiveTextField(
                    value = line,
                    onValueChange = { line = it },
                    suggestions = lineSuggestions,
                    label = { Text("Line") },
                    placeholder = { Text("12lb Fluoro") },
                    showSuggestionsWhenEmptyAndFocused = true,
                    textFieldModifier = Modifier.testTag("rig_line_input"),
                    modifier = Modifier.weight(1f),
                  )
                  PredictiveTextField(
                    value = lure,
                    onValueChange = { lure = it },
                    suggestions = lureSuggestions,
                    label = { Text("Lure / Bait") },
                    placeholder = { Text("Ned Rig") },
                    showSuggestionsWhenEmptyAndFocused = true,
                    textFieldModifier = Modifier.testTag("rig_lure_input"),
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }

            // Basic Water Information
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Water Information",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilterChip(
                    selected = !deepWater,
                    onClick = { deepWater = false },
                    label = { Text("Not Deep (Shallow)") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("water_not_deep_chip"),
                  )
                  FilterChip(
                    selected = deepWater,
                    onClick = { deepWater = true },
                    label = { Text("Deep Water") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("water_deep_chip"),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("Seaweed on the ground?", style = MaterialTheme.typography.bodyLarge)
                  Switch(
                    checked = hasSeaweed,
                    onCheckedChange = { hasSeaweed = it },
                    modifier = Modifier.testTag("water_seaweed_switch"),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = depthFtText,
                    onValueChange = { depthFtText = it },
                    label = { Text("Depth (ft)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = waterTempText,
                    onValueChange = { waterTempText = it },
                    label = { Text("Water Temp (°F)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(
                  modifier = Modifier.horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  listOf("Clear", "Stained", "Murky").forEach { c ->
                    FilterChip(
                      selected = waterClarity == c,
                      onClick = { waterClarity = c },
                      label = { Text(c) },
                      modifier = Modifier.heightIn(min = 48.dp),
                    )
                  }
                }
              }
            }

            // Zero-Leak Vault Privacy Settings
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      "Zero-Leak Vault Privacy (Opt-In Share)",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      when {
                        isLocationPrivate ->
                          "Location Privacy Mode is ON — community sharing is locked off so your spot stays strictly private."
                        !viewModel.isSignedIn ->
                          "Saved strictly to your on-device Local Vault (sign in under Community to share publicly)."
                        !shareToCommunity ->
                          "Private by default: exact honey-hole pins never leave your Vault."
                        else ->
                          "Shared to Community Feed with 3–5 mile coordinate grid fuzzing."
                      },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = effectiveShareToCommunity,
                    onCheckedChange = {
                      if (viewModel.isSignedIn && !isLocationPrivate) shareToCommunity = it
                    },
                    enabled = viewModel.isSignedIn && !isLocationPrivate,
                  )
                }
                if (effectiveShareToCommunity) {
                  Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      "Scramble Lat/Long to 3–5 mi Grid",
                      style = MaterialTheme.typography.labelLarge,
                    )
                    Switch(checked = fuzzCoords, onCheckedChange = { fuzzCoords = it })
                  }
                }
              }
            }

            OutlinedTextField(
              value = notes,
              onValueChange = { notes = it },
              label = { Text("Field Notes") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(Modifier.height(24.dp))
      }
    }
  }

  if (showCameraXCapture) {
    CatchCameraXDialog(
      onPhotoCaptured = { uri ->
        pickedPhotoUri = uri
        permissionFeedback = null
        showCameraXCapture = false
      },
      onFallbackSystemCamera = {
        val photoUri = createCameraPhotoUri(context)
        pendingCameraUri = photoUri
        cameraLauncher.launch(photoUri)
      },
      onDismiss = { showCameraXCapture = false },
    )
  }
}

private fun createCameraPhotoUri(context: Context): Uri {
  val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
  val photoFile = File(dir, "catch_cam_${UUID.randomUUID()}.jpg")
  return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}
