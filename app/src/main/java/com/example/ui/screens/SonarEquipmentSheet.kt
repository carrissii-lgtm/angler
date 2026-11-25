package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ChartplotterBrand
import com.example.data.local.ImportedSonarContourTrack
import com.example.data.remote.DiscoveredBleSonar
import com.example.data.remote.DiscoveredUsbSonar
import com.example.data.remote.SonarConnectionStatus
import com.example.data.remote.SonarPresets
import com.example.data.remote.SonarTransport
import com.example.data.remote.SonarUiState
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonarEquipmentSheet(
  sonarState: SonarUiState,
  fusedContextInsight: String,
  importedContourTracks: List<ImportedSonarContourTrack> = emptyList(),
  onImportChartplotterFile: (Uri, ChartplotterBrand) -> Unit = { _, _ -> },
  onClearImportedContours: () -> Unit = {},
  onConnectWifi: (host: String, port: Int, transport: SonarTransport, label: String) -> Unit,
  onStartBleScan: () -> Unit,
  onConnectBle: (DiscoveredBleSonar) -> Unit,
  onScanUsb: () -> Unit,
  onConnectUsb: (DiscoveredUsbSonar) -> Unit,
  onDisconnect: () -> Unit,
  onUseSonarForCatchLog: (depthFt: Double?, waterTempF: Double?) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Wi-Fi NMEA 0183, 1 = Bluetooth LE
  var hostText by remember { mutableStateOf("192.168.1.1") }
  var portText by remember { mutableStateOf("10110") }
  var wifiTransport by remember { mutableStateOf(SonarTransport.WIFI_NMEA_TCP) }
  var blePermissionNotice by remember { mutableStateOf<String?>(null) }
  var selectedBrand by remember { mutableStateOf(ChartplotterBrand.GARMIN) }

  val chartplotterFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onImportChartplotterFile(uri, selectedBrand)
      }
    }

  val blePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val allGranted = results.values.all { it }
      if (allGranted) {
        blePermissionNotice = null
        onStartBleScan()
      } else {
        blePermissionNotice =
          "Bluetooth permission is needed to discover nearby BLE fishfinders. You can still connect via Wi-Fi NMEA 0183."
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    modifier = Modifier.testTag("sonar_equipment_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Sensors,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = "Sonar & Fishfinder Link",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Wi-Fi NMEA 0183, Bluetooth LE & Wired USB-OTG",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(48.dp).testTag("sonar_sheet_close_btn"),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Close sonar connection")
        }
      }

      // Live Connection Status Banner
      val statusBg =
        when (sonarState.status) {
          SonarConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.primaryContainer
          SonarConnectionStatus.CONNECTING -> MaterialTheme.colorScheme.secondaryContainer
          SonarConnectionStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
          SonarConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerLow
        }
      val statusFg =
        when (sonarState.status) {
          SonarConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.onPrimaryContainer
          SonarConnectionStatus.CONNECTING -> MaterialTheme.colorScheme.onSecondaryContainer
          SonarConnectionStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
          SonarConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        }

      Surface(
        color = statusBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("sonar_status_card"),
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
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              if (sonarState.status == SonarConnectionStatus.CONNECTING) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = statusFg,
                )
              } else if (sonarState.status == SonarConnectionStatus.CONNECTED) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = "Connected",
                  tint = statusFg,
                  modifier = Modifier.size(18.dp),
                )
              }
              Text(
                text =
                  when (sonarState.status) {
                    SonarConnectionStatus.CONNECTED ->
                      "Live • ${sonarState.connectedDeviceLabel} (${sonarState.packetsReceived} NMEA)"
                    SonarConnectionStatus.CONNECTING -> "Connecting…"
                    SonarConnectionStatus.ERROR -> "Connection Issue"
                    SonarConnectionStatus.DISCONNECTED -> "Not Connected"
                  },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = statusFg,
              )
            }
            if (
              sonarState.status == SonarConnectionStatus.CONNECTED ||
                sonarState.status == SonarConnectionStatus.CONNECTING
            ) {
              OutlinedButton(
                onClick = onDisconnect,
                modifier = Modifier.heightIn(min = 48.dp).testTag("sonar_disconnect_btn"),
              ) {
                Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Disconnect")
              }
            }
          }
          Text(
            text = sonarState.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = statusFg,
          )
        }
      }

      // Live Sonar Depth & Water Temperature Readouts + Depth Contour Graph
      if (
        sonarState.status == SonarConnectionStatus.CONNECTED ||
          sonarState.reading.depthFt != null ||
          sonarState.reading.waterTempF != null
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SonarMetricBox(
            label = "Sonar Depth",
            value = sonarState.reading.depthFt?.let { String.format("%.1f ft", it) } ?: "— ft",
            icon = Icons.Rounded.Water,
            modifier = Modifier.weight(1f),
          )
          SonarMetricBox(
            label = "Transducer Temp",
            value = sonarState.reading.waterTempF?.let { String.format("%.1f°F", it) } ?: "— °F",
            icon = Icons.Rounded.Thermostat,
            modifier = Modifier.weight(1f),
          )
        }

        if (sonarState.depthHistoryFt.size >= 2) {
          SonarDepthGraphCard(depths = sonarState.depthHistoryFt)
        }

        if (sonarState.reading.depthFt != null || sonarState.reading.waterTempF != null) {
          FilledTonalButton(
            onClick = {
              onUseSonarForCatchLog(sonarState.reading.depthFt, sonarState.reading.waterTempF)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sonar_log_catch_btn"),
          ) {
            Icon(Icons.Rounded.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Log Catch with Live Sonar Depth & Temp")
          }
        }
      }

      // Fused Sonar + GPS + Weather + Catch History Insight Card
      if (fusedContextInsight.isNotBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("sonar_fused_insight_card"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Fused Sonar • GPS • Weather • History Insight",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
              text = fusedContextInsight,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }

      // Transport Selector Tabs (Wi-Fi NMEA 0183 / Bluetooth LE / Wired USB-OTG)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp)) },
          label = { Text("Wi-Fi NMEA") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("sonar_tab_wifi"),
        )
        FilterChip(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          leadingIcon = { Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp)) },
          label = { Text("Bluetooth LE") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("sonar_tab_ble"),
        )
        FilterChip(
          selected = selectedTab == 2,
          onClick = {
            selectedTab = 2
            onScanUsb()
          },
          leadingIcon = { Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(18.dp)) },
          label = { Text("Wired USB-OTG") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("sonar_tab_usb"),
        )
      }

      if (selectedTab == 0) {
        Text(
          text = "Marine Fishfinder Quick Presets",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SonarPresets.all.forEach { preset ->
            FilterChip(
              selected =
                wifiTransport == preset.transport &&
                  portText == preset.port.toString() &&
                  (preset.transport == SonarTransport.WIFI_NMEA_UDP || hostText == preset.host),
              onClick = {
                wifiTransport = preset.transport
                hostText = preset.host
                portText = preset.port.toString()
              },
              label = { Text(preset.label) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = wifiTransport == SonarTransport.WIFI_NMEA_TCP,
            onClick = { wifiTransport = SonarTransport.WIFI_NMEA_TCP },
            label = { Text("TCP Client") },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          )
          FilterChip(
            selected = wifiTransport == SonarTransport.WIFI_NMEA_UDP,
            onClick = { wifiTransport = SonarTransport.WIFI_NMEA_UDP },
            label = { Text("UDP Broadcast") },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (wifiTransport == SonarTransport.WIFI_NMEA_TCP) {
            OutlinedTextField(
              value = hostText,
              onValueChange = { hostText = it },
              label = { Text("Sonar IP Host") },
              placeholder = { Text("192.168.1.1") },
              singleLine = true,
              modifier = Modifier.weight(1.4f).testTag("sonar_wifi_host_input"),
            )
          }
          OutlinedTextField(
            value = portText,
            onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
            label = { Text("NMEA Port") },
            placeholder = { Text("10110") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("sonar_wifi_port_input"),
          )
        }

        Button(
          onClick = {
            val port = portText.toIntOrNull() ?: 10110
            onConnectWifi(hostText, port, wifiTransport, "")
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("sonar_wifi_connect_btn"),
        ) {
          Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            if (wifiTransport == SonarTransport.WIFI_NMEA_UDP) "Start Listening on UDP :${portText.ifBlank { "10110" }}"
            else "Connect to Wi-Fi NMEA Sonar"
          )
        }

        Text(
          text =
            "Supports Garmin, Lowrance, Simrad, Raymarine, Humminbird, and NMEA 0183 Wi-Fi multiplexers outputting \$SDDBT, \$SDDPT, \$SDMTW, or \$GPGGA sentences.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else if (selectedTab == 1) {
        if (blePermissionNotice != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = blePermissionNotice.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Button(
          onClick = {
            val requiredPerms =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                  Manifest.permission.BLUETOOTH_SCAN,
                  Manifest.permission.BLUETOOTH_CONNECT,
                )
              } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
              }
            blePermissionLauncher.launch(requiredPerms)
          },
          enabled = !sonarState.isScanningBle,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("sonar_ble_scan_btn"),
        ) {
          if (sonarState.isScanningBle) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
            Text("Scanning Nearby BLE Fishfinders…")
          } else {
            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Scan for Bluetooth LE Sonar")
          }
        }

        if (sonarState.discoveredBleDevices.isEmpty()) {
          Text(
            text =
              "No BLE sonar devices listed yet. Turn on your Bluetooth fishfinder/sensor and tap Scan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sonarState.discoveredBleDevices.forEach { dev ->
              Card(
                colors =
                  CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = dev.name,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "${dev.address} • Signal ${dev.rssi} dBm",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  FilledTonalButton(
                    onClick = { onConnectBle(dev) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text("Pair")
                  }
                }
              }
            }
          }
        }
      } else {
        Button(
          onClick = onScanUsb,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("sonar_usb_scan_btn"),
        ) {
          Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Scan Wired USB-OTG NMEA Adapters")
        }
        if (sonarState.discoveredUsbDevices.isEmpty()) {
          Text(
            text =
              "No wired USB-OTG fishfinder bridge attached. Plug in an NMEA 0183 / Actisense USB-C OTG adapter and tap Scan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sonarState.discoveredUsbDevices.forEach { usb ->
              Card(
                colors =
                  CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = usb.displayLabel,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "VID:0x${usb.vendorId.toString(16)} PID:0x${usb.productId.toString(16)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  FilledTonalButton(
                    onClick = { onConnectUsb(usb) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text("Connect")
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(18.dp))
      // Garmin / Lowrance / Humminbird Waypoint, Sonar Log & Custom Depth Contour Importer
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("chartplotter_sync_card"),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Chartplotter & Sonar Log Sync",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              "Import waypoints, sonar tracklogs, and custom depth contours (GPX / CSV) directly from Garmin ActiveCaptain / Quickdraw, Lowrance Genesis, or Humminbird AutoChart. Stored 100% offline on-device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ChartplotterBrand.entries.forEach { brand ->
              FilterChip(
                selected = selectedBrand == brand,
                onClick = { selectedBrand = brand },
                label = { Text(brand.label) },
                modifier = Modifier.heightIn(min = 44.dp).testTag("sonar_brand_${brand.name.lowercase()}"),
              )
            }
          }
          FilledTonalButton(
            onClick = { chartplotterFileLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sonar_import_chartplotter_btn"),
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Import ${selectedBrand.label} GPX / Depth Log", fontWeight = FontWeight.Bold)
          }
          if (importedContourTracks.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Loaded Custom Contours (${importedContourTracks.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              OutlinedButton(
                onClick = onClearImportedContours,
                modifier = Modifier.heightIn(min = 40.dp).testTag("sonar_clear_contours_btn"),
              ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear")
              }
            }
            importedContourTracks.forEach { track ->
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(
                    text = "${track.brand} • ${track.name}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text =
                      "${track.points.size} depth soundings • ${track.minDepthFt.roundToInt()}–${track.maxDepthFt.roundToInt()} ft • Rendered on Map",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SonarMetricBox(
  label: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
      )
    }
  }
}

@Composable
private fun SonarDepthGraphCard(depths: List<Double>) {
  val lineColor = MaterialTheme.colorScheme.primary
  val fillTop = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
  val fillBottom = MaterialTheme.colorScheme.primary.copy(alpha = 0.04f)
  val maxDepth = max(10.0, (depths.maxOrNull() ?: 20.0) * 1.15)

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Live Bottom Profile",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Scale 0 – ${maxDepth.toInt()} ft",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
        val stepX = size.width / (depths.size - 1).coerceAtLeast(1)
        val path = Path()
        val fillPath = Path()
        depths.forEachIndexed { idx, d ->
          val x = idx * stepX
          val y = ((d / maxDepth).coerceIn(0.05, 0.98) * size.height).toFloat()
          if (idx == 0) {
            path.moveTo(x, y)
            fillPath.moveTo(x, size.height)
            fillPath.lineTo(x, y)
          } else {
            path.lineTo(x, y)
            fillPath.lineTo(x, y)
          }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()
        drawPath(
          path = fillPath,
          brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
        )
        drawPath(path = path, color = lineColor, style = Stroke(width = 4f))
        val lastY = ((depths.last() / maxDepth).coerceIn(0.05, 0.98) * size.height).toFloat()
        drawCircle(color = lineColor, radius = 6f, center = Offset(size.width - 4f, lastY))
      }
    }
  }
}
