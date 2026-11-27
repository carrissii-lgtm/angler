package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.LocationFishSpecies
import com.example.data.remote.LocationStockingReport
import com.example.data.remote.NearbyWaterBody
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.WeatherConditions
import com.example.ui.UiState
import com.example.ui.components.PredictiveTextField
import kotlin.math.roundToInt

private enum class IntelTab(val label: String) {
  NEARBY_WATERS("Nearby Waters"),
  SPECIES("Species & Tackle"),
  BITE_TIMES("Bite Times"),
  WATER("Water"),
  STOCKING("Stocking"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterBodyIntelSheet(
  intelState: UiState<WaterBodyIntelligence>,
  weather: WeatherConditions,
  selectedPlanDayIndex: Int,
  isSearching: Boolean,
  searchSuggestions: List<String>,
  isOfflinePackSaved: Boolean = false,
  isDownloadingPack: Boolean = false,
  onSaveOfflineTripPack: (() -> Unit)? = null,
  onSelectDay: (Int) -> Unit,
  onSearchLocation: (String) -> Unit,
  onSelectNearbyWater: (NearbyWaterBody) -> Unit,
  onRefreshIntel: () -> Unit,
  onLogSpeciesCatch: (speciesName: String, topTechnique: String, locationName: String, lat: Double, lon: Double) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableStateOf(IntelTab.NEARBY_WATERS) }
  var searchQuery by remember { mutableStateOf("") }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val headerTitle =
            when (intelState) {
              is UiState.Success -> intelState.data.locationName
              else -> weather.locationLabel
            }
          val headerSubtitle =
            when (intelState) {
              is UiState.Success -> "${intelState.data.waterType} • ${intelState.data.regionLabel}"
              is UiState.Loading -> "Analyzing species, water & stocking…"
              is UiState.Error -> "Location Intelligence"
            }
          Text(
            text = headerTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = headerSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onRefreshIntel,
            modifier = Modifier.size(48.dp).testTag("waterbody_intel_refresh_btn"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh location intelligence")
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("waterbody_intel_close_btn"),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close spot intelligence")
          }
        }
      }

