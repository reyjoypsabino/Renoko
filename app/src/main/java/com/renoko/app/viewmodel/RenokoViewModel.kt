package com.renoko.app.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.renoko.app.BuildConfig
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.AppUpdateChecker
import com.renoko.app.data.AppUpdateUiState
import com.renoko.app.data.AppointmentRecord
import com.renoko.app.data.DailyHealthGuidance
import com.renoko.app.data.stringsFor
import com.renoko.app.data.DoseRecord
import com.renoko.app.data.DoseScheduler
import com.renoko.app.data.DoseStatus
import com.renoko.app.data.EmergencyInfo
import com.renoko.app.data.BleMeasurementType
import com.renoko.app.data.BleWatchManager
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.data.HealthConnectAvailability
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.data.HealthConnectStatus
import com.renoko.app.data.SyncedDeviceVital
import com.renoko.app.data.HealthScopeGuard
import com.renoko.app.data.LocalPrefsStore
import com.renoko.app.data.MedicineRecord
import com.renoko.app.data.RedFlagChecker
import com.renoko.app.data.RenokoAiRepository
import com.renoko.app.data.RenokoFirestoreRepository
import com.renoko.app.data.ScannedMedicine
import com.renoko.app.data.ScheduledDose
import com.renoko.app.data.UserProfile
import com.renoko.app.data.VitalRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Date
import java.util.UUID

sealed interface ChatMessage {
    val id: String

    data class User(override val id: String, val text: String) : ChatMessage
    data class Assistant(
        override val id: String,
        val text: String,
        val basedOn: String? = null,
        val isStreaming: Boolean = false,
        val isOffTopicRefusal: Boolean = false
    ) : ChatMessage

    data class Emergency(override val id: String, val crisis: Boolean) : ChatMessage
    data class ConsentPrompt(override val id: String, val pendingQuestion: String) : ChatMessage
    data class ErrorBubble(override val id: String, val text: String) : ChatMessage
}

sealed interface DailyGuidanceState {
    data object ConsentRequired : DailyGuidanceState
    data object Loading : DailyGuidanceState
    data class Ready(val guidance: DailyHealthGuidance) : DailyGuidanceState
    data class Error(val message: String) : DailyGuidanceState
}

data class GuidedPrompt(
    val label: String,
    val prompt: String
)

data class RenokoUiState(
    val isLoading: Boolean = true,
    val profile: UserProfile? = null,
    val medicines: List<MedicineRecord> = emptyList(),
    val doseRecords: List<DoseRecord> = emptyList(),
    val todaySchedule: List<ScheduledDose> = emptyList(),
    val appointments: List<AppointmentRecord> = emptyList(),
    val vitals: List<VitalRecord> = emptyList(),
    val syncError: String? = null
)

data class SmartwatchSyncUiState(
    val status: HealthConnectStatus = HealthConnectStatus(),
    val isCheckingStatus: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncedAtMs: Long? = null,
    val lastSyncMessage: String? = null,
    val lastSyncedCountsByType: Map<String, Int> = emptyMap(),
    val missingVitalsHint: String? = null,
    val syncError: String? = null
) {
    val availability: HealthConnectAvailability get() = status.availability
    val grantedPermissions: Set<String> get() = status.grantedPermissions
    val hasAnyPermission: Boolean get() = status.hasAnyPermission
    val hasAllPermissions: Boolean get() = status.hasAllPermissions
    val grantedCount: Int get() = status.grantedCount
    val totalCount: Int get() = status.totalCount
}

