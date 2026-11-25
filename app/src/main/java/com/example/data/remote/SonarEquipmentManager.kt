package com.example.data.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val SONAR_TAG = "SonarEquipMgr"

enum class SonarTransport(val label: String) {
  WIFI_NMEA_TCP("Wi-Fi NMEA TCP"),
  WIFI_NMEA_UDP("Wi-Fi NMEA UDP"),
  BLUETOOTH_LE("Bluetooth LE"),
  WIRED_USB_OTG("Wired USB-OTG"),
}

enum class SonarConnectionStatus {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  ERROR,
}

data class SonarPreset(
  val id: String,
  val label: String,
  val transport: SonarTransport,
  val host: String,
  val port: Int,
  val notes: String,
)

data class DiscoveredBleSonar(
  val name: String,
  val address: String,
  val rssi: Int,
)

data class DiscoveredUsbSonar(
  val deviceName: String,
  val displayLabel: String,
  val vendorId: Int,
  val productId: Int,
  val hasPermission: Boolean,
)

data class SonarTelemetryReading(
  val depthFt: Double? = null,
  val waterTempF: Double? = null,
  val transducerLat: Double? = null,
  val transducerLon: Double? = null,
  val lastSentence: String = "",
  val updatedAtMillis: Long = 0L,
)

data class SonarUiState(
  val status: SonarConnectionStatus = SonarConnectionStatus.DISCONNECTED,
  val transport: SonarTransport = SonarTransport.WIFI_NMEA_TCP,
  val connectedDeviceLabel: String = "",
  val statusMessage: String = "Connect a Wi-Fi NMEA 0183 fishfinder, Bluetooth LE sonar, or wired USB-OTG bridge.",
  val reading: SonarTelemetryReading = SonarTelemetryReading(),
  val depthHistoryFt: List<Double> = emptyList(),
  val packetsReceived: Int = 0,
  val isScanningBle: Boolean = false,
  val discoveredBleDevices: List<DiscoveredBleSonar> = emptyList(),
  val discoveredUsbDevices: List<DiscoveredUsbSonar> = emptyList(),
)

object SonarPresets {
  val all: List<SonarPreset> =
    listOf(
      SonarPreset(
        id = "garmin_tcp",
        label = "Garmin / ActiveCaptain Wi-Fi",
        transport = SonarTransport.WIFI_NMEA_TCP,
        host = "192.168.1.1",
        port = 10110,
        notes = "Standard NMEA 0183 TCP bridge (port 10110) on Garmin/marine Wi-Fi routers.",
      ),
      SonarPreset(
        id = "lowrance_udp",
        label = "Lowrance / Simrad GoFree UDP",
        transport = SonarTransport.WIFI_NMEA_UDP,
        host = "0.0.0.0",
        port = 10110,
        notes = "Listens for NMEA 0183 UDP broadcasts (port 10110) on vessel Wi-Fi.",
      ),
      SonarPreset(
        id = "raymarine_tcp",
        label = "Raymarine / Digital Yacht",
        transport = SonarTransport.WIFI_NMEA_TCP,
        host = "192.168.1.1",
        port = 2000,
        notes = "TCP NMEA 0183 stream on port 2000 for Raymarine/multiplexer gateways.",
      ),
      SonarPreset(
        id = "humminbird_vexilar",
        label = "Humminbird / Vexilar Bridge",
        transport = SonarTransport.WIFI_NMEA_UDP,
        host = "0.0.0.0",
        port = 4352,
        notes = "UDP NMEA 0183 broadcast listener on port 4352.",
      ),
    )
}

/**
 * Real sonar & fishfinder telemetry manager supporting:
 * 1. Wi-Fi NMEA 0183 TCP clients & UDP listeners ($--DBT, $--DPT, $--MTW, $--GGA)
 * 2. Android Bluetooth LE (BLE) scanning & GATT NMEA/environmental stream notifications
 *
 * Compatible across Android 7.0 (API 24) through Android 16 (API 36) with runtime permission guards.
 */
