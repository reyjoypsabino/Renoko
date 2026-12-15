package com.renoko.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.reflect.KClass

private const val HC_TAG = "HealthConnectManager"
private const val HC_PROVIDER_PACKAGE = "com.google.android.apps.healthdata"
private const val MAX_READINGS_PER_TYPE = 20
private const val MAX_PAGES_PER_TYPE = 10

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

data class HealthConnectVitalPermission(
    val vitalType: String,
    val label: String,
    val permission: String
)

data class HealthConnectStatus(
    val availability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val grantedPermissions: Set<String> = emptySet()
) {
    val totalCount: Int get() = HealthConnectManager.VITAL_PERMISSIONS.size
    val grantedCount: Int get() = HealthConnectManager.REQUIRED_PERMISSIONS.count { it in grantedPermissions }
    val hasAnyPermission: Boolean get() = grantedCount > 0
    val hasAllPermissions: Boolean get() = grantedCount >= totalCount
}

data class SyncedDeviceVital(
    val docId: String,
    val type: String,
    val value: Double? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val unit: String,
    val measuredAtEpochMs: Long,
    val sourceLabel: String
)

data class WatchCompanionAppGuide(
    val id: String,
    val displayName: String,
    val packageNames: List<String>,
    val commonModels: String,
    val healthConnectSteps: List<String>,
    val watchNotificationSteps: List<String>
)

data class InstalledCompanionApp(
    val guide: WatchCompanionAppGuide,
    val installedPackageName: String
)

class HealthConnectManager(private val context: Context) {

    companion object {
        val VITAL_PERMISSIONS: List<HealthConnectVitalPermission> = listOf(
            HealthConnectVitalPermission(
                vitalType = "heart-rate",
                label = "Heart rate (bpm)",
                permission = HealthPermission.getReadPermission(HeartRateRecord::class)
            ),
            HealthConnectVitalPermission(
                vitalType = "blood-pressure",
                label = "Blood pressure (mmHg)",
                permission = HealthPermission.getReadPermission(BloodPressureRecord::class)
            ),
            HealthConnectVitalPermission(
                vitalType = "blood-oxygen",
                label = "Blood oxygen (SpO2 %)",
                permission = HealthPermission.getReadPermission(OxygenSaturationRecord::class)
            ),
            HealthConnectVitalPermission(
                vitalType = "blood-sugar",
                label = "Blood sugar (mg/dL)",
                permission = HealthPermission.getReadPermission(BloodGlucoseRecord::class)
            ),
            HealthConnectVitalPermission(
                vitalType = "weight",
                label = "Weight (kg)",
                permission = HealthPermission.getReadPermission(WeightRecord::class)
            )
        )

        val REQUIRED_PERMISSIONS: Set<String> = VITAL_PERMISSIONS.map { it.permission }.toSet()

        fun openHealthConnectSettings(context: Context): Boolean {
            val settingsIntent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(settingsIntent)
                true
            }.getOrElse {
                openHealthConnectPlayStore(context)
            }
        }

        fun openHealthConnectPlayStore(context: Context): Boolean {
            val uriString =
                "market://details?id=$HC_PROVIDER_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"
            val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                setPackage("com.android.vending")
                putExtra("overlay", true)
                putExtra("callerId", context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(playIntent)
                true
            }.getOrElse {
                runCatching {
                    val webIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=$HC_PROVIDER_PACKAGE")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(webIntent)
                    true
                }.getOrDefault(false)
            }
        }

