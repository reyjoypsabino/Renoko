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
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

private const val BLE_TAG = "BleWatchManager"
private const val BLE_SCAN_TIMEOUT_MS = 12_000L
private const val BLE_MEASURE_TIMEOUT_MS = 35_000L

enum class BleWatchConnectionStatus {
    IDLE,
    CONNECTING,
    CONNECTED_LIVE_HR,
    CONNECTED_COMPANION_ONLY,
    ERROR
}

enum class BleMeasurementType {
    HEART_RATE,
    SPO2,
    BLOOD_PRESSURE
}

data class BlePulseOximeterReading(
    val spo2Percent: Double,
    val pulseBpm: Int? = null
)

data class BleBloodPressureReading(
    val systolic: Int,
    val diastolic: Int,
    val pulseBpm: Int? = null
)

sealed interface CrrepaVitalPacket {
    data class HeartRate(val bpm: Int) : CrrepaVitalPacket
    data class BloodOxygen(val spo2Percent: Double) : CrrepaVitalPacket
    data class BloodPressure(val systolic: Int, val diastolic: Int) : CrrepaVitalPacket
}

enum class BleDeviceCategory(val label: String) {
    SMARTWATCH("Smartwatch"),
    BP_CUFF("Blood pressure cuff"),
    PULSE_OXIMETER("Pulse oximeter"),
    WEIGHT_SCALE("Smart scale"),
    GLUCOMETER("Glucose meter"),
    HEALTH_DEVICE("Bluetooth device")
}

data class DiscoveredBleWatch(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBonded: Boolean = false,
    val advertisesHeartRate: Boolean = false,
    val advertisesBloodPressure: Boolean = false,
    val advertisesSpO2: Boolean = false,
    val advertisesWeight: Boolean = false,
    val advertisesGlucose: Boolean = false,
    val category: BleDeviceCategory = BleDeviceCategory.HEALTH_DEVICE
) {
    val advertisesAnyHealthService: Boolean
        get() = advertisesHeartRate || advertisesBloodPressure || advertisesSpO2 || advertisesWeight || advertisesGlucose
}

data class BleWatchUiState(
    val bleSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val discoveredWatches: List<DiscoveredBleWatch> = emptyList(),
    val connectionStatus: BleWatchConnectionStatus = BleWatchConnectionStatus.IDLE,
    val connectedWatchName: String? = null,
    val connectedWatchAddress: String? = null,
    val connectedDeviceCategory: BleDeviceCategory = BleDeviceCategory.SMARTWATCH,
    val liveHeartRateBpm: Int? = null,
    val liveSpO2Percent: Double? = null,
    val liveBpSystolic: Int? = null,
    val liveBpDiastolic: Int? = null,
    val liveWeightKg: Double? = null,
    val liveGlucoseMgDl: Double? = null,
    val batteryPercent: Int? = null,
    val lastReadingAtMs: Long? = null,
    val supportsHeartRate: Boolean = false,
    val supportsSpO2: Boolean = false,
    val supportsBloodPressure: Boolean = false,
    val supportsWeight: Boolean = false,
    val supportsGlucose: Boolean = false,
    val supportsCrrepaControl: Boolean = false,
    val activeMeasurement: BleMeasurementType? = null,
    val detectedProtocolLabel: String? = null,
    val isSavingReading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val hasAnyLiveVital: Boolean
        get() = liveHeartRateBpm != null ||
            liveSpO2Percent != null ||
            (liveBpSystolic != null && liveBpDiastolic != null) ||
            liveWeightKg != null ||
            liveGlucoseMgDl != null
}

private sealed interface GattOp {
    data class Subscribe(
        val characteristic: BluetoothGattCharacteristic,
        val useIndication: Boolean
    ) : GattOp

    data class Read(val characteristic: BluetoothGattCharacteristic) : GattOp

    data class Write(
        val characteristic: BluetoothGattCharacteristic,
        val payload: ByteArray
    ) : GattOp
}

/**
 * Direct Bluetooth Low Energy (BLE) smartwatch manager for Renoko.
 *
 * Supports:
 * - Standard Bluetooth SIG GATT profiles:
 *   - Heart Rate Service (0x180D -> 0x2A37)
 *   - Pulse Oximeter Service (0x1822 -> 0x2A5E Spot-Check / 0x2A5F Continuous SpO2)
 *   - Blood Pressure Service (0x1810 -> 0x2A35)
 *   - Weight Scale Service (0x181D -> 0x2A9D)
 *   - Battery Service (0x180F -> 0x2A19)
 * - Aolon / Da Fit / MoYoung / Crrepa BLE protocol (0xFEEA service -> 0xFEE2 command / 0xFEE3 notify)
 *   for on-demand Heart Rate, SpO2 (blood oxygen), and Blood Pressure readings.
 */
class BleWatchManager(context: Context) {