class RenokoViewModel(
    private val repository: RenokoFirestoreRepository,
    private val aiRepository: RenokoAiRepository,
    private val healthConnectManager: HealthConnectManager,
    private val bleWatchManager: BleWatchManager,
    defaultFirstName: String?,
    defaultRegion: String?,
    initialLanguage: AppLanguage = AppLanguage.EN,
    private val localPrefs: LocalPrefsStore? = null
) : ViewModel() {

    private val _syncError = MutableStateFlow<String?>(null)
    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _language = MutableStateFlow(initialLanguage)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _waterGlasses = MutableStateFlow(0)
    val waterGlasses: StateFlow<Int> = _waterGlasses.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _dailyGuidance = MutableStateFlow<DailyGuidanceState>(DailyGuidanceState.ConsentRequired)
    val dailyGuidance: StateFlow<DailyGuidanceState> = _dailyGuidance.asStateFlow()

    private val _smartwatchState = MutableStateFlow(SmartwatchSyncUiState())
    val smartwatchState: StateFlow<SmartwatchSyncUiState> = _smartwatchState.asStateFlow()

    val bleWatchState: StateFlow<BleWatchUiState> = bleWatchManager.state

    private val _configuredUpdateRepo = MutableStateFlow(resolveActiveUpdateRepo())
    val configuredUpdateRepo: StateFlow<String> = _configuredUpdateRepo.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateUiState>(
        if (resolveActiveUpdateRepo().isBlank()) AppUpdateUiState.NotConfigured else AppUpdateUiState.Idle
    )
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private var guidanceJob: Job? = null
    private var guidanceLoadedOnce = false
    private var smartwatchAutoSyncedOnce = false
    private val autoCleanedAppointmentIds = mutableSetOf<String>()

    private fun resolveActiveUpdateRepo(): String {
        val buildRepo = AppUpdateChecker.normalizeRepoSlug(BuildConfig.UPDATE_REPO)
        if (!buildRepo.isNullOrBlank()) return buildRepo
        return AppUpdateChecker.normalizeRepoSlug(localPrefs?.getCustomUpdateRepo()).orEmpty()
    }

    fun setLanguage(newLanguage: AppLanguage) {
        if (_language.value == newLanguage) return
        _language.value = newLanguage
    }

    private val profileFlow = repository.observeProfile()
        .catch { e -> handleStreamError(e, "profile"); emit(null) }

    private val medicinesFlow = repository.observeMedicines()
        .catch { e -> handleStreamError(e, "medicines"); emit(emptyList()) }

    private val dosesFlow = repository.observeDoses()
        .catch { e -> handleStreamError(e, "doses"); emit(emptyList()) }

    private val appointmentsFlow = repository.observeAppointments()
        .catch { e -> handleStreamError(e, "appointments"); emit(emptyList()) }

    private val vitalsFlow = repository.observeVitals()
        .catch { e -> handleStreamError(e, "vitals"); emit(emptyList()) }

    val uiState: StateFlow<RenokoUiState> = combine(
        profileFlow,
        medicinesFlow,
        dosesFlow,
        appointmentsFlow,
        vitalsFlow
    ) { profile, medicines, doses, appointments, vitals ->
        RenokoUiState(
            isLoading = false,
            profile = profile,
            medicines = medicines,
            doseRecords = doses,
            todaySchedule = DoseScheduler.buildTodaySchedule(medicines, doses),
            appointments = appointments,
            vitals = vitals,
            syncError = _syncError.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RenokoUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(defaultFirstName, defaultRegion)
                .onFailure { _actionError.value = it.localizedMessage }
        }
        viewModelScope.launch {
            repository.observeTodayWater()
                .catch { e -> handleStreamError(e, "water"); emit(0) }
                .collect { savedGlasses ->
                    _waterGlasses.value = savedGlasses
                }
        }
        viewModelScope.launch {
            uiState.collect { state ->
                if (state.isLoading || state.profile == null) return@collect
                if (!smartwatchAutoSyncedOnce && state.profile.onboardedAt != null) {
                    smartwatchAutoSyncedOnce = true
                    refreshSmartwatchStatus(autoSyncIfConnected = true)
                }
                val nowMs = System.currentTimeMillis()
                val expiredAppointments = state.appointments.filter { appt ->
                    appt.id.isNotBlank() &&
                        appt.isPast(nowMs) &&
                        appt.id !in autoCleanedAppointmentIds
                }
                if (expiredAppointments.isNotEmpty()) {
                    expiredAppointments.forEach { appt ->
                        autoCleanedAppointmentIds += appt.id
                        launch { repository.deleteAppointment(appt.id) }
                    }
                }
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(2_000L)
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        val repo = resolveActiveUpdateRepo()
        _configuredUpdateRepo.value = repo
        if (repo.isBlank()) {
            _updateState.value = AppUpdateUiState.NotConfigured
            return
        }
        if (_updateState.value is AppUpdateUiState.Checking) return
        if (manual) {
            _updateState.value = AppUpdateUiState.Checking
        }
        viewModelScope.launch {
            val result = AppUpdateChecker.fetchLatestRelease(repo)
            result.onSuccess { release ->
                val installed = BuildConfig.VERSION_NAME
                if (release != null && AppUpdateChecker.isNewerVersion(release.tagName, installed)) {
                    val dismissedTag = localPrefs?.getDismissedUpdateTag()
                    _updateState.value = AppUpdateUiState.UpdateAvailable(
                        installedVersion = installed,
                        release = release,
                        isDismissedForBanner = !manual && dismissedTag == release.tagName
                    )
                } else {
                    _updateState.value = AppUpdateUiState.UpToDate(
                        installedVersion = installed,
                        checkedAtMs = System.currentTimeMillis()
                    )
                }
            }.onFailure { err ->
                if (manual) {
                    _updateState.value = AppUpdateUiState.Error(
                        err.localizedMessage ?: "Could not check for updates. Check your internet connection."
                    )
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        val current = _updateState.value as? AppUpdateUiState.UpdateAvailable ?: return
        localPrefs?.setDismissedUpdateTag(current.release.tagName)
        _updateState.value = current.copy(isDismissedForBanner = true)
    }

    fun saveCustomUpdateRepo(rawRepo: String): Boolean {
        val clean = AppUpdateChecker.normalizeRepoSlug(rawRepo) ?: return false
        localPrefs?.setCustomUpdateRepo(clean)
        _configuredUpdateRepo.value = clean
        checkForUpdates(manual = true)
        return true
    }

    fun refreshSmartwatchStatus(autoSyncIfConnected: Boolean = false) {
        bleWatchManager.refreshAvailability()
        viewModelScope.launch {
            _smartwatchState.update { it.copy(isCheckingStatus = true) }
            val status = healthConnectManager.getStatus()
            _smartwatchState.update {
                it.copy(
                    status = status,
                    isCheckingStatus = false
                )
            }
            if (autoSyncIfConnected && status.availability == HealthConnectAvailability.AVAILABLE && status.hasAnyPermission) {
                syncSmartwatchVitals(silentIfNoNew = true)
            }
        }
    }

    fun refreshBleWatchStatus() = bleWatchManager.refreshAvailability()

    fun startBleWatchScan() = bleWatchManager.startScan()

    fun stopBleWatchScan() = bleWatchManager.stopScan()

    fun connectBleWatch(watch: DiscoveredBleWatch) = bleWatchManager.connect(watch)

    fun disconnectBleWatch() = bleWatchManager.disconnect()

    fun triggerBleMeasurement(type: BleMeasurementType) = bleWatchManager.triggerMeasurement(type)

    fun stopBleMeasurement() = bleWatchManager.stopActiveMeasurement()

    fun saveLiveBleHeartRate() = saveLiveBleVitals()

    fun saveLiveBleVitals() {
        val snapshot = bleWatchState.value
        if (!snapshot.hasAnyLiveVital || snapshot.isSavingReading) return
        val watchName = snapshot.connectedWatchName?.trim()?.takeIf { it.isNotEmpty() } ?: "Smartwatch"
        val nowMs = System.currentTimeMillis()
        val epochSec = nowMs / 1000L
        val sourceLabel = "$watchName (Bluetooth)"

        val toSave = mutableListOf<SyncedDeviceVital>()
        val summaryParts = mutableListOf<String>()

        snapshot.liveHeartRateBpm?.let { bpm ->
            toSave += SyncedDeviceVital(
                docId = "ble_hr_$epochSec",
                type = "heart-rate",
                value = bpm.toDouble(),
                unit = "bpm",
                measuredAtEpochMs = nowMs,
                sourceLabel = sourceLabel
            )
            summaryParts += "$bpm bpm"
        }
        snapshot.liveSpO2Percent?.let { spo2 ->
            toSave += SyncedDeviceVital(
                docId = "ble_spo2_$epochSec",
                type = "blood-oxygen",
                value = spo2,
                unit = "%",
                measuredAtEpochMs = nowMs,
                sourceLabel = sourceLabel
            )
            summaryParts += "SpO2 ${if (spo2 % 1.0 == 0.0) spo2.toInt().toString() else spo2.toString()}%"
        }
        if (snapshot.liveBpSystolic != null && snapshot.liveBpDiastolic != null) {
            toSave += SyncedDeviceVital(
                docId = "ble_bp_$epochSec",
                type = "blood-pressure",
                systolic = snapshot.liveBpSystolic,
                diastolic = snapshot.liveBpDiastolic,
                unit = "mmHg",
                measuredAtEpochMs = nowMs,
                sourceLabel = sourceLabel
            )
            summaryParts += "BP ${snapshot.liveBpSystolic}/${snapshot.liveBpDiastolic}"
        }
        snapshot.liveWeightKg?.let { kg ->
            toSave += SyncedDeviceVital(
                docId = "ble_wt_$epochSec",
                type = "weight",
                value = kg,
                unit = "kg",
                measuredAtEpochMs = nowMs,
                sourceLabel = sourceLabel
            )
            summaryParts += "$kg kg"
        }
        snapshot.liveGlucoseMgDl?.let { mgDl ->
            toSave += SyncedDeviceVital(
                docId = "ble_bg_$epochSec",
                type = "blood-sugar",
                value = mgDl,
                unit = "mg/dL",
                measuredAtEpochMs = nowMs,
                sourceLabel = sourceLabel
            )
            summaryParts += "${if (mgDl % 1.0 == 0.0) mgDl.toInt().toString() else mgDl.toString()} mg/dL"
        }

        if (toSave.isEmpty()) return

        bleWatchManager.setSavingState(saving = true, error = null)
        viewModelScope.launch {
            val existingIds = uiState.value.vitals.map { it.id }.toSet()
            repository.saveDeviceVitals(toSave, existingIds)
                .onSuccess {
                    bleWatchManager.setSavingState(
                        saving = false,
                        message = "Saved ${summaryParts.joinToString(", ")} from $watchName to your Vitals.",
                        error = null
                    )
                }
                .onFailure { err ->
                    bleWatchManager.setSavingState(
                        saving = false,
                        error = err.localizedMessage ?: "Could not save smartwatch readings."
                    )
                }
        }
    }

    override fun onCleared() {
        bleWatchManager.release()
        super.onCleared()
    }

    fun onHealthConnectPermissionsResult(granted: Set<String>) {
        val relevant = granted.intersect(HealthConnectManager.REQUIRED_PERMISSIONS)
        _smartwatchState.update { current ->
            current.copy(
                status = current.status.copy(
                    availability = HealthConnectAvailability.AVAILABLE,
                    grantedPermissions = relevant
                ),
                syncError = if (relevant.isEmpty()) {
                    "No smartwatch vital permissions were allowed. You can allow them anytime in Health Connect."
                } else null,
                lastSyncMessage = null
            )
        }
        if (relevant.isNotEmpty()) {
            syncSmartwatchVitals(silentIfNoNew = false)
        }
    }

    fun syncSmartwatchVitals(silentIfNoNew: Boolean = false) {
        if (_smartwatchState.value.isSyncing) return
        viewModelScope.launch {
            _smartwatchState.update {
                it.copy(isSyncing = true, syncError = null, lastSyncMessage = null)
            }
            val status = healthConnectManager.getStatus()
            _smartwatchState.update { it.copy(status = status) }

            if (status.availability != HealthConnectAvailability.AVAILABLE) {
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        syncError = if (status.availability == HealthConnectAvailability.UPDATE_REQUIRED) {
                            "Install or update Health Connect to sync vitals from your smartwatch."
                        } else {
                            "Health Connect is not available on this phone."
                        }
                    )
                }
                return@launch
            }

            if (!status.hasAnyPermission) {
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        syncError = "Allow at least one vital in Health Connect first."
                    )
                }
                return@launch
            }

            val readResult = healthConnectManager.readRecentVitals(daysBack = 30L)
            val readings = readResult.getOrElse { err ->
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        syncError = err.localizedMessage ?: "Could not read vitals from Health Connect."
                    )
                }
                return@launch
            }

            val countsByType = readings.groupingBy { it.type }.eachCount()
            val spo2Permission = HealthConnectManager.VITAL_PERMISSIONS
                .firstOrNull { it.vitalType == "blood-oxygen" }?.permission
            val spo2Allowed = spo2Permission != null && spo2Permission in status.grantedPermissions
            val spo2Count = countsByType["blood-oxygen"] ?: 0

            val missingHint = when {
                spo2Allowed && spo2Count == 0 ->
                    "No SpO2 (blood oxygen) readings were found in Health Connect. On Aolon Curve / Da Fit watches, check Health Connect → App permissions → Da Fit and allow Oxygen saturation—or use the Bluetooth tab's Measure SpO2 button (some Da Fit versions only export Heart rate & Steps)."
                !spo2Allowed && status.hasAnyPermission ->
                    "Blood oxygen (SpO2) read permission is off. Tap Allow all vitals to let Renoko read SpO2 from Health Connect."
                else -> null
            }

            if (readings.isEmpty()) {
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncedAtMs = System.currentTimeMillis(),
                        lastSyncedCountsByType = emptyMap(),
                        missingVitalsHint = missingHint,
                        lastSyncMessage = if (silentIfNoNew) null else {
                            "Connected to Health Connect. No smartwatch vital readings were found in the last 30 days yet."
                        }
                    )
                }
                return@launch
            }

            val existingIds = uiState.value.vitals.map { it.id }.toSet()
            val saveResult = repository.saveDeviceVitals(readings, existingIds)
            saveResult.onSuccess { importedCount ->
                val breakdown = buildList {
                    countsByType["heart-rate"]?.let { add("Heart rate: $it") }
                    countsByType["blood-oxygen"]?.let { add("SpO2: $it") }
                    countsByType["blood-pressure"]?.let { add("BP: $it") }
                    countsByType["weight"]?.let { add("Weight: $it") }
                    countsByType["blood-sugar"]?.let { add("Blood sugar: $it") }
                }.joinToString(" · ")
                val message = when {
                    importedCount == 1 -> "Synced 1 new reading ($breakdown)."
                    importedCount > 1 -> "Synced $importedCount new readings ($breakdown)."
                    silentIfNoNew -> null
                    else -> "Up to date ($breakdown found in Health Connect)."
                }
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncedAtMs = System.currentTimeMillis(),
                        lastSyncedCountsByType = countsByType,
                        missingVitalsHint = missingHint,
                        lastSyncMessage = message,
                        syncError = null
                    )
                }
            }.onFailure { err ->
                _smartwatchState.update {
                    it.copy(
                        isSyncing = false,
                        syncError = err.localizedMessage ?: "Could not save smartwatch readings."
                    )
                }
            }
        }
    }

    private fun handleStreamError(error: Throwable, what: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        _syncError.value = "Could not sync $what: ${root.localizedMessage ?: "Check connection"}"
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun incrementWater() {
        val previous = _waterGlasses.value
        val next = (previous + 1).coerceAtMost(20)
        if (next == previous) return
        _waterGlasses.value = next
        val today = LocalDate.now().toString()
        viewModelScope.launch {
            repository.saveWaterGlasses(today, next)
                .onFailure {
                    _waterGlasses.value = previous
                    _actionError.value = it.localizedMessage ?: "Could not save water intake."
                }
        }
    }

    fun markDose(dose: ScheduledDose, state: String, snoozeMinutes: Long? = null) {
        viewModelScope.launch {
            repository.recordDose(dose.medicineId, dose.date, dose.time, state, snoozeMinutes)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save dose status." }
        }
    }

    fun addMedicine(
        name: String,
        strength: String,
        form: String,
        amount: String,
        food: String,
        times: List<String>,
        pillsLeft: Int?,
        notes: String?,
        endDate: String? = null,
        fromScan: Boolean = false,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.addMedicine(name, strength, form, amount, food, times, pillsLeft, notes, endDate, fromScan)
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save medicine." }
        }
    }

    fun scanPrescription(
        bitmap: Bitmap,
        onResult: (Result<List<ScannedMedicine>>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val meds = aiRepository.scanPrescription(bitmap, language = _language.value)
                onResult(Result.success(meds))
            } catch (e: TimeoutCancellationException) {
                Log.e("ScanPrescription", "Prescription scan timed out", e)
                onResult(Result.failure(Exception("Reading the photo timed out. Try again in brighter light or type the details below.")))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ScanPrescription", "Prescription scan failed", e)
                onResult(Result.failure(e))
            }
        }
    }

    fun saveScannedMedicines(
        medicines: List<ScannedMedicine>,
        onSuccess: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            var savedCount = 0
            val today = LocalDate.now()
            for (med in medicines) {
                val cleanName = med.name.trim()
                val cleanStrength = med.strength.trim()
                val displayName = if (cleanStrength.isNotEmpty() && !cleanName.contains(cleanStrength, ignoreCase = true)) {
                    "$cleanName $cleanStrength"
                } else {
                    cleanName
                }
                val endDate = med.durationDays?.let { today.plusDays((it - 1).coerceAtLeast(0).toLong()).toString() }
                val res = repository.addMedicine(
                    name = displayName,
                    strength = cleanStrength,
                    form = med.form.trim().ifEmpty { "tablet" },
                    amount = med.amount.trim(),
                    food = med.food,
                    times = med.times,
                    pillsLeft = med.quantity,
                    notes = null,
                    endDate = endDate,
                    fromScan = med.source.isNotEmpty()
                )
                if (res.isSuccess) {
                    savedCount++
                } else {
                    val msg = res.exceptionOrNull()?.localizedMessage ?: "Could not save medicine."
                    _actionError.value = msg
                    onError(msg)
                    return@launch
                }
            }
            onSuccess(savedCount)
        }
    }

    fun toggleMedicineReminders(medicineId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setMedicineReminders(medicineId, enabled)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not update reminder." }
        }
    }

    fun markMedicineCompleted(medicineId: String) {
        viewModelScope.launch {
            repository.markMedicineCompleted(medicineId)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not mark medicine as completed." }
        }
    }

    fun refillMedicine(medicineId: String, pillsLeft: Int?, durationDays: Int? = null) {
        val endDate = durationDays?.takeIf { it > 0 }?.let {
            LocalDate.now().plusDays((it - 1).coerceAtLeast(0).toLong()).toString()
        }
        viewModelScope.launch {
            repository.refillMedicine(medicineId, pillsLeft, endDate)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not restart prescription." }
        }
    }

    fun deleteMedicine(medicineId: String) {
        viewModelScope.launch {
            repository.deleteMedicine(medicineId)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not remove medicine." }
        }
    }

    fun addAppointment(
        doctor: String,
        reason: String?,
        place: String?,
        startsAt: Date,
        reminder: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.addAppointment(doctor, reason, place, startsAt, reminder)
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save check-up." }
        }
    }

    fun deleteAppointment(id: String) {
        viewModelScope.launch {
            repository.deleteAppointment(id)
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not remove check-up." }
        }
    }

    fun clearPastAppointments() {
        val nowMs = System.currentTimeMillis()
        val pastIds = uiState.value.appointments.filter { it.id.isNotBlank() && it.isPast(nowMs) }.map { it.id }
        if (pastIds.isEmpty()) return
        viewModelScope.launch {
            pastIds.forEach { id ->
                repository.deleteAppointment(id)
                    .onFailure { _actionError.value = it.localizedMessage ?: "Could not remove past check-up." }
            }
        }
    }

    fun addBloodPressure(systolic: Int, diastolic: Int, pulse: Int?, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addBloodPressure(systolic, diastolic, pulse)
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save reading." }
        }
    }

    fun addSingleVital(type: String, value: Double, unit: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addSingleVital(type, value, unit)
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save reading." }
        }
    }

    fun saveConsent(aiConsent: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveConsent(aiConsent)
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save consent." }
        }
    }

    fun completeOnboarding(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.completeOnboarding()
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not complete setup." }
        }
    }

    fun updateProfile(
        firstName: String? = null,
        region: String? = null,
        birthDate: String? = null,
        updateBirthDate: Boolean = false,
        sex: String? = null,
        updateSex: Boolean = false,
        aiConsent: Boolean? = null,
        emergency: EmergencyInfo? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.updateProfile(
                firstName = firstName,
                region = region,
                birthDate = birthDate,
                updateBirthDate = updateBirthDate,
                sex = sex,
                updateSex = updateSex,
                aiConsent = aiConsent,
                emergency = emergency
            )
                .onSuccess { onDone() }
                .onFailure { _actionError.value = it.localizedMessage ?: "Could not save profile." }
        }
    }

    // ---------- Daily AI Health Guidance (Consent-Gated) ----------

    fun refreshDailyGuidance() {
        val snapshot = uiState.value
        if (snapshot.profile?.aiConsent != true) {
            _dailyGuidance.value = DailyGuidanceState.ConsentRequired
            return
        }
        guidanceJob?.cancel()
        guidanceJob = viewModelScope.launch {
            _dailyGuidance.value = DailyGuidanceState.Loading
            try {
                val contextSummary = aiRepository.buildContextSummary(
                    profile = snapshot.profile,
                    medicines = snapshot.medicines,
                    doses = snapshot.todaySchedule,
                    vitals = snapshot.vitals,
                    appointments = snapshot.appointments,
                    waterGlasses = _waterGlasses.value,
                    activeScreen = "Today"
                )
                val guidance = aiRepository.generateDailyGuidance(contextSummary, language = _language.value)
                _dailyGuidance.value = DailyGuidanceState.Ready(guidance)
            } catch (e: TimeoutCancellationException) {
                Log.w("DailyGuidance", "Daily guidance timed out", e)
                _dailyGuidance.value = DailyGuidanceState.Error("Guidance took too long to load. Tap Refresh to try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("DailyGuidance", "Daily guidance failed (cause=${e.cause})", e)
                _dailyGuidance.value = DailyGuidanceState.Error("Could not load today's health tip right now. Tap Refresh to try again.")
            }
        }
    }

    fun enableAiConsentAndLoadGuidance() {
        viewModelScope.launch {
            _dailyGuidance.value = DailyGuidanceState.Loading
            repository.updateProfile(aiConsent = true)
                .onSuccess {
                    guidanceLoadedOnce = true
                    val snapshot = uiState.value
                    val contextSummary = aiRepository.buildContextSummary(
                        profile = snapshot.profile?.copy(aiConsent = true),
                        medicines = snapshot.medicines,
                        doses = snapshot.todaySchedule,
                        vitals = snapshot.vitals,
                        appointments = snapshot.appointments,
                        waterGlasses = _waterGlasses.value,
                        activeScreen = "Today"
                    )
                    try {
                        val guidance = aiRepository.generateDailyGuidance(contextSummary, language = _language.value)
                        _dailyGuidance.value = DailyGuidanceState.Ready(guidance)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("DailyGuidance", "Daily guidance failed after consent (cause=${e.cause})", e)
                        _dailyGuidance.value = DailyGuidanceState.Error("AI guidance is now on. Tap Refresh to load today's tip.")
                    }
                }
                .onFailure {
                    _dailyGuidance.value = DailyGuidanceState.ConsentRequired
                    _actionError.value = it.localizedMessage ?: "Could not turn on AI guidance right now."
                }
        }
    }

    // ---------- Ask Renoko (Red-Flag Safety + Firebase AI Logic) ----------

    fun showUrgentCardInChat() {
        _chatMessages.update { it + ChatMessage.Emergency(UUID.randomUUID().toString(), crisis = false) }
    }

    fun clearChat() {
        if (!_isAiBusy.value) {
            _chatMessages.value = emptyList()
        }
    }

    fun sendChatMessage(rawText: String, sourceScreen: String? = null) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || _isAiBusy.value) return

        val userMsg = ChatMessage.User(UUID.randomUUID().toString(), trimmed)
        _chatMessages.update { it + userMsg }

        // Step 1: Rule-based red-flag check runs immediately on device before any AI call.
        val flags = RedFlagChecker.check(trimmed)
        if (flags.urgent) {
            _chatMessages.update {
                it + ChatMessage.Emergency(UUID.randomUUID().toString(), crisis = flags.crisis)
            }
            return
        }

        // Step 2: Health-only guardrail blocks clearly non-health requests immediately on device.
        if (HealthScopeGuard.isClearlyOffTopic(trimmed)) {
            _chatMessages.update {
                it + ChatMessage.Assistant(
                    id = UUID.randomUUID().toString(),
                    text = HealthScopeGuard.offTopicMessageFor(_language.value),
                    basedOn = null,
                    isStreaming = false,
                    isOffTopicRefusal = true
                )
            }
            return
        }

        // Step 3: Require explicit per-user AI consent before sending de-identified context.
        val consented = uiState.value.profile?.aiConsent == true
        if (!consented) {
            _chatMessages.update {
                it + ChatMessage.ConsentPrompt(UUID.randomUUID().toString(), pendingQuestion = trimmed)
            }
            return
        }

        askGemini(trimmed, sourceScreen)
    }

    fun acceptAiConsentAndSend(promptId: String, pendingQuestion: String) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            val result = repository.updateProfile(aiConsent = true)
            _isAiBusy.value = false
            if (result.isSuccess) {
                _chatMessages.update { list -> list.filterNot { it.id == promptId } }
                askGemini(pendingQuestion, sourceScreen = "Ask")
            } else {
                _chatMessages.update {
                    it + ChatMessage.ErrorBubble(
                        UUID.randomUUID().toString(),
                        "Could not turn on AI help right now. Check your connection and try again."
                    )
                }
            }
        }
    }

    fun declineAiConsent(promptId: String) {
        _chatMessages.update { list ->
            list.filterNot { it.id == promptId } + ChatMessage.Assistant(
                id = UUID.randomUUID().toString(),
                text = "Okay, AI help stays off. You can turn it on any time in Profile. The Emergency button always works."
            )
        }
    }

    private fun askGemini(question: String, sourceScreen: String? = null) {
        viewModelScope.launch {
            _isAiBusy.value = true
            val replyId = UUID.randomUUID().toString()
            val snapshot = uiState.value
            val contextSummary = aiRepository.buildContextSummary(
                profile = snapshot.profile,
                medicines = snapshot.medicines,
                doses = snapshot.todaySchedule,
                vitals = snapshot.vitals,
                appointments = snapshot.appointments,
                waterGlasses = _waterGlasses.value,
                activeScreen = sourceScreen ?: "Ask"
            )
            val basedOnText = if (contextSummary.usedKinds.isNotEmpty()) {
                val list = contextSummary.usedKinds
                val joined = if (list.size == 1) list[0]
                else "${list.dropLast(1).joinToString(", ")} and ${list.last()}"
                "Based on $joined saved in Renoko."
            } else null

            val rawMessages = _chatMessages.value
            val historyPairs = buildList {
                var i = 0
                while (i < rawMessages.size - 1) {
                    val msg = rawMessages[i]
                    val next = rawMessages.getOrNull(i + 1)
                    if (msg is ChatMessage.User && next is ChatMessage.Assistant && next.isOffTopicRefusal) {
                        i += 2
                        continue
                    }
                    when (msg) {
                        is ChatMessage.User -> add(true to msg.text)
                        is ChatMessage.Assistant -> if (!msg.isOffTopicRefusal) add(false to msg.text)
                        else -> Unit
                    }
                    i++
                }
            }

            val activeLanguage = _language.value
            val thinkingText = stringsFor(activeLanguage).thinking
            _chatMessages.update {
                it + ChatMessage.Assistant(id = replyId, text = thinkingText, isStreaming = true)
            }

            try {
                val finalReply = aiRepository.streamReply(
                    userMessage = question,
                    history = historyPairs,
                    context = contextSummary,
                    language = activeLanguage,
                    onChunk = { accumulated ->
                        val offTopic = HealthScopeGuard.isOffTopicRefusalReply(accumulated)
                        _chatMessages.update { list ->
                            list.map { item ->
                                if (item.id == replyId) {
                                    ChatMessage.Assistant(
                                        id = replyId,
                                        text = accumulated,
                                        basedOn = if (offTopic) null else basedOnText,
                                        isStreaming = true,
                                        isOffTopicRefusal = offTopic
                                    )
                                } else item
                            }
                        }
                    }
                )
                val cleanReply = finalReply.trim()
                val offTopicFinal = HealthScopeGuard.isOffTopicRefusalReply(cleanReply)
                _chatMessages.update { list ->
                    list.map { item ->
                        if (item.id == replyId) {
                            if (cleanReply.isNotEmpty()) {
                                ChatMessage.Assistant(
                                    id = replyId,
                                    text = cleanReply,
                                    basedOn = if (offTopicFinal) null else basedOnText,
                                    isStreaming = false,
                                    isOffTopicRefusal = offTopicFinal
                                )
                            } else {
                                ChatMessage.ErrorBubble(
                                    id = replyId,
                                    text = "Renoko returned an empty reply. Please try asking again."
                                )
                            }
                        } else item
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("AskRenoko", "AI generation timed out", e)
                replaceWithError(replyId, "That took too long. Please try again. If this feels urgent, tap Emergency.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AskRenoko", "AI generation failed", e)
                replaceWithError(
                    replyId,
                    e.localizedMessage ?: "Could not reach Renoko AI right now. If this feels urgent, tap Emergency."
                )
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    private fun replaceWithError(id: String, message: String) {
        _chatMessages.update { list ->
            list.map { if (it.id == id) ChatMessage.ErrorBubble(id, message) else it }
        }
    }
}

fun buildPersonalizedStarters(uiState: RenokoUiState, waterGlasses: Int): List<GuidedPrompt> {
    val starters = mutableListOf<GuidedPrompt>()
    val overdue = uiState.todaySchedule.firstOrNull { it.status == DoseStatus.MISSED }
    val nextDose = uiState.todaySchedule.firstOrNull { it.status == DoseStatus.NEXT }
    val nowMs = System.currentTimeMillis()
    val upcomingCheckup = uiState.appointments
        .filter { (it.startsAt?.toDate()?.time ?: nowMs) >= nowMs - 3_600_000L }
        .minByOrNull { it.startsAt?.toDate()?.time ?: Long.MAX_VALUE }

    when {
        overdue != null -> starters.add(
            GuidedPrompt(
                label = "Overdue dose help",
                prompt = "My ${overdue.medicineName} dose is overdue. What general safety steps should I follow, and when should I ask my pharmacist?"
            )
        )
        nextDose != null -> starters.add(
            GuidedPrompt(
                label = "Review today's meds",
                prompt = "Can you review my medicines, food timing, and remaining doses for today so I stay on track?"
            )
        )
        uiState.medicines.isNotEmpty() -> starters.add(
            GuidedPrompt(
                label = "Medicine & food tips",
                prompt = "Can you give me plain-language reminders about my saved medicines and food timing?"
            )
        )
        else -> starters.add(
            GuidedPrompt(
                label = "Add or scan meds",
                prompt = "How can I scan my prescription or add medicines in Renoko to get started?"
            )
        )
    }

    if (uiState.medicines.isNotEmpty()) {
        starters.add(
            GuidedPrompt(
                label = "What are my meds for?",
                prompt = "Can you explain in plain words what each of my saved medicines is commonly used for?"
            )
        )
    }

    if (uiState.vitals.isNotEmpty()) {
        starters.add(
            GuidedPrompt(
                label = "Explain my readings",
                prompt = "Can you explain my latest vital readings in plain words and what patterns are useful to share with my doctor?"
            )
        )
    } else {
        starters.add(
            GuidedPrompt(
                label = "How to track vitals",
                prompt = "Which vitals should I track in Renoko, and how do I take an accurate reading at home?"
            )
        )
    }

    if (upcomingCheckup != null) {
        starters.add(
            GuidedPrompt(
                label = "Prep for my check-up",
                prompt = "Help me prepare a short checklist of questions and health notes to bring to my upcoming check-up."
            )
        )
    }

    if (waterGlasses < 6) {
        starters.add(
            GuidedPrompt(
                label = "Stay hydrated today",
                prompt = "I have logged $waterGlasses glasses of water today. What are simple ways to stay safely hydrated?"
            )
        )
    }

    if (starters.size < 4) {
        starters.add(
            GuidedPrompt(
                label = "Guide me in Renoko",
                prompt = "Walk me through the best way to use Renoko each day for my medicines, vitals, and check-ups."
            )
        )
    }

    return starters.take(4)
}

fun buildFollowUpPrompts(messages: List<ChatMessage>, uiState: RenokoUiState): List<GuidedPrompt> {
    val last = messages.lastOrNull() as? ChatMessage.Assistant ?: return emptyList()
    if (last.isStreaming) return emptyList()
    if (last.isOffTopicRefusal) {
        return listOf(
            GuidedPrompt(
                label = "Gentle home remedies",
                prompt = "What simple, safe home remedies can help with mild everyday discomfort like a headache or sore throat?"
            ),
            GuidedPrompt(
                label = "Review my health plan",
                prompt = "Can you review my medicines, readings, and check-ups saved in Renoko?"
            )
        )
    }
    return listOf(
        GuidedPrompt(
            label = "Gentle home remedies",
            prompt = "Are there any gentle, safe home remedies or comfort steps I can try at home for this?"
        ),
        GuidedPrompt(
            label = "Questions for my doctor",
            prompt = "Based on what we just talked about, what 3 short questions should I ask my doctor or pharmacist?"
        ),
        GuidedPrompt(
            label = "Warning signs to watch",
            prompt = "What warning signs should I watch for that mean I should seek medical care right away?"
        )
    )
}
