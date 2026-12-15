package com.renoko.app.data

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
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val BLE_TAG = "BleWatchManager"
private const val BLE_SCAN_TIMEOUT_MS = 12_000L

enum class BleWatchConnectionStatus {
    IDLE,
    CONNECTING,
    CONNECTED_LIVE_HR,
    CONNECTED_COMPANION_ONLY,
    ERROR
}

data class DiscoveredBleWatch(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBonded: Boolean = false,
    val advertisesHeartRate: Boolean = false
)

data class BleWatchUiState(
    val bleSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val discoveredWatches: List<DiscoveredBleWatch> = emptyList(),
    val connectionStatus: BleWatchConnectionStatus = BleWatchConnectionStatus.IDLE,
    val connectedWatchName: String? = null,
    val connectedWatchAddress: String? = null,
    val liveHeartRateBpm: Int? = null,
    val batteryPercent: Int? = null,
    val lastReadingAtMs: Long? = null,
    val isSavingReading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Direct Bluetooth Low Energy (BLE) smartwatch manager for Renoko.
 *
 * - Scans nearby BLE devices (bounded 12-second window) and lists bonded Bluetooth wearables.
 * - Connects via standard Bluetooth SIG GATT profiles:
 *   - Heart Rate Service (0x180D) -> Heart Rate Measurement (0x2A37)
 *   - Battery Service (0x180F) -> Battery Level (0x2A19)
 * - Gracefully detects proprietary-only budget watches (common on some Aolon models) that do not
 *   expose the open Heart Rate GATT service and guides the user straight to Health Connect sync.
 */
class BleWatchManager(context: Context) {

    companion object {
        val HEART_RATE_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        fun requiredBluetoothPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

        fun hasBluetoothPermissions(context: Context): Boolean {
            return requiredBluetoothPermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }

        fun openBluetoothSettings(context: Context) {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        /**
         * Decodes Bluetooth SIG Heart Rate Measurement characteristic (0x2A37).
         * Bit 0 of flags byte: 0 = UINT8 BPM at byte[1], 1 = UINT16 little-endian BPM at bytes[1..2].
         */
        fun parseHeartRateMeasurement(bytes: ByteArray?): Int? {
            if (bytes == null || bytes.size < 2) return null
            val flags = bytes[0].toInt() and 0xFF
            val is16Bit = (flags and 0x01) != 0
            val bpm = if (is16Bit) {
                if (bytes.size < 3) return null
                (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
            } else {
                bytes[1].toInt() and 0xFF
            }
            return bpm.takeIf { it in 25..260 }
        }

        fun parseBatteryLevel(bytes: ByteArray?): Int? {
            if (bytes == null || bytes.isEmpty()) return null
            val pct = bytes[0].toInt() and 0xFF
            return pct.takeIf { it in 0..100 }
        }

        internal fun looksLikeSmartwatchName(name: String): Boolean {
            val lower = name.lowercase()
            return listOf(
                "aolon", "curve", "tetra", "navi", "gtr", "watch", "band", "fit",
                "pulse", "heart", "polar", "garmin", "miband", "amazfit", "galaxy",
                "huawei", "honor", "haylou", "colmi", "kieslect", "zeblaze", "redmi",
                "xiaomi", "ora", "hrm", "spo2", "cuff", "omron", "bp"
            ).any { it in lower }
        }
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(BleWatchUiState())
    val state: StateFlow<BleWatchUiState> = _state.asStateFlow()

    private val discoveredByAddress = LinkedHashMap<String, DiscoveredBleWatch>()
    private var activeGatt: BluetoothGatt? = null
    private var activeScanCallback: ScanCallback? = null
    private var scanTimeoutJob: Job? = null
    private var pendingBatteryChar: BluetoothGattCharacteristic? = null

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun refreshAvailability() {
        val bleSupported = runCatching {
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        }.getOrDefault(false)
        val adapter = bluetoothAdapter()
        val enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        _state.update {
            it.copy(
                bleSupported = bleSupported,
                bluetoothEnabled = enabled
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        refreshAvailability()
        val current = _state.value
        if (!current.bleSupported) {
            _state.update {
                it.copy(errorMessage = "This device does not support Bluetooth Low Energy scanning.")
            }
            return
        }
        if (!hasBluetoothPermissions(appContext)) {
            _state.update {
                it.copy(errorMessage = "Allow Nearby devices permission to scan for your smartwatch.")
            }
            return
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    bluetoothEnabled = false,
                    errorMessage = "Bluetooth is turned off. Turn on Bluetooth to scan for your smartwatch."
                )
            }
            return
        }

        stopScan()
        discoveredByAddress.clear()

        // Immediately include already-paired watches so Aolon watches paired in Android Bluetooth show up right away.
        runCatching {
            adapter.bondedDevices?.forEach { device ->
                val name = device.name?.trim().orEmpty()
                val address = device.address ?: return@forEach
                if (name.isNotEmpty()) {
                    discoveredByAddress[address] = DiscoveredBleWatch(
                        name = name,
                        address = address,
                        rssi = null,
                        isBonded = true,
                        advertisesHeartRate = false
                    )
                }
            }
        }
        publishDiscoveredList()

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update {
                it.copy(
                    isScanning = false,
                    statusMessage = if (discoveredByAddress.isEmpty()) {
                        "No paired watches found. Pair your watch in Bluetooth settings or try again."
                    } else {
                        "Showing paired Bluetooth devices."
                    }
                )
            }
            return
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                recordScanResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { recordScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(BLE_TAG, "BLE scan failed with code $errorCode")
                _state.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = "Bluetooth scan could not start (code $errorCode). Make sure Bluetooth is on and try again."
                    )
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        activeScanCallback = callback
        _state.update {
            it.copy(
                isScanning = true,
                errorMessage = null,
                statusMessage = "Scanning for nearby smartwatches..."
            )
        }

        runCatching {
            scanner.startScan(null, settings, callback)
        }.onFailure { err ->
            Log.w(BLE_TAG, "startScan threw: ${err.message}")
            activeScanCallback = null
            _state.update {
                it.copy(
                    isScanning = false,
                    errorMessage = "Could not start Bluetooth scan. Check Nearby devices permission."
                )
            }
            return
        }

        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(BLE_SCAN_TIMEOUT_MS)
            stopScan()
            _state.update { st ->
                st.copy(
                    statusMessage = if (st.discoveredWatches.isEmpty()) {
                        "No smartwatches found nearby. Keep your watch screen awake and try again."
                    } else {
                        "Tap your smartwatch below to connect."
                    }
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        val cb = activeScanCallback
        activeScanCallback = null
        if (cb != null && hasBluetoothPermissions(appContext)) {
            runCatching { bluetoothAdapter()?.bluetoothLeScanner?.stopScan(cb) }
        }
        _state.update { it.copy(isScanning = false) }
    }

    @SuppressLint("MissingPermission")
    private fun recordScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val rawName = result.scanRecord?.deviceName?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: runCatching { device.name?.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: return

        val advertisesHr = result.scanRecord?.serviceUuids
            ?.any { it.uuid == HEART_RATE_SERVICE_UUID } == true

        val existing = discoveredByAddress[address]
        discoveredByAddress[address] = DiscoveredBleWatch(
            name = rawName,
            address = address,
            rssi = result.rssi,
            isBonded = existing?.isBonded == true ||
                runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            advertisesHeartRate = advertisesHr || existing?.advertisesHeartRate == true
        )
        publishDiscoveredList()
    }

    private fun publishDiscoveredList() {
        val sorted = discoveredByAddress.values.sortedWith(
            compareByDescending<DiscoveredBleWatch> { it.advertisesHeartRate }
                .thenByDescending { looksLikeSmartwatchName(it.name) }
                .thenByDescending { it.isBonded }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE }
        )
        _state.update { it.copy(discoveredWatches = sorted) }
    }

    @SuppressLint("MissingPermission")
    fun connect(watch: DiscoveredBleWatch) {
        if (!hasBluetoothPermissions(appContext)) {
            _state.update {
                it.copy(errorMessage = "Allow Nearby devices permission before connecting.")
            }
            return
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    bluetoothEnabled = false,
                    errorMessage = "Turn on Bluetooth before connecting to ${watch.name}."
                )
            }
            return
        }

        stopScan()
        closeGattInternal()

        val remoteDevice = runCatching { adapter.getRemoteDevice(watch.address) }.getOrNull()
        if (remoteDevice == null) {
            _state.update {
                it.copy(
                    connectionStatus = BleWatchConnectionStatus.ERROR,
                    errorMessage = "Could not locate Bluetooth device ${watch.name}."
                )
            }
            return
        }

        _state.update {
            it.copy(
                connectionStatus = BleWatchConnectionStatus.CONNECTING,
                connectedWatchName = watch.name,
                connectedWatchAddress = watch.address,
                liveHeartRateBpm = null,
                batteryPercent = null,
                lastReadingAtMs = null,
                statusMessage = "Connecting to ${watch.name}...",
                errorMessage = null
            )
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w(BLE_TAG, "GATT connection error status=$status newState=$newState")
                    closeGattInternal()
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.ERROR,
                            errorMessage = "Could not stay connected to ${watch.name}. Keep the watch close and try again.",
                            statusMessage = null
                        )
                    }
                    return
                }
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        _state.update { it.copy(statusMessage = "Connected to ${watch.name}. Checking heart-rate sensor...") }
                        runCatching { gatt.discoverServices() }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        closeGattInternal()
                        _state.update {
                            it.copy(
                                connectionStatus = BleWatchConnectionStatus.IDLE,
                                liveHeartRateBpm = null,
                                statusMessage = "Disconnected from ${watch.name}."
                            )
                        }
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.ERROR,
                            errorMessage = "Could not inspect services on ${watch.name}."
                        )
                    }
                    return
                }

                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_UUID)
                pendingBatteryChar = batteryChar

                val hrChar = gatt.getService(HEART_RATE_SERVICE_UUID)
                    ?.getCharacteristic(HEART_RATE_MEASUREMENT_UUID)

                if (hrChar == null) {
                    // Watch connected cleanly, e.g. an Aolon model using a proprietary companion protocol.
                    if (batteryChar != null) {
                        runCatching { gatt.readCharacteristic(batteryChar) }
                    }
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.CONNECTED_COMPANION_ONLY,
                            statusMessage = "${watch.name} connected over Bluetooth, but its heart-rate sensor syncs through its companion app instead of open BLE. Use the Health Connect tab to sync all vitals.",
                            errorMessage = null
                        )
                    }
                    return
                }

                val subscribed = enableCharacteristicNotifications(gatt, hrChar)
                if (subscribed) {
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                            statusMessage = "Connected to ${watch.name}. Waiting for live heart rate...",
                            errorMessage = null
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.CONNECTED_COMPANION_ONLY,
                            statusMessage = "${watch.name} did not accept live heart-rate streaming. Use the Health Connect tab to sync readings from its companion app.",
                            errorMessage = null
                        )
                    }
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                val battery = pendingBatteryChar
                pendingBatteryChar = null
                if (battery != null) {
                    runCatching { gatt.readCharacteristic(battery) }
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_UUID) {
                    parseBatteryLevel(value)?.let { pct ->
                        _state.update { it.copy(batteryPercent = pct) }
                    }
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_UUID) {
                    @Suppress("DEPRECATION")
                    parseBatteryLevel(characteristic.value)?.let { pct ->
                        _state.update { it.copy(batteryPercent = pct) }
                    }
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                if (characteristic.uuid == HEART_RATE_MEASUREMENT_UUID) {
                    handleHeartRatePacket(value)
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (characteristic.uuid == HEART_RATE_MEASUREMENT_UUID) {
                    @Suppress("DEPRECATION")
                    handleHeartRatePacket(characteristic.value)
                }
            }
        }

        activeGatt = runCatching {
            remoteDevice.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
        }.getOrNull()

        if (activeGatt == null) {
            _state.update {
                it.copy(
                    connectionStatus = BleWatchConnectionStatus.ERROR,
                    errorMessage = "Could not open Bluetooth connection to ${watch.name}."
                )
            }
        }
    }

    private fun handleHeartRatePacket(bytes: ByteArray?) {
        val bpm = parseHeartRateMeasurement(bytes) ?: return
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                liveHeartRateBpm = bpm,
                lastReadingAtMs = now,
                statusMessage = "Live heart rate active",
                errorMessage = null
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableCharacteristicNotifications(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ): Boolean {
        val localOk = runCatching { gatt.setCharacteristicNotification(characteristic, true) }.getOrDefault(false)
        if (!localOk) return false
        val cccd = characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG_UUID) ?: return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }.getOrDefault(false)
    }

    fun setSavingState(saving: Boolean, message: String? = null, error: String? = null) {
        _state.update {
            it.copy(
                isSavingReading = saving,
                statusMessage = message ?: it.statusMessage,
                errorMessage = error
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        closeGattInternal()
        _state.update {
            it.copy(
                connectionStatus = BleWatchConnectionStatus.IDLE,
                connectedWatchName = null,
                connectedWatchAddress = null,
                liveHeartRateBpm = null,
                batteryPercent = null,
                lastReadingAtMs = null,
                isSavingReading = false,
                statusMessage = "Watch disconnected.",
                errorMessage = null
            )
        }
    }

    fun release() {
        stopScan()
        closeGattInternal()
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal() {
        pendingBatteryChar = null
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }
}
