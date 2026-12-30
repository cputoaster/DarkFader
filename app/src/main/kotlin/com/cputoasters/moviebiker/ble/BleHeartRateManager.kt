package com.cputoasters.moviebiker.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import com.cputoasters.moviebiker.model.ConnectionState
import com.cputoasters.moviebiker.model.ScannedSensor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BleHeartRateManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _liveBpm = MutableStateFlow<Int?>(null)
    val liveBpm: StateFlow<Int?> = _liveBpm.asStateFlow()

    private val _sensorContactDetected = MutableStateFlow<Boolean?>(null)
    val sensorContactDetected: StateFlow<Boolean?> = _sensorContactDetected.asStateFlow()

    private val _scannedSensors = MutableStateFlow<List<ScannedSensor>>(emptyList())
    val scannedSensors: StateFlow<List<ScannedSensor>> = _scannedSensors.asStateFlow()

    private val discoveredDevices = ConcurrentHashMap<String, ScannedSensor>()

    private val stateLock = Any()
    private var activeGatt: BluetoothGatt? = null
    private var activeScanner: BluetoothLeScanner? = null
    private var isScanning = false
    private var scanTimeoutJob: Job? = null
    private var reconnectJob: Job? = null

    private var desiredAddress: String? = null
    private var desiredName: String = "Heart Rate Sensor"
    private var userInitiatedDisconnect = false
    private var reconnectAttempt = 0
    private var batteryReadPending = false

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!hasScanPermission()) return
            val device = result.device ?: return
            val address = device.address ?: return
            val rawName = result.scanRecord?.deviceName ?: safeDeviceName(device)
            val displayName = rawName?.takeIf { it.isNotBlank() } ?: "BLE Device"
            val serviceUuids = result.scanRecord?.serviceUuids.orEmpty()
            val advertisesHr = serviceUuids.any { it.uuid == HEART_RATE_SERVICE_UUID }
            val lowerName = displayName.lowercase()
            val isKnownHrBrand = KNOWN_HR_BRAND_KEYWORDS.any { lowerName.contains(it) }

            discoveredDevices[address] = ScannedSensor(
                name = displayName,
                address = address,
                rssi = result.rssi,
                isKnownHrBrand = isKnownHrBrand,
                advertisesHeartRate = advertisesHr,
            )
            publishSortedSensors()
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "BLE scan failed with code $errorCode")
            synchronized(stateLock) {
                isScanning = false
                scanTimeoutJob?.cancel()
                scanTimeoutJob = null
            }
            _connectionState.value = ConnectionState.Error(
                "Bluetooth scan failed (error $errorCode). Ensure Bluetooth is enabled and try again."
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device?.address ?: desiredAddress.orEmpty()
            val name = safeDeviceName(gatt.device)?.takeIf { it.isNotBlank() } ?: desiredName

            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.w(TAG, "GATT disconnected with status=$status for $address")
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    synchronized(stateLock) {
                        if (activeGatt != gatt) {
                            safeCloseGatt(gatt)
                            return
                        }
                        reconnectAttempt = 0
                        reconnectJob?.cancel()
                        reconnectJob = null
                    }
                    if (!hasConnectPermission()) {
                        _connectionState.value = ConnectionState.Error("Missing Bluetooth Connect permission.")
                        disconnect()
                        return
                    }
                    val started = gatt.discoverServices()
                    if (!started) {
                        _connectionState.value = ConnectionState.Error("Could not discover services on $name.")
                        scheduleReconnectOrDisconnect(gatt, address, name)
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    _liveBpm.value = null
                    _sensorContactDetected.value = null
                    scheduleReconnectOrDisconnect(gatt, address, name)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val address = gatt.device?.address ?: desiredAddress.orEmpty()
            val name = safeDeviceName(gatt.device)?.takeIf { it.isNotBlank() } ?: desiredName

            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = ConnectionState.Error("Service discovery failed on $name (status $status).")
                scheduleReconnectOrDisconnect(gatt, address, name)
                return
            }

            if (!hasConnectPermission()) {
                _connectionState.value = ConnectionState.Error("Missing Bluetooth Connect permission.")
                return
            }

            val hrService = gatt.getService(HEART_RATE_SERVICE_UUID)
            val hrChar = hrService?.getCharacteristic(HEART_RATE_MEASUREMENT_UUID)
            if (hrService == null || hrChar == null) {
                _connectionState.value = ConnectionState.Error(
                    "$name does not expose the standard Bluetooth Heart Rate Service (0x180D). Ensure your sensor is broadcasting live heart rate."
                )
                userInitiatedDisconnect = true
                closeCurrentGatt()
                return
            }

            val notified = gatt.setCharacteristicNotification(hrChar, true)
            if (!notified) {
                _connectionState.value = ConnectionState.Error("Failed to enable HR notifications on $name.")
                scheduleReconnectOrDisconnect(gatt, address, name)
                return
            }

            val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                ?.getCharacteristic(BATTERY_LEVEL_UUID)
            synchronized(stateLock) {
                batteryReadPending = batteryChar != null
            }

            val cccd = hrChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                val writeOk = writeCccdEnableNotifications(gatt, cccd)
                if (!writeOk) {
                    Log.w(TAG, "Failed to write CCCD descriptor on $name")
                    synchronized(stateLock) { batteryReadPending = false }
                    _connectionState.value = ConnectionState.Error("Could not subscribe to heart rate notifications on $name.")
                    scheduleReconnectOrDisconnect(gatt, address, name)
                    return
                }
            } else if (batteryChar != null) {
                synchronized(stateLock) { batteryReadPending = false }
                gatt.readCharacteristic(batteryChar)
            }

            _connectionState.value = ConnectionState.Connected(
                name = name,
                address = address,
                batteryPercent = null,
            )
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (descriptor.uuid != CCCD_UUID) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "CCCD write failed with status=$status")
                synchronized(stateLock) { batteryReadPending = false }
                return
            }

            val shouldReadBattery = synchronized(stateLock) {
                val pending = batteryReadPending
                batteryReadPending = false
                pending
            }
            if (shouldReadBattery && hasConnectPermission()) {
                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == HEART_RATE_MEASUREMENT_UUID) {
                handleHeartRatePacket(value)
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                characteristic.uuid == HEART_RATE_MEASUREMENT_UUID
            ) {
                characteristic.value?.let { handleHeartRatePacket(it) }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_UUID) {
                handleBatteryLevel(value)
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                status == BluetoothGatt.GATT_SUCCESS &&
                characteristic.uuid == BATTERY_LEVEL_UUID
            ) {
                characteristic.value?.let { handleBatteryLevel(it) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasScanPermission()) {
            _connectionState.value = ConnectionState.Error("Bluetooth scan permission is required.")
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Bluetooth is turned off. Enable Bluetooth and try again.")
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = ConnectionState.Error("BLE scanner is unavailable on this device.")
            return
        }

        stopScanInternal(updateState = false)
        discoveredDevices.clear()
        _scannedSensors.value = emptyList()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            synchronized(stateLock) {
                activeScanner = scanner
                isScanning = true
            }
            if (_connectionState.value !is ConnectionState.Connected &&
                _connectionState.value !is ConnectionState.Connecting
            ) {
                _connectionState.value = ConnectionState.Scanning
            }
            scanner.startScan(null, settings, scanCallback)
            scanTimeoutJob?.cancel()
            scanTimeoutJob = scope.launch {
                delay(SCAN_TIMEOUT_MS)
                stopScan()
            }
        } catch (e: SecurityException) {
            synchronized(stateLock) { isScanning = false }
            _connectionState.value = ConnectionState.Error("Bluetooth permission denied: ${e.message}")
        } catch (e: IllegalStateException) {
            synchronized(stateLock) { isScanning = false }
            _connectionState.value = ConnectionState.Error("Could not start BLE scan: ${e.message}")
        }
    }

    fun stopScan() {
        stopScanInternal(updateState = true)
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal(updateState: Boolean) {
        val scannerToStop: BluetoothLeScanner?
        val wasScanning: Boolean
        synchronized(stateLock) {
            scanTimeoutJob?.cancel()
            scanTimeoutJob = null
            wasScanning = isScanning
            isScanning = false
            scannerToStop = activeScanner
            activeScanner = null
        }
        if (wasScanning && scannerToStop != null && hasScanPermission()) {
            try {
                scannerToStop.stopScan(scanCallback)
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping BLE scan", e)
            }
        }
        if (updateState && _connectionState.value is ConnectionState.Scanning) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayName: String) {
        stopScanInternal(updateState = false)

        if (!hasConnectPermission()) {
            _connectionState.value = ConnectionState.Error("Bluetooth Connect permission is required.")
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Bluetooth is turned off. Enable Bluetooth and try again.")
            return
        }

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            _connectionState.value = ConnectionState.Error("Invalid sensor address: $address")
            return
        }

        synchronized(stateLock) {
            reconnectJob?.cancel()
            reconnectJob = null
            userInitiatedDisconnect = false
            desiredAddress = address
            desiredName = displayName
            reconnectAttempt = 0
            batteryReadPending = false
        }

        _liveBpm.value = null
        _sensorContactDetected.value = null
        _connectionState.value = ConnectionState.Connecting(displayName, address)

        initiateGattConnection(device, displayName, address)
    }

    @SuppressLint("MissingPermission")
    private fun initiateGattConnection(
        device: BluetoothDevice,
        displayName: String,
        address: String,
    ) {
        closeCurrentGatt()
        try {
            val gatt = device.connectGatt(
                appContext,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE,
            )
            if (gatt == null) {
                _connectionState.value = ConnectionState.Error("Failed to connect to $displayName.")
                return
            }
            synchronized(stateLock) {
                activeGatt = gatt
            }
        } catch (e: SecurityException) {
            _connectionState.value = ConnectionState.Error("Bluetooth permission denied: ${e.message}")
        } catch (e: Exception) {
            _connectionState.value = ConnectionState.Error("Connection error for $address: ${e.message}")
        }
    }

    fun disconnect() {
        stopScanInternal(updateState = false)
        synchronized(stateLock) {
            userInitiatedDisconnect = true
            desiredAddress = null
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectAttempt = 0
            batteryReadPending = false
        }
        closeCurrentGatt()
        _liveBpm.value = null
        _sensorContactDetected.value = null
        _connectionState.value = ConnectionState.Disconnected
    }

    @SuppressLint("MissingPermission")
    private fun closeCurrentGatt() {
        val gattToClose = synchronized(stateLock) {
            val current = activeGatt
            activeGatt = null
            current
        }
        if (gattToClose != null) {
            safeCloseGatt(gattToClose)
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeCloseGatt(gatt: BluetoothGatt) {
        try {
            if (hasConnectPermission()) {
                gatt.disconnect()
            }
        } catch (_: Exception) {
        }
        try {
            gatt.close()
        } catch (_: Exception) {
        }
    }

    private fun scheduleReconnectOrDisconnect(
        disconnectedGatt: BluetoothGatt,
        address: String,
        name: String,
    ) {
        val shouldReconnect: Boolean
        val targetAddress: String?
        val delayMs: Long
        synchronized(stateLock) {
            if (activeGatt == disconnectedGatt) {
                activeGatt = null
            }
            batteryReadPending = false
            shouldReconnect = !userInitiatedDisconnect && desiredAddress != null
            targetAddress = desiredAddress
            if (shouldReconnect) {
                reconnectAttempt += 1
                delayMs = (reconnectAttempt * 2_000L).coerceAtMost(MAX_RECONNECT_DELAY_MS)
            } else {
                delayMs = 0L
            }
        }
        safeCloseGatt(disconnectedGatt)

        if (!shouldReconnect || targetAddress == null) {
            if (_connectionState.value !is ConnectionState.Error) {
                _connectionState.value = ConnectionState.Disconnected
            }
            return
        }

        _connectionState.value = ConnectionState.Connecting(name, targetAddress)
        synchronized(stateLock) {
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(delayMs)
                val stillWanted = synchronized(stateLock) {
                    !userInitiatedDisconnect && desiredAddress == targetAddress
                }
                if (!stillWanted) return@launch
                if (!hasConnectPermission()) {
                    _connectionState.value = ConnectionState.Error("Bluetooth Connect permission revoked.")
                    return@launch
                }
                val adapter = bluetoothAdapter
                if (adapter == null || !adapter.isEnabled) {
                    _connectionState.value = ConnectionState.Error("Bluetooth is turned off.")
                    return@launch
                }
                val device = try {
                    adapter.getRemoteDevice(targetAddress)
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (device != null) {
                    initiateGattConnection(device, name, targetAddress)
                }
            }
        }
    }

    private fun handleHeartRatePacket(bytes: ByteArray) {
        val parsed = HeartRatePacketParser.parse(bytes) ?: return
        _liveBpm.value = parsed.bpm
        _sensorContactDetected.value = if (parsed.sensorContactSupported) {
            parsed.sensorContactDetected
        } else {
            null
        }
    }

    private fun handleBatteryLevel(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val level = (bytes[0].toInt() and 0xFF).coerceIn(0, 100)
        val current = _connectionState.value
        if (current is ConnectionState.Connected) {
            _connectionState.value = current.copy(batteryPercent = level)
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeCccdEnableNotifications(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(
                descriptor,
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE,
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt.writeDescriptor(descriptor)
        }
    }

    private fun publishSortedSensors() {
        val sorted = discoveredDevices.values.sortedWith(
            compareByDescending<ScannedSensor> { it.advertisesHeartRate }
                .thenByDescending { it.isKnownHrBrand }
                .thenByDescending { it.rssi }
        )
        _scannedSensors.value = sorted
    }

    private fun hasScanPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_SCAN,
        ) == PackageManager.PERMISSION_GRANTED

    private fun hasConnectPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice?): String? {
        if (device == null || !hasConnectPermission()) return null
        return try {
            device.name
        } catch (_: SecurityException) {
            null
        }
    }

    companion object {
        private const val TAG = "BleHeartRateManager"
        private const val SCAN_TIMEOUT_MS = 15_000L
        private const val MAX_RECONNECT_DELAY_MS = 10_000L

        val HEART_RATE_SERVICE_UUID: UUID =
            ParcelUuid.fromString("0000180d-0000-1000-8000-00805f9b34fb").uuid
        val HEART_RATE_MEASUREMENT_UUID: UUID =
            UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val BATTERY_SERVICE_UUID: UUID =
            UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_UUID: UUID =
            UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        private val KNOWN_HR_BRAND_KEYWORDS = listOf(
            "polar", "wahoo", "tickr", "garmin", "hrm",
            "coospo", "scosche", "magene", "coros", "suunto",
            "whoop", "sense", "h10", "oh1", "h9",
        )
    }
}
