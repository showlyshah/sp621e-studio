package com.powerwizardlabz.sp621estudio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.UUID

/**
 * SP621E discovery follows UniLED's BanlanX v2 identification data:
 * company IDs 20563 / 5053 and SP621E manufacturer-data prefixes 0x0D / 0x16.
 * We still scan without filters so unknown advertisements remain visible.
 */
data class Sp621eLiveState(
    val power: Boolean,
    val mode: Int,
    val effectId: Int,
    val chipOrder: Int,
    val brightness: Int,
    val speed: Int,
    val length: Int,
    val red: Int,
    val green: Int,
    val blue: Int,
    val audioInput: Int,
    val sensitivity: Int
)

data class NearbyBleDevice(
    val device: BluetoothDevice,
    val name: String,
    val address: String,
    val rssi: Int,
    val manufacturerData: String,
    val advertisedServices: List<String>,
    val isLikelyController: Boolean
)

class SpBleController(
    private val context: Context,
    private val onUpdate: (String) -> Unit,
    private val onDevicesChanged: (List<NearbyBleDevice>) -> Unit,
    private val onDiagnosticReport: (String) -> Unit = {},
    private val onControllerState: (Sp621eLiveState) -> Unit = {}
) {
    private val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private val writeQueue = mutableListOf<ByteArray>()
    private var writeInProgress = false
    private val discovered = linkedMapOf<String, NearbyBleDevice>()
    private val serviceUuid = UUID.fromString(BanlanXProtocol.SERVICE_UUID)
    private val writeUuid = UUID.fromString(BanlanXProtocol.WRITE_UUID)
    private var scanning = false
    private var advertisementCount = 0
    private var lastAdvertisementAtMs = 0L
    private var lastScanError = "none"
    private var diagnosticReport = "Connect to the SP621E to generate its GATT capability report."
    private val deviceInfoUuid = UUID.fromString("0000180A-0000-1000-8000-00805F9B34FB")
    private val infoReadQueue = mutableListOf<BluetoothGattCharacteristic>()
    private var infoReadIndex = 0
    private val notificationDescriptorQueue = mutableListOf<BluetoothGattDescriptor>()
    private var notificationDescriptorIndex = 0
    private var notificationCount = 0
    private var statusPayload = ByteArray(0)
    private var statusExpectedLength = 0
    private var statusLastPacket = 0

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            try {
                advertisementCount++
                lastAdvertisementAtMs = android.os.SystemClock.elapsedRealtime()
                val device = result.device
                val record = result.scanRecord
                val address = device.address
                val advertisedName = record?.deviceName?.takeIf { it.isNotBlank() }
                val bondedName = try {
                    device.name?.takeIf { it.isNotBlank() }
                } catch (_: SecurityException) {
                    null
                }
                val manufacturerEntries = record?.manufacturerSpecificData
                val manufacturerParts = mutableListOf<String>()
                var matchesSp621e = false

                if (manufacturerEntries != null) {
                    for (i in 0 until manufacturerEntries.size()) {
                        val companyId = manufacturerEntries.keyAt(i)
                        val bytes = manufacturerEntries.valueAt(i) ?: continue
                        manufacturerParts += "%04X:%s".format(companyId, bytes.toHex())
                        // UniLED's BanlanX v2 table uses these company IDs and
                        // SP621E data prefixes 0D or 16.
                        if (companyId == SP621E_COMPANY_ID &&
                            bytes.size >= 8 &&
                            bytes[0] == 0x0D.toByte() &&
                            bytes[1] == 0x10.toByte() &&
                            bytes.toHex().endsWith(SP621E_DEVICE_SUFFIX)
                        ) {
                            matchesSp621e = true
                        }
                    }
                }

                val services = record?.serviceUuids?.map { it.uuid.toString() }.orEmpty()
                val name = advertisedName ?: bondedName ?: "Unknown BLE device"
                val entry = NearbyBleDevice(
                    device = device,
                    name = name,
                    address = address,
                    rssi = result.rssi,
                    manufacturerData = manufacturerParts.joinToString("  "),
                    advertisedServices = services,
                    isLikelyController = matchesSp621e ||
                        address.equals(SP621E_ADDRESS, true) ||
                        name.contains("SP621", true) ||
                        name.contains("DsignLaser", true) ||
                        name.contains("Banlan", true)
                )

                val previous = discovered[address]
                if (previous == null ||
                    previous.name != entry.name ||
                    previous.manufacturerData != entry.manufacturerData ||
                    previous.advertisedServices != entry.advertisedServices ||
                    kotlin.math.abs(previous.rssi - entry.rssi) >= 4
                ) {
                    discovered[address] = entry
                    publishDevices()
                }

                if (advertisementCount == 1 || advertisementCount % 10 == 0) {
                    onUpdate("Scanning BLE… $advertisementCount advertisements • ${discovered.size} devices")
                }
            } catch (e: SecurityException) {
                onUpdate("BLE scan permission error: ${e.message ?: "Nearby devices permission required"}")
            } catch (e: Exception) {
                onUpdate("Could not read BLE advertisement: ${e.message ?: "unknown error"}")
            }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            lastScanError = "Android scan error $errorCode"
            onUpdate(when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "Android says a BLE scan is already running. Stop and retry."
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Android could not register SP621E Studio as a BLE scanner."
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "This phone reports BLE scanning is unsupported."
                SCAN_FAILED_INTERNAL_ERROR -> "Android Bluetooth scanner internal error."
                SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Bluetooth scanner resources are busy. Restart Bluetooth and retry."
                else -> "BLE scan failed (Android error $errorCode)."
            })
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasPermissions()) {
            onUpdate("Nearby devices permission is missing. Allow Bluetooth Scan and Connect in App permissions.")
            return
        }
        if (adapter == null) {
            onUpdate("This phone does not expose a Bluetooth adapter.")
            return
        }
        if (!adapter.isEnabled) {
            onUpdate("Bluetooth is switched off. Turn it on, then scan again.")
            return
        }

        stopScan()
        val scanner = try {
            adapter.bluetoothLeScanner
        } catch (e: SecurityException) {
            onUpdate("Android denied access to the BLE scanner: ${e.message}")
            return
        }
        if (scanner == null) {
            onUpdate("Android returned no BLE scanner. Toggle Bluetooth off/on and retry.")
            return
        }

        discovered.clear()
        advertisementCount = 0
        lastAdvertisementAtMs = 0L
        lastScanError = "none"
        publishDevices()
        scanning = true
        onUpdate("Searching for nearby BLE devices…")

        try {
            // Keep scanning unfiltered and request foreground low-latency mode.
            // Avoid optional callback/match tuning while collecting diagnostics.
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0L)
                .build()
            // Empty filter list means scan all nearby BLE peripherals. Filtering is performed only for the SP621E badge, not discovery.
            scanner.startScan(emptyList(), settings, scanCallback)
        } catch (e: SecurityException) {
            scanning = false
            onUpdate("Bluetooth permission denied while starting scan: ${e.message}")
        } catch (e: IllegalStateException) {
            scanning = false
            onUpdate("Android BLE scanner is temporarily unavailable: ${e.message}")
        } catch (e: Exception) {
            scanning = false
            onUpdate("Could not start BLE scan: ${e.message ?: "unknown error"}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (scanning) {
            try {
                adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            } catch (_: Exception) {
                // The adapter may already have stopped the scan.
            }
        }
        scanning = false
    }


    @SuppressLint("MissingPermission")
    fun diagnosticsSnapshot(): String {
        val scanPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        val connectPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val locationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val enabled = try { adapter?.isEnabled?.toString() ?: "no adapter" } catch (e: Exception) { "unavailable (${e.javaClass.simpleName})" }
        val scannerAvailable = try { adapter?.bluetoothLeScanner != null } catch (e: Exception) { false }
        val age = if (lastAdvertisementAtMs == 0L) "never" else "${(android.os.SystemClock.elapsedRealtime() - lastAdvertisementAtMs) / 1000}s ago"
        return listOf(
            "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "Bluetooth enabled: $enabled",
            "BLE scanner available: $scannerAvailable",
            "BLUETOOTH_SCAN: $scanPermission",
            "BLUETOOTH_CONNECT: $connectPermission",
            "ACCESS_FINE_LOCATION: $locationPermission",
            "Scan active: $scanning",
            "Advertisements received: $advertisementCount",
            "Unique devices: ${discovered.size}",
            "Last advertisement: $age",
            "Last scan error: $lastScanError"
        ).joinToString(" | ")
    }

    private fun publishDevices() {
        onDevicesChanged(
            discovered.values.sortedWith(
                compareByDescending<NearbyBleDevice> { it.isLikelyController }
                    .thenByDescending { it.rssi }
            )
        )
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        if (!hasPermissions()) {
            onUpdate("Bluetooth permissions required")
            return
        }
        stopScan()
        writeQueue.clear()
        writeInProgress = false
        val label = try { device.name ?: device.address } catch (_: SecurityException) { device.address }
        onUpdate("Connecting to $label…")
        try {
            gatt?.disconnect()
            gatt?.close()
            writeCharacteristic = null
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
            if (gatt == null) onUpdate("Android could not create a GATT connection.")
        } catch (e: SecurityException) {
            onUpdate("Bluetooth connection permission denied: ${e.message}")
        } catch (e: Exception) {
            onUpdate("Could not start connection: ${e.message ?: "unknown error"}")
        }
    }

    private fun propertyNames(p: Int): String = buildList {
        if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("Read")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("Write")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("Write without response")
        if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("Notify")
        if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("Indicate")
        if (p and BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE != 0) add("Signed write")
        if (p and BluetoothGattCharacteristic.PROPERTY_BROADCAST != 0) add("Broadcast")
        if (p and BluetoothGattCharacteristic.PROPERTY_EXTENDED_PROPS != 0) add("Extended properties")
    }.ifEmpty { listOf("No exposed properties") }.joinToString(", ")

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onUpdate("GATT connection error: status $status")
                g.close()
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                onUpdate("Connected • discovering SP621E services")
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeCharacteristic = null
                writeQueue.clear()
                writeInProgress = false
                onUpdate("Disconnected from controller")
                g.close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onUpdate("GATT service discovery failed: $status")
                return
            }
            val service = g.getService(serviceUuid)
            writeCharacteristic = service?.getCharacteristic(writeUuid)
            diagnosticReport = buildString {
                appendLine("SP621E CAPABILITY & EFFECT DIAGNOSTIC")
                appendLine("Device: DsignLaser SP621E")
                appendLine("Address: ${g.device.address}")
                appendLine("GATT services found: ${g.services.size}")
                g.services.forEach { s ->
                    appendLine()
                    appendLine("SERVICE: ${s.uuid}")
                    appendLine("Type: ${if (s.type == BluetoothGattService.SERVICE_TYPE_PRIMARY) "Primary" else "Secondary"}")
                    appendLine("Characteristics: ${s.characteristics.size}")
                    s.characteristics.forEach { ch ->
                        appendLine("  CHARACTERISTIC: ${ch.uuid}")
                        appendLine("  Properties: ${propertyNames(ch.properties)}")
                        appendLine("  Permissions: 0x${ch.permissions.toString(16)}")
                        ch.descriptors.forEach { d -> appendLine("    DESCRIPTOR: ${d.uuid} (permissions 0x${d.permissions.toString(16)})") }
                    }
                }
                appendLine()
                appendLine("GATT property map lists readable, writable and notification capabilities.")
                appendLine("Effect names are not normally advertised by BLE GATT. Controller query responses will be appended if received.")
            }
            if (writeCharacteristic == null) {
                onUpdate("Connected, but command characteristic FFE1 was not found.")
                return
            }

            // Subscribe to all notify/indicate endpoints, including FFE1 and the
            // otherwise-unused FF03. Only standard CCCD subscription writes occur.
            // The suspected OTA/write-only FF02 endpoint is never written.
            notificationDescriptorQueue.clear()
            notificationDescriptorIndex = 0
            notificationCount = 0
            val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
            g.services.forEach { service ->
                service.characteristics.forEach { characteristic ->
                    val notify = characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
                    val indicate = characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
                    if (notify || indicate) {
                        val descriptor = characteristic.getDescriptor(cccdUuid)
                        if (descriptor != null) {
                            val enabled = try { g.setCharacteristicNotification(characteristic, true) } catch (_: Exception) { false }
                            diagnosticReport += "\\nNotification endpoint ${service.uuid}/${characteristic.uuid}: local-enable=$enabled"
                            notificationDescriptorQueue += descriptor
                        } else diagnosticReport += "\\nNotification endpoint ${characteristic.uuid}: CCCD missing"
                    }
                }
            }
            onDiagnosticReport(diagnosticReport)
            if (notificationDescriptorQueue.isEmpty()) startDeviceInfoReads(g)
            else writeNextNotificationDescriptor(g)
        }

        @SuppressLint("MissingPermission")
        private fun writeNextNotificationDescriptor(g: BluetoothGatt) {
            if (notificationDescriptorIndex >= notificationDescriptorQueue.size) {
                diagnosticReport += "\\nNotification subscriptions configured: $notificationDescriptorIndex"
                onDiagnosticReport(diagnosticReport)
                startDeviceInfoReads(g)
                return
            }
            val descriptor = notificationDescriptorQueue[notificationDescriptorIndex++]
            val characteristic = descriptor.characteristic
            val value = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            val accepted = try {
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(descriptor, value) == BluetoothGatt.GATT_SUCCESS
                else {
                    @Suppress("DEPRECATION")
                    descriptor.value = value
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(descriptor)
                }
            } catch (_: Exception) { false }
            if (!accepted) {
                diagnosticReport += "\\nCCCD subscription could not be queued for ${characteristic.uuid}"
                onDiagnosticReport(diagnosticReport)
                writeNextNotificationDescriptor(g)
            }
        }

        @SuppressLint("MissingPermission")
        private fun startDeviceInfoReads(g: BluetoothGatt) {
            infoReadQueue.clear()
            infoReadIndex = 0
            // Sweep every characteristic that explicitly advertises READ.
            // Never attempt a read on write-only characteristics.
            g.services.forEach { service ->
                service.characteristics.forEach { characteristic ->
                    if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 &&
                        infoReadQueue.none { it.uuid == characteristic.uuid && it.service.uuid == service.uuid }) {
                        infoReadQueue += characteristic
                    }
                }
            }
            diagnosticReport += "\\n\\nSAFE GATT READBACK SWEEP"
            diagnosticReport += "\\nReadable characteristics queued: ${infoReadQueue.size}"
            diagnosticReport += "\\nNotification/indication endpoints found: ${notificationDescriptorQueue.size}"
            diagnosticReport += "\\nWrite-only FF02 was not touched. No OTA or firmware-write commands were sent."
            if (infoReadQueue.isEmpty()) diagnosticReport += "\\nNo characteristics advertise READ; raw firmware is not exposed through standard GATT reads."
            onDiagnosticReport(diagnosticReport)
            onUpdate("SP621E connected • monitoring notifications and reading all GATT-readable characteristics")
            if (infoReadQueue.isNotEmpty()) readNextDeviceInfo(g) else send(BanlanXProtocol.queryState())
        }
        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            diagnosticReport += "\\nCCCD ${descriptor.characteristic.uuid}: " +
                if (status == BluetoothGatt.GATT_SUCCESS) "subscription enabled" else "subscription failed (GATT $status)"
            onDiagnosticReport(diagnosticReport)
            writeNextNotificationDescriptor(g)
        }
        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            handleDeviceInfoRead(g, characteristic, characteristic.value, status)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            handleDeviceInfoRead(g, characteristic, value, status)
        }

        private fun handleDeviceInfoRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && value != null) {
                val decoded = value.toString(Charsets.UTF_8).trim().ifBlank { value.toHex() }
                val label = when (characteristic.uuid.toString().lowercase()) {
                    "00002a26-0000-1000-8000-00805f9b34fb" -> "Firmware Revision"
                    "00002a27-0000-1000-8000-00805f9b34fb" -> "Hardware Revision"
                    "00002a24-0000-1000-8000-00805f9b34fb" -> "Model Number"
                    "00002a29-0000-1000-8000-00805f9b34fb" -> "Manufacturer"
                    "00002a25-0000-1000-8000-00805f9b34fb" -> "Serial Number"
                    "00002a28-0000-1000-8000-00805f9b34fb" -> "Software Revision"
                    BanlanXProtocol.WRITE_UUID -> "Vendor FFE1 readable value"
                    else -> characteristic.uuid.toString()
                }
                diagnosticReport += "\n" + label + " (" + characteristic.uuid + "): " + decoded
            } else {
                diagnosticReport += "\nRead failed for " + characteristic.uuid + ": GATT status " + status
            }
            onDiagnosticReport(diagnosticReport)
            readNextDeviceInfo(g)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            handleControllerNotification(characteristic, characteristic.value)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            handleControllerNotification(characteristic, value)
        }

        private fun handleControllerNotification(characteristic: BluetoothGattCharacteristic, value: ByteArray?) {
            if (value != null) {
                notificationCount++
                val hex = value.toHex()
                val ascii = value.map { b ->
                    val c = b.toInt() and 0xFF
                    if (c in 32..126) c.toChar() else '.'
                }.joinToString("")
                diagnosticReport += "\\nNOTIFY #$notificationCount [${characteristic.uuid}] len=${value.size} HEX=$hex ASCII=$ascii"
                // Keep the BanlanX status decoder; retain other vendor packets raw.
                consumeBanlanXStatus(value)
                onDiagnosticReport(diagnosticReport)
            }
        }
        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            writeInProgress = false
            if (writeQueue.isNotEmpty()) writeQueue.removeAt(0)
            if (status != BluetoothGatt.GATT_SUCCESS) onUpdate("BLE write failed: $status")
            writeNext()
        }
    }

    private fun consumeBanlanXStatus(packet: ByteArray) {
        if (packet.size < 5 || packet[0] != 0x53.toByte() || packet[1] != 0x43.toByte()) return
        val packetNumber = packet[2].toInt() and 0xFF
        val messageLength = packet[3].toInt() and 0xFF
        val payloadLength = packet[4].toInt() and 0xFF
        val payload = packet.copyOfRange(5, packet.size).take(payloadLength).toByteArray()
        if (packetNumber == 1) {
            statusPayload = payload
            statusExpectedLength = messageLength
            statusLastPacket = 1
        } else if (packetNumber == statusLastPacket + 1 && statusExpectedLength > 0) {
            statusPayload += payload
            statusLastPacket = packetNumber
        } else {
            statusPayload = ByteArray(0)
            statusExpectedLength = 0
            statusLastPacket = 0
            return
        }
        if (statusExpectedLength > 0 && statusPayload.size >= statusExpectedLength) {
            val data = statusPayload.copyOf(statusExpectedLength)
            statusPayload = ByteArray(0)
            statusExpectedLength = 0
            statusLastPacket = 0
            if (data.size >= 12) {
                fun u(i: Int) = data[i].toInt() and 0xFF
                val mode = when (u(1)) { 0 -> "Single effect"; 1 -> "Auto dynamic"; 2 -> "Auto music"; else -> "Unknown(${u(1)})" }
                val effect = u(2)
                val input = when (u(10)) { 0 -> "Input 0"; 1 -> "Player"; 2 -> "External mic"; else -> "Unknown(${u(10)})" }
                onControllerState(Sp621eLiveState(
                    power = u(0) != 0, mode = u(1), effectId = effect, chipOrder = u(3),
                    brightness = u(4), speed = u(5), length = u(6),
                    red = u(7), green = u(8), blue = u(9),
                    audioInput = u(10), sensitivity = u(11)
                ))
                diagnosticReport += "\n\nDECODED BANLANX V2 STATUS"
                diagnosticReport += "\nPower=${u(0) != 0}, mode=$mode, effect=0x${effect.toString(16).uppercase()}"
                diagnosticReport += "\nChip order index=${u(3)}, brightness=${u(4)}, speed=${u(5)}, length=${u(6)}"
                diagnosticReport += "\nRGB=${u(7)},${u(8)},${u(9)}, audio=$input, sensitivity=${u(11)}"
                if (data.size > 12) {
                    val signatureEnd = minOf(22, data.size)
                    if (signatureEnd > 12) {
                        val signature = data.copyOfRange(12, signatureEnd)
                        diagnosticReport += "\nVendor signature bytes (not confirmed firmware version): ${signature.toHex()}"
                    }
                }
                if (data.size > 22) diagnosticReport += "\nTimer slots reported by controller: ${u(22)}"
                diagnosticReport += "\nStatus payload length=${data.size}; raw=${data.toHex()}"
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readNextDeviceInfo(connection: BluetoothGatt) {
        if (infoReadIndex >= infoReadQueue.size) {
            onUpdate("Device information read • querying SP621E live status")
            send(BanlanXProtocol.queryState())
            return
        }
        val characteristic = infoReadQueue[infoReadIndex++]
        val accepted = try { connection.readCharacteristic(characteristic) } catch (_: Exception) { false }
        if (!accepted) {
            diagnosticReport += "\nRead could not be queued for " + characteristic.uuid
            onDiagnosticReport(diagnosticReport)
            readNextDeviceInfo(connection)
        }
    }

    @SuppressLint("MissingPermission")
    fun send(bytes: ByteArray) {
        if (gatt == null || writeCharacteristic == null) {
            onUpdate("Connect to an SP621E controller first")
            return
        }
        writeQueue.add(bytes.copyOf())
        writeNext()
    }

    @SuppressLint("MissingPermission")
    private fun writeNext() {
        if (writeInProgress || writeQueue.isEmpty()) return
        val connection = gatt ?: return
        val characteristic = writeCharacteristic ?: return
        val bytes = writeQueue.first()
        writeInProgress = true
        val accepted = try {
            if (Build.VERSION.SDK_INT >= 33) {
                connection.writeCharacteristic(characteristic, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = bytes
                @Suppress("DEPRECATION")
                connection.writeCharacteristic(characteristic)
            }
        } catch (_: Exception) { false }
        if (!accepted) {
            writeInProgress = false
            if (writeQueue.isNotEmpty()) writeQueue.removeAt(0)
            onUpdate("BLE write could not be queued; continuing with next command")
            writeNext()
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
        writeCharacteristic = null
        writeQueue.clear()
        writeInProgress = false
        onUpdate("Disconnected")
    }

    private fun hasPermissions(): Boolean {
        val required = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return required.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    private companion object {
        const val SP621E_COMPANY_ID = 0x5053
        const val SP621E_DEVICE_SUFFIX = "714BDF"
        const val SP621E_ADDRESS = "63:11:AA:71:4B:DF"
    }
}