class SonarEquipmentManager(private val appContext: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(SonarUiState())
  val state: StateFlow<SonarUiState> = _state.asStateFlow()

  private var networkJob: Job? = null
  private var bleScanStopJob: Job? = null
  private var activeSocket: Socket? = null
  private var activeDatagramSocket: DatagramSocket? = null
  private var activeGatt: BluetoothGatt? = null
  private var activeUsbConnection: UsbDeviceConnection? = null
  private var activeScanCallback: ScanCallback? = null
  private val bleLineBuffer = StringBuilder()

  fun connectWifiNmea(
    host: String,
    port: Int,
    transport: SonarTransport,
    label: String = "",
  ) {
    disconnect()
    val cleanHost = host.trim()
    val validPort = port.coerceIn(1, 65535)
    val deviceLabel =
      label.ifBlank {
        if (transport == SonarTransport.WIFI_NMEA_UDP) "NMEA UDP :$validPort"
        else "$cleanHost:$validPort"
      }

    _state.update {
      it.copy(
        status = SonarConnectionStatus.CONNECTING,
        transport = transport,
        connectedDeviceLabel = deviceLabel,
        statusMessage =
          if (transport == SonarTransport.WIFI_NMEA_UDP) {
            "Listening for NMEA 0183 sonar packets on UDP port $validPort…"
          } else {
            "Connecting to NMEA 0183 TCP sonar at $cleanHost:$validPort…"
          },
        packetsReceived = 0,
        depthHistoryFt = emptyList(),
      )
    }

    networkJob =
      scope.launch {
        if (transport == SonarTransport.WIFI_NMEA_UDP) {
          runUdpListener(validPort, deviceLabel)
        } else {
          runTcpClient(cleanHost, validPort, deviceLabel)
        }
      }
  }

  private suspend fun runTcpClient(host: String, port: Int, label: String) {
    if (host.isBlank()) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Enter your sonar Wi-Fi bridge IP address (e.g., 192.168.1.1).",
        )
      }
      return
    }
    var socket: Socket? = null
    try {
      socket = Socket()
      activeSocket = socket
      socket.connect(InetSocketAddress(host, port), 5_000)
      socket.soTimeout = 10_000

      _state.update {
        it.copy(
          status = SonarConnectionStatus.CONNECTED,
          connectedDeviceLabel = label,
          statusMessage = "Connected to $label — awaiting NMEA 0183 depth & water temp sentences.",
        )
      }

      val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
      while (scope.isActive && !socket.isClosed) {
        val line =
          try {
            reader.readLine()
          } catch (_: SocketTimeoutException) {
            continue
          } ?: break
        handleIncomingNmeaLine(line)
      }

      _state.update {
        if (it.status == SonarConnectionStatus.CONNECTED) {
          it.copy(
            status = SonarConnectionStatus.DISCONNECTED,
            statusMessage = "Sonar stream ended by $label.",
          )
        } else {
          it
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(SONAR_TAG, "TCP NMEA sonar connection failed: ${e.message}")
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage =
            "Could not reach $host:$port (${e.localizedMessage ?: "connection refused"}). Join your fishfinder Wi-Fi network and verify NMEA 0183 TCP output is enabled.",
        )
      }
    } finally {
      try {
        socket?.close()
      } catch (_: Exception) {}
      if (activeSocket === socket) activeSocket = null
    }
  }

  private suspend fun runUdpListener(port: Int, label: String) {
    var datagramSocket: DatagramSocket? = null
    try {
      datagramSocket =
        DatagramSocket(null).apply {
          reuseAddress = true
          bind(InetSocketAddress(port))
          soTimeout = 4_000
        }
      activeDatagramSocket = datagramSocket

      _state.update {
        it.copy(
          status = SonarConnectionStatus.CONNECTED,
          connectedDeviceLabel = label,
          statusMessage = "Listening on UDP :$port for NMEA 0183 sonar broadcasts ($--DBT / $--DPT / $--MTW).",
        )
      }

      val buf = ByteArray(2048)
      while (scope.isActive && !datagramSocket.isClosed) {
        val packet = DatagramPacket(buf, buf.size)
        try {
          datagramSocket.receive(packet)
          val payload = String(packet.data, 0, packet.length)
          payload.lineSequence().forEach { line -> handleIncomingNmeaLine(line) }
        } catch (_: SocketTimeoutException) {
          // Keep listening until user disconnects
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(SONAR_TAG, "UDP NMEA listener failed: ${e.message}")
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Could not open UDP port $port (${e.localizedMessage ?: "port busy"}).",
        )
      }
    } finally {
      try {
        datagramSocket?.close()
      } catch (_: Exception) {}
      if (activeDatagramSocket === datagramSocket) activeDatagramSocket = null
    }
  }

  fun hasBleScanPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    }
  }

  @SuppressLint("MissingPermission")
  fun startBleScan() {
    if (!hasBleScanPermission()) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Bluetooth permission is required to scan for nearby BLE fishfinders.",
        )
      }
      return
    }
    val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter: BluetoothAdapter? = btManager?.adapter
    if (adapter == null || !adapter.isEnabled) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          isScanningBle = false,
          statusMessage = "Bluetooth is turned off or unavailable on this device. Enable Bluetooth to scan.",
        )
      }
      return
    }
    val scanner = adapter.bluetoothLeScanner
    if (scanner == null) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          isScanningBle = false,
          statusMessage = "Bluetooth LE scanning is unavailable on this device.",
        )
      }
      return
    }

    stopBleScan()
    _state.update {
      it.copy(
        transport = SonarTransport.BLUETOOTH_LE,
        isScanningBle = true,
        discoveredBleDevices = emptyList(),
        statusMessage = "Scanning for nearby Bluetooth LE fishfinders & marine sensors (10s)…",
      )
    }

    val callback =
      object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
          val device = result.device ?: return
          val deviceName =
            try {
              device.name ?: result.scanRecord?.deviceName
            } catch (_: SecurityException) {
              null
            } ?: return
          if (deviceName.isBlank()) return
          val entry =
            DiscoveredBleSonar(
              name = deviceName.trim(),
              address = device.address,
              rssi = result.rssi,
            )
          _state.update { current ->
            val updated =
              (current.discoveredBleDevices.filterNot { it.address == entry.address } + entry)
                .sortedByDescending { it.rssi }
                .take(15)
            current.copy(discoveredBleDevices = updated)
          }
        }

        override fun onScanFailed(errorCode: Int) {
          _state.update {
            it.copy(
              isScanningBle = false,
              status = SonarConnectionStatus.ERROR,
              statusMessage = "BLE scan failed (code $errorCode). Ensure Bluetooth is on and retry.",
            )
          }
        }
      }
    activeScanCallback = callback
    try {
      val settings =
        ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
      scanner.startScan(null, settings, callback)
      bleScanStopJob =
        scope.launch {
          delay(10_000L)
          stopBleScan()
          _state.update { st ->
            if (st.status != SonarConnectionStatus.CONNECTED) {
              st.copy(
                statusMessage =
                  if (st.discoveredBleDevices.isEmpty()) {
                    "No BLE sonar devices detected nearby. Power on your fishfinder or use Wi-Fi NMEA 0183."
                  } else {
                    "Found ${st.discoveredBleDevices.size} Bluetooth LE device(s). Tap one to connect."
                  }
              )
            } else {
              st
            }
          }
        }
    } catch (e: Exception) {
      Log.w(SONAR_TAG, "startBleScan failed", e)
      _state.update {
        it.copy(
          isScanningBle = false,
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Could not start BLE scan: ${e.localizedMessage ?: "check permissions"}.",
        )
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun stopBleScan() {
    bleScanStopJob?.cancel()
    bleScanStopJob = null
    val cb = activeScanCallback ?: return
    activeScanCallback = null
    try {
      val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
      btManager?.adapter?.bluetoothLeScanner?.stopScan(cb)
    } catch (_: Exception) {}
    _state.update { it.copy(isScanningBle = false) }
  }

  @SuppressLint("MissingPermission")
  fun connectBleDevice(device: DiscoveredBleSonar) {
    if (!hasBleScanPermission()) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Bluetooth permission is required to connect to ${device.name}.",
        )
      }
      return
    }
    disconnect()
    val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val btDevice = btManager?.adapter?.getRemoteDevice(device.address)
    if (btDevice == null) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Bluetooth device ${device.name} is no longer available.",
        )
      }
      return
    }

    _state.update {
      it.copy(
        status = SonarConnectionStatus.CONNECTING,
        transport = SonarTransport.BLUETOOTH_LE,
        connectedDeviceLabel = device.name,
        statusMessage = "Connecting to BLE sonar ${device.name}…",
        packetsReceived = 0,
        depthHistoryFt = emptyList(),
      )
    }

    val gattCallback =
      object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
          if (newState == BluetoothProfile.STATE_CONNECTED) {
            _state.update {
              it.copy(
                status = SonarConnectionStatus.CONNECTED,
                statusMessage = "Paired with ${device.name} — discovering NMEA & sensor services…",
              )
            }
            try {
              gatt.discoverServices()
            } catch (_: SecurityException) {}
          } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            _state.update {
              it.copy(
                status = SonarConnectionStatus.DISCONNECTED,
                statusMessage = "Disconnected from ${device.name}.",
              )
            }
          }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
          if (status != BluetoothGatt.GATT_SUCCESS) return
          var subscribed = 0
          val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
          gatt.services.forEach { service ->
            service.characteristics.forEach { ch ->
              val props = ch.properties
              val supportsNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
              if (supportsNotify) {
                try {
                  gatt.setCharacteristicNotification(ch, true)
                  ch.getDescriptor(cccdUuid)?.let { desc ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                      gatt.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                      @Suppress("DEPRECATION")
                      desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                      @Suppress("DEPRECATION")
                      gatt.writeDescriptor(desc)
                    }
                  }
                  subscribed++
                } catch (_: Exception) {}
              }
            }
          }
          _state.update {
            it.copy(
              statusMessage =
                if (subscribed > 0) {
                  "Connected to ${device.name} ($subscribed telemetry stream${if (subscribed > 1) "s" else ""} active)."
                } else {
                  "Connected to ${device.name}. No standard NMEA/notify characteristic exposed; Wi-Fi NMEA 0183 is recommended for full depth telemetry."
                }
            )
          }
        }

        override fun onCharacteristicChanged(
          gatt: BluetoothGatt,
          characteristic: BluetoothGattCharacteristic,
          value: ByteArray,
        ) {
          handleBlePayload(value)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
          gatt: BluetoothGatt,
          characteristic: BluetoothGattCharacteristic,
        ) {
          characteristic.value?.let { handleBlePayload(it) }
        }
      }

    try {
      activeGatt = btDevice.connectGatt(appContext, false, gattCallback)
    } catch (e: Exception) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "BLE connection error: ${e.localizedMessage ?: "unknown"}",
        )
      }
    }
  }

  private fun handleBlePayload(bytes: ByteArray) {
    val text = String(bytes)
    synchronized(bleLineBuffer) {
      bleLineBuffer.append(text)
      var idx = bleLineBuffer.indexOf("\n")
      while (idx >= 0) {
        val line = bleLineBuffer.substring(0, idx).trim()
        bleLineBuffer.delete(0, idx + 1)
        if (line.isNotBlank()) handleIncomingNmeaLine(line)
        idx = bleLineBuffer.indexOf("\n")
      }
      if (bleLineBuffer.length > 512) bleLineBuffer.clear()
    }
  }

  fun scanUsbDevices() {
    val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    if (usbManager == null) {
      _state.update {
        it.copy(
          discoveredUsbDevices = emptyList(),
          statusMessage = "USB Host mode is not available on this device.",
        )
      }
      return
    }
    val found =
      usbManager.deviceList.values.map { dev: UsbDevice ->
        val prod =
          try {
            dev.productName?.takeIf { it.isNotBlank() }
          } catch (_: SecurityException) {
            null
          } ?: "USB NMEA Adapter (0x${dev.vendorId.toString(16)})"
        DiscoveredUsbSonar(
          deviceName = dev.deviceName,
          displayLabel = prod,
          vendorId = dev.vendorId,
          productId = dev.productId,
          hasPermission = usbManager.hasPermission(dev),
        )
      }
    _state.update {
      it.copy(
        transport = SonarTransport.WIRED_USB_OTG,
        discoveredUsbDevices = found,
        statusMessage =
          if (found.isEmpty()) {
            "No wired USB-OTG NMEA 0183 bridge detected. Plug in a USB-OTG sonar adapter and tap Rescan."
          } else {
            "Detected ${found.size} USB-OTG device(s). Tap Connect to read NMEA 0183 depth & temp."
          },
      )
    }
  }

  fun connectUsbDevice(usbSonar: DiscoveredUsbSonar) {
    disconnect()
    val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    val device = usbManager?.deviceList?.get(usbSonar.deviceName)
    if (usbManager == null || device == null) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "USB device ${usbSonar.displayLabel} is no longer attached.",
        )
      }
      return
    }
    if (!usbManager.hasPermission(device)) {
      _state.update {
        it.copy(
          status = SonarConnectionStatus.ERROR,
          statusMessage = "Grant USB access when Android prompts for ${usbSonar.displayLabel}, then tap Connect again.",
        )
      }
      return
    }
    _state.update {
      it.copy(
        status = SonarConnectionStatus.CONNECTING,
        transport = SonarTransport.WIRED_USB_OTG,
        connectedDeviceLabel = usbSonar.displayLabel,
        statusMessage = "Opening wired USB-OTG NMEA 0183 stream on ${usbSonar.displayLabel}…",
      )
    }
    networkJob =
      scope.launch {
        try {
          val conn = usbManager.openDevice(device)
          if (conn == null) {
            _state.update {
              it.copy(
                status = SonarConnectionStatus.ERROR,
                statusMessage = "Could not open USB connection to ${usbSonar.displayLabel}.",
              )
            }
            return@launch
          }
          activeUsbConnection = conn
          var inEndpoint: android.hardware.usb.UsbEndpoint? = null
          var claimedInterface: android.hardware.usb.UsbInterface? = null
          for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            for (e in 0 until intf.endpointCount) {
              val ep = intf.getEndpoint(e)
              if (
                ep.direction == UsbConstants.USB_DIR_IN &&
                  ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
              ) {
                if (conn.claimInterface(intf, true)) {
                  claimedInterface = intf
                  inEndpoint = ep
                  break
                }
              }
            }
            if (inEndpoint != null) break
          }
          if (inEndpoint == null) {
            conn.close()
            _state.update {
              it.copy(
                status = SonarConnectionStatus.ERROR,
                statusMessage = "No bulk-IN NMEA data endpoint found on ${usbSonar.displayLabel}.",
              )
            }
            return@launch
          }

          _state.update {
            it.copy(
              status = SonarConnectionStatus.CONNECTED,
              statusMessage = "Connected via USB-OTG to ${usbSonar.displayLabel} — reading NMEA 0183 stream.",
            )
          }
          val buf = ByteArray(1024)
          val lineBuf = StringBuilder()
          while (scope.isActive) {
            val read = conn.bulkTransfer(inEndpoint, buf, buf.size, 2_000)
            if (read > 0) {
              lineBuf.append(String(buf, 0, read))
              var nl = lineBuf.indexOf("\n")
              while (nl >= 0) {
                val line = lineBuf.substring(0, nl).trim()
                lineBuf.delete(0, nl + 1)
                if (line.isNotBlank()) handleIncomingNmeaLine(line)
                nl = lineBuf.indexOf("\n")
              }
              if (lineBuf.length > 512) lineBuf.clear()
            }
          }
          claimedInterface?.let { conn.releaseInterface(it) }
          conn.close()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _state.update {
            it.copy(
              status = SonarConnectionStatus.ERROR,
              statusMessage = "USB sonar stream error: ${e.localizedMessage ?: "disconnected"}.",
            )
          }
        }
      }
  }

  @SuppressLint("MissingPermission")
  fun disconnect() {
    stopBleScan()
    networkJob?.cancel()
    networkJob = null
    try {
      activeSocket?.close()
    } catch (_: Exception) {}
    activeSocket = null
    try {
      activeDatagramSocket?.close()
    } catch (_: Exception) {}
    activeDatagramSocket = null
    try {
      activeGatt?.disconnect()
      activeGatt?.close()
    } catch (_: Exception) {}
    activeGatt = null
    try {
      activeUsbConnection?.close()
    } catch (_: Exception) {}
    activeUsbConnection = null
    _state.update {
      it.copy(
        status = SonarConnectionStatus.DISCONNECTED,
        connectedDeviceLabel = "",
        statusMessage = "Disconnected. Choose Wi-Fi NMEA 0183, Bluetooth LE, or wired USB-OTG.",
      )
    }
  }

  fun handleIncomingNmeaLine(rawLine: String) {
    val clean = rawLine.trim()
    if (!clean.startsWith("$")) return
    val parsed = parseNmeaSentence(clean) ?: return
    _state.update { current ->
      val nextDepth = parsed.depthFt ?: current.reading.depthFt
      val nextTemp = parsed.waterTempF ?: current.reading.waterTempF
      val nextLat = parsed.transducerLat ?: current.reading.transducerLat
      val nextLon = parsed.transducerLon ?: current.reading.transducerLon
      val nextHistory =
        if (parsed.depthFt != null) {
          (current.depthHistoryFt + parsed.depthFt).takeLast(32)
        } else {
          current.depthHistoryFt
        }
      current.copy(
        status = SonarConnectionStatus.CONNECTED,
        packetsReceived = current.packetsReceived + 1,
        depthHistoryFt = nextHistory,
        reading =
          SonarTelemetryReading(
            depthFt = nextDepth,
            waterTempF = nextTemp,
            transducerLat = nextLat,
            transducerLon = nextLon,
            lastSentence = clean.take(64),
            updatedAtMillis = System.currentTimeMillis(),
          ),
        statusMessage = "Receiving live NMEA 0183 telemetry from ${current.connectedDeviceLabel}.",
      )
    }
  }

  fun destroy() {
    disconnect()
  }

  companion object {
    private const val METERS_TO_FEET = 3.28084

    /**
     * Parses standard marine NMEA 0183 sentences:
     * - $--DBT: Depth Below Transducer ($SDDBT,14.2,f,4.3,M,2.3,F*xx)
     * - $--DPT: Depth of Water ($SDDPT,5.4,0.3*xx)
     * - $--MTW: Mean Water Temperature ($SDMTW,19.6,C*xx)
     * - $--GGA: GPS Fix ($GPGGA,hhmmss,llll.ll,N,yyyyy.yy,W,...)
     */
    fun parseNmeaSentence(sentence: String): SonarTelemetryReading? {
      val body = sentence.substringBefore("*").trim()
      if (!body.startsWith("$")) return null
      val fields = body.split(",")
      val header = fields.firstOrNull()?.uppercase() ?: return null
      val type = if (header.length >= 6) header.takeLast(3) else return null

      return when (type) {
        "DBT" -> {
          val feet = fields.getOrNull(1)?.toDoubleOrNull()
          val meters = fields.getOrNull(3)?.toDoubleOrNull()
          val depthFt =
            feet ?: meters?.let { ((it * METERS_TO_FEET) * 10.0).roundToInt() / 10.0 }
          depthFt?.let { SonarTelemetryReading(depthFt = it, lastSentence = sentence) }
        }
        "DPT" -> {
          val meters = fields.getOrNull(1)?.toDoubleOrNull() ?: return null
          val offsetMeters = fields.getOrNull(2)?.toDoubleOrNull() ?: 0.0
          val depthFt = (((meters + offsetMeters) * METERS_TO_FEET) * 10.0).roundToInt() / 10.0
          SonarTelemetryReading(depthFt = depthFt.coerceAtLeast(0.0), lastSentence = sentence)
        }
        "MTW" -> {
          val tempVal = fields.getOrNull(1)?.toDoubleOrNull() ?: return null
          val unit = fields.getOrNull(2)?.uppercase() ?: "C"
          val tempF =
            if (unit == "F") tempVal else ((tempVal * 9.0 / 5.0 + 32.0) * 10.0).roundToInt() / 10.0
          SonarTelemetryReading(waterTempF = tempF, lastSentence = sentence)
        }
        "GGA" -> {
          val latRaw = fields.getOrNull(2)
          val latHem = fields.getOrNull(3)
          val lonRaw = fields.getOrNull(4)
          val lonHem = fields.getOrNull(5)
          val lat = parseNmeaCoord(latRaw, latHem, isLat = true)
          val lon = parseNmeaCoord(lonRaw, lonHem, isLat = false)
          if (lat != null && lon != null) {
            SonarTelemetryReading(transducerLat = lat, transducerLon = lon, lastSentence = sentence)
          } else {
            null
          }
        }
        else -> null
      }
    }

    private fun parseNmeaCoord(raw: String?, hemisphere: String?, isLat: Boolean): Double? {
      if (raw.isNullOrBlank()) return null
      val degDigits = if (isLat) 2 else 3
      if (raw.length <= degDigits) return null
      val deg = raw.substring(0, degDigits).toDoubleOrNull() ?: return null
      val min = raw.substring(degDigits).toDoubleOrNull() ?: return null
      var decimal = deg + (min / 60.0)
      if (hemisphere.equals("S", true) || hemisphere.equals("W", true)) {
        decimal = -decimal
      }
      return decimal
    }
  }
}
