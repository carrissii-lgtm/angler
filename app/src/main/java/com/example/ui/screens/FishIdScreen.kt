package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.billing.ProFeature
import com.example.data.local.FishSpeciesEntity
import com.example.ui.AnglerViewModel
import com.example.ui.CatchDraftPreFill
import com.example.ui.FishIdUiState
import com.example.ui.UiState
import com.example.ui.components.AnglerScreenHeader
import com.example.ui.components.PredictiveTextField
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FishIdScreen(
  viewModel: AnglerViewModel,
  onNavigateToMap: () -> Unit,
  onNavigateToLogCatch: (CatchDraftPreFill) -> Unit,
) {
  val context = LocalContext.current
  val speciesList by viewModel.fishSpecies.collectAsStateWithLifecycle()
  val fishIdState by viewModel.fishIdState.collectAsStateWithLifecycle()
  val fishScanHistory by viewModel.fishScanHistory.collectAsStateWithLifecycle()
  val pendingFishScans by viewModel.pendingFishScans.collectAsStateWithLifecycle()
  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val mapFocusTarget by viewModel.mapFocusTarget.collectAsStateWithLifecycle()
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val catchesState by viewModel.catchesState.collectAsStateWithLifecycle()
  val loggedCatches = (catchesState as? UiState.Success)?.data.orEmpty()
  val billingState by viewModel.billingState.collectAsStateWithLifecycle()
  val canUseAiTools = billingState.canAccess(ProFeature.AI_GUIDE_AND_VISION)

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = AI Fish ID, 1 = Voice AI, 2 = Fish DB
  var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

  // Visual Trait Matcher filters (works offline)
  var showTraitMatcher by remember { mutableStateOf(false) }
  var traitWater by remember { mutableStateOf("All") }
  var traitShape by remember { mutableStateOf("All") }
  var traitColor by remember { mutableStateOf("All") }
  var traitPattern by remember { mutableStateOf("All") }

  // Database search & filter
  var dbSearch by remember { mutableStateOf("") }
  var dbWaterFilter by remember { mutableStateOf("All") }
  var dbShapeFilter by remember { mutableStateOf("All") }

  var inspectedSpecies by remember { mutableStateOf<FishSpeciesEntity?>(null) }

  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var showCameraXCapture by remember { mutableStateOf(false) }
  var cameraDeniedNotice by remember { mutableStateOf<String?>(null) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        cameraDeniedNotice = null
        selectedPhotoUri = uri
        viewModel.identifyFishPhoto(context, uri)
      }
    }

  val fishCameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
      if (captured) {
        pendingCameraUri?.let { uri ->
          cameraDeniedNotice = null
          selectedPhotoUri = uri
          viewModel.identifyFishPhoto(context, uri)
        }
      }
    }

  val fishCameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        cameraDeniedNotice = null
        showCameraXCapture = true
      } else {
        cameraDeniedNotice =
          "Camera permission denied. Choose a photo from Gallery or enable Camera in Settings."
      }
    }

  val waterOptions = remember { listOf("All", "Freshwater", "Saltwater", "Brackish") }
  val shapeOptions =
    remember { listOf("All", "Torpedo", "Deep-Bodied", "Elongated", "Flat / Bottom", "Streamlined") }
  val colorOptions =
    remember {
      listOf(
        "All",
        "Olive / Green",
        "Silver / Chrome",
        "Bronze / Gold",
        "Red / Copper",
        "Blue / Steel",
        "Dark / Mottled",
      )
    }
  val patternOptions =
    remember {
      listOf(
        "All",
        "Lateral Stripe",
        "Speckled / Spotted",
        "Vertical Bars",
        "Solid / Countershaded",
        "Mottled / Marbled",
      )
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Spacer(Modifier.statusBarsPadding().height(8.dp))

    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AnglerScreenHeader(
        title = "Fish ID",
        subtitle = "${mapFocusTarget.label} • ${weather.airTempF.roundToInt()}°F • ${speciesList.size}-species offline DB",
      )

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
          icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
          modifier = Modifier.testTag("fish_tab_photo_id"),
        ) {
          Text("Photo ID")
        }
        SegmentedButton(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
          icon = { Icon(Icons.Rounded.Mic, contentDescription = null) },
          modifier = Modifier.testTag("fish_tab_voice_guide"),
        ) {
          Text("Voice AI")
        }
        SegmentedButton(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
          icon = { Icon(Icons.Rounded.Book, contentDescription = null) },
          modifier = Modifier.testTag("fish_tab_database"),
        ) {
          Text("Fish DB")
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    if ((selectedTab == 0 || selectedTab == 1) && !canUseAiTools) {
      Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Angler Command Pro Feature",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = ProFeature.AI_GUIDE_AND_VISION.benefit,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Button(
              onClick = { viewModel.openProPaywall(ProFeature.AI_GUIDE_AND_VISION) },
              shape = RoundedCornerShape(50),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fish_id_unlock_pro_btn"),
            ) {
              Text("View Pro Plans (Subscription or Lifetime)")
            }
          }
        }
        OutlinedButton(
          onClick = { selectedTab = 2 },
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Text("Browse Free Offline 42-Species Fish DB")
        }
      }
    } else if (selectedTab == 1) {
      VoiceGuideSection(
        viewModel = viewModel,
        onNavigateToMap = onNavigateToMap,
        onSwitchToPhotoId = { selectedTab = 0 },
        onNavigateToLogCatch = onNavigateToLogCatch,
      )
    } else if (selectedTab == 0) {
      val traitMatches =
        remember(speciesList, traitWater, traitShape, traitColor, traitPattern) {
          speciesList.filter { s ->
            (traitWater == "All" || s.waterType.equals(traitWater, ignoreCase = true)) &&
              (traitShape == "All" || s.bodyShape.equals(traitShape, ignoreCase = true)) &&
              (traitColor == "All" || s.primaryColor.equals(traitColor, ignoreCase = true)) &&
              (traitPattern == "All" || s.pattern.equals(traitPattern, ignoreCase = true))
          }
        }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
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
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "AI Fish Scanner",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "Snap or upload a photo for instant species ID, size estimate & rig match.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (!isOnline) {
                Surface(
                  color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth().testTag("fish_id_offline_banner"),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = "Offline Field Mode — Auto-Queue Enabled",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                      )
                    }
                    Text(
                      text =
                        "Photos snapped now are saved to your Pending AI Queue and automatically identified when signal returns. Or use the Offline Visual Trait Matcher & 42-Species DB right away.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      TextButton(onClick = { showTraitMatcher = true }) {
                        Text("Open Offline Trait Matcher")
                      }
                      TextButton(onClick = { selectedTab = 2 }) {
                        Text("Browse 42-Species DB")
                      }
                    }
                  }
                }
              }

              val previewUri =
                (fishIdState as? FishIdUiState.Identified)?.photoUri ?: selectedPhotoUri
              if (previewUri != null) {
                AsyncImage(
                  model = previewUri,
                  contentDescription = "Selected fish photo for identification",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(14.dp)),
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = {
                    val camGranted =
                      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (camGranted) {
                      cameraDeniedNotice = null
                      showCameraXCapture = true
                    } else {
                      fishCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                  },
                  shape = RoundedCornerShape(50),
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("camera_fish_photo_btn"),
                ) {
                  Icon(
                    Icons.Rounded.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Scan Fish")
                }
                OutlinedButton(
                  onClick = {
                    photoPicker.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  shape = RoundedCornerShape(50),
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("pick_fish_photo_btn"),
                ) {
                  Icon(
                    Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Gallery")
                }
                if (previewUri != null && fishIdState !is FishIdUiState.Identifying) {
                  OutlinedButton(
                    onClick = { viewModel.identifyFishPhoto(context, previewUri) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("reanalyze_fish_btn"),
                  ) {
                    Icon(
                      Icons.Rounded.Refresh,
                      contentDescription = "Re-analyze photo",
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }

              if (cameraDeniedNotice != null) {
                Text(
                  text = cameraDeniedNotice.orEmpty(),
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }

              when (val state = fishIdState) {
                is FishIdUiState.Idle -> {}
                is FishIdUiState.Identifying -> {
                  Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                      Text(
                        text = "Analyzing jaw line, dorsal fins, markings & local watershed species…",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                      )
                    }
                  }
                }
                is FishIdUiState.Error -> {
                  Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(12.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                      )
                      TextButton(onClick = { viewModel.resetFishId() }) {
                        Text("Dismiss")
                      }
                    }
                  }
                }
                is FishIdUiState.Identified -> {
                  val res = state.result
                  val dbMatch = state.matchedDatabaseSpecies
                  if (!res.isFishDetected) {
                    Surface(
                      color = MaterialTheme.colorScheme.tertiaryContainer,
                      shape = RoundedCornerShape(16.dp),
                      modifier = Modifier.fillMaxWidth().testTag("fish_id_no_fish_card"),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Text(
                          text = "No Fish Clearly Detected",
                          style = MaterialTheme.typography.titleMedium,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                          text =
                            res.identifyingTraits.ifBlank {
                              "Try snapping a clear side-profile photo showing the head, dorsal fin, and tail in bright light."
                            },
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                      }
                    }
                  } else {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = RoundedCornerShape(16.dp),
                      modifier = Modifier.fillMaxWidth().testTag("fish_id_result_card"),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.Top,
                        ) {
                          Column(modifier = Modifier.weight(1f)) {
                            Text(
                              text = res.speciesName,
                              style = MaterialTheme.typography.titleLarge,
                              fontWeight = FontWeight.Bold,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            if (res.scientificName.isNotBlank()) {
                              Text(
                                text = res.scientificName,
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color =
                                  MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                              )
                            }
                            Text(
                              text = res.waterPreference,
                              style = MaterialTheme.typography.labelMedium,
                              color =
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                          }
                          Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(50),
                          ) {
                            Text(
                              text = "${res.confidencePercent}% • ${res.confidence}",
                              style = MaterialTheme.typography.labelMedium,
                              fontWeight = FontWeight.ExtraBold,
                              color = MaterialTheme.colorScheme.onPrimary,
                              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                          }
                        }

                        val estParts =
                          listOfNotNull(
                            res.estimatedLengthIn?.let { "Est. Length" to "${String.format("%.1f", it)} in" },
                            res.estimatedWeightLbs?.let { "Est. Weight" to "${String.format("%.1f", it)} lb" },
                            res.detectedLure.takeIf { it.isNotBlank() }?.let { "Lure Spotted" to it },
                          )
                        if (estParts.isNotEmpty()) {
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            estParts.forEach { (metricLabel, metricVal) ->
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                              ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                  Text(
                                    text = metricLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                  )
                                  Text(
                                    text = metricVal,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                  )
                                }
                              }
                            }
                          }
                        }

                        if (res.identifyingTraits.isNotBlank()) {
                          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                              text = "Why AI Matched This Fish",
                              style = MaterialTheme.typography.labelMedium,
                              fontWeight = FontWeight.Bold,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                              text = res.identifyingTraits,
                              style = MaterialTheme.typography.bodyMedium,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                          }
                        }

                        if (res.contextualBiteInsight.isNotBlank() || res.personalHistoryComparison.isNotBlank()) {
                          Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("fish_id_context_insight_card"),
                          ) {
                            Column(
                              modifier = Modifier.padding(10.dp),
                              verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                              if (res.contextualBiteInsight.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                  Text(
                                    text = "Location & Weather Pattern",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                  )
                                  Text(
                                    text = res.contextualBiteInsight,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                  )
                                }
                              }
                              if (res.personalHistoryComparison.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                  Text(
                                    text = "Your Fishing History Match",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                  )
                                  Text(
                                    text = res.personalHistoryComparison,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                  )
                                }
                              }
                            }
                          }
                        }

                        if (res.recommendedLures.isNotBlank() || res.suggestedRig.isNotBlank()) {
                          Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                          ) {
                            Column(
                              modifier = Modifier.padding(10.dp),
                              verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                              if (res.recommendedLures.isNotBlank()) {
                                Text(
                                  text = "Top Lures & Bait: ${res.recommendedLures}",
                                  style = MaterialTheme.typography.bodySmall,
                                  fontWeight = FontWeight.SemiBold,
                                  color = MaterialTheme.colorScheme.onSurface,
                                )
                              }
                              if (res.suggestedRig.isNotBlank()) {
                                Text(
                                  text = "Suggested Rig: ${res.suggestedRig}",
                                  style = MaterialTheme.typography.bodySmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                              }
                            }
                          }
                        }

                        if (res.handlingAndSafetyNote.isNotBlank()) {
                          Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(12.dp),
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
                                text = res.handlingAndSafetyNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                              )
                            }
                          }
                        }

                        if (res.alternateCandidates.isNotEmpty()) {
                          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                              text = "Close Lookalikes to Verify",
                              style = MaterialTheme.typography.labelMedium,
                              fontWeight = FontWeight.Bold,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            res.alternateCandidates.forEach { alt ->
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                              ) {
                                Row(
                                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                  horizontalArrangement = Arrangement.SpaceBetween,
                                  verticalAlignment = Alignment.CenterVertically,
                                ) {
                                  Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                      text = "${alt.speciesName} (${alt.confidencePercent}%)",
                                      style = MaterialTheme.typography.labelLarge,
                                      fontWeight = FontWeight.Bold,
                                      color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (alt.distinguishingDifference.isNotBlank()) {
                                      Text(
                                        text = alt.distinguishingDifference,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                      )
                                    }
                                  }
                                  TextButton(
                                    onClick = {
                                      onNavigateToLogCatch(
                                        CatchDraftPreFill(
                                          speciesName = alt.speciesName,
                                          lengthIn =
                                            res.estimatedLengthIn?.let { String.format("%.1f", it) } ?: "",
                                          weightLbs =
                                            res.estimatedWeightLbs?.let { String.format("%.1f", it) } ?: "",
                                          lure = res.detectedLure,
                                          locationName = mapFocusTarget.label,
                                          latitude = mapFocusTarget.latitude,
                                          longitude = mapFocusTarget.longitude,
                                          photoUri = state.photoUri,
                                        )
                                      )
                                    }
                                  ) {
                                    Text("Log Alt")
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
                          if (dbMatch != null) {
                            OutlinedButton(
                              onClick = { inspectedSpecies = dbMatch },
                              shape = RoundedCornerShape(50),
                              modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                              Text("Species Guide")
                            }
                          }
                          Button(
                            onClick = {
                              onNavigateToLogCatch(
                                CatchDraftPreFill(
                                  speciesName = dbMatch?.commonName ?: res.speciesName,
                                  lengthIn =
                                    res.estimatedLengthIn?.let { String.format("%.1f", it) } ?: "",
                                  weightLbs =
                                    res.estimatedWeightLbs?.let { String.format("%.1f", it) } ?: "",
                                  lure = res.detectedLure,
                                  locationName = mapFocusTarget.label,
                                  latitude = mapFocusTarget.latitude,
                                  longitude = mapFocusTarget.longitude,
                                  photoUri = state.photoUri,
                                )
                              )
                            },
                            shape = RoundedCornerShape(50),
                            modifier =
                              Modifier.weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("log_identified_catch_btn"),
                          ) {
                            Icon(
                              Icons.Rounded.Phishing,
                              contentDescription = null,
                              modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Log Catch")
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (pendingFishScans.isNotEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(18.dp),
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ),
              border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("pending_offline_fish_scans_card"),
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
                      text = "Pending Offline AI Queue (${pendingFishScans.size})",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text =
                        if (isOnline) "Signal detected — ready to identify queued photos"
                        else "Waiting for cell/Wi-Fi signal to auto-identify",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isOnline) {
                    Button(
                      onClick = { viewModel.processPendingFishScans(context) },
                      shape = RoundedCornerShape(50),
                      modifier = Modifier.heightIn(min = 44.dp).testTag("run_pending_scans_btn"),
                    ) {
                      Text("Run AI Now")
                    }
                  }
                }

                pendingFishScans.forEach { queued ->
                  Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(10.dp),
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      AsyncImage(
                        model = File(queued.localPhotoPath),
                        contentDescription = "Queued offline fish photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                      )
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                          text = queued.locationLabel,
                          style = MaterialTheme.typography.labelLarge,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1,
                        )
                        Text(
                          text =
                            when (queued.status) {
                              "IDENTIFYING" -> "Running AI Identification…"
                              "FAILED" -> queued.errorMessage.ifBlank { "Queued for retry" }
                              else -> "Queued for AI ID on reconnect"
                            },
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(
                          onClick = {
                            onNavigateToLogCatch(
                              CatchDraftPreFill(
                                locationName = queued.locationLabel,
                                latitude = queued.latitude,
                                longitude = queued.longitude,
                                photoUri = Uri.fromFile(File(queued.localPhotoPath)),
                              )
                            )
                          },
                          contentPadding = PaddingValues(0.dp),
                        ) {
                          Text("Log Catch Now")
                        }
                      }
                      IconButton(
                        onClick = { viewModel.removePendingFishScan(queued.id) },
                        modifier = Modifier.size(44.dp),
                      ) {
                        Icon(
                          Icons.Rounded.DeleteOutline,
                          contentDescription = "Remove queued scan",
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (fishScanHistory.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "Recent AI Scans (${fishScanHistory.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                fishScanHistory.forEach { scan ->
                  Card(
                    onClick = {
                      selectedPhotoUri = scan.photoUri
                      viewModel.selectPreviousFishScan(scan)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors =
                      CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                      ),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.width(148.dp).testTag("recent_scan_${scan.id}"),
                  ) {
                    Column {
                      AsyncImage(
                        model = scan.photoUri,
                        contentDescription = scan.result.speciesName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(84.dp),
                      )
                      Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                      ) {
                        Text(
                          text = scan.result.speciesName,
                          style = MaterialTheme.typography.labelLarge,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1,
                        )
                        Text(
                          text = "${scan.result.confidencePercent}% • ${scan.locationLabel}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Offline Visual Trait Matcher (collapsible for sleek layout)
        val hasActiveTraits =
          traitWater != "All" || traitShape != "All" || traitColor != "All" || traitPattern != "All"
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
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { showTraitMatcher = !showTraitMatcher },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column {
                    Text(
                      text = "Offline Trait Matcher",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "${traitMatches.size} of ${speciesList.size} species match (no signal needed)",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (hasActiveTraits) {
                    TextButton(
                      onClick = {
                        traitWater = "All"
                        traitShape = "All"
                        traitColor = "All"
                        traitPattern = "All"
                      }
                    ) {
                      Text("Reset")
                    }
                  }
                  Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(50),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = if (showTraitMatcher) "Hide" else "Filters",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                      )
                      Icon(
                        if (showTraitMatcher) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription =
                          if (showTraitMatcher) "Collapse offline filters" else "Expand offline filters",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                      )
                    }
                  }
                }
              }

              AnimatedVisibility(visible = showTraitMatcher) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  TraitFilterRow("Water Type", waterOptions, traitWater) { traitWater = it }
                  TraitFilterRow("Body Shape", shapeOptions, traitShape) { traitShape = it }
                  TraitFilterRow("Primary Color", colorOptions, traitColor) { traitColor = it }
                  TraitFilterRow("Pattern", patternOptions, traitPattern) { traitPattern = it }
                }
              }
            }
          }
        }

        if (showTraitMatcher || hasActiveTraits) {
          items(traitMatches.take(12), key = { "trait_${it.id}" }) { species ->
            SpeciesListCard(
              species = species,
              onClick = { inspectedSpecies = species },
            )
          }
        }
      }
    } else {
      // Full 42-Species Database Explorer
      val filteredDb =
        remember(speciesList, dbSearch, dbWaterFilter, dbShapeFilter) {
          val q = dbSearch.trim()
          speciesList.filter { s ->
            val matchesQuery =
              q.isBlank() ||
                s.commonName.contains(q, true) ||
                s.scientificName.contains(q, true) ||
                s.family.contains(q, true) ||
                s.identifyingTraits.contains(q, true) ||
                s.topLures.contains(q, true) ||
                s.habitatRegions.contains(q, true)
            val matchesWater =
              dbWaterFilter == "All" || s.waterType.equals(dbWaterFilter, ignoreCase = true)
            val matchesShape =
              dbShapeFilter == "All" || s.bodyShape.equals(dbShapeFilter, ignoreCase = true)
            matchesQuery && matchesWater && matchesShape
          }
        }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          val dbSearchSuggestions =
            remember(speciesList) {
              speciesList.map { it.commonName } +
                listOf("Freshwater", "Saltwater", "Deep", "Shallow", "Spinnerbait", "Ned Rig", "Jig")
            }
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PredictiveTextField(
              value = dbSearch,
              onValueChange = { dbSearch = it },
              suggestions = dbSearchSuggestions,
              label = { Text("Search species, traits, lures, or waters") },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              extraTrailingIcon = {
                if (dbSearch.isNotBlank()) {
                  IconButton(onClick = { dbSearch = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                  }
                }
              },
              textFieldModifier = Modifier.testTag("fish_db_search_input"),
              modifier = Modifier.fillMaxWidth(),
            )
            TraitFilterRow("Water", waterOptions, dbWaterFilter) { dbWaterFilter = it }
            TraitFilterRow("Shape", shapeOptions, dbShapeFilter) { dbShapeFilter = it }
          }
        }

        if (filteredDb.isEmpty()) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "No fish species match those filters.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(18.dp),
              )
            }
          }
        } else {
          items(filteredDb, key = { "db_${it.id}" }) { species ->
            SpeciesListCard(
              species = species,
              onClick = { inspectedSpecies = species },
            )
          }
        }
      }
    }
  }

  inspectedSpecies?.let { species ->
    ModalBottomSheet(onDismissRequest = { inspectedSpecies = null }) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = species.commonName,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${species.scientificName} • ${species.family}",
              style = MaterialTheme.typography.bodyMedium,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
          ) {
            Text(
              text = species.waterType,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SpeciesStatTile(
            label = "Avg / Max Wt",
            value = "${species.avgWeightLbs} / ${species.maxWeightLbs} lb",
            modifier = Modifier.weight(1f),
          )
          SpeciesStatTile(
            label = "Avg Length",
            value = "${species.avgLengthIn} in",
            modifier = Modifier.weight(1f),
          )
          SpeciesStatTile(
            label = "Prime Temp",
            value = species.optimalTempRangeF,
            modifier = Modifier.weight(1f),
          )
        }

        HorizontalDivider()

        DetailSection("Identifying Traits", species.identifyingTraits)
        DetailSection("Preferred Depth & Structure", "${species.preferredDepthFt} • ${species.preferredStructure}")
        DetailSection("Top Lures & Baits", species.topLures)
        DetailSection("Habitat Regions", species.habitatRegions)

        Surface(
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              Icons.Rounded.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = species.conservationNote,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }

        Button(
          onClick = {
            inspectedSpecies = null
            onNavigateToLogCatch(
              CatchDraftPreFill(
                speciesName = species.commonName,
                lure = species.topLures.substringBefore(",").trim(),
              )
            )
          },
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sheet_log_species_btn"),
        ) {
          Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Log ${species.commonName} Catch")
        }

        Spacer(Modifier.height(20.dp))
      }
    }
  }

  if (showCameraXCapture) {
    CatchCameraXDialog(
      onPhotoCaptured = { uri ->
        showCameraXCapture = false
        cameraDeniedNotice = null
        selectedPhotoUri = uri
        viewModel.identifyFishPhoto(context, uri)
      },
      onFallbackSystemCamera = {
        showCameraXCapture = false
        val uri = createFishIdCameraUri(context)
        pendingCameraUri = uri
        fishCameraLauncher.launch(uri)
      },
      onDismiss = { showCameraXCapture = false },
    )
  }
}

