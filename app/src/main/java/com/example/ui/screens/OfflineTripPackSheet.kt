package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineTripPack
import com.example.data.local.PendingFishScan
import com.example.data.local.TripPackDownloadProgress
import com.example.ui.MapFocusTarget
import com.example.ui.components.formatCatchDate
import com.example.ui.components.formatCoords

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineTripPackSheet(
  isOnline: Boolean,
  isLocationPrivate: Boolean,
  focusTarget: MapFocusTarget,
  savedPacks: List<OfflineTripPack>,
  downloadProgress: TripPackDownloadProgress,
  pendingFishScans: List<PendingFishScan>,
  pendingCloudSyncCount: Int,
  tileCacheSizeMb: Double,
  onDownloadPack: (label: String, lat: Double, lon: Double, radiusMiles: Double, includeMarine: Boolean) -> Unit,
  onCancelDownload: () -> Unit,
  onLoadPackOffline: (OfflineTripPack) -> Unit,
  onDeletePack: (String) -> Unit,
  onSyncPendingScans: () -> Unit,
  onClearTileCache: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedRadiusMiles by remember { mutableDoubleStateOf(5.0) }
  var includeMarineCharts by remember { mutableStateOf(true) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Offline Trip Packs & Sync",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Pre-download maps, marine charts, 10-day weather & local rules before losing cell service",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.Close, contentDescription = "Close offline trip packs")
        }
      }

      // Live Connectivity & Offline Readiness Card
      Surface(
        color =
          if (isOnline) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
          else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("offline_connectivity_status_card"),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
              contentDescription = null,
              tint =
                if (isOnline) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
              text =
                if (isOnline) "Online — Ready to Download & Sync"
                else "Offline Field Mode Active",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color =
                if (isOnline) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
          Text(
            text =
              if (isOnline) {
                "Download Trip Packs for remote lakes, rivers, or offshore reefs before leaving coverage."
              } else {
                "GPS, Bluetooth/USB/Wi-Fi Sonar, Saved Trip Packs, Catch Vault, and 42-Species Guide remain 100% usable with zero bars."
              },
            style = MaterialTheme.typography.bodySmall,
            color =
              if (isOnline) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onTertiaryContainer,
          )
          if (pendingFishScans.isNotEmpty() || pendingCloudSyncCount > 0) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val queueText =
                buildList {
                  if (pendingFishScans.isNotEmpty()) {
                    add("${pendingFishScans.size} AI Fish ID scan(s) queued")
                  }
                  if (pendingCloudSyncCount > 0) {
                    add("$pendingCloudSyncCount record(s) queued for cloud sync")
                  }
                }.joinToString(" • ")
              Text(
                text = queueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
              )
              if (isOnline && pendingFishScans.isNotEmpty()) {
                TextButton(
                  onClick = onSyncPendingScans,
                  modifier = Modifier.testTag("offline_sync_pending_scans_btn"),
                ) {
                  Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Run AI Now")
                }
              }
            }
          }
        }
      }

      // Download Current Area Card
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("offline_download_current_card"),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.CloudDownload,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Save Area: ${focusTarget.label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text =
                  if (isLocationPrivate) "Private Location Mode (~3.5 mi area)"
                  else formatCoords(focusTarget.latitude, focusTarget.longitude),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Text(
            text = "Coverage Radius",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(3.0 to "3 mi (Compact)", 5.0 to "5 mi (Lake/Bay)", 10.0 to "10 mi (Wide)").forEach {
              (radius, label) ->
              FilterChip(
                selected = selectedRadiusMiles == radius,
                onClick = { selectedRadiusMiles = radius },
                enabled = !downloadProgress.isDownloading,
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Include NOAA Marine & Seamark Charts",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Bundles nautical depths, channel buoys, 10-day weather & local regulations",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = includeMarineCharts,
              onCheckedChange = { includeMarineCharts = it },
              enabled = !downloadProgress.isDownloading,
            )
          }

          if (downloadProgress.isDownloading) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              LinearProgressIndicator(
                progress = { downloadProgress.fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = downloadProgress.stageLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancelDownload) {
                  Text("Cancel")
                }
              }
            }
          } else {
            Button(
              onClick = {
                onDownloadPack(
                  focusTarget.label,
                  focusTarget.latitude,
                  focusTarget.longitude,
                  selectedRadiusMiles,
                  includeMarineCharts,
                )
              },
              enabled = isOnline,
              shape = RoundedCornerShape(50),
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("download_trip_pack_btn"),
            ) {
              Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text =
                  if (isOnline) "Download Offline Trip Pack"
                  else "Connect to Signal to Download New Pack",
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      HorizontalDivider()

      // Saved Offline Trip Packs List
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Saved Trip Packs (${savedPacks.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            Icons.Rounded.Storage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "${String.format("%.1f", tileCacheSizeMb)} MB tiles",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (savedPacks.isEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              "No Trip Packs saved yet. Search any city, lake, bayou, or reef, then tap 'Download Offline Trip Pack' above before heading off-grid.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp),
          )
        }
      } else {
        savedPacks.forEach { pack ->
          SavedTripPackCard(
            pack = pack,
            isOnline = isOnline,
            isDownloading = downloadProgress.isDownloading,
            onLoadOffline = { onLoadPackOffline(pack) },
            onRefreshPack = {
              onDownloadPack(
                pack.locationName,
                pack.latitude,
                pack.longitude,
                pack.radiusMiles,
                pack.includesMarineCharts,
              )
            },
            onDelete = { onDeletePack(pack.id) },
          )
        }
      }

      OutlinedButton(
        onClick = onClearTileCache,
        enabled = !downloadProgress.isDownloading,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clear_offline_tile_cache_btn"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Clear Cached Map Tiles (Keeps Saved Forecasts & Rules)")
      }

      Spacer(Modifier.height(20.dp))
    }
  }
}

@Composable
private fun SavedTripPackCard(
  pack: OfflineTripPack,
  isOnline: Boolean,
  isDownloading: Boolean,
  onLoadOffline: () -> Unit,
  onRefreshPack: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("saved_trip_pack_${pack.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = pack.locationName,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
          }
          Text(
            text =
              "${pack.tilesDownloaded} map tiles (${formatSizeKb(pack.estimatedSizeKb)}) • ${pack.radiusMiles.toInt()} mi radius • Saved ${formatCatchDate(pack.downloadedAtMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val bundledSummary =
            buildList {
              if (pack.includesMarineCharts) add("NOAA Marine")
              add("${pack.intel.species.size} species")
              add("${pack.weather.dailyForecasts.size}-day weather")
              if (pack.intel.regulations != null) add("Local regs")
            }.joinToString(" • ")
          Text(
            text = bundledSummary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
          Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = "Delete offline pack",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onLoadOffline,
          shape = RoundedCornerShape(50),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Open Offline")
        }
        if (isOnline) {
          OutlinedButton(
            onClick = onRefreshPack,
            enabled = !isDownloading,
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Update")
          }
        }
      }
    }
  }
}

private fun formatSizeKb(kb: Long): String {
  return if (kb >= 1024L) {
    String.format("%.1f MB", kb / 1024.0)
  } else {
    "$kb KB"
  }
}