      if (onSaveOfflineTripPack != null) {
        FilledTonalButton(
          onClick = onSaveOfflineTripPack,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("intel_save_offline_pack_btn"),
        ) {
          Icon(
            imageVector = if (isOfflinePackSaved) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.size(8.dp))
          Text(
            text =
              when {
                isDownloadingPack -> "Downloading Offline Trip Pack…"
                isOfflinePackSaved -> "Offline Trip Pack Saved • Manage / Update"
                else -> "Download Offline Trip Pack (Maps + Weather + Regs)"
              },
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      // Inline Location Search Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PredictiveTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          suggestions = searchSuggestions,
          label = { Text("Check any lake, river, pond or bay") },
          placeholder = { Text("e.g., Lake Fork TX, Chatfield Reservoir") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions =
            KeyboardActions(
              onSearch = {
                if (searchQuery.isNotBlank()) {
                  onSearchLocation(searchQuery)
                }
              }
            ),
          onSuggestionSelected = { picked ->
            searchQuery = picked
            onSearchLocation(picked)
          },
          modifier = Modifier.weight(1f),
          textFieldModifier = Modifier.testTag("waterbody_intel_search_input"),
        )
        FilledTonalButton(
          onClick = {
            if (searchQuery.isNotBlank()) {
              onSearchLocation(searchQuery)
            }
          },
          enabled = !isSearching && searchQuery.isNotBlank(),
          modifier = Modifier.heightIn(min = 52.dp).testTag("waterbody_intel_search_go"),
        ) {
          if (isSearching) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Text("Go")
          }
        }
      }

      // 5-Tab Section Switcher
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IntelTab.entries.forEach { tab ->
          val badgeCount =
            if (intelState is UiState.Success) {
              when (tab) {
                IntelTab.NEARBY_WATERS -> " (${intelState.data.nearbyWaters.size})"
                IntelTab.SPECIES -> " (${intelState.data.species.size})"
                IntelTab.STOCKING -> " (${intelState.data.stockingReports.size})"
                else -> ""
              }
            } else {
              ""
            }
          val icon =
            when (tab) {
              IntelTab.NEARBY_WATERS -> Icons.Rounded.LocationOn
              IntelTab.SPECIES -> Icons.Rounded.Phishing
              IntelTab.BITE_TIMES -> Icons.Rounded.Schedule
              IntelTab.WATER -> Icons.Rounded.WaterDrop
              IntelTab.STOCKING -> Icons.Rounded.LocalShipping
            }
          FilterChip(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("${tab.label}$badgeCount", fontWeight = FontWeight.SemiBold) },
            modifier =
              Modifier.heightIn(min = 48.dp).testTag("waterbody_intel_tab_${tab.name.lowercase()}"),
          )
        }
      }

      // Body by UiState
      when (intelState) {
        is UiState.Loading -> {
          Card(
            colors =
              CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator()
              Text(
                text = "Loading localized fish species, water profile & state stocking reports…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        is UiState.Error -> {
          Card(
            colors =
              CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Could not load spot intelligence",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              Text(
                text = intelState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              Button(
                onClick = onRefreshIntel,
                modifier = Modifier.heightIn(min = 48.dp).testTag("waterbody_intel_retry_btn"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Retry Lookup")
              }
            }
          }
        }

        is UiState.Success -> {
          val intel = intelState.data

          // "Where You Are • What's Here • How to Catch Them" Arrival Briefing
          if (intel.hereSummary.isNotBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().testTag("waterbody_intel_here_summary"),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  imageVector = Icons.Rounded.LocationOn,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = "Where You Are • What's Here • How to Catch Them",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = intel.hereSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
            }
          }

          // Overview card
          val displayOverview =
            intel.overview.takeUnless {
              it.startsWith("Species notes unavailable", ignoreCase = true) ||
                it.contains("all endpoints failed", ignoreCase = true)
            } ?: "Live weather, barometric pressure trend, and OpenStreetMap water bodies around ${intel.locationName}."
          val displayLookupNote =
            intel.nearbyWatersLookupNote?.takeUnless {
              it.startsWith("Species notes unavailable", ignoreCase = true) ||
                it.contains("all endpoints failed", ignoreCase = true) ||
                it.contains("endpoint", ignoreCase = true)
            }
          if (displayOverview.isNotBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Explore,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = displayOverview,
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  Text(
                    text =
                      if (intel.isPresetOffline) "Offline Chart + Live Open-Meteo Telemetry"
                      else "Live AI Local Fisheries Profile + Open-Meteo Telemetry",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          when (selectedTab) {
            IntelTab.NEARBY_WATERS -> {
              NearbyWatersIntelSection(
                waters = intel.nearbyWaters,
                onSelectWater = { water ->
                  onSelectNearbyWater(water)
                  selectedTab = IntelTab.SPECIES
                },
                lookupNote = displayLookupNote,
              )
            }

            IntelTab.SPECIES -> {
              SpeciesIntelSection(
                intel = intel,
                onLogSpecies = { sp ->
                  onLogSpeciesCatch(
                    sp.speciesName,
                    sp.topTechnique,
                    intel.locationName,
                    intel.latitude,
                    intel.longitude,
                  )
                },
              )
            }

            IntelTab.BITE_TIMES -> {
              BiteTimesIntelSection(
                weather = weather,
                selectedPlanDayIndex = selectedPlanDayIndex,
                onSelectDay = onSelectDay,
              )
            }

            IntelTab.WATER -> {
              WaterConditionsIntelSection(intel = intel, weather = weather)
            }

            IntelTab.STOCKING -> {
              StockingReportsIntelSection(intel = intel)
            }
          }
        }
      }

      Spacer(Modifier.height(20.dp))
    }
  }
}