    companion object {
        // Standard Bluetooth SIG Health & Battery UUIDs
        val HEART_RATE_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")

        val PULSE_OXIMETER_SERVICE_UUID: UUID = UUID.fromString("00001822-0000-1000-8000-00805f9b34fb")
        val PLX_SPOT_CHECK_UUID: UUID = UUID.fromString("00002a5e-0000-1000-8000-00805f9b34fb")
        val PLX_CONTINUOUS_UUID: UUID = UUID.fromString("00002a5f-0000-1000-8000-00805f9b34fb")

        val BLOOD_PRESSURE_SERVICE_UUID: UUID = UUID.fromString("00001810-0000-1000-8000-00805f9b34fb")
        val BLOOD_PRESSURE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a35-0000-1000-8000-00805f9b34fb")
        val INTERMEDIATE_CUFF_PRESSURE_UUID: UUID = UUID.fromString("00002a36-0000-1000-8000-00805f9b34fb")

        val WEIGHT_SCALE_SERVICE_UUID: UUID = UUID.fromString("0000181d-0000-1000-8000-00805f9b34fb")
        val WEIGHT_MEASUREMENT_UUID: UUID = UUID.fromString("00002a9d-0000-1000-8000-00805f9b34fb")

        val GLUCOSE_SERVICE_UUID: UUID = UUID.fromString("00001808-0000-1000-8000-00805f9b34fb")
        val GLUCOSE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a18-0000-1000-8000-00805f9b34fb")

        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        // Aolon / Da Fit / MoYoung / Crrepa proprietary BLE GATT service & characteristics
        val CRREPA_SERVICE_UUID: UUID = UUID.fromString("0000feea-0000-1000-8000-00805f9b34fb")
        val CRREPA_DATA_NOTIFY_ALT_UUID: UUID = UUID.fromString("0000fee1-0000-1000-8000-00805f9b34fb")
        val CRREPA_COMMAND_WRITE_UUID: UUID = UUID.fromString("0000fee2-0000-1000-8000-00805f9b34fb")
        val CRREPA_RESPONSE_NOTIFY_UUID: UUID = UUID.fromString("0000fee3-0000-1000-8000-00805f9b34fb")

        val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Crrepa / Da Fit measurement trigger commands (FE EA 10 06 <cmd> <00=start|01=stop>)
        private const val CRREPA_CMD_BLOOD_PRESSURE = 0x68
        private const val CRREPA_CMD_SPO2_ALT = 0x69
        private const val CRREPA_CMD_SPO2 = 0x6B
        private const val CRREPA_CMD_HEART_RATE_DYNAMIC = 0x6D
        private const val CRREPA_CMD_HEART_RATE_SINGLE = 0x6F

        fun buildCrrepaMeasureCommand(type: BleMeasurementType, start: Boolean): ByteArray {
            val cmd = when (type) {
                BleMeasurementType.HEART_RATE -> CRREPA_CMD_HEART_RATE_SINGLE
                BleMeasurementType.SPO2 -> CRREPA_CMD_SPO2
                BleMeasurementType.BLOOD_PRESSURE -> CRREPA_CMD_BLOOD_PRESSURE
            }
            val action = if (start) 0x00 else 0x01
            return byteArrayOf(
                0xFE.toByte(),
                0xEA.toByte(),
                0x10.toByte(),
                0x06.toByte(),
                cmd.toByte(),
                action.toByte()
            )
        }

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
         * Decodes IEEE 11073 16-bit SFLOAT (little-endian) used by Bluetooth SIG PLX & BP profiles.
         */
        fun decodeSfloat(lowByte: Byte, highByte: Byte): Double? {
            val raw = (lowByte.toInt() and 0xFF) or ((highByte.toInt() and 0xFF) shl 8)
            // Reserved special values: NaN (0x07FF), NRes (0x0800), +INF (0x07FE), -INF (0x0802), RFU (0x0801)
            if (raw == 0x07FF || raw == 0x0800 || raw == 0x07FE || raw == 0x0802 || raw == 0x0801) {
                return null
            }
            var mantissa = raw and 0x0FFF
            if (mantissa >= 0x0800) mantissa -= 0x1000
            var exponent = (raw ushr 12) and 0x0F
            if (exponent >= 0x08) exponent -= 0x10
            val value = mantissa * 10.0.pow(exponent.toDouble())
            return value.takeIf { it.isFinite() }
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

        /**
         * Decodes Bluetooth SIG Pulse Oximeter Spot-Check (0x2A5E) or Continuous (0x2A5F) measurement.
         * Layout: [0]=Flags, [1..2]=SpO2 (SFLOAT %), [3..4]=Pulse Rate (SFLOAT bpm).
         */
        fun parsePulseOximeterMeasurement(bytes: ByteArray?): BlePulseOximeterReading? {
            if (bytes == null || bytes.size < 5) return null
            val spo2Raw = decodeSfloat(bytes[1], bytes[2]) ?: return null
            val spo2 = round(spo2Raw * 10.0) / 10.0
            if (spo2 !in 50.0..100.0) return null
            val pulseRaw = decodeSfloat(bytes[3], bytes[4])?.roundToInt()
            val pulse = pulseRaw?.takeIf { it in 25..260 }
            return BlePulseOximeterReading(spo2Percent = spo2, pulseBpm = pulse)
        }

        /**
         * Decodes Bluetooth SIG Blood Pressure Measurement characteristic (0x2A35).
         * Bit 0 of flags: 0 = mmHg, 1 = kPa.
         * Bit 1: timestamp present (7 bytes). Bit 2: pulse rate present (2 bytes SFLOAT).
         */
        fun parseBloodPressureMeasurement(bytes: ByteArray?): BleBloodPressureReading? {
            if (bytes == null || bytes.size < 7) return null
            val flags = bytes[0].toInt() and 0xFF
            val isKpa = (flags and 0x01) != 0
            val hasTimestamp = (flags and 0x02) != 0
            val hasPulse = (flags and 0x04) != 0

            val sysRaw = decodeSfloat(bytes[1], bytes[2]) ?: return null
            val diaRaw = decodeSfloat(bytes[3], bytes[4]) ?: return null
            val factor = if (isKpa) 7.50062 else 1.0
            val systolic = (sysRaw * factor).roundToInt()
            val diastolic = (diaRaw * factor).roundToInt()
            if (systolic !in 40..300 || diastolic !in 20..200 || systolic <= diastolic) return null

            var offset = 7 // flags(1) + sys(2) + dia(2) + map(2)
            if (hasTimestamp) offset += 7
            val pulse = if (hasPulse && bytes.size >= offset + 2) {
                decodeSfloat(bytes[offset], bytes[offset + 1])?.roundToInt()?.takeIf { it in 25..260 }
            } else {
                null
            }
            return BleBloodPressureReading(systolic = systolic, diastolic = diastolic, pulseBpm = pulse)
        }

        /**
         * Decodes Bluetooth SIG Weight Measurement characteristic (0x2A9D).
         * Bit 0 of flags: 0 = SI (resolution 0.005 kg), 1 = Imperial (resolution 0.01 lb -> kg).
         */
        fun parseWeightMeasurement(bytes: ByteArray?): Double? {
            if (bytes == null || bytes.size < 3) return null
            val flags = bytes[0].toInt() and 0xFF
            val isImperial = (flags and 0x01) != 0
            val raw = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
            if (raw == 0xFFFF || raw == 0) return null
            val kg = if (isImperial) {
                (raw * 0.01) * 0.45359237
            } else {
                raw * 0.005
            }
            val rounded = round(kg * 10.0) / 10.0
            return rounded.takeIf { it in 10.0..500.0 }
        }

        /**
         * Decodes Aolon / Da Fit / MoYoung / Crrepa response packets over 0xFEE3 / 0xFEE1.
         * Standard Crrepa frame: [0]=0xFE, [1]=0xEA, [2]=flags/ver, [3]=len, [4]=cmd, [5..]=payload.
         */
        fun parseCrrepaPacket(bytes: ByteArray?): CrrepaVitalPacket? {
            if (bytes == null || bytes.size < 6) return null
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 != 0xFE || b1 != 0xEA) return null

            val cmd = bytes[4].toInt() and 0xFF
            val v1 = bytes[5].toInt() and 0xFF
            val v2 = if (bytes.size >= 7) bytes[6].toInt() and 0xFF else 0

            return when (cmd) {
                CRREPA_CMD_SPO2, CRREPA_CMD_SPO2_ALT -> {
                    // Ignore measuring/zero/0xFF sentinel packets; valid SpO2 is 50..100%
                    val spo2 = when {
                        v1 in 50..100 -> v1
                        v2 in 50..100 -> v2
                        else -> return null
                    }
                    CrrepaVitalPacket.BloodOxygen(spo2.toDouble())
                }
                CRREPA_CMD_HEART_RATE_SINGLE, CRREPA_CMD_HEART_RATE_DYNAMIC -> {
                    val bpm = when {
                        v1 in 25..260 -> v1
                        v2 in 25..260 -> v2
                        else -> return null
                    }
                    CrrepaVitalPacket.HeartRate(bpm)
                }
                CRREPA_CMD_BLOOD_PRESSURE -> {
                    if (bytes.size < 7) return null
                    if (v1 in 60..260 && v2 in 30..180 && v1 > v2) {
                        CrrepaVitalPacket.BloodPressure(systolic = v1, diastolic = v2)
                    } else {
                        null
                    }
                }
                else -> null
            }
        }

        /**
         * Decodes Bluetooth SIG Glucose Measurement characteristic (0x2A18).
         * Flags bit 0: Time Offset present (+2 bytes)
         * Flags bit 1: Glucose Concentration + Type/Sample Location present
         * Flags bit 2: Units (0 = kg/L -> *100000 mg/dL, 1 = mol/L -> *18015.59 mg/dL)
         */
        fun parseGlucoseMeasurement(bytes: ByteArray?): Double? {
            if (bytes == null || bytes.size < 12) return null
            val flags = bytes[0].toInt() and 0xFF
            val hasTimeOffset = (flags and 0x01) != 0
            val hasConcentration = (flags and 0x02) != 0
            val isMolPerLiter = (flags and 0x04) != 0
            if (!hasConcentration) return null
            val offset = 10 + if (hasTimeOffset) 2 else 0
            if (bytes.size < offset + 2) return null
            val raw = decodeSfloat(bytes[offset], bytes[offset + 1]) ?: return null
            val mgDl = if (isMolPerLiter) {
                raw * 18_015.59
            } else {
                raw * 100_000.0
            }
            val rounded = round(mgDl * 10.0) / 10.0
            return rounded.takeIf { it in 20.0..700.0 }
        }

        fun parseBatteryLevel(bytes: ByteArray?): Int? {
            if (bytes == null || bytes.isEmpty()) return null
            val pct = bytes[0].toInt() and 0xFF
            return pct.takeIf { it in 0..100 }
        }

        fun classifyBleDevice(
            name: String,
            serviceUuids: Collection<UUID> = emptyList()
        ): BleDeviceCategory {
            if (BLOOD_PRESSURE_SERVICE_UUID in serviceUuids) return BleDeviceCategory.BP_CUFF
            if (PULSE_OXIMETER_SERVICE_UUID in serviceUuids) return BleDeviceCategory.PULSE_OXIMETER
            if (WEIGHT_SCALE_SERVICE_UUID in serviceUuids) return BleDeviceCategory.WEIGHT_SCALE
            if (GLUCOSE_SERVICE_UUID in serviceUuids) return BleDeviceCategory.GLUCOMETER
            if (HEART_RATE_SERVICE_UUID in serviceUuids || CRREPA_SERVICE_UUID in serviceUuids) {
                return BleDeviceCategory.SMARTWATCH
            }

            val lower = name.lowercase()
            if (listOf(
                    "omron", "hem-", "hem ", "cuff", "bpm", "bp ", "bp-", "bp_", "blood pressure",
                    "beurer", "bm ", "bm-", "bm5", "bm6", "bm7", "bm8", "bm9",
                    "microlife", "rossmax", "yuwell", "qardio", "withings bpm", "ua-", "a&d",
                    "ihealth", "contec", "indoplas", "blt", "sphygmo"
                ).any { it in lower }
            ) {
                return BleDeviceCategory.BP_CUFF
            }
            if (listOf("oximeter", "spo2", "jumper", "choicemmed", "nonin", "berry", "cms50", "pc-60").any { it in lower }) {
                return BleDeviceCategory.PULSE_OXIMETER
            }
            if (listOf("scale", "renpho", "eufy", "mi_scale", "mibfs", "withings body", "yunmai", "fitdays").any { it in lower }) {
                return BleDeviceCategory.WEIGHT_SCALE
            }
            if (listOf("glucose", "glucometer", "accu-chek", "contour", "onetouch", "freestyle", "sinocare", "caresens").any { it in lower }) {
                return BleDeviceCategory.GLUCOMETER
            }
            if (looksLikeSmartwatchName(name)) {
                return BleDeviceCategory.SMARTWATCH
            }
            return BleDeviceCategory.HEALTH_DEVICE
        }

        internal fun looksLikeSmartwatchName(name: String): Boolean {
            val lower = name.lowercase()
            return listOf(
                "aolon", "curve", "tetra", "navi", "gtr", "gts", "watch", "band", "fit",
                "pulse", "heart", "polar", "garmin", "miband", "amazfit", "zepp", "galaxy",
                "pixel", "fitbit", "huawei", "honor", "haylou", "colmi", "kieslect", "zeblaze",
                "redmi", "xiaomi", "suunto", "coros", "ticwatch", "fossil", "oneplus", "oppo",
                "realme", "cmf", "nothing", "glory", "veryfit", "ora", "hrm", "withings",
                "omron", "hem-", "beurer", "microlife", "rossmax", "yuwell", "qardio",
                "cuff", "bpm", "oximeter", "spo2", "scale", "renpho", "glucometer",
                "accu-chek", "contour", "onetouch", "ihealth", "contec", "indoplas"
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
    private var measureTimeoutJob: Job? = null

    private var crrepaWriteChar: BluetoothGattCharacteristic? = null
    private val gattOpQueue = ArrayDeque<GattOp>()
    private var gattOpInFlight = false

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

        // Immediately include already-paired watches, BP cuffs, scales, and sensors paired in Android Bluetooth.
        runCatching {
            adapter.bondedDevices?.forEach { device ->
                val name = device.name?.trim().orEmpty()
                val address = device.address ?: return@forEach
                if (name.isNotEmpty()) {
                    val bondedUuids = runCatching { device.uuids?.map { it.uuid }.orEmpty() }.getOrDefault(emptyList())
                    val category = classifyBleDevice(name, bondedUuids)
                    discoveredByAddress[address] = DiscoveredBleWatch(
                        name = name,
                        address = address,
                        rssi = null,
                        isBonded = true,
                        advertisesHeartRate = HEART_RATE_SERVICE_UUID in bondedUuids || CRREPA_SERVICE_UUID in bondedUuids,
                        advertisesBloodPressure = BLOOD_PRESSURE_SERVICE_UUID in bondedUuids,
                        advertisesSpO2 = PULSE_OXIMETER_SERVICE_UUID in bondedUuids,
                        advertisesWeight = WEIGHT_SCALE_SERVICE_UUID in bondedUuids,
                        advertisesGlucose = GLUCOSE_SERVICE_UUID in bondedUuids,
                        category = category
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
                        "No paired watches or cuffs found. Pair your device in Bluetooth settings or try again."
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
                statusMessage = "Scanning for nearby watches, BP cuffs, oximeters & scales..."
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
                        "No health devices found nearby. Wake your watch or press the Bluetooth/pair button on your BP cuff, then scan again."
                    } else {
                        "Tap your smartwatch, BP cuff, or health device below to connect."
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

        val uuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
        val existing = discoveredByAddress[address]
        val hasHr = HEART_RATE_SERVICE_UUID in uuids || CRREPA_SERVICE_UUID in uuids || existing?.advertisesHeartRate == true
        val hasBp = BLOOD_PRESSURE_SERVICE_UUID in uuids || existing?.advertisesBloodPressure == true
        val hasSpo2 = PULSE_OXIMETER_SERVICE_UUID in uuids || existing?.advertisesSpO2 == true
        val hasWeight = WEIGHT_SCALE_SERVICE_UUID in uuids || existing?.advertisesWeight == true
        val hasGlucose = GLUCOSE_SERVICE_UUID in uuids || existing?.advertisesGlucose == true
        val category = classifyBleDevice(rawName, uuids).let { detected ->
            if (detected == BleDeviceCategory.HEALTH_DEVICE && existing != null) existing.category else detected
        }

        discoveredByAddress[address] = DiscoveredBleWatch(
            name = rawName,
            address = address,
            rssi = result.rssi,
            isBonded = existing?.isBonded == true ||
                runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            advertisesHeartRate = hasHr,
            advertisesBloodPressure = hasBp,
            advertisesSpO2 = hasSpo2,
            advertisesWeight = hasWeight,
            advertisesGlucose = hasGlucose,
            category = category
        )
        publishDiscoveredList()
    }

    private fun publishDiscoveredList() {
        val sorted = discoveredByAddress.values.sortedWith(
            compareByDescending<DiscoveredBleWatch> { it.advertisesAnyHealthService }
                .thenByDescending { it.category != BleDeviceCategory.HEALTH_DEVICE }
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
                connectedDeviceCategory = watch.category,
                liveHeartRateBpm = null,
                liveSpO2Percent = null,
                liveBpSystolic = null,
                liveBpDiastolic = null,
                liveWeightKg = null,
                liveGlucoseMgDl = null,
                batteryPercent = null,
                lastReadingAtMs = null,
                supportsHeartRate = false,
                supportsSpO2 = false,
                supportsBloodPressure = false,
                supportsWeight = false,
                supportsGlucose = false,
                supportsCrrepaControl = false,
                activeMeasurement = null,
                detectedProtocolLabel = null,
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
                            activeMeasurement = null,
                            errorMessage = "Could not stay connected to ${watch.name}. Keep the watch close and try again.",
                            statusMessage = null
                        )
                    }
                    return
                }
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        _state.update { it.copy(statusMessage = "Connected to ${watch.name}. Inspecting vital sensors...") }
                        runCatching { gatt.discoverServices() }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        closeGattInternal()
                        _state.update {
                            it.copy(
                                connectionStatus = BleWatchConnectionStatus.IDLE,
                                liveHeartRateBpm = null,
                                liveSpO2Percent = null,
                                liveBpSystolic = null,
                                liveBpDiastolic = null,
                                liveWeightKg = null,
                                activeMeasurement = null,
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

                gattOpQueue.clear()
                gattOpInFlight = false
                crrepaWriteChar = null

                // 1. Standard Bluetooth SIG Health Services
                val hrChar = gatt.getService(HEART_RATE_SERVICE_UUID)
                    ?.getCharacteristic(HEART_RATE_MEASUREMENT_UUID)

                val plxService = gatt.getService(PULSE_OXIMETER_SERVICE_UUID)
                val plxContinuous = plxService?.getCharacteristic(PLX_CONTINUOUS_UUID)
                val plxSpotCheck = plxService?.getCharacteristic(PLX_SPOT_CHECK_UUID)

                val bpService = gatt.getService(BLOOD_PRESSURE_SERVICE_UUID)
                val bpChar = bpService?.getCharacteristic(BLOOD_PRESSURE_MEASUREMENT_UUID)
                val bpIntermediateChar = bpService?.getCharacteristic(INTERMEDIATE_CUFF_PRESSURE_UUID)

                val weightChar = gatt.getService(WEIGHT_SCALE_SERVICE_UUID)
                    ?.getCharacteristic(WEIGHT_MEASUREMENT_UUID)

                val glucoseChar = gatt.getService(GLUCOSE_SERVICE_UUID)
                    ?.getCharacteristic(GLUCOSE_MEASUREMENT_UUID)

                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_UUID)

                // 2. Aolon / Da Fit / MoYoung / Crrepa Service (0xFEEA)
                val crrepaService = gatt.getService(CRREPA_SERVICE_UUID)
                val crrepaWrite = crrepaService?.let { svc ->
                    svc.getCharacteristic(CRREPA_COMMAND_WRITE_UUID)
                        ?: svc.characteristics.firstOrNull { ch ->
                            (ch.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                        }
                }
                val crrepaNotifyChars = crrepaService?.let { svc ->
                    listOfNotNull(
                        svc.getCharacteristic(CRREPA_RESPONSE_NOTIFY_UUID),
                        svc.getCharacteristic(CRREPA_DATA_NOTIFY_ALT_UUID)
                    ).ifEmpty {
                        svc.characteristics.filter { ch ->
                            (ch.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                                BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
                        }
                    }
                }.orEmpty()

                val hasCrrepa = crrepaWrite != null && crrepaNotifyChars.isNotEmpty()
                if (hasCrrepa) {
                    crrepaWriteChar = crrepaWrite
                }

                fun subscribePreferringProperty(ch: BluetoothGattCharacteristic, preferIndicate: Boolean) {
                    val hasInd = (ch.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    val hasNot = (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                    val useInd = when {
                        preferIndicate && hasInd -> true
                        !preferIndicate && hasNot -> false
                        hasInd -> true
                        else -> false
                    }
                    enqueueGattOp(gatt, GattOp.Subscribe(ch, useIndication = useInd))
                }

                // Queue all subscriptions sequentially so Android BLE never drops overlapping CCCD writes
                hrChar?.let { subscribePreferringProperty(it, preferIndicate = false) }
                plxContinuous?.let { subscribePreferringProperty(it, preferIndicate = false) }
                plxSpotCheck?.let { subscribePreferringProperty(it, preferIndicate = true) }
                bpChar?.let { subscribePreferringProperty(it, preferIndicate = true) }
                bpIntermediateChar?.let { subscribePreferringProperty(it, preferIndicate = false) }
                weightChar?.let { subscribePreferringProperty(it, preferIndicate = true) }
                glucoseChar?.let { subscribePreferringProperty(it, preferIndicate = false) }
                crrepaNotifyChars.forEach { ch -> subscribePreferringProperty(ch, preferIndicate = false) }
                batteryChar?.let { enqueueGattOp(gatt, GattOp.Read(it)) }

                val supportsHr = hrChar != null || hasCrrepa
                val supportsSpO2 = plxContinuous != null || plxSpotCheck != null || hasCrrepa
                val supportsBp = bpChar != null || hasCrrepa
                val supportsWeight = weightChar != null
                val supportsGlucose = glucoseChar != null
                val hasAnyHealthSensor = supportsHr || supportsSpO2 || supportsBp || supportsWeight || supportsGlucose

                val resolvedCategory = when {
                    bpChar != null -> BleDeviceCategory.BP_CUFF
                    plxContinuous != null || plxSpotCheck != null -> BleDeviceCategory.PULSE_OXIMETER
                    weightChar != null -> BleDeviceCategory.WEIGHT_SCALE
                    glucoseChar != null -> BleDeviceCategory.GLUCOMETER
                    supportsHr -> BleDeviceCategory.SMARTWATCH
                    else -> watch.category
                }

                if (!hasAnyHealthSensor) {
                    _state.update {
                        it.copy(
                            connectionStatus = BleWatchConnectionStatus.CONNECTED_COMPANION_ONLY,
                            connectedDeviceCategory = resolvedCategory,
                            supportsHeartRate = false,
                            supportsSpO2 = false,
                            supportsBloodPressure = false,
                            supportsWeight = false,
                            supportsGlucose = false,
                            supportsCrrepaControl = false,
                            detectedProtocolLabel = "Companion app sync",
                            statusMessage = "${watch.name} connected over Bluetooth, but it syncs readings through its companion app (like OMRON Connect, Samsung Health, Fitbit, Garmin, Withings, or Da Fit) into Health Connect.",
                            errorMessage = null
                        )
                    }
                    return
                }

                val protocolLabel = when {
                    bpChar != null -> "Bluetooth BP Cuff"
                    plxContinuous != null || plxSpotCheck != null -> "Bluetooth Pulse Oximeter"
                    weightChar != null -> "Bluetooth Smart Scale"
                    glucoseChar != null -> "Bluetooth Glucose Meter"
                    hasCrrepa -> "Aolon / Da Fit BLE"
                    else -> "Bluetooth Heart Rate"
                }

                val readyMessage = when {
                    bpChar != null ->
                        "Connected to ${watch.name}. Start a reading on your blood pressure cuff—Renoko will capture systolic, diastolic, and pulse automatically."
                    plxContinuous != null || plxSpotCheck != null ->
                        "Connected to ${watch.name}. Place your finger in the oximeter for live SpO2 and pulse."
                    weightChar != null ->
                        "Connected to ${watch.name}. Step onto your smart scale to capture your weight."
                    glucoseChar != null ->
                        "Connected to ${watch.name}. Take or sync a reading on your glucose meter."
                    hasCrrepa ->
                        "Connected to ${watch.name}. Tap Measure SpO2, HR, or BP below—or start a check on your watch."
                    else ->
                        "Connected to ${watch.name}. Listening for live heart rate over Bluetooth."
                }

                _state.update {
                    it.copy(
                        connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                        connectedDeviceCategory = resolvedCategory,
                        supportsHeartRate = supportsHr,
                        supportsSpO2 = supportsSpO2,
                        supportsBloodPressure = supportsBp,
                        supportsWeight = supportsWeight,
                        supportsGlucose = supportsGlucose,
                        supportsCrrepaControl = hasCrrepa,
                        detectedProtocolLabel = protocolLabel,
                        statusMessage = readyMessage,
                        errorMessage = null
                    )
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                onGattOpComplete(gatt)
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                onGattOpComplete(gatt)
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
                onGattOpComplete(gatt)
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
                onGattOpComplete(gatt)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingCharacteristic(characteristic.uuid, value)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                handleIncomingCharacteristic(characteristic.uuid, characteristic.value)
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

    /**
     * Triggers an on-demand sensor reading (SpO2, Heart Rate, or Blood Pressure) on an
     * Aolon / Da Fit / Crrepa (0xFEEA) smartwatch connected over BLE.
     */
    @SuppressLint("MissingPermission")
    fun triggerMeasurement(type: BleMeasurementType) {
        val gatt = activeGatt
        val writeChar = crrepaWriteChar
        if (gatt == null || writeChar == null) {
            _state.update {
                it.copy(
                    statusMessage = "Start the measurement directly on your watch, or use Health Connect / quick log."
                )
            }
            return
        }

        val label = when (type) {
            BleMeasurementType.HEART_RATE -> "heart rate"
            BleMeasurementType.SPO2 -> "blood oxygen (SpO2)"
            BleMeasurementType.BLOOD_PRESSURE -> "blood pressure"
        }

        // Stop any previous active sensor first
        _state.value.activeMeasurement?.let { prev ->
            if (prev != type) {
                enqueueGattOp(gatt, GattOp.Write(writeChar, buildCrrepaMeasureCommand(prev, start = false)))
            }
        }

        enqueueGattOp(gatt, GattOp.Write(writeChar, buildCrrepaMeasureCommand(type, start = true)))

        _state.update {
            it.copy(
                activeMeasurement = type,
                statusMessage = "Measuring $label on ${it.connectedWatchName ?: "watch"}... Keep your wrist still for ~20 seconds.",
                errorMessage = null
            )
        }

        measureTimeoutJob?.cancel()
        measureTimeoutJob = scope.launch {
            delay(BLE_MEASURE_TIMEOUT_MS)
            if (_state.value.activeMeasurement == type) {
                stopActiveMeasurement(
                    finishedMessage = "No live $label packet arrived from the watch. If the result showed on your watch screen, tap Log SpO2 / vitals or sync via Da Fit → Health Connect."
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopActiveMeasurement(finishedMessage: String? = null) {
        measureTimeoutJob?.cancel()
        measureTimeoutJob = null
        val active = _state.value.activeMeasurement
        val gatt = activeGatt
        val writeChar = crrepaWriteChar
        if (active != null && gatt != null && writeChar != null) {
            enqueueGattOp(gatt, GattOp.Write(writeChar, buildCrrepaMeasureCommand(active, start = false)))
        }
        _state.update {
            it.copy(
                activeMeasurement = null,
                statusMessage = finishedMessage ?: it.statusMessage
            )
        }
    }

    private fun handleIncomingCharacteristic(uuid: UUID, bytes: ByteArray?) {
        when (uuid) {
            HEART_RATE_MEASUREMENT_UUID -> {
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
            PLX_CONTINUOUS_UUID, PLX_SPOT_CHECK_UUID -> {
                val reading = parsePulseOximeterMeasurement(bytes) ?: return
                val now = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                        liveSpO2Percent = reading.spo2Percent,
                        liveHeartRateBpm = reading.pulseBpm ?: it.liveHeartRateBpm,
                        lastReadingAtMs = now,
                        activeMeasurement = if (it.activeMeasurement == BleMeasurementType.SPO2) null else it.activeMeasurement,
                        statusMessage = "Received SpO2 ${reading.spo2Percent.toInt()}% from ${it.connectedWatchName ?: "watch"}",
                        errorMessage = null
                    )
                }
            }
            BLOOD_PRESSURE_MEASUREMENT_UUID -> {
                val bp = parseBloodPressureMeasurement(bytes) ?: return
                val now = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                        liveBpSystolic = bp.systolic,
                        liveBpDiastolic = bp.diastolic,
                        liveHeartRateBpm = bp.pulseBpm ?: it.liveHeartRateBpm,
                        lastReadingAtMs = now,
                        activeMeasurement = if (it.activeMeasurement == BleMeasurementType.BLOOD_PRESSURE) null else it.activeMeasurement,
                        statusMessage = "Received BP ${bp.systolic}/${bp.diastolic} mmHg",
                        errorMessage = null
                    )
                }
            }
            INTERMEDIATE_CUFF_PRESSURE_UUID -> {
                if (bytes != null && bytes.size >= 3) {
                    val flags = bytes[0].toInt() and 0xFF
                    val isKpa = (flags and 0x01) != 0
                    val cuffRaw = decodeSfloat(bytes[1], bytes[2])
                    if (cuffRaw != null) {
                        val mmHg = (cuffRaw * if (isKpa) 7.50062 else 1.0).roundToInt()
                        if (mmHg in 10..300) {
                            _state.update {
                                it.copy(
                                    statusMessage = "Measuring blood pressure (cuff $mmHg mmHg)...",
                                    errorMessage = null
                                )
                            }
                        }
                    }
                }
            }
            WEIGHT_MEASUREMENT_UUID -> {
                val kg = parseWeightMeasurement(bytes) ?: return
                val now = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                        liveWeightKg = kg,
                        lastReadingAtMs = now,
                        statusMessage = "Received weight $kg kg",
                        errorMessage = null
                    )
                }
            }
            GLUCOSE_MEASUREMENT_UUID -> {
                val mgDl = parseGlucoseMeasurement(bytes) ?: return
                val now = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                        liveGlucoseMgDl = mgDl,
                        lastReadingAtMs = now,
                        statusMessage = "Received blood sugar $mgDl mg/dL",
                        errorMessage = null
                    )
                }
            }
            CRREPA_RESPONSE_NOTIFY_UUID, CRREPA_DATA_NOTIFY_ALT_UUID -> {
                val packet = parseCrrepaPacket(bytes) ?: return
                val now = System.currentTimeMillis()
                when (packet) {
                    is CrrepaVitalPacket.BloodOxygen -> {
                        measureTimeoutJob?.cancel()
                        _state.update {
                            it.copy(
                                connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                                liveSpO2Percent = packet.spo2Percent,
                                lastReadingAtMs = now,
                                activeMeasurement = if (it.activeMeasurement == BleMeasurementType.SPO2) null else it.activeMeasurement,
                                statusMessage = "Received SpO2 ${packet.spo2Percent.toInt()}% from ${it.connectedWatchName ?: "watch"}",
                                errorMessage = null
                            )
                        }
                    }
                    is CrrepaVitalPacket.HeartRate -> {
                        measureTimeoutJob?.cancel()
                        _state.update {
                            it.copy(
                                connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                                liveHeartRateBpm = packet.bpm,
                                lastReadingAtMs = now,
                                activeMeasurement = if (it.activeMeasurement == BleMeasurementType.HEART_RATE) null else it.activeMeasurement,
                                statusMessage = "Received ${packet.bpm} bpm from ${it.connectedWatchName ?: "watch"}",
                                errorMessage = null
                            )
                        }
                    }
                    is CrrepaVitalPacket.BloodPressure -> {
                        measureTimeoutJob?.cancel()
                        _state.update {
                            it.copy(
                                connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
                                liveBpSystolic = packet.systolic,
                                liveBpDiastolic = packet.diastolic,
                                lastReadingAtMs = now,
                                activeMeasurement = if (it.activeMeasurement == BleMeasurementType.BLOOD_PRESSURE) null else it.activeMeasurement,
                                statusMessage = "Received BP ${packet.systolic}/${packet.diastolic} mmHg from ${it.connectedWatchName ?: "watch"}",
                                errorMessage = null
                            )
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    private fun enqueueGattOp(gatt: BluetoothGatt, op: GattOp) {
        gattOpQueue.addLast(op)
        if (!gattOpInFlight) {
            drainNextGattOp(gatt)
        }
    }

    @Synchronized
    private fun onGattOpComplete(gatt: BluetoothGatt) {
        gattOpInFlight = false
        drainNextGattOp(gatt)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun drainNextGattOp(gatt: BluetoothGatt) {
        if (gattOpInFlight) return
        val next = gattOpQueue.pollFirst() ?: return
        gattOpInFlight = true

        val dispatched = when (next) {
            is GattOp.Subscribe -> enableCharacteristicNotifications(gatt, next.characteristic, next.useIndication)
            is GattOp.Read -> runCatching { gatt.readCharacteristic(next.characteristic) }.getOrDefault(false)
            is GattOp.Write -> writeCharacteristicBytes(gatt, next.characteristic, next.payload)
        }

        if (!dispatched) {
            gattOpInFlight = false
            drainNextGattOp(gatt)
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableCharacteristicNotifications(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        useIndication: Boolean
    ): Boolean {
        val localOk = runCatching { gatt.setCharacteristicNotification(characteristic, true) }.getOrDefault(false)
        if (!localOk) return false
        val cccd = characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG_UUID) ?: return false
        val value = if (useIndication) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, value) == android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = value
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicBytes(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ): Boolean {
        val writeType = if ((characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(characteristic, payload, writeType) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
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
                liveSpO2Percent = null,
                liveBpSystolic = null,
                liveBpDiastolic = null,
                liveWeightKg = null,
                batteryPercent = null,
                lastReadingAtMs = null,
                supportsHeartRate = false,
                supportsSpO2 = false,
                supportsBloodPressure = false,
                supportsWeight = false,
                supportsCrrepaControl = false,
                activeMeasurement = null,
                detectedProtocolLabel = null,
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
        measureTimeoutJob?.cancel()
        measureTimeoutJob = null
        synchronized(this) {
            gattOpQueue.clear()
            gattOpInFlight = false
        }
        crrepaWriteChar = null
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }
}
