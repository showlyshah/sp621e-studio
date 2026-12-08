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

data class NearbyBleDevice(val device: BluetoothDevice, val name: String, val address: String, val rssi: Int) {
    val isLikelyController: Boolean get() = name.contains("SP621", true) || name.contains("Banlan", true)
}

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

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                ?: device.name?.takeIf { it.isNotBlank() } ?: "Unnamed BLE device"
            val entry = NearbyBleDevice(device, name, device.address, result.rssi)
            val old = discovered[entry.address]
            if (old == null || old.name == "Unnamed BLE device" || old.rssi != entry.rssi) {
                discovered[entry.address] = entry
                publishDevices()
            }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            onUpdate(when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "A Bluetooth scan is already running"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Android could not register the BLE scanner"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE scanning is not supported"
                SCAN_FAILED_INTERNAL_ERROR -> "Android Bluetooth scanner error"
                SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Bluetooth scanner is out of resources"
                else -> "BLE scan failed (code $errorCode)"
            })
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasPermissions()) { onUpdate("Bluetooth permissions required"); return }
        if (adapter == null) { onUpdate("This device does not have Bluetooth"); return }
        if (!adapter.isEnabled) { onUpdate("Turn on Bluetooth, then tap Scan"); return }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) { onUpdate("BLE scanner unavailable. Check Bluetooth."); return }
        discovered.clear()
        publishDevices()
        scanning = true
        onUpdate("Scanning for nearby Bluetooth LE devices…")
        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0L)
                .build()
            // Deliberately scan without name/service filters: some compatible controllers
            // advertise without exposing SP621E or Banlan in their device name.
            scanner.startScan(null, settings, scanCallback)
        } catch (e: SecurityException) {
            scanning = false
            onUpdate("Bluetooth permission denied: ${e.message ?: "permission required"}")
        } catch (e: IllegalStateException) {
            scanning = false
            onUpdate("Bluetooth scanner is temporarily unavailable")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (scanning) try { adapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) { }
        scanning = false
    }

    private fun publishDevices() {
        onDevicesChanged(discovered.values.sortedWith(
            compareByDescending<NearbyBleDevice> { it.isLikelyController }.thenByDescending { it.rssi }
        ))
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        if (!hasPermissions()) { onUpdate("Bluetooth permissions required"); return }
        stopScan()
        onUpdate("Connecting to ${device.name ?: device.address}…")
        try {
            gatt?.close()
            writeCharacteristic = null
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            onUpdate("Bluetooth connection permission denied")
        } catch (e: Exception) {
            onUpdate("Could not start connection: ${e.message ?: "unknown error"}")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onUpdate("Connection error: $status")
                g.close()
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                onUpdate("Connected • discovering controller services")
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeCharacteristic = null
                onUpdate("Disconnected")
                g.close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) { onUpdate("Service discovery failed: $status"); return }
            writeCharacteristic = g.getService(serviceUuid)?.getCharacteristic(writeUuid)
            if (writeCharacteristic != null) {
                onUpdate("SP621E connected • ready")
                send(BanlanXProtocol.queryState())
            } else onUpdate("Connected, but SP621E service FFE0 / FFE1 was not found")
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) onUpdate("BLE write failed: $status")
        }
    }

    @SuppressLint("MissingPermission")
    fun send(bytes: ByteArray) {
        val connection = gatt
        val characteristic = writeCharacteristic
        if (connection == null || characteristic == null) { onUpdate("Connect to an SP621E controller first"); return }
        if (Build.VERSION.SDK_INT >= 33) {
            val result = connection.writeCharacteristic(characteristic, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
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
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        writeCharacteristic = null
        onUpdate("Disconnected")
    }

    private fun hasPermissions(): Boolean {
        val required = if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        return required.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
}