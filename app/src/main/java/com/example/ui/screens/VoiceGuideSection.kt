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
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.remote.OfflineCharts
import com.example.ui.AnglerViewModel
import com.example.ui.CatchDraftPreFill
import com.example.ui.GuideTurnItem
import com.example.ui.UiState
import com.example.ui.VoiceGuideUiState
import com.example.ui.components.PredictiveTextField
import com.example.ui.components.launchMapDirections
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun VoiceGuideSection(
  viewModel: AnglerViewModel,
  onNavigateToMap: () -> Unit,
  onSwitchToPhotoId: () -> Unit,
  onNavigateToLogCatch: (CatchDraftPreFill) -> Unit,
) {
  val context = LocalContext.current
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val selectedChart by viewModel.selectedChart.collectAsStateWithLifecycle()
  val mapFocusTarget by viewModel.mapFocusTarget.collectAsStateWithLifecycle()
  val tackleState by viewModel.tackleState.collectAsStateWithLifecycle()
  val guideState by viewModel.voiceGuideState.collectAsStateWithLifecycle()
  val guideHistory by viewModel.guideHistory.collectAsStateWithLifecycle()

  var queryText by remember { mutableStateOf("") }
  var attachedPhotoUri by remember { mutableStateOf<Uri?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var isListening by remember { mutableStateOf(false) }
  var speakReplies by remember { mutableStateOf(true) }
  var permissionNotice by remember { mutableStateOf<String?>(null) }
  var gpsLockedLabel by remember { mutableStateOf<String?>(null) }

  var ttsReady by remember { mutableStateOf(false) }
  val tts =
    remember(context) {
      var engine: TextToSpeech? = null
      engine =
        TextToSpeech(context.applicationContext) { status ->
          if (status == TextToSpeech.SUCCESS) {
            engine?.language = Locale.getDefault()
            ttsReady = true
          }
        }
      engine
    }

  DisposableEffect(tts) {
    onDispose {
      tts.stop()
      tts.shutdown()
    }
  }

  fun submitPrompt(prompt: String) {
    val clean = prompt.trim()
    if (clean.isBlank()) return
    val photoForTurn = attachedPhotoUri
    queryText = ""
    attachedPhotoUri = null
    viewModel.askVoiceFishingGuide(context, clean, photoForTurn) { advice ->
      if (speakReplies && ttsReady && advice.spokenReply.isNotBlank()) {
        tts.speak(advice.spokenReply, TextToSpeech.QUEUE_FLUSH, null, "guide_${System.currentTimeMillis()}")
      }
      when (advice.voiceAction) {
        "OPEN_MAP" -> onNavigateToMap()
        "OPEN_CAMERA_ID" -> onSwitchToPhotoId()
        "OPEN_LOG_CATCH" ->
          onNavigateToLogCatch(
            CatchDraftPreFill(
              locationName = advice.resolvedLocationLabel,
              lure = advice.recommendedLure,
              latitude = advice.resolvedLatitude,
              longitude = advice.resolvedLongitude,
              photoUri = photoForTurn,
            )
          )
      }
    }
  }

  val fallbackSpeechLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
      isListening = false
      val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
      val spoken = matches?.firstOrNull().orEmpty()
      if (spoken.isNotBlank()) {
        queryText = spoken
        submitPrompt(spoken)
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
          isListening = true
          permissionNotice = null
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
          isListening = false
        }

        override fun onError(error: Int) {
          isListening = false
          if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            permissionNotice = "Couldn't catch that speech cleanly. Try speaking again or type your question."
          }
        }

        override fun onResults(results: Bundle?) {
          isListening = false
          val text =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
          if (text.isNotBlank()) {
            queryText = text
            submitPrompt(text)
          }
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val partial =
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
          if (!partial.isNullOrBlank()) {
            queryText = partial
          }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
      }
    )
    onDispose {
      speechRecognizer?.destroy()
    }
  }

  fun startListeningNow() {
    tts.stop()
    if (speechRecognizer != null) {
      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Angler Command where you're fishing or what to throw…")
        }
      isListening = true
      speechRecognizer.startListening(intent)
    } else {
      val fallbackIntent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Angler Command where you're fishing…")
        }
      if (fallbackIntent.resolveActivity(context.packageManager) != null) {
        isListening = true
        fallbackSpeechLauncher.launch(fallbackIntent)
      } else {
        permissionNotice = "Speech recognition service is unavailable on this device. Type your question below."
      }
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        permissionNotice = null
        startListeningNow()
      } else {
        permissionNotice = "Microphone permission was denied. Enable Microphone in Settings for voice control."
      }
    }

  val locationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val granted =
        results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      if (granted) {
        permissionNotice = null
        val coords = viewModel.resolveGpsCoordinates(context)
        gpsLockedLabel =
          coords?.let { String.format(Locale.US, "%.4f, %.4f", it.first, it.second) } ?: "Enabled"
        viewModel.refreshWeatherWithGps(context)
      } else {
        permissionNotice = "Location permission was denied. Enable Location in Settings to use live GPS context."
      }
    }

  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
      if (captured) {
        pendingCameraUri?.let { attachedPhotoUri = it }
        permissionNotice = null
      }
    }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        val uri = createGuideCameraUri(context)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
      } else {
        permissionNotice = "Camera permission was denied. Allow Camera in Settings or attach a photo from Gallery."
      }
    }

  val galleryPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        attachedPhotoUri = uri
      }
    }

  val tackleCount = (tackleState as? UiState.Success)?.data?.size ?: 0

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Compact Live Context Bar (Location + Weather + Tackle + TTS toggle)
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = gpsLockedLabel?.let { "GPS: $it" } ?: mapFocusTarget.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                "${weather.airTempF.roundToInt()}°F • ${weather.windSpeedMph.roundToInt()} mph ${weather.windDirection} • ${weather.pressureTrend} • $tackleCount lures",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                val fineOk =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                val coarseOk =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (fineOk || coarseOk) {
                  val coords = viewModel.resolveGpsCoordinates(context)
                  gpsLockedLabel =
                    coords?.let { String.format(Locale.US, "%.4f, %.4f", it.first, it.second) }
                      ?: "Enabled"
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
              modifier = Modifier.testTag("guide_gps_btn"),
            ) {
              Icon(
                Icons.Rounded.MyLocation,
                contentDescription = "Use live GPS & weather",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = {
                speakReplies = !speakReplies
                if (!speakReplies) tts.stop()
              },
              modifier = Modifier.testTag("guide_tts_toggle"),
            ) {
              Icon(
                if (speakReplies) Icons.AutoMirrored.Rounded.VolumeUp
                else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = if (speakReplies) "Voice replies enabled" else "Voice replies muted",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    if (permissionNotice != null) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = permissionNotice.orEmpty(),
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
              onClick = {
                val intent =
                  Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                  )
                if (intent.resolveActivity(context.packageManager) != null) {
                  context.startActivity(intent)
                }
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Open App Settings")
            }
          }
        }
      }
    }

    // Voice Control & Camera Card
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Button(
            onClick = {
              if (isListening) {
                speechRecognizer?.stopListening()
                isListening = false
              } else {
                val micOk =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (micOk) {
                  startListeningNow()
                } else {
                  micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
              }
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor =
                  if (isListening) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.primary
              ),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("voice_guide_mic_btn"),
          ) {
            Icon(
              if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isListening) "Listening… Tap to Stop" else "Speak to Angler Command AI",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }

          if (attachedPhotoUri != null) {
            Box(modifier = Modifier.fillMaxWidth()) {
              AsyncImage(
                model = attachedPhotoUri,
                contentDescription = "Attached water or lure photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)),
              )
              IconButton(
                onClick = { attachedPhotoUri = null },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                  shape = RoundedCornerShape(20.dp),
                ) {
                  Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove attached photo",
                    modifier = Modifier.padding(4.dp),
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                val camOk =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (camOk) {
                  val uri = createGuideCameraUri(context)
                  pendingCameraUri = uri
                  cameraLauncher.launch(uri)
                } else {
                  cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
              },
              shape = RoundedCornerShape(50),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_camera_btn"),
            ) {
              Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Snap Spot")
            }
            OutlinedButton(
              onClick = {
                galleryPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              shape = RoundedCornerShape(50),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Gallery")
            }
          }

          val guideSuggestions =
            remember(mapFocusTarget.label, selectedChart.id, tackleCount) {
              listOf(
                "What fish are biting near ${mapFocusTarget.label} today?",
                "What lure and rig setup should I use right now?",
                "Should I fish shallow cover or deeper drop-offs in this temperature?",
                "Where should I cast in this wind, tide, and barometer?",
                "Which day in the next 7 days has the strongest bite window?",
                "Recommend a setup from my tacklebox for stained water",
              ) + OfflineCharts.charts.map { "What's biting at ${it.name}?" }
            }

          PredictiveTextField(
            value = queryText,
            onValueChange = { queryText = it },
            suggestions = guideSuggestions,
            label = { Text("Ask about local waters, fish, lures, or conditions") },
            placeholder = { Text("Ask which species are active or what lure to tie on…") },
            singleLine = false,
            maxLines = 3,
            extraTrailingIcon = {
              IconButton(
                onClick = { submitPrompt(queryText) },
                enabled = queryText.isNotBlank() && guideState !is VoiceGuideUiState.Thinking,
                modifier = Modifier.testTag("guide_send_btn"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send question")
              }
            },
            textFieldModifier = Modifier.testTag("guide_query_input"),
            modifier = Modifier.fillMaxWidth(),
          )

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val quickPrompts =
              listOf(
                "Local fish biting" to
                  "What fish species are biting near ${mapFocusTarget.label} today and where are they holding?",
                "Best lure now" to
                  "What lure, color, and retrieve pace should I throw right now in these conditions?",
                "Shallow vs deep" to
                  "Should I target shallow cover or deeper structure given today's water temp and pressure?",
                "Wind & barometer" to
                  "Where should I cast in this wind direction and barometric trend?",
                "Best day this week" to
                  "Which day in the upcoming 7-day forecast has the best bite window?",
              )
            quickPrompts.forEach { (chipLabel, fullPrompt) ->
              AssistChip(
                onClick = { submitPrompt(fullPrompt) },
                label = { Text(chipLabel) },
                shape = RoundedCornerShape(50),
              )
            }
          }

          when (val state = guideState) {
            is VoiceGuideUiState.Idle -> {}
            is VoiceGuideUiState.Thinking -> {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                  Text(
                    text = "Checking spot location, live weather & your tacklebox…",
                    style = MaterialTheme.typography.bodyMedium,
                  )
                }
              }
            }
            is VoiceGuideUiState.Error -> {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = { viewModel.dismissVoiceGuideError() }) {
                    Text("Dismiss")
                  }
                }
              }
            }
          }
        }
      }
    }

    items(guideHistory, key = { it.id }) { turn ->
      GuideTurnCard(
        turn = turn,
        onReadAloud = {
          if (ttsReady && turn.advice.spokenReply.isNotBlank()) {
            tts.speak(turn.advice.spokenReply, TextToSpeech.QUEUE_FLUSH, null, turn.id)
          }
        },
        onStopSpeech = { tts.stop() },
        onOpenMap = onNavigateToMap,
        onDirections = {
          launchMapDirections(
            context = context,
            latitude = turn.advice.resolvedLatitude,
            longitude = turn.advice.resolvedLongitude,
            label = turn.advice.resolvedLocationLabel,
          )
        },
        onLogCatchWithAdvice = {
          onNavigateToLogCatch(
            CatchDraftPreFill(
              locationName = turn.advice.resolvedLocationLabel,
              lure = turn.advice.recommendedLure,
              latitude = turn.advice.resolvedLatitude,
              longitude = turn.advice.resolvedLongitude,
              photoUri = turn.photoUri,
            )
          )
        },
        onReportAnswer = {
          viewModel.reportContent(
            targetType = "ai_response",
            targetId = turn.id,
            reason = "User flagged AI guide response: ${turn.advice.headline}",
          )
        },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideTurnCard(
  turn: GuideTurnItem,
  onReadAloud: () -> Unit,
  onStopSpeech: () -> Unit,
  onOpenMap: () -> Unit,
  onDirections: () -> Unit,
  onLogCatchWithAdvice: () -> Unit,
  onReportAnswer: () -> Unit,
) {
  val advice = turn.advice
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("guide_turn_${turn.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "You: \"${turn.userQuery}\"",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      turn.photoUri?.let { uri ->
        AsyncImage(
          model = uri,
          contentDescription = "Question photo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(12.dp)),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = advice.headline,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Row {
          IconButton(onClick = onReadAloud) {
            Icon(
              Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = "Read answer aloud",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(onClick = onStopSpeech) {
            Icon(
              Icons.Rounded.Stop,
              contentDescription = "Stop speech",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = advice.resolvedLocationLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          if (!advice.spotWeatherSummary.isNullOrBlank()) {
            Text(
              text = "Live Spot Weather: ${advice.spotWeatherSummary}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }

      if (advice.spotSummary.isNotBlank()) {
        Text(text = advice.spotSummary, style = MaterialTheme.typography.bodyMedium)
      }

      if (advice.targetSpecies.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          advice.targetSpecies.forEach { sp ->
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = sp,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Recommended Lure & Rig Setup",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Lure / Bait: ${advice.recommendedLure}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Setup: ${advice.recommendedRigSetup}",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }

      if (advice.weatherAndWaterAdvice.isNotBlank()) {
        HorizontalDivider()
        Text(
          text = "Weather & Water Playbook",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(text = advice.weatherAndWaterAdvice, style = MaterialTheme.typography.bodyMedium)
      }

      if (advice.regsAndSafetyNote.isNotBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              Icons.Rounded.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = advice.regsAndSafetyNote,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpenMap,
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Map")
        }
        OutlinedButton(
          onClick = onDirections,
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_directions_btn"),
        ) {
          Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Go")
        }
        Button(
          onClick = onLogCatchWithAdvice,
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Log")
        }
      }
      TextButton(
        onClick = onReportAnswer,
        modifier = Modifier.align(Alignment.End).testTag("guide_report_ai_btn"),
      ) {
        Text("Report AI Answer", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

private fun createGuideCameraUri(context: Context): Uri {
  val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
  val photoFile = File(dir, "guide_cam_${UUID.randomUUID()}.jpg")
  return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}