        val WATCH_COMPANION_GUIDES: List<WatchCompanionAppGuide> = listOf(
            WatchCompanionAppGuide(
                id = "dafit",
                displayName = "Da Fit",
                packageNames = listOf("com.crrepa.band.dafit"),
                commonModels = "Aolon Curve, GTR, Tetra, Navi & many Aolon watches",
                healthConnectSteps = listOf(
                    "Open Da Fit and tap the Profile tab (bottom right).",
                    "Tap Third-Party Integration (or Google Fit / Health Connect) and turn syncing ON.",
                    "If Da Fit syncs to Google Fit, open Google Fit → Profile → Settings and turn on Sync Fit with Health Connect."
                ),
                watchNotificationSteps = listOf(
                    "Open Da Fit and tap the Watch tab (bottom center).",
                    "Tap Notifications → turn on Other Apps (or App Alerts).",
                    "Scroll down and switch ON Renoko so medicine and check-up reminders buzz on your watch."
                )
            ),
            WatchCompanionAppGuide(
                id = "fitcloudpro",
                displayName = "FitCloudPro",
                packageNames = listOf("com.topstep.fitcloudpro"),
                commonModels = "Aolon FitCloud & RT/GT series watches",
                healthConnectSteps = listOf(
                    "Open FitCloudPro and tap the Me tab.",
                    "Tap Third-Party Access / Data Sharing and link Google Fit or Health Connect.",
                    "Return to Renoko and tap Sync watch vitals now."
                ),
                watchNotificationSteps = listOf(
                    "Open FitCloudPro and tap the Device tab.",
                    "Tap Push Notifications → App Reminders.",
                    "Find Renoko in the app list and turn it ON."
                )
            ),
            WatchCompanionAppGuide(
                id = "gloryfit",
                displayName = "GloryFit",
                packageNames = listOf("com.yc.gloryfit"),
                commonModels = "Aolon & slim AMOLED fitness watches",
                healthConnectSteps = listOf(
                    "Open GloryFit and go to Profile (Me).",
                    "Tap Third-Party Services → Google Fit and allow access.",
                    "In Google Fit settings, turn on Sync Fit with Health Connect, then sync in Renoko."
                ),
                watchNotificationSteps = listOf(
                    "Open GloryFit and tap Device → App Reminder.",
                    "Grant Notification Access if prompted.",
                    "Turn ON Renoko so reminders appear on your wrist."
                )
            ),
            WatchCompanionAppGuide(
                id = "aolon_veryfit",
                displayName = "Aolon App / VeryFit",
                packageNames = listOf("com.aolon.app", "com.aolon.fit", "com.veryfit.multi"),
                commonModels = "Newer official Aolon & VeryFit watches",
                healthConnectSteps = listOf(
                    "Open the Aolon or VeryFit app → My / Settings.",
                    "Open Data Sharing / Third-Party Apps and connect Health Connect or Google Fit.",
                    "Return to Renoko and tap Sync watch vitals now."
                ),
                watchNotificationSteps = listOf(
                    "Open the Aolon or VeryFit app → Device → Message Notifications.",
                    "Turn on Allow Notifications and switch ON Renoko."
                )
            ),
            WatchCompanionAppGuide(
                id = "hband_rdfit",
                displayName = "H Band / RDFit",
                packageNames = listOf("com.veepoo.hband", "com.rd.fit"),
                commonModels = "Blood-pressure & SpO2 budget smartwatches",
                healthConnectSteps = listOf(
                    "Open H Band or RDFit → Mine / Settings → Third-Party / Google Fit.",
                    "Turn on Google Fit or Health Connect sync, then tap Sync watch vitals now in Renoko."
                ),
                watchNotificationSteps = listOf(
                    "Open H Band or RDFit → Device → Message Push / App Alerts.",
                    "Enable Renoko in the app notification list."
                )
            ),
            WatchCompanionAppGuide(
                id = "google_fit",
                displayName = "Google Fit (Bridge)",
                packageNames = listOf("com.google.android.apps.fitness"),
                commonModels = "Bridges older watch apps into Android Health Connect",
                healthConnectSteps = listOf(
                    "Open Google Fit → Profile → Settings (gear icon).",
                    "Turn ON Sync Fit with Health Connect and allow Heart rate, Blood pressure, SpO2, and Weight.",
                    "Return to Renoko and tap Sync watch vitals now."
                ),
                watchNotificationSteps = listOf(
                    "Enable Renoko under App Notifications inside your watch's pairing app (such as Da Fit, FitCloudPro, or GloryFit)."
                )
            )
        )

