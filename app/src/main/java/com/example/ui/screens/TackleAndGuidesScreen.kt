package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.billing.ProFeature
import com.example.data.remote.GuideTrip
import com.example.data.remote.TackleItem
import com.example.ui.AnglerViewModel
import com.example.ui.LureRecommendation
import com.example.ui.UiState
import com.example.ui.components.AnglerScreenHeader
import com.example.ui.components.PredictiveTextField
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TackleAndGuidesScreen(viewModel: AnglerViewModel) {
  val context = LocalContext.current
  val tackleState by viewModel.tackleState.collectAsStateWithLifecycle()
  val catchesState by viewModel.catchesState.collectAsStateWithLifecycle()
  val guideTripsState by viewModel.guideTripsState.collectAsStateWithLifecycle()
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  val billingState by viewModel.billingState.collectAsStateWithLifecycle()
  val waterBodyIntelState by viewModel.waterBodyIntelState.collectAsStateWithLifecycle()
  val selectedPlanDayIndex by viewModel.selectedPlanDayIndex.collectAsStateWithLifecycle()
  val waterIntel = (waterBodyIntelState as? UiState.Success)?.data
  val selectedChart by viewModel.selectedChart.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Tacklebox, 1 = Guides & Charters

  // Lure Recommendation Engine controls
  var clarity by remember { mutableStateOf("Clear") }
  var deepWater by remember { mutableStateOf(false) }
  var hasSeaweed by remember { mutableStateOf(true) }
  var showAllLurePicks by remember { mutableStateOf(false) }

  var showAddTackleDialog by remember { mutableStateOf(false) }
  var showAddGuideTripDialog by remember { mutableStateOf(false) }

  val ownedTackleCount = (tackleState as? UiState.Success)?.data?.size ?: 0

  Column(modifier = Modifier.fillMaxSize()) {
    Spacer(Modifier.statusBarsPadding().height(8.dp))

    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AnglerScreenHeader(
        title = "Tackle & Guides",
        subtitle = "$ownedTackleCount lures in box • ${weather.conditionLabel}",
      )
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          icon = { Icon(Icons.Rounded.Inventory2, contentDescription = null) },
          modifier = Modifier.testTag("tackle_tab_inventory"),
        ) {
          Text("Tacklebox")
        }
        SegmentedButton(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          icon = { Icon(Icons.Rounded.DirectionsBoat, contentDescription = null) },
          modifier = Modifier.testTag("tackle_tab_guides"),
        ) {
          Text("Guides")
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    if (selectedTab == 0) {
      val ownedTackle = (tackleState as? UiState.Success)?.data.orEmpty()
      val pastCatches = (catchesState as? UiState.Success)?.data.orEmpty()
      val plannedForecast =
        if (selectedPlanDayIndex > 0) {
          weather.dailyForecasts.getOrNull(selectedPlanDayIndex)
        } else {
          null
        }
      val effectiveWeather =
        remember(weather, plannedForecast) {
          if (plannedForecast == null) {
            weather
          } else {
            weather.copy(
              conditionLabel = plannedForecast.conditionLabel,
              cloudCoverPercent = plannedForecast.cloudCoverPercent,
              windSpeedMph = plannedForecast.windSpeedMph,
              windGustsMph = plannedForecast.windGustsMph,
              windDirection = plannedForecast.windDirection,
              pressureInHg = plannedForecast.pressureInHg,
              pressureTrend = plannedForecast.pressureTrend,
              frontPhase = plannedForecast.frontPhase,
            )
          }
        }
      val recommendations =
        remember(ownedTackle, clarity, deepWater, hasSeaweed, effectiveWeather, pastCatches, waterIntel) {
          viewModel.recommendLures(
            tackleItems = ownedTackle,
            waterClarity = clarity,
            deepWater = deepWater,
            hasSeaweed = hasSeaweed,
            weatherCond = effectiveWeather,
            pastCatches = pastCatches,
            waterIntel = waterIntel,
          )
        }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Smart Lure & Color Recommendation Engine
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "Smart Lure Engine",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.weight(1f),
                )
                if (plannedForecast != null) {
                  FilterChip(
                    selected = true,
                    onClick = { viewModel.selectPlanDay(0) },
                    label = { Text("${plannedForecast.shortDayLabel} • Reset") },
                  )
                }
              }
              Text(
                text =
                  if (plannedForecast != null) {
                    "${plannedForecast.shortDayLabel} (${plannedForecast.dateLabel}): ${effectiveWeather.conditionLabel} • ${effectiveWeather.windSpeedMph.roundToInt()} mph ${effectiveWeather.windDirection}"
                  } else {
                    "${effectiveWeather.conditionLabel} (${effectiveWeather.cloudCoverPercent}% cloud) • ${effectiveWeather.windSpeedMph.roundToInt()} mph ${effectiveWeather.windDirection}"
                  },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              // Local Fishing Conditions Summary
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Text(
                    text = "Local Conditions: ${waterIntel?.locationName ?: effectiveWeather.locationLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text =
                      buildString {
                        append("Water: $clarity")
                        if (waterIntel != null) {
                          append(" • ${waterIntel.waterConditions.waterTempF.roundToInt()}°F (${waterIntel.waterType})")
                        }
                        append(" • Sky: ${effectiveWeather.conditionLabel} (${effectiveWeather.cloudCoverPercent}% clouds)")
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text =
                      "Pressure: ${"%.2f".format(effectiveWeather.pressureInHg)} inHg (${effectiveWeather.pressureTrend}, ${effectiveWeather.frontPhase}) • Wind ${effectiveWeather.windSpeedMph.roundToInt()} mph",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                listOf("Clear", "Stained", "Murky").forEach { option ->
                  FilterChip(
                    selected = clarity == option,
                    onClick = { clarity = option },
                    label = { Text(option) },
                  )
                }
                FilterChip(
                  selected = deepWater,
                  onClick = { deepWater = !deepWater },
                  label = { Text(if (deepWater) "Deep" else "Shallow") },
                )
                FilterChip(
                  selected = hasSeaweed,
                  onClick = { hasSeaweed = !hasSeaweed },
                  label = { Text("Seaweed") },
                )
              }

              val hasSmartTackleAccess = billingState.canAccess(ProFeature.SMART_TACKLE_ENGINE)
              val visibleRecs =
                if (hasSmartTackleAccess) recommendations else recommendations.take(2)
              Text(
                text = "Top ${recommendations.size} Bait & Lure Suggestions (How to Fish Today)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              visibleRecs.forEachIndexed { idx, rec ->
                RecommendationRow(rec = rec, rank = idx + 1)
              }
              if (!hasSmartTackleAccess && recommendations.size > 2) {
                FilledTonalButton(
                  onClick = { viewModel.openProPaywall(ProFeature.SMART_TACKLE_ENGINE) },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Unlock Picks #3–#${recommendations.size} (AnglerIQ Pro)")
                }
              }
            }
          }
        }

        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "My Tacklebox (${ownedTackle.size})",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Button(
              onClick = { showAddTackleDialog = true },
              shape = RoundedCornerShape(50),
              modifier = Modifier.heightIn(min = 48.dp).testTag("add_tackle_btn"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add Lure")
            }
          }
        }

        when (val state = tackleState) {
          is UiState.Loading -> {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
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
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }
          is UiState.Success -> {
            if (state.data.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(20.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                  elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Image(
                      painter = painterResource(id = R.drawable.img_tackle_empty),
                      contentDescription = "Organized fishing tacklebox",
                      contentScale = ContentScale.Crop,
                      modifier =
                        Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(14.dp)),
                    )
                    Text(
                      text = "Your Tacklebox is Empty",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "Add your favorite lures so the Smart Engine prioritizes your gear.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                      onClick = { showAddTackleDialog = true },
                      shape = RoundedCornerShape(50),
                    ) {
                      Text("Add First Lure")
                    }
                  }
                }
              }
            } else {
              items(state.data, key = { it.id }) { item ->
                TackleCard(
                  item = item,
                  onUpdateQty = { nextQty -> viewModel.updateTackleQuantity(item.id, nextQty) },
                  onDelete = { viewModel.deleteTackle(item.id) },
                )
              }
            }
          }
        }
      }
    } else {
      // Guides & Charters Tab
      val trips = (guideTripsState as? UiState.Success)?.data.orEmpty()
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
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Local Guides & Charters",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Find licensed captains near ${selectedChart.name} and keep trip notes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    val query = Uri.encode("fishing charter guide near ${selectedChart.name}")
                    val geoUri =
                      Uri.parse(
                        "geo:${selectedChart.centerLat},${selectedChart.centerLon}?q=$query"
                      )
                    val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
                    if (mapIntent.resolveActivity(context.packageManager) != null) {
                      context.startActivity(mapIntent)
                    } else {
                      val webUri =
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")
                      val webIntent = Intent(Intent.ACTION_VIEW, webUri)
                      if (webIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(webIntent)
                      }
                    }
                  },
                  shape = RoundedCornerShape(50),
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("find_nearby_guides_btn"),
                ) {
                  Icon(
                    Icons.Rounded.Explore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Find Guides")
                }
                Button(
                  onClick = { showAddGuideTripDialog = true },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("add_guide_trip_btn"),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Log Trip")
                }
              }
            }
          }
        }

        when (val state = guideTripsState) {
          is UiState.Loading -> {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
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
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }
          is UiState.Success -> {
            if (trips.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(20.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                  elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "No Charter Trips Logged",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "Save favorite captains, species & trip notes for next time.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            } else {
              items(trips, key = { it.id }) { trip ->
                GuideTripCard(
                  trip = trip,
                  onDelete = { viewModel.deleteGuideTrip(trip.id) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showAddTackleDialog) {
    AddTackleDialog(
      onDismiss = { showAddTackleDialog = false },
      onSave = { item ->
        viewModel.saveTackle(item) { showAddTackleDialog = false }
      },
    )
  }

  if (showAddGuideTripDialog) {
    AddGuideTripDialog(
      defaultRegion = selectedChart.name,
      onDismiss = { showAddGuideTripDialog = false },
      onSave = { trip ->
        viewModel.saveGuideTrip(trip) { showAddGuideTripDialog = false }
      },
    )
  }
}

@Composable
private fun RecommendationRow(rec: LureRecommendation, rank: Int = 1) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "#$rank • ${rec.title}",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          if (rec.lowStock) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = "Low Stock",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(50),
          ) {
            Text(
              text = "${rec.score}% Match",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
      }
      Text(text = rec.reason, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = "Color: ${rec.colorAdvice}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "Retrieve: ${rec.retrieveAdvice}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (rec.pastCatchesCount > 0) {
        Text(
          text = "Proven in your Vault: ${rec.pastCatchesCount} logged catches",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.tertiary,
        )
      }
    }
  }
}

@Composable
private fun TackleCard(
  item: TackleItem,
  onUpdateQty: (Long) -> Unit,
  onDelete: () -> Unit,
) {
  val isLowStock = item.quantity <= 1L
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("tackle_card_${item.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "${item.name} • ${item.colorPattern}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            if (isLowStock) {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = "Low Stock",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text =
              "${item.category} • ${item.weightOz} • ${item.targetDepth} • ${item.clarityMatch} water${if (item.weedless) " • Weedless" else ""}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (item.notes.isNotBlank()) {
            Text(text = item.notes, style = MaterialTheme.typography.bodyMedium)
          }
        }
        IconButton(onClick = onDelete) {
          Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = "Delete tackle item",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Tray Stock: ${item.quantity} remaining",
          style = MaterialTheme.typography.labelLarge,
          color =
            if (isLowStock) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = { onUpdateQty((item.quantity - 1L).coerceAtLeast(1L)) },
            enabled = item.quantity > 1L,
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("−1")
          }
          FilledTonalButton(
            onClick = { onUpdateQty((item.quantity + 1L).coerceAtMost(999L)) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("+1")
          }
        }
      }
    }
  }
}

