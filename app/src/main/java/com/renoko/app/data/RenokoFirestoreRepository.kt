package com.renoko.app.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.renoko.app.R
import com.renoko.app.firebase.OperationType
import com.renoko.app.firebase.handleFirestoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

class RenokoFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMedicines(): Flow<List<MedicineRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/medicines"
        emitAll(
            userDoc(uid).collection("medicines").snapshots()
                .map { snap ->
                    snap.toObjects(MedicineRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDoses(): Flow<List<DoseRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/doses"
        val sinceDate = LocalDate.now().minusDays(8).toString()
        emitAll(
            userDoc(uid).collection("doses")
                .whereGreaterThanOrEqualTo("date", sinceDate)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DoseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAppointments(): Flow<List<AppointmentRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/appointments"
        emitAll(
            userDoc(uid).collection("appointments")
                .orderBy("startsAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppointmentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeVitals(): Flow<List<VitalRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/vitals"
        emitAll(
            userDoc(uid).collection("vitals")
                .orderBy("measuredAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VitalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeTodayWater(date: String = LocalDate.now().toString()): Flow<Int> = flow {
        val uid = requireUserId()
        val path = "users/$uid/waterLogs/$date"
        emitAll(
            userDoc(uid).collection("waterLogs").document(date).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        (snap.get("glasses") as? Number)?.toInt()?.coerceIn(0, 20) ?: 0
                    } else 0
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, op, path)
        }
    }

    suspend fun ensureProfileExists(defaultFirstName: String?, regionCode: String?): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "aiConsent" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val cleanName = defaultFirstName?.trim()?.take(50)
                if (!cleanName.isNullOrBlank()) payload["firstName"] = cleanName
                val cleanRegion = regionCode?.uppercase()?.takeIf { Regex("^[A-Z]{2}$").matches(it) }
                if (cleanRegion != null) payload["region"] = cleanRegion
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveConsent(aiConsent: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "aiConsent" to aiConsent,
                    "dataConsentAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun completeOnboarding(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "onboardedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        firstName: String? = null,
        region: String? = null,
        birthDate: String? = null,
        updateBirthDate: Boolean = false,
        sex: String? = null,
        updateSex: Boolean = false,
        aiConsent: Boolean? = null,
        emergency: EmergencyInfo? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any?>("updatedAt" to FieldValue.serverTimestamp())
            if (firstName != null) updates["firstName"] = firstName.trim().take(50)
            if (region != null && Regex("^[A-Z]{2}$").matches(region.uppercase())) {
                updates["region"] = region.uppercase()
            }
            if (updateBirthDate) {
                val cleanDob = birthDate?.trim()?.takeIf { Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(it) }
                updates["birthDate"] = cleanDob
            }
            if (updateSex) {
                val cleanSex = sex?.trim()?.lowercase()?.takeIf { it in listOf("female", "male", "other") }
                updates["sex"] = cleanSex
            }
            if (aiConsent != null) updates["aiConsent"] = aiConsent
            if (emergency != null) {
                val emMap = mutableMapOf<String, Any?>(
                    "contacts" to emergency.contacts.take(10).map {
                        mapOf("name" to it.name, "relation" to it.relation, "phone" to it.phone)
                    }
                )
                if (!emergency.allergies.isNullOrBlank()) emMap["allergies"] = emergency.allergies.trim().take(500)
                if (!emergency.conditions.isNullOrBlank()) emMap["conditions"] = emergency.conditions.trim().take(500)
                if (!emergency.bloodType.isNullOrBlank()) emMap["bloodType"] = emergency.bloodType.trim().take(5)
                updates["emergency"] = emMap
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMedicine(
        name: String,
        strength: String,
        form: String,
        amount: String,
        food: String,
        times: List<String>,
        pillsLeft: Int?,
        notes: String?,
        endDate: String? = null,
        fromScan: Boolean = false
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medicines"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Medicine name is required." }
            val validTimes = times.filter { Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$").matches(it) }
                .distinct().sorted().take(8)
            require(validTimes.isNotEmpty()) { "At least one valid schedule time (HH:mm) is required." }
            val safeFood = if (food in listOf("any", "with", "without")) food else "any"

            val ref = userDoc(uid).collection("medicines").document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "strength" to strength.trim().take(50),
                "form" to form.trim().take(30),
                "amount" to amount.trim().take(60),
                "food" to safeFood,
                "times" to validTimes,
                "startDate" to LocalDate.now().toString(),
                "remindersOn" to true,
                "fromScan" to fromScan,
                "timeZone" to ZoneId.systemDefault().id.take(64),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!endDate.isNullOrBlank() && Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(endDate)) {
                payload["endDate"] = endDate
            }
            if (!notes.isNullOrBlank()) payload["notes"] = notes.trim().take(500)
            if (pillsLeft != null && pillsLeft >= 0) payload["pillsLeft"] = pillsLeft

            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setMedicineReminders(medicineId: String, enabled: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medicines/$medicineId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("medicines").document(medicineId)
            path = ref.path
            ref.update(
                mapOf(
                    "remindersOn" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMedicineCompleted(medicineId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medicines/$medicineId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("medicines").document(medicineId)
            path = ref.path
            ref.update(
                mapOf(
                    "pillsLeft" to 0,
                    "endDate" to LocalDate.now().toString(),
                    "remindersOn" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun refillMedicine(
        medicineId: String,
        pillsLeft: Int?,
        endDate: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medicines/$medicineId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("medicines").document(medicineId)
            path = ref.path
            val safePills = pillsLeft?.takeIf { it > 0 }
            val safeEnd = endDate?.trim()?.takeIf { Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(it) }
            ref.update(
                mapOf(
                    "pillsLeft" to safePills,
                    "endDate" to safeEnd,
                    "remindersOn" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMedicine(medicineId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medicines/$medicineId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("medicines").document(medicineId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDose(
        medicineId: String,
        date: String,
        time: String,
        state: String,
        snoozeMinutes: Long? = null
    ): Result<Unit> {
        val id = DoseScheduler.doseId(medicineId, date, time)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/doses/$id"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("doses").document(id)
            path = ref.path
            val safeState = if (state in listOf("open", "taken", "skipped")) state else "open"
            val previousState = runCatching { ref.get().await().getString("state") }.getOrNull()
            val payload = mutableMapOf<String, Any?>(
                "medicineId" to medicineId,
                "date" to date,
                "time" to time,
                "state" to safeState,
                "takenAt" to if (safeState == "taken") Timestamp.now() else null,
                "snoozedUntil" to if (safeState == "open" && snoozeMinutes != null) {
                    Timestamp(Date(System.currentTimeMillis() + snoozeMinutes * 60_000L))
                } else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()

            // When a scheduled dose transitions into "taken", decrement prescribed pillsLeft.
            // If pillsLeft hits 0, automatically turn reminders off so the finished course stays quiet.
            if (safeState == "taken" && previousState != "taken") {
                runCatching {
                    val medRef = userDoc(uid).collection("medicines").document(medicineId)
                    val medSnap = medRef.get().await()
                    val med = medSnap.toObject(MedicineRecord::class.java)
                    val currentPills = med?.pillsLeft
                    if (med != null && currentPills != null && currentPills > 0) {
                        val nextPills = (currentPills - med.doseUnitCount()).coerceAtLeast(0)
                        val updates = mutableMapOf<String, Any>(
                            "pillsLeft" to nextPills,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (nextPills == 0) {
                            updates["remindersOn"] = false
                        }
                        medRef.update(updates).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addAppointment(
        doctor: String,
        reason: String?,
        place: String?,
        startsAt: Date,
        reminder: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appointments"
        return try {
            val uid = requireUserId()
            val cleanDoctor = doctor.trim().take(100)
            require(cleanDoctor.isNotEmpty()) { "Doctor or clinic name is required." }
            val safeReminder = if (reminder in listOf("none", "1h", "1d")) reminder else "1d"
            val ref = userDoc(uid).collection("appointments").document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "doctor" to cleanDoctor,
                "startsAt" to Timestamp(startsAt),
                "timeZone" to ZoneId.systemDefault().id.take(64),
                "reminder" to safeReminder,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!reason.isNullOrBlank()) payload["reason"] = reason.trim().take(200)
            if (!place.isNullOrBlank()) payload["place"] = place.trim().take(200)
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAppointment(appointmentId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appointments/$appointmentId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("appointments").document(appointmentId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addBloodPressure(systolic: Int, diastolic: Int, pulse: Int?): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vitals"
        return try {
            val uid = requireUserId()
            require(systolic in 40..300) { "Top number (systolic) must be between 40 and 300." }
            require(diastolic in 20..200) { "Bottom number (diastolic) must be between 20 and 200." }
            require(systolic > diastolic) { "Top number must be higher than bottom number." }
            if (pulse != null) require(pulse in 20..300) { "Pulse must be between 20 and 300 bpm." }

            val ref = userDoc(uid).collection("vitals").document()
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "type" to "blood-pressure",
                "systolic" to systolic,
                "diastolic" to diastolic,
                "unit" to "mmHg",
                "measuredAt" to Timestamp.now(),
                "source" to "manual",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (pulse != null) payload["pulse"] = pulse
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addSingleVital(type: String, value: Double, unit: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vitals"
        return try {
            val uid = requireUserId()
            require(type in listOf("blood-sugar", "weight", "heart-rate", "blood-oxygen")) {
                "Unsupported vital type."
            }
            require(value in 0.0..1000.0) { "Value must be between 0 and 1000." }
            val ref = userDoc(uid).collection("vitals").document()
            path = ref.path
            val payload = mapOf(
                "type" to type,
                "value" to value,
                "unit" to unit.trim().take(16),
                "measuredAt" to Timestamp.now(),
                "source" to "manual",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDeviceVitals(
        readings: List<SyncedDeviceVital>,
        existingVitalIds: Set<String>
    ): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vitals"
        return try {
            val uid = requireUserId()
            val vitalsCol = userDoc(uid).collection("vitals")
            var importedCount = 0

            for (reading in readings) {
                val safeId = reading.docId.replace(Regex("[^A-Za-z0-9_-]"), "").take(60)
                if (safeId.isEmpty() || safeId in existingVitalIds) continue

                val ref = vitalsCol.document(safeId)
                path = ref.path

                // Skip already-persisted documents so we never violate stampedOnUpdate() rules.
                val snap = ref.get().await()
                if (snap.exists()) continue

                val cleanSourceLabel = reading.sourceLabel.trim().take(60).ifEmpty { "Smartwatch" }
                val payload = mutableMapOf<String, Any>(
                    "type" to reading.type,
                    "unit" to reading.unit.trim().take(16),
                    "measuredAt" to Timestamp(Date(reading.measuredAtEpochMs)),
                    "source" to "device",
                    "sourceLabel" to cleanSourceLabel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                if (reading.type == "blood-pressure") {
                    val sys = reading.systolic ?: continue
                    val dia = reading.diastolic ?: continue
                    if (sys !in 40..300 || dia !in 20..200 || sys <= dia) continue
                    payload["systolic"] = sys
                    payload["diastolic"] = dia
                } else {
                    if (reading.type !in listOf("blood-sugar", "weight", "heart-rate", "blood-oxygen")) continue
                    val value = reading.value ?: continue
                    if (value !in 0.0..1000.0) continue
                    payload["value"] = value
                }

                ref.set(payload).await()
                importedCount++
            }
            Result.success(importedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveWaterGlasses(date: String, glasses: Int): Result<Unit> {
        val safeDate = date.trim()
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/waterLogs/$safeDate"
        return try {
            val uid = requireUserId()
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(safeDate)) {
                "Invalid water log date."
            }
            val safeGlasses = glasses.coerceIn(0, 20)
            val ref = userDoc(uid).collection("waterLogs").document(safeDate)
            path = ref.path
            val payload = mapOf(
                "date" to safeDate,
                "glasses" to safeGlasses,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