        fun detectInstalledCompanionApps(context: Context): List<InstalledCompanionApp> {
            val pm = context.packageManager
            return WATCH_COMPANION_GUIDES.mapNotNull { guide ->
                val foundPkg = guide.packageNames.firstOrNull { pkg ->
                    runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
                }
                foundPkg?.let { InstalledCompanionApp(guide = guide, installedPackageName = it) }
            }
        }

        fun openCompanionApp(context: Context, packageName: String): Boolean {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: return false
            return runCatching {
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }

        internal fun friendlySourceNameForPackage(packageName: String): String {
            val pkg = packageName.lowercase()
            return when {
                "dafit" in pkg || "crrepa" in pkg -> "Aolon / Da Fit"
                "fitcloudpro" in pkg || "topstep" in pkg -> "Aolon / FitCloudPro"
                "gloryfit" in pkg -> "Aolon / GloryFit"
                "aolon" in pkg -> "Aolon Watch"
                "veryfit" in pkg -> "VeryFit Watch"
                "hband" in pkg || "veepoo" in pkg -> "H Band Watch"
                "rd.fit" in pkg || "rdfit" in pkg -> "RDFit Watch"
                "shealth" in pkg || "samsung" in pkg -> "Samsung Health"
                "fitbit" in pkg -> "Fitbit"
                "garmin" in pkg -> "Garmin Connect"
                "google.android.apps.fitness" in pkg -> "Google Fit"
                "withings" in pkg -> "Withings"
                "omron" in pkg -> "OMRON Connect"
                "huawei" in pkg -> "Huawei Health"
                "xiaomi" in pkg || "zepp" in pkg || "mi.health" in pkg -> "Mi Fitness / Zepp"
                "polar" in pkg -> "Polar Flow"
                "oura" in pkg -> "Oura"
                "whoop" in pkg -> "WHOOP"
                else -> "Smartwatch (Health Connect)"
            }
        }
    }