@Composable
private fun SpeciesIntelSection(
  intel: WaterBodyIntelligence,
  onLogSpecies: (LocationFishSpecies) -> Unit,
) {
  if (intel.species.isEmpty()) {
    val cleanNote =
      intel.nearbyWatersLookupNote?.takeIf {
        it.isNotBlank() &&
          !it.startsWith("Species notes unavailable", ignoreCase = true) &&
          !it.contains("endpoint", ignoreCase = true)
      }
    Text(
      text = cleanNote ?: "Tap Refresh to load local species patterns for this spot.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    intel.species.forEach { sp ->
      val activityContainer =
        when (sp.activityRating.uppercase()) {
          "HOT" -> MaterialTheme.colorScheme.primaryContainer
          "ACTIVE" -> MaterialTheme.colorScheme.tertiaryContainer
          "MODERATE" -> MaterialTheme.colorScheme.secondaryContainer
          else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }
      val activityOnContainer =
        when (sp.activityRating.uppercase()) {
          "HOT" -> MaterialTheme.colorScheme.onPrimaryContainer
          "ACTIVE" -> MaterialTheme.colorScheme.onTertiaryContainer
          "MODERATE" -> MaterialTheme.colorScheme.onSecondaryContainer
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

      Card(
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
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
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = sp.speciesName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = sp.abundance,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              color = activityContainer,
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = sp.activityRating.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = activityOnContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }

          IntelDetailRow(label = "Best Bite Window", value = sp.bestBiteWindow)
          IntelDetailRow(label = "Holding Depth", value = sp.holdingDepth)
          IntelDetailRow(label = "Top Lure / Bait", value = sp.topTechnique)
          if (sp.suggestedRig.isNotBlank()) {
            IntelDetailRow(label = "Suggested Rig & Line", value = sp.suggestedRig)
          }

          OutlinedButton(
            onClick = { onLogSpecies(sp) },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("log_species_${sp.speciesName.lowercase().replace(" ", "_")}"),
          ) {
            Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Log ${sp.speciesName} Catch")
          }
        }
      }
    }
  }
}