@Composable
private fun TraitFilterRow(
  label: String,
  options: List<String>,
  selected: String,
  onSelect: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      options.forEach { option ->
        FilterChip(
          selected = selected == option,
          onClick = { onSelect(option) },
          label = { Text(option) },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeciesListCard(
  species: FishSpeciesEntity,
  onClick: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .testTag("species_card_${species.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = species.commonName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${species.scientificName} • ${species.family}",
            style = MaterialTheme.typography.labelMedium,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(50),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              Icons.Rounded.Water,
              contentDescription = null,
              modifier = Modifier.size(13.dp),
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = species.waterType,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }

      Text(
        text = species.identifyingTraits,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SpeciesTagChip("${species.bodyShape}")
        SpeciesTagChip("${species.primaryColor}")
        SpeciesTagChip("${species.preferredDepthFt}")
      }
    }
  }
}

@Composable
private fun SpeciesTagChip(text: String) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    shape = RoundedCornerShape(50),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SpeciesStatTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun DetailSection(title: String, body: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.SemiBold,
    )
    Text(text = body, style = MaterialTheme.typography.bodyMedium)
  }
}

private fun createFishIdCameraUri(context: Context): Uri {
  val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
  val photoFile = File(dir, "fish_id_${UUID.randomUUID()}.jpg")
  return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}