@Composable
private fun GuideTripCard(
  trip: GuideTrip,
  onDelete: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = trip.captainOrOutfitter,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${trip.region} • ${trip.tripDateLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            Icons.Rounded.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(3.dp))
          Text(
            text = "${trip.rating}/5",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
          IconButton(onClick = onDelete) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = "Delete trip note",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
      if (trip.targetSpecies.isNotBlank()) {
        Text(
          text = "Target: ${trip.targetSpecies}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      if (trip.notes.isNotBlank()) {
        Text(text = trip.notes, style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}

@Composable
private fun AddTackleDialog(
  onDismiss: () -> Unit,
  onSave: (TackleItem) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var category by remember { mutableStateOf("Soft Plastic") }
  var colorPattern by remember { mutableStateOf("Green Pumpkin") }
  var weightOz by remember { mutableStateOf("3/8 oz") }
  var targetDepth by remember { mutableStateOf("MID") }
  var clarityMatch by remember { mutableStateOf("ALL") }
  var weedless by remember { mutableStateOf(true) }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Lure or Rig") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PredictiveTextField(
          value = name,
          onValueChange = { name = it },
          suggestions =
            listOf(
              "Texas-Rigged Senko",
              "Green Pumpkin Ned Rig",
              "Chatterbait Bladed Jig",
              "White Willow Spinnerbait",
              "Hollow-Body Topwater Frog",
              "Gold Spoon",
              "Squarebill Crankbait",
              "Deep Diving Crankbait",
              "Paddle-Tail Swimbait",
              "Tube Jig",
            ),
          label = { Text("Lure Name *") },
          placeholder = { Text("e.g., Texas-Rigged Senko") },
          showSuggestionsWhenEmptyAndFocused = true,
          textFieldModifier = Modifier.testTag("tackle_name_input"),
          modifier = Modifier.fillMaxWidth(),
        )
        PredictiveTextField(
          value = colorPattern,
          onValueChange = { colorPattern = it },
          suggestions =
            listOf(
              "Green Pumpkin",
              "Chartreuse / White",
              "Black & Blue",
              "Watermelon Red",
              "Sexy Shad",
              "Gold / Silver Flash",
              "Junebug",
            ),
          label = { Text("Color Pattern") },
          showSuggestionsWhenEmptyAndFocused = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = weightOz,
          onValueChange = { weightOz = it },
          label = { Text("Weight / Size") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Category", style = MaterialTheme.typography.labelMedium)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf("Soft Plastic", "Jig", "Crankbait", "Topwater", "Spinner / Spoon").forEach { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(cat) },
            )
          }
        }
        Text("Target Depth", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("SHALLOW", "MID", "DEEP").forEach { d ->
            FilterChip(
              selected = targetDepth == d,
              onClick = { targetDepth = d },
              label = { Text(d) },
            )
          }
        }
        Text("Best Water Clarity", style = MaterialTheme.typography.labelMedium)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf("ALL", "CLEAR", "STAINED", "MURKY").forEach { c ->
            FilterChip(
              selected = clarityMatch == c,
              onClick = { clarityMatch = c },
              label = { Text(c) },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Weedless (good for seaweed)", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = weedless, onCheckedChange = { weedless = it })
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank()) {
            onSave(
              TackleItem(
                name = name.trim(),
                category = category,
                colorPattern = colorPattern.trim().ifBlank { "Natural" },
                weightOz = weightOz.trim().ifBlank { "3/8 oz" },
                targetDepth = targetDepth,
                weedless = weedless,
                clarityMatch = clarityMatch,
                notes = notes.trim(),
              )
            )
          }
        },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("save_tackle_btn"),
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun AddGuideTripDialog(
  defaultRegion: String,
  onDismiss: () -> Unit,
  onSave: (GuideTrip) -> Unit,
) {
  var captain by remember { mutableStateOf("") }
  var region by remember { mutableStateOf(defaultRegion) }
  var targetSpecies by remember { mutableStateOf("") }
  var tripDate by remember { mutableStateOf("") }
  var rating by remember { mutableIntStateOf(5) }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Log Guide / Charter Trip") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = captain,
          onValueChange = { captain = it },
          label = { Text("Captain / Outfitter *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("guide_captain_input"),
        )
        OutlinedTextField(
          value = region,
          onValueChange = { region = it },
          label = { Text("Water Body / Region") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = targetSpecies,
          onValueChange = { targetSpecies = it },
          label = { Text("Target Species") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = tripDate,
          onValueChange = { tripDate = it },
          label = { Text("Trip Date") },
          placeholder = { Text("e.g., May 14, 2025") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Rating", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (1..5).forEach { stars ->
            FilterChip(
              selected = rating == stars,
              onClick = { rating = stars },
              label = { Text("${stars}★") },
            )
          }
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Trip Notes & Takeaways") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (captain.isNotBlank()) {
            onSave(
              GuideTrip(
                captainOrOutfitter = captain.trim(),
                region = region.trim().ifBlank { defaultRegion },
                targetSpecies = targetSpecies.trim(),
                tripDateLabel = tripDate.trim().ifBlank { "Recent Trip" },
                rating = rating.toLong(),
                notes = notes.trim(),
              )
            )
          }
        },
        enabled = captain.isNotBlank(),
        modifier = Modifier.testTag("save_guide_trip_btn"),
      ) {
        Text("Save Trip")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
