package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.material.icons.rounded.EmojiEvents
import com.example.R
import com.example.data.billing.ProFeature
import com.example.data.remote.CatchRecord
import com.example.data.remote.displayNotes
import com.example.data.remote.isCatchAndRelease
import com.example.ui.AnglerViewModel
import com.example.ui.PersonalAnalytics
import com.example.ui.UiState
import com.example.ui.components.AnglerScreenHeader
import com.example.ui.components.CompactConditionsStrip
import com.example.ui.components.RigDetailsBlock
import com.example.ui.components.SquallAndTelemetryCard
import com.example.ui.components.WaterConditionPills
import com.example.ui.components.formatCatchDate
import com.example.ui.components.formatCoords
import java.io.File

@Composable
fun CatchLogScreen(
  viewModel: AnglerViewModel,
  onOpenLogCatch: () -> Unit,
) {
  val context = LocalContext.current
  val catchesState by viewModel.catchesState.collectAsStateWithLifecycle()
  val analytics by viewModel.analytics.collectAsStateWithLifecycle()
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val selectedChart by viewModel.selectedChart.collectAsStateWithLifecycle()
  val waterBodyIntelState by viewModel.waterBodyIntelState.collectAsStateWithLifecycle()
  val isLocationPrivate by viewModel.isLocationPrivate.collectAsStateWithLifecycle()
  val selectedPlanDayIndex by viewModel.selectedPlanDayIndex.collectAsStateWithLifecycle()
  val isLoadingWeather by viewModel.isLoadingWeather.collectAsStateWithLifecycle()

  val pastCatches = (catchesState as? UiState.Success)?.data.orEmpty()
  val activeLocationIntel = (waterBodyIntelState as? UiState.Success)?.data

  var showAnalyticsExpanded by remember { mutableStateOf(false) }
  var showConditionsExpanded by remember { mutableStateOf(false) }
  var showRegulationsSheet by remember { mutableStateOf(false) }
  var depthFilter by remember { mutableStateOf("ALL") } // ALL, DEEP, SHALLOW
  var seaweedOnly by remember { mutableStateOf(false) }

  val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = onOpenLogCatch,
        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
        text = { Text("Log Catch") },
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = Modifier.testTag("log_catch_fab"),
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding()),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          end = 16.dp,
          bottom = 128.dp + navBarBottomPadding,
        ),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Spacer(Modifier.statusBarsPadding().height(8.dp))
        AnglerScreenHeader(
          title = "Catch Log",
          subtitle = "${analytics.totalCatches} catches • ${analytics.speciesCount} species",
          trailing = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Surface(
                onClick = { showRegulationsSheet = true },
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 40.dp).testTag("catchlog_rules_ruler_btn"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    Icons.Rounded.Gavel,
                    contentDescription = "Rules & Ruler",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "Rules",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                }
              }
              IconButton(
                onClick = { viewModel.refreshWeatherForChart() },
                enabled = !isLoadingWeather,
              ) {
                if (isLoadingWeather) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Refresh live conditions",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          },
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CompactConditionsStrip(
            weather = weather,
            expanded = showConditionsExpanded,
            onToggleExpand = { showConditionsExpanded = !showConditionsExpanded },
          )
          AnimatedVisibility(visible = showConditionsExpanded) {
            SquallAndTelemetryCard(
              weather = weather,
              selectedDayOffset = selectedPlanDayIndex,
              onSelectDay = viewModel::selectPlanDay,
            )
          }
        }
      }

      item {
        PersonalAnalyticsCard(
          analytics = analytics,
          hasCatches = pastCatches.isNotEmpty(),
          expanded = showAnalyticsExpanded,
          onToggle = { showAnalyticsExpanded = !showAnalyticsExpanded },
          onExport = { format ->
            viewModel.requireProFeature(ProFeature.DATA_EXPORT) {
              if (pastCatches.isEmpty()) {
                Toast.makeText(context, "Log at least 1 catch before exporting.", Toast.LENGTH_SHORT).show()
              } else {
                val uri = viewModel.createCatchesExportUri(context, pastCatches, format)
                if (uri != null) {
                  val mime = if (format.equals("JSON", ignoreCase = true)) "application/json" else "text/csv"
                  val shareIntent =
                    Intent(Intent.ACTION_SEND).apply {
                      type = mime
                      putExtra(Intent.EXTRA_STREAM, uri)
                      putExtra(Intent.EXTRA_SUBJECT, "Angler Command Vault Export ($format)")
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                  context.startActivity(Intent.createChooser(shareIntent, "Export Catch Vault ($format)"))
                }
              }
            }
          },
        )
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = depthFilter == "ALL",
            onClick = { depthFilter = "ALL" },
            label = { Text("All") },
            modifier = Modifier.heightIn(min = 42.dp),
          )
          FilterChip(
            selected = depthFilter == "DEEP",
            onClick = { depthFilter = "DEEP" },
            label = { Text("Deep") },
            modifier = Modifier.heightIn(min = 42.dp),
          )
          FilterChip(
            selected = depthFilter == "SHALLOW",
            onClick = { depthFilter = "SHALLOW" },
            label = { Text("Shallow") },
            modifier = Modifier.heightIn(min = 42.dp),
          )
          FilterChip(
            selected = seaweedOnly,
            onClick = { seaweedOnly = !seaweedOnly },
            label = { Text("Seaweed") },
            modifier = Modifier.heightIn(min = 42.dp),
          )
        }
      }

      when (val state = catchesState) {
        is UiState.Loading -> {
          item {
            Box(
              modifier = Modifier.fillMaxWidth().padding(32.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
        }
        is UiState.Error -> {
          item {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = state.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        }
        is UiState.Success -> {
          val filtered =
            state.data.filter { rec ->
              val matchesDepth =
                when (depthFilter) {
                  "DEEP" -> rec.deepWater
                  "SHALLOW" -> !rec.deepWater
                  else -> true
                }
              val matchesSeaweed = !seaweedOnly || rec.hasSeaweed
              matchesDepth && matchesSeaweed
            }
          if (filtered.isEmpty()) {
            item {
              EmptyCatchesCard(onOpenLogCatch = onOpenLogCatch)
            }
          } else {
            items(filtered, key = { it.id }) { catchItem ->
              CatchRecordCard(
                record = catchItem,
                isLocationPrivate = isLocationPrivate,
                onDelete = { viewModel.deleteCatch(catchItem.id) },
              )
            }
          }
        }
      }
    }
  }

  if (showRegulationsSheet) {
    RegulationsCheckerSheet(
      selectedChart = selectedChart,
      activeLocationIntel = activeLocationIntel,
      todayKeptBySpecies = analytics.todayKeptBySpecies,
      onDismiss = { showRegulationsSheet = false },
    )
  }
}

@Composable
private fun PersonalAnalyticsCard(
  analytics: PersonalAnalytics,
  hasCatches: Boolean,
  expanded: Boolean,
  onToggle: () -> Unit,
  onExport: (String) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("personal_analytics_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Rounded.Analytics,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Vault Stats & Export",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = if (expanded) "Hide" else "Details",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Collapse analytics" else "Expand analytics",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // Clean 3-KPI Summary Strip
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatBox(
          label = "Catches",
          value = analytics.totalCatches.toString(),
          subValue = "${String.format("%.1f", analytics.catchPerHour)}/hr",
          modifier = Modifier.weight(1f),
        )
        StatBox(
          label = "Personal Best",
          value = analytics.personalBestWeightLbs?.let { "${it} lb" } ?: "—",
          subValue = analytics.personalBestSpecies,
          modifier = Modifier.weight(1f),
        )
        StatBox(
          label = "C&R Rate",
          value = "${analytics.releaseRatePercent}%",
          subValue = "${analytics.releasedCount} rel",
          modifier = Modifier.weight(1f),
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatBox(
              label = "Avg Weight",
              value = analytics.averageWeightLbs?.let { "${it} lb" } ?: "—",
              modifier = Modifier.weight(1f),
            )
            StatBox(
              label = "Best Wind",
              value = analytics.bestWindDirection,
              modifier = Modifier.weight(1f),
            )
            StatBox(
              label = "Top Species",
              value = analytics.topSpecies,
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatBox(
              label = "Top Lure",
              value = analytics.topLure,
              modifier = Modifier.weight(1f),
            )
            StatBox(
              label = "Best Window",
              value = analytics.bestTimeWindow,
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatBox(
              label = "Depth & Temp",
              value = "${analytics.deepCatches} Deep / ${analytics.shallowCatches} Shallow",
              subValue = analytics.bestTempBand,
              modifier = Modifier.weight(1f),
            )
            StatBox(
              label = "Clarity & Baro",
              value = "${analytics.bestClarity} • ${analytics.bestPressureTrend}",
              modifier = Modifier.weight(1f),
            )
          }

          if (analytics.earnedBadges.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              analytics.earnedBadges.forEach { badge ->
                Surface(
                  color =
                    if (badge.unlocked) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                  shape = RoundedCornerShape(12.dp),
                  border =
                    BorderStroke(
                      0.5.dp,
                      if (badge.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      Icons.Rounded.EmojiEvents,
                      contentDescription = null,
                      tint =
                        if (badge.unlocked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                      modifier = Modifier.size(15.dp),
                    )
                    Text(
                      text = badge.title,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color =
                        if (badge.unlocked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Pattern Gameplan: ${analytics.actionableGameplan}",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(10.dp),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onExport("CSV") },
              enabled = hasCatches,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("export_csv_button"),
            ) {
              Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Export CSV")
            }
            OutlinedButton(
              onClick = { onExport("JSON") },
              enabled = hasCatches,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("export_json_button"),
            ) {
              Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Export JSON")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatBox(
  label: String,
  value: String,
  subValue: String? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
      if (!subValue.isNullOrBlank() && subValue != "—") {
        Text(
          text = subValue,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun CatchRecordCard(
  record: CatchRecord,
  isLocationPrivate: Boolean,
  onDelete: () -> Unit,
) {
  val isReleased = record.isCatchAndRelease()
  val cleanNotes = record.displayNotes()

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("catch_card_${record.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      // Photo (if attached)
      val photoPath = record.localPhotoPath
      if (!photoPath.isNullOrBlank() && File(photoPath).exists()) {
        AsyncImage(
          model = File(photoPath),
          contentDescription = "Catch photo of ${record.speciesName}",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp)),
        )
      }

      // Species, Size & Delete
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
              text = record.speciesName,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Surface(
              color =
                if (isReleased) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = if (isReleased) "Released" else "Kept",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                  if (isReleased) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
            if (record.sharedToCommunity) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "Shared to community with coordinate fuzzing",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Private in Zero-Leak Vault",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
          val stats =
            listOfNotNull(
              record.weightLbs?.let { "${it} lb" },
              record.lengthIn?.let { "${it} in" },
            ).joinToString(" • ")
          if (stats.isNotBlank()) {
            Text(
              text = stats,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.secondary,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
        IconButton(onClick = onDelete) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Delete catch",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Location & Date
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              if (isLocationPrivate) "${record.locationName} (Private Location)"
              else "${record.locationName} (${formatCoords(record.latitude, record.longitude)})",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = formatCatchDate(record.caughtAtMillis),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Basic Water Info (Deep vs Not Deep, Seaweed on Ground)
      WaterConditionPills(
        deepWater = record.deepWater,
        depthFt = record.depthFt?.toInt(),
        hasSeaweed = record.hasSeaweed,
      )

      // Weather & Water Temperature Strip
      val condText =
        buildList {
          add(record.weatherCondition)
          record.airTempF?.let { add("Air ${it.toInt()}°F") }
          record.waterTempF?.let { add("Water ${it.toInt()}°F") }
          record.pressureInHg?.let { add("${it} inHg (${record.pressureTrend})") }
          add("Clarity: ${record.waterClarity}")
        }.joinToString(" • ")
      Text(
        text = condText,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Optional Rig Details (Rod, Reel, Line, Lure)
      RigDetailsBlock(
        rod = record.rod,
        reel = record.reel,
        line = record.line,
        lure = record.lure,
      )

      if (cleanNotes.isNotBlank()) {
        Text(
          text = cleanNotes,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

@Composable
private fun EmptyCatchesCard(onOpenLogCatch: () -> Unit) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_tackle_empty),
        contentDescription = "Tackle box illustration",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)),
      )
      Text(
        text = "No Catches Logged Yet",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Snap a fish photo to auto-identify species & size, or log your catch with rig and water conditions.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onOpenLogCatch,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Icon(Icons.Rounded.Phishing, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Log Your First Catch")
      }
    }
  }
}