@Composable
private fun NearbyWatersIntelSection(
  waters: List<NearbyWaterBody>,
  onSelectWater: (NearbyWaterBody) -> Unit,
  lookupNote: String? = null,
) {
  if (waters.isEmpty()) {
    Text(
      text =
        lookupNote
          ?: "No nearby lakes, rivers, or ponds were found in this area. Tap Refresh to try again.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (!lookupNote.isNullOrBlank()) {
      Text(
        text = lookupNote,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("nearby_waters_lookup_note"),
      )
    }
    waters.forEachIndexed { idx, water ->
      Card(
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("nearby_water_card_$idx"),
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
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = water.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              if (water.distanceLabel.isNotBlank()) {
                Text(
                  text = water.distanceLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = water.waterCategory,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }

          if (water.keySpecies.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              water.keySpecies.forEach { sp ->
                Surface(
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = sp,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Rounded.Build,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Suggested Tackle",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = water.suggestedTackle,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }

          if (water.accessNote.isNotBlank()) {
            Text(
              text = water.accessNote,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          FilledTonalButton(
            onClick = { onSelectWater(water) },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("nearby_water_focus_btn_$idx"),
          ) {
            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Focus on Map & Full Intel")
          }
        }
      }
    }
  }
}

@Composable
private fun BiteTimesIntelSection(
  weather: WeatherConditions,
  selectedPlanDayIndex: Int,
  onSelectDay: (Int) -> Unit,
) {
  val activeDay =
    weather.dailyForecasts.getOrNull(
      selectedPlanDayIndex.coerceIn(0, (weather.dailyForecasts.size - 1).coerceAtLeast(0))
    )
  val biteScore = activeDay?.biteScore ?: weather.biteScore
  val biteRating = activeDay?.biteRating ?: weather.biteRating
  val majorWindow = activeDay?.majorBiteWindow ?: weather.majorBiteWindow
  val windows = activeDay?.biteWindows ?: weather.biteWindows
  val solunar = activeDay?.solunarTable ?: weather.solunarTable
  val moonPhase = activeDay?.moonPhase ?: weather.moonPhase
  val moonIllum = activeDay?.moonIlluminationPercent ?: weather.moonIlluminationPercent

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (weather.dailyForecasts.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        weather.dailyForecasts.forEachIndexed { idx, day ->
          FilterChip(
            selected = idx == selectedPlanDayIndex,
            onClick = { onSelectDay(idx) },
            label = {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day.shortDayLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text("${day.biteScore}/100", style = MaterialTheme.typography.labelSmall)
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("intel_day_chip_$idx"),
          )
        }
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "$biteRating Bite • $biteScore/100",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "Peak Window: $majorWindow",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "$moonPhase ($moonIllum% illum) • ${solunar.dayRating}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          )
        }
      }
    }

    windows.forEach { w ->
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${w.label} • ${w.timeRange}",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Surface(
              color =
                if (w.rating.equals("Peak", ignoreCase = true)) {
                  MaterialTheme.colorScheme.primaryContainer
                } else {
                  MaterialTheme.colorScheme.secondaryContainer
                },
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = w.rating,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Text(
            text = w.reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
      border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Solunar & Daylight Table",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        IntelDetailRow("Sunrise / Sunset", "${solunar.sunrise}  •  ${solunar.sunset}")
        IntelDetailRow("Major Feeds", "${solunar.moonOverheadMajor}  •  ${solunar.moonUnderfootMajor}")
        IntelDetailRow("Minor Feeds", "${solunar.moonriseMinor}  •  ${solunar.moonsetMinor}")
      }
    }
  }
}

@Composable
private fun WaterConditionsIntelSection(
  intel: WaterBodyIntelligence,
  weather: WeatherConditions,
) {
  val wc = intel.waterConditions
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      MetricTile(
        title = "Water Temp",
        value = "${wc.waterTempF.roundToInt()}°F",
        subtitle = "Air ${weather.airTempF.roundToInt()}°F",
        icon = Icons.Rounded.Thermostat,
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        title = "Surface & Wind",
        value = wc.surfaceAndWave,
        subtitle = weather.windAdvisory,
        icon = Icons.Rounded.Waves,
        modifier = Modifier.weight(1f),
      )
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
      border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Water & Habitat Telemetry",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        IntelDetailRow("Water Clarity", wc.clarity)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        IntelDetailRow("Flow / Tide", wc.flowOrTideSummary)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        IntelDetailRow("Barometer & Front", wc.pressureAndFront)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        IntelDetailRow("Depth Profile", wc.depthProfile)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        IntelDetailRow("Bottom & Cover", wc.bottomAndCover)
        if (intel.marineChartNote.isNotBlank()) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
          IntelDetailRow("Marine Chart & Navigation", intel.marineChartNote)
        }
      }
    }

    intel.regulations?.let { reg ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Local Fishing Regulations (${reg.agency})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Text(
            text = "${reg.seasonStatus} • ${reg.licenseNote}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          if (reg.sanctuaryOrSpecialNote.isNotBlank()) {
            Text(
              text = "Note: ${reg.sanctuaryOrSpecialNote}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
          if (reg.speciesRules.isNotEmpty()) {
            Text(
              text =
                reg.speciesRules.take(3).joinToString(" • ") {
                  "${it.speciesName}: ${it.dailyBagLimit}"
                },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    if (weather.insights.isNotEmpty()) {
      Text(
        text = "Live Weather Impact on Fish",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      weather.insights.take(4).forEach { insight ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "${insight.title} (${insight.impact})",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = insight.detail,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StockingReportsIntelSection(intel: WaterBodyIntelligence) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Icon(
          imageVector = Icons.Rounded.Verified,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = intel.stockingStatusSummary,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }

    if (intel.stockingReports.isEmpty()) {
      Text(
        text = "No stocking or fisheries survey entries logged for this waterbody yet.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      intel.stockingReports.forEach { report ->
        StockingReportCard(report = report)
      }
    }

    Text(
      text =
        "Note: Hatchery truck dates can shift with water temps and flows. Confirm active weekly release logs with the listed state wildlife agency before heading out.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun StockingReportCard(report: LocationStockingReport) {
  val (badgeLabel, badgeContainer, badgeOnContainer) =
    when (report.reportType.uppercase()) {
      "STOCKING" ->
        Triple(
          "HATCHERY STOCKING",
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.onPrimaryContainer,
        )
      "BIO_SURVEY" ->
        Triple(
          "BIOLOGIST SURVEY",
          MaterialTheme.colorScheme.tertiaryContainer,
          MaterialTheme.colorScheme.onTertiaryContainer,
        )
      "HABITAT" ->
        Triple(
          "FISH HABITAT",
          MaterialTheme.colorScheme.secondaryContainer,
          MaterialTheme.colorScheme.onSecondaryContainer,
        )
      else ->
        Triple(
          "WILD FISHERY",
          MaterialTheme.colorScheme.surfaceContainerHighest,
          MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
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
          text = report.speciesStocked,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        Surface(color = badgeContainer, shape = RoundedCornerShape(50)) {
          Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = badgeOnContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      IntelDetailRow("Agency", report.agency)
      IntelDetailRow("Program / Size", report.quantityAndSize)
      IntelDetailRow("Schedule / Date", report.scheduleOrDate)
      IntelDetailRow("Access / Drop Zone", report.dropLocation)

      if (report.notes.isNotBlank()) {
        Text(
          text = report.notes,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun MetricTile(
  title: String,
  value: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun IntelDetailRow(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
    )
  }
}
