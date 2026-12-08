package com.powerwizardlabz.sp621estudio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.UUID

class SpBleController(private val context: Context, private val onUpdate: (String) -> Unit) {
    private val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private val serviceUuid = UUID.fromString(BanlanXProtocol.SERVICE_UUID)
    private val writeUuid = UUID.fromString(BanlanXProtocol.WRITE_UUID)

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.device.name ?: result.scanRecord?.deviceName ?: ""
            if (name.contains("SP621", true) || name.contains("Banlan", true)) {
                stopScan()
                onUpdate("Found SP621E • " + result.device.address)
                connect(result.device)
            }
        }
        override fun onScanFailed(errorCode: Int) { onUpdate("BLE scan failed: " + errorCode) }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasPermissions()) { onUpdate("Bluetooth permissions required"); return }
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) { onUpdate("Bluetooth is unavailable or switched off"); return }
        onUpdate("Scanning for SP621E…")
        scanner.startScan(scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice) {
        onUpdate("Connecting…")
        gatt?.close()
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onUpdate("Connection error: " + status)
                g.close()
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                onUpdate("Connected • discovering services")
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeCharacteristic = null
                onUpdate("Disconnected")
                g.close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            writeCharacteristic = g.getService(serviceUuid)?.getCharacteristic(writeUuid)
            if (status == BluetoothGatt.GATT_SUCCESS && writeCharacteristic != null) {
                onUpdate("SP621E connected • ready")
                send(BanlanXProtocol.queryState())
            } else onUpdate("SP621E write service not found")
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) onUpdate("BLE write failed: " + status)
        }
    }

    @SuppressLint("MissingPermission")
    fun send(bytes: ByteArray) {
        val connection = gatt
        val characteristic = writeCharacteristic
        if (connection == null || characteristic == null) { onUpdate("Connect to SP621E first"); return }
        if (Build.VERSION.SDK_INT >= 33) {
            val result = connection.writeCharacteristic(characteristic, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            if (result != BluetoothGatt.GATT_SUCCESS) onUpdate("Write queue error: " + result)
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
