package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.OfflineCharts
import com.example.data.remote.SpeciesRegulationRule
import com.example.data.remote.WaterBodyChart
import com.example.data.remote.WaterBodyIntelligence
import com.example.data.remote.parseDailyBagLimitCount
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegulationsCheckerSheet(
  selectedChart: WaterBodyChart,
  activeLocationIntel: WaterBodyIntelligence? = null,
  todayKeptBySpecies: Map<String, Int> = emptyMap(),
  onDismiss: () -> Unit,
) {
  val locationRegs = activeLocationIntel?.regulations
  val activeLocationTitle = activeLocationIntel?.locationName ?: selectedChart.name
  val activeWaterType = activeLocationIntel?.waterType ?: selectedChart.waterType
  val activeAgency = locationRegs?.agency ?: selectedChart.regulations.regionAgency
  val activeSeasonStatus = locationRegs?.seasonStatus ?: selectedChart.regulations.seasonStatus
  val activeLicenseOrBag = locationRegs?.licenseNote ?: selectedChart.regulations.dailyBagLimit
  val activeSanctuary = locationRegs?.sanctuaryOrSpecialNote ?: selectedChart.regulations.sanctuaryNote

  val primaryRules =
    remember(selectedChart.id, locationRegs) {
      locationRegs?.speciesRules?.takeIf { it.isNotEmpty() } ?: selectedChart.speciesRules
    }
  val allRules =
    remember(selectedChart.id, primaryRules) {
      (primaryRules + OfflineCharts.allRegulationRulesForChart(selectedChart))
        .distinctBy { "${it.speciesName.lowercase()}_${it.waterType.lowercase()}" }
    }

  var scopeFilter by remember(activeLocationTitle) { mutableStateOf("THIS_WATER") } // THIS_WATER, FRESHWATER, SALTWATER
  val filteredRules =
    remember(allRules, primaryRules, scopeFilter) {
      when (scopeFilter) {
        "FRESHWATER" -> allRules.filter { it.waterType.equals("Freshwater", ignoreCase = true) }
        "SALTWATER" -> allRules.filter { it.waterType.equals("Saltwater", ignoreCase = true) }
        else -> primaryRules.ifEmpty { allRules }
      }.ifEmpty { allRules }
    }

  var selectedRule: SpeciesRegulationRule by remember(filteredRules) {
    mutableStateOf(filteredRules.firstOrNull() ?: allRules.first())
  }
  var lengthInches by remember(selectedRule.speciesName) {
    val defaultLen =
      when {
        selectedRule.minLengthIn != null -> (selectedRule.minLengthIn!! + 1.0).toFloat()
        else -> 14.0f
      }.coerceIn(4f, 48f)
    mutableFloatStateOf(defaultLen)
  }

  val roundedHalfInch = ((lengthInches * 2f).roundToInt() / 2.0)
  val (verdictLabel, verdictDetail) = selectedRule.evaluateLength(roundedHalfInch)
  val isLegal = verdictLabel.startsWith("LEGAL")
  val keptTodayForSpecies =
    todayKeptBySpecies.entries
      .filter { (sp, _) ->
        val normalizedInput = sp.substringBefore("(").trim()
        val normalizedRule = selectedRule.speciesName.substringBefore("(").trim()
        normalizedInput.equals(normalizedRule, ignoreCase = true)
      }
      .sumOf { it.value }
  val dailyMaxBag = parseDailyBagLimitCount(selectedRule.dailyBagLimit)
  val isBagLimitReached = dailyMaxBag != null && keptTodayForSpecies >= dailyMaxBag

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("regulations_checker_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Gavel,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = "Regulations & Quick-Measure",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "$activeLocationTitle ($activeWaterType) • $activeAgency",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = "Close regulations")
        }
      }

      // Sanctuary, Agency & Daily Catch Limit Reminder Banner
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "$activeSeasonStatus • $activeLicenseOrBag",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Text(
            text = "Special Rule: $activeSanctuary",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          if (dailyMaxBag != null) {
            Text(
              text =
                if (isBagLimitReached) {
                  "Daily Bag Limit Alert (${selectedRule.speciesName}): $keptTodayForSpecies/$dailyMaxBag kept today — Catch & Release Only!"
                } else {
                  "Daily Harvest Tracker (${selectedRule.speciesName}): $keptTodayForSpecies of $dailyMaxBag kept today."
                },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              color =
                if (isBagLimitReached) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      // Water Scope Selector (This Location / Freshwater / Saltwater)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = scopeFilter == "THIS_WATER",
          onClick = { scopeFilter = "THIS_WATER" },
          label = { Text("This Location (${primaryRules.size})") },
        )
        FilterChip(
          selected = scopeFilter == "FRESHWATER",
          onClick = { scopeFilter = "FRESHWATER" },
          label = { Text("All Freshwater") },
        )
        FilterChip(
          selected = scopeFilter == "SALTWATER",
          onClick = { scopeFilter = "SALTWATER" },
          label = { Text("All Saltwater") },
        )
      }

      // Species Picker
      Text(
        text = "Target Species",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        filteredRules.forEach { rule ->
          FilterChip(
            selected = rule.speciesName == selectedRule.speciesName && rule.waterType == selectedRule.waterType,
            onClick = { selectedRule = rule },
            label = { Text(rule.speciesName) },
          )
        }
      }

      // Quick-Measure Ruler Bar
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Straighten,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Quick-Measure Ruler",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = String.format("%.1f in", roundedHalfInch),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("ruler_length_value"),
            )
          }

          val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
          val highlightColor = MaterialTheme.colorScheme.primary
          Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            val totalInches = 44f // 4" to 48"
            for (inch in 4..48) {
              val frac = (inch - 4) / totalInches
              val x = frac * size.width
              val isMajor = inch % 6 == 0
              val isSelected = kotlin.math.abs(inch - roundedHalfInch) <= 0.5
              drawLine(
                color = if (isSelected) highlightColor else tickColor,
                start = Offset(x, if (isMajor) 0f else size.height * 0.45f),
                end = Offset(x, size.height),
                strokeWidth = if (isSelected) 5f else if (isMajor) 3f else 1.5f,
              )
            }
          }

          Slider(
            value = lengthInches,
            onValueChange = { lengthInches = it },
            valueRange = 4f..48f,
            modifier = Modifier.fillMaxWidth().testTag("ruler_length_slider"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("4\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("16\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("28\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("40\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("48\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }

      // Instant Legal Verdict Card
      val verdictBg =
        if (isLegal) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.errorContainer
      val verdictFg =
        if (isLegal) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onErrorContainer

      Surface(
        color = verdictBg,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("regulation_verdict_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = if (isLegal) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
              contentDescription = verdictLabel,
              tint = verdictFg,
            )
            Text(
              text = if (isLegal && !isBagLimitReached) "Meets Listed Size" else if (isLegal && isBagLimitReached) "Bag Limit Reached" else verdictLabel,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.ExtraBold,
              color = verdictFg,
            )
            Spacer(Modifier.width(4.dp))
            Surface(
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
              shape = RoundedCornerShape(50),
            ) {
              Text(
                text = selectedRule.dailyBagLimit,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = verdictFg,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Text(
            text = verdictDetail,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = verdictFg,
          )
          HorizontalDivider(color = verdictFg.copy(alpha = 0.25f))
          Text(
            text = selectedRule.ruleSummary,
            style = MaterialTheme.typography.labelMedium,
            color = verdictFg.copy(alpha = 0.9f),
          )
          if (selectedRule.specialException.isNotBlank()) {
            Text(
              text = "Special Note: ${selectedRule.specialException}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = verdictFg,
            )
          }
          HorizontalDivider(color = verdictFg.copy(alpha = 0.2f))
          Text(
            text = "Reference summary only — always verify current seasons, slot limits, and emergency closures with $activeAgency before keeping any catch.",
            style = MaterialTheme.typography.labelSmall,
            color = verdictFg.copy(alpha = 0.85f),
          )
        }
      }

      Spacer(Modifier.height(18.dp))
    }
  }
}