    private fun checkAvailabilitySync(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context, HC_PROVIDER_PACKAGE)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        if (checkAvailabilitySync() != HealthConnectAvailability.AVAILABLE) return null
        return runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
    }

    suspend fun getStatus(): HealthConnectStatus = withContext(Dispatchers.IO) {
        val availability = checkAvailabilitySync()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            return@withContext HealthConnectStatus(availability = availability, grantedPermissions = emptySet())
        }
        val granted = try {
            val client = HealthConnectClient.getOrCreate(context)
            client.permissionController.getGrantedPermissions().intersect(REQUIRED_PERMISSIONS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(HC_TAG, "Could not query Health Connect permissions", e)
            emptySet()
        }
        HealthConnectStatus(availability = availability, grantedPermissions = granted)
    }

    suspend fun readRecentVitals(daysBack: Long = 14L): Result<List<SyncedDeviceVital>> = withContext(Dispatchers.IO) {
        try {
            val availability = checkAvailabilitySync()
            if (availability != HealthConnectAvailability.AVAILABLE) {
                return@withContext Result.failure(
                    IllegalStateException(
                        if (availability == HealthConnectAvailability.UPDATE_REQUIRED) {
                            "Health Connect needs to be installed or updated to sync your smartwatch."
                        } else {
                            "Health Connect is not available on this device."
                        }
                    )
                )
            }

            val client = getClientOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Health Connect client could not start."))

            val granted = client.permissionController.getGrantedPermissions()
            val endTime = Instant.now()
            val startTime = endTime.minus(daysBack.coerceIn(1L, 30L), ChronoUnit.DAYS)
            val range = TimeRangeFilter.between(startTime, endTime)

            val allReadings = mutableListOf<SyncedDeviceVital>()

            if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
                allReadings += readHeartRates(client, range)
            }
            if (HealthPermission.getReadPermission(BloodPressureRecord::class) in granted) {
                allReadings += readBloodPressures(client, range)
            }
            if (HealthPermission.getReadPermission(OxygenSaturationRecord::class) in granted) {
                allReadings += readOxygenSaturations(client, range)
            }
            if (HealthPermission.getReadPermission(BloodGlucoseRecord::class) in granted) {
                allReadings += readBloodGlucoses(client, range)
            }
            if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
                allReadings += readWeights(client, range)
            }

            val sorted = allReadings.sortedByDescending { it.measuredAtEpochMs }
            Result.success(sorted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Log.w(HC_TAG, "Health Connect permission denied while reading vitals", e)
            Result.failure(Exception("Please allow Health Connect permissions before syncing."))
        } catch (e: Exception) {
            Log.e(HC_TAG, "Failed reading Health Connect vitals", e)
            Result.failure(e)
        }
    }

    private suspend fun <T : Record> readAllPages(
        client: HealthConnectClient,
        recordType: KClass<T>,
        range: TimeRangeFilter
    ): List<T> {
        val records = mutableListOf<T>()
        var pageToken: String? = null
        var pagesRead = 0
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = recordType,
                    timeRangeFilter = range,
                    pageToken = pageToken
                )
            )
            records += response.records
            pageToken = response.pageToken
            pagesRead++
        } while (!pageToken.isNullOrEmpty() && pagesRead < MAX_PAGES_PER_TYPE)
        return records
    }

    private suspend fun readHeartRates(
        client: HealthConnectClient,
        range: TimeRangeFilter
    ): List<SyncedDeviceVital> {
        val records = readAllPages(client, HeartRateRecord::class, range)
        // Continuous smartwatches record heart rate every few seconds/minutes.
        // Group into 30-minute buckets and keep the latest reading per bucket, capped at MAX_READINGS_PER_TYPE.
        val bucketed = LinkedHashMap<Long, SyncedDeviceVital>()
        records.forEach { rec ->
            val label = buildSourceLabel(rec.metadata)
            rec.samples.forEach { sample ->
                val bpm = sample.beatsPerMinute.toDouble()
                if (bpm in 25.0..260.0) {
                    val epochMs = sample.time.toEpochMilli()
                    val bucketSec = (epochMs / 1000L / 1800L) * 1800L
                    val existing = bucketed[bucketSec]
                    if (existing == null || epochMs > existing.measuredAtEpochMs) {
                        bucketed[bucketSec] = SyncedDeviceVital(
                            docId = "hc_hr_$bucketSec",
                            type = "heart-rate",
                            value = bpm,
                            unit = "bpm",
                            measuredAtEpochMs = epochMs,
                            sourceLabel = label
                        )
                    }
                }
            }
        }
        return bucketed.values
            .sortedByDescending { it.measuredAtEpochMs }
            .take(MAX_READINGS_PER_TYPE)
    }

    private suspend fun readBloodPressures(
        client: HealthConnectClient,
        range: TimeRangeFilter
    ): List<SyncedDeviceVital> {
        val records = readAllPages(client, BloodPressureRecord::class, range)
        return records.mapNotNull { rec ->
            val sys = rec.systolic.inMillimetersOfMercury.roundToInt()
            val dia = rec.diastolic.inMillimetersOfMercury.roundToInt()
            if (sys !in 40..300 || dia !in 20..200 || sys <= dia) return@mapNotNull null
            val epochMs = rec.time.toEpochMilli()
            SyncedDeviceVital(
                docId = "hc_bp_${epochMs / 1000L}",
                type = "blood-pressure",
                systolic = sys,
                diastolic = dia,
                unit = "mmHg",
                measuredAtEpochMs = epochMs,
                sourceLabel = buildSourceLabel(rec.metadata)
            )
        }
            .distinctBy { it.docId }
            .sortedByDescending { it.measuredAtEpochMs }
            .take(MAX_READINGS_PER_TYPE)
    }

    private suspend fun readOxygenSaturations(
        client: HealthConnectClient,
        range: TimeRangeFilter
    ): List<SyncedDeviceVital> {
        val records = readAllPages(client, OxygenSaturationRecord::class, range)
        val bucketed = LinkedHashMap<Long, SyncedDeviceVital>()
        records.forEach { rec ->
            val pct = round(rec.percentage.value * 10.0) / 10.0
            if (pct in 50.0..100.0) {
                val epochMs = rec.time.toEpochMilli()
                val bucketSec = (epochMs / 1000L / 1800L) * 1800L
                val existing = bucketed[bucketSec]
                if (existing == null || epochMs > existing.measuredAtEpochMs) {
                    bucketed[bucketSec] = SyncedDeviceVital(
                        docId = "hc_spo2_$bucketSec",
                        type = "blood-oxygen",
                        value = pct,
                        unit = "%",
                        measuredAtEpochMs = epochMs,
                        sourceLabel = buildSourceLabel(rec.metadata)
                    )
                }
            }
        }
        return bucketed.values
            .sortedByDescending { it.measuredAtEpochMs }
            .take(MAX_READINGS_PER_TYPE)
    }

    private suspend fun readBloodGlucoses(
        client: HealthConnectClient,
        range: TimeRangeFilter
    ): List<SyncedDeviceVital> {
        val records = readAllPages(client, BloodGlucoseRecord::class, range)
        return records.mapNotNull { rec ->
            val mgDl = round(rec.level.inMilligramsPerDeciliter * 10.0) / 10.0
            if (mgDl !in 20.0..700.0) return@mapNotNull null
            val epochMs = rec.time.toEpochMilli()
            SyncedDeviceVital(
                docId = "hc_bg_${epochMs / 1000L}",
                type = "blood-sugar",
                value = mgDl,
                unit = "mg/dL",
                measuredAtEpochMs = epochMs,
                sourceLabel = buildSourceLabel(rec.metadata)
            )
        }
            .distinctBy { it.docId }
            .sortedByDescending { it.measuredAtEpochMs }
            .take(MAX_READINGS_PER_TYPE)
    }

    private suspend fun readWeights(
        client: HealthConnectClient,
        range: TimeRangeFilter
    ): List<SyncedDeviceVital> {
        val records = readAllPages(client, WeightRecord::class, range)
        return records.mapNotNull { rec ->
            val kg = round(rec.weight.inKilograms * 10.0) / 10.0
            if (kg !in 10.0..500.0) return@mapNotNull null
            val epochMs = rec.time.toEpochMilli()
            SyncedDeviceVital(
                docId = "hc_wt_${epochMs / 1000L}",
                type = "weight",
                value = kg,
                unit = "kg",
                measuredAtEpochMs = epochMs,
                sourceLabel = buildSourceLabel(rec.metadata)
            )
        }
            .distinctBy { it.docId }
            .sortedByDescending { it.measuredAtEpochMs }
            .take(MAX_READINGS_PER_TYPE)
    }

    private fun buildSourceLabel(metadata: Metadata): String {
        val device = metadata.device
        val manufacturer = device?.manufacturer?.trim().orEmpty()
        val model = device?.model?.trim().orEmpty()
        val combinedDevice = when {
            manufacturer.isNotEmpty() && model.isNotEmpty() -> {
                if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
            }
            model.isNotEmpty() -> model
            manufacturer.isNotEmpty() -> manufacturer
            else -> ""
        }
        if (combinedDevice.isNotEmpty()) return combinedDevice.take(60)

        return friendlySourceNameForPackage(metadata.dataOrigin.packageName).take(60)
    }
}
