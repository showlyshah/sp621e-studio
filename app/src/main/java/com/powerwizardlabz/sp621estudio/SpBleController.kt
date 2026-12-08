package com.powerwizardlabz.sp621estudio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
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
    private val onDevicesChanged: (List<NearbyBleDevice>) -> Unit
) {
    private val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private val discovered = linkedMapOf<String, NearbyBleDevice>()
    private val serviceUuid = UUID.fromString(BanlanXProtocol.SERVICE_UUID)
    private val writeUuid = UUID.fromString(BanlanXProtocol.WRITE_UUID)
    private var scanning = false
    private var advertisementCount = 0
    private var lastAdvertisementAtMs = 0L
    private var lastScanError = "none"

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
                        if (companyId in BANLANX_COMPANY_IDS &&
                            bytes.isNotEmpty() && (bytes[0].toInt() and 0xFF) in SP621E_PREFIXES
                        ) {
                            matchesSp621e = true
                        }
                    }
                }

                val services = record?.serviceUuids?.map { it.uuid.toString() }.orEmpty()
                val name = advertisedName ?: bondedName
                    ?: if (matchesSp621e) "SP621E controller" else "Unnamed BLE device"
                val entry = NearbyBleDevice(
                    device = device,
                    name = name,
                    address = address,
                    rssi = result.rssi,
                    manufacturerData = manufacturerParts.joinToString("  "),
                    advertisedServices = services,
                    isLikelyController = matchesSp621e ||
                        name.contains("SP621", true) ||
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
        onUpdate("Starting active low-latency BLE scan (all devices, no filters)…")

        try {
            // Keep scanning unfiltered and request foreground low-latency mode.
            // Avoid optional callback/match tuning while collecting diagnostics.
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0L)
                .build()
            scanner.startScan(null, settings, scanCallback)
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
            if (writeCharacteristic != null) {
                onUpdate("SP621E service found • connected")
                send(BanlanXProtocol.queryState())
            } else {
                val found = g.services?.joinToString { it.uuid.toString() }.orEmpty()
                onUpdate("Connected, but FFE0/FFE1 was not found. Services: ${found.ifBlank { "none" }}")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) onUpdate("BLE write failed: $status")
        }
    }

    @SuppressLint("MissingPermission")
    fun send(bytes: ByteArray) {
        val connection = gatt
        val characteristic = writeCharacteristic
        if (connection == null || characteristic == null) {
            onUpdate("Connect to an SP621E controller first")
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val result = connection.writeCharacteristic(
                characteristic,
                bytes,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (result != BluetoothGatt.GATT_SUCCESS) onUpdate("Write queue error: $result")
        } else {
            @Suppress("DEPRECATION")
            characteristic.value = bytes
            @Suppress("DEPRECATION")
            val ok = connection.writeCharacteristic(characteristic)
            if (!ok) onUpdate("Write could not be queued")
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
        val BANLANX_COMPANY_IDS = setOf(20563, 5053)
        val SP621E_PREFIXES = setOf(0x0D, 0x16)
    }
}
