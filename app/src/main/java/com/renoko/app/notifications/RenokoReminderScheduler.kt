package com.renoko.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.renoko.app.MainActivity
import com.renoko.app.R
import com.renoko.app.data.AppointmentRecord
import com.renoko.app.data.DoseRecord
import com.renoko.app.data.MedicineRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val TAG = "RenokoReminders"
private const val PREFS_NAME = "renoko_reminder_alarms"
private const val KEY_SCHEDULED_ALARMS = "scheduled_alarms_v1"

const val REMINDER_CHANNEL_ID = "renoko_reminders"
const val EXTRA_REMINDER_ID = "renoko_reminder_id"
const val EXTRA_REMINDER_KIND = "renoko_reminder_kind"
const val EXTRA_REMINDER_REPEAT_DAILY = "renoko_reminder_repeat_daily"
const val EXTRA_REMINDER_HHMM = "renoko_reminder_hhmm"
const val EXTRA_OPEN_DESTINATION = "renoko_open_destination"

const val DEST_TODAY = "today"
const val DEST_CHECKUPS = "checkups"

const val KIND_MEDICINE = "medicine"
const val KIND_CHECKUP = "checkup"

@Serializable
data class ScheduledReminderAlarm(
    val id: String,
    val kind: String,
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val timeHhMm: String? = null
)

/**
 * Native Android local reminder scheduler for Renoko.
 *
 * Privacy guarantee: notifications never include medicine names, doses, or clinician names
 * on the lock screen — only generic copy ("You have a medicine reminder" /
 * "You have an upcoming check-up reminder"). Tapping opens Renoko to the relevant tab.
 */
object RenokoReminderScheduler {

    private val json = Json { ignoreUnknownKeys = true }
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            REMINDER_CHANNEL_ID,
            "Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Medicine dose and check-up reminders"
            enableVibration(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val enabledInSystem = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!enabledInSystem) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Pure planner for all upcoming medicine and check-up reminder alarms.
     * - Schedules active medicine doses for today (respecting taken/skipped/snoozed) and tomorrow.
     * - Schedules future check-up reminders according to each appointment's reminder lead time.
     */
    fun buildUpcomingReminders(
        medicines: List<MedicineRecord>,
        doseRecords: List<DoseRecord>,
        appointments: List<AppointmentRecord>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledReminderAlarm> {
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val today = nowInstant.atZone(zoneId).toLocalDate()
        val tomorrow = today.plusDays(1)
        val todayStr = today.format(dateFormatter)
        val tomorrowStr = tomorrow.format(dateFormatter)

        val todayDoseByKey = doseRecords
            .filter { it.date == todayStr }
            .associateBy { "${it.medicineId}_${it.time}" }

        val planned = mutableListOf<ScheduledReminderAlarm>()

        // 1. Medicine dose reminders (today + tomorrow so overnight/closed-app alarms fire reliably)
        for (med in medicines) {
            if (!med.remindersOn || med.id.isBlank()) continue
            val uniqueTimes = med.times.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            for (timeStr in uniqueTimes) {
                val localTime = parseHhMm(timeStr) ?: continue

                // Today's slot
                val todayRecord = todayDoseByKey["${med.id}_$timeStr"]
                val todayState = todayRecord?.state
                if (todayState != "taken" && todayState != "skipped") {
                    val snoozedMillis = todayRecord?.snoozedUntil?.toDate()?.time
                    val scheduledTodayMillis = today.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
                    val triggerToday = when {
                        snoozedMillis != null && snoozedMillis > nowMillis -> snoozedMillis
                        scheduledTodayMillis > nowMillis -> scheduledTodayMillis
                        else -> null
                    }
                    if (triggerToday != null) {
                        planned += ScheduledReminderAlarm(
                            id = "med_${med.id}_${todayStr}_$timeStr",
                            kind = KIND_MEDICINE,
                            triggerAtMillis = triggerToday,
                            repeatDaily = true,
                            timeHhMm = timeStr
                        )
                    }
                }

                // Tomorrow's slot (guaranteed even if user doesn't reopen the app overnight)
                val scheduledTomorrowMillis = tomorrow.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
                if (scheduledTomorrowMillis > nowMillis) {
                    planned += ScheduledReminderAlarm(
                        id = "med_${med.id}_${tomorrowStr}_$timeStr",
                        kind = KIND_MEDICINE,
                        triggerAtMillis = scheduledTomorrowMillis,
                        repeatDaily = true,
                        timeHhMm = timeStr
                    )
                }
            }
        }

        // 2. Check-up / appointment reminders
        for (appt in appointments) {
            if (appt.id.isBlank()) continue
            val startsAtMillis = appt.startsAt?.toDate()?.time ?: continue
            val leadMillis = appointmentReminderLeadMillis(appt.reminder) ?: continue
            val triggerMillis = startsAtMillis - leadMillis
            if (triggerMillis > nowMillis) {
                planned += ScheduledReminderAlarm(
                    id = "appt_${appt.id}_${appt.reminder}",
                    kind = KIND_CHECKUP,
                    triggerAtMillis = triggerMillis,
                    repeatDaily = false
                )
            }
        }

        return planned.sortedBy { it.triggerAtMillis }
    }

    fun appointmentReminderLeadMillis(reminderCode: String): Long? {
        return when (reminderCode.trim().lowercase()) {
            "none", "off", "" -> null
            "15m" -> 15L * 60_000L
            "30m" -> 30L * 60_000L
            "1h" -> 60L * 60_000L
            "2h" -> 2L * 60L * 60_000L
            "1d" -> 24L * 60L * 60_000L
            else -> 24L * 60L * 60_000L
        }
    }

    /**
     * Replaces all previously registered Renoko reminder alarms with the latest schedule.
     * Safe to call whenever medicines, doses, snoozes, or appointments change.
     */
    fun syncReminders(
        context: Context,
        medicines: List<MedicineRecord>,
        doseRecords: List<DoseRecord>,
        appointments: List<AppointmentRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        cancelStoredAlarms(appContext)

        if (!hasNotificationPermission(appContext)) {
            saveStoredAlarms(appContext, emptyList())
            return 0
        }

        val upcoming = buildUpcomingReminders(
            medicines = medicines,
            doseRecords = doseRecords,
            appointments = appointments,
            nowMillis = nowMillis
        )
        upcoming.forEach { scheduleSingleAlarm(appContext, it) }
        saveStoredAlarms(appContext, upcoming)
        return upcoming.size
    }

    /** Cancels every scheduled reminder alarm and clears local schedule storage (e.g. on sign-out). */
    fun cancelAllReminders(context: Context) {
        val appContext = context.applicationContext
        cancelStoredAlarms(appContext)
        saveStoredAlarms(appContext, emptyList())
    }

    /** Re-registers all future alarms from local storage after device reboot or time change. */
    fun reschedulePersistedAlarms(context: Context, nowMillis: Long = System.currentTimeMillis()): Int {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return 0
        ensureNotificationChannel(appContext)

        val stored = loadStoredAlarms(appContext)
        val future = stored.filter { it.triggerAtMillis > nowMillis }
        future.forEach { scheduleSingleAlarm(appContext, it) }
        saveStoredAlarms(appContext, future)
        return future.size
    }

    fun getScheduledAlarmCount(context: Context, nowMillis: Long = System.currentTimeMillis()): Int {
        return loadStoredAlarms(context.applicationContext).count { it.triggerAtMillis > nowMillis }
    }

    /** Schedules the next day's occurrence for a repeating medicine alarm that just fired. */
    fun scheduleNextDailyOccurrence(
        context: Context,
        alarmId: String,
        timeHhMm: String?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val localTime = timeHhMm?.let { parseHhMm(it) } ?: return
        val zoneId = ZoneId.systemDefault()
        val tomorrow = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
        val nextTrigger = tomorrow.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
        val nextId = "${alarmId.substringBeforeLast("_")}_${tomorrow.format(dateFormatter)}_$timeHhMm"

        val nextAlarm = ScheduledReminderAlarm(
            id = nextId,
            kind = KIND_MEDICINE,
            triggerAtMillis = nextTrigger,
            repeatDaily = true,
            timeHhMm = timeHhMm
        )
        val appContext = context.applicationContext
        scheduleSingleAlarm(appContext, nextAlarm)
        val updated = (loadStoredAlarms(appContext)
            .filter { it.triggerAtMillis > nowMillis && it.id != nextAlarm.id }) + nextAlarm
        saveStoredAlarms(appContext, updated)
    }

    fun showReminderNotification(
        context: Context,
        reminderId: String,
        kind: String
    ): Boolean {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return false
        ensureNotificationChannel(appContext)

        val isCheckup = kind == KIND_CHECKUP
        val destination = if (isCheckup) DEST_CHECKUPS else DEST_TODAY
        val bodyText = if (isCheckup) {
            "You have an upcoming check-up reminder. Open Renoko to view details."
        } else {
            "You have a medicine reminder. Open Renoko to see what is due."
        }

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DESTINATION, destination)
        }
        val requestCode = stableRequestCode("open_$reminderId")
        val contentIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(appContext, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_renoko)
            .setContentTitle("Renoko")
            .setContentText("You have a reminder")
            .build()

        val notification = NotificationCompat.Builder(appContext, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_renoko)
            .setContentTitle("Renoko")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(stableRequestCode(reminderId), notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when posting reminder: ${se.message}")
            false
        }
    }

    fun showTestReminderNotification(context: Context): Boolean {
        return showReminderNotification(
            context = context,
            reminderId = "test_reminder_${System.currentTimeMillis()}",
            kind = KIND_MEDICINE
        )
    }

    private fun scheduleSingleAlarm(context: Context, alarm: ScheduledReminderAlarm) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, alarm)
        try {
            val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            if (canUseExact) {
                AlarmManagerCompat.setExactAndAllowWhileIdle(
                    alarmManager,
                    AlarmManager.RTC_WAKEUP,
                    alarm.triggerAtMillis,
                    pendingIntent
                )
            } else {
                AlarmManagerCompat.setAndAllowWhileIdle(
                    alarmManager,
                    AlarmManager.RTC_WAKEUP,
                    alarm.triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Falling back to inexact alarm for ${alarm.id}: ${se.message}")
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager,
                AlarmManager.RTC_WAKEUP,
                alarm.triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelStoredAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val stored = loadStoredAlarms(context)
        for (alarm in stored) {
            val pendingIntent = buildAlarmPendingIntent(context, alarm)
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        alarm: ScheduledReminderAlarm
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = "com.renoko.app.ACTION_FIRE_REMINDER"
            putExtra(EXTRA_REMINDER_ID, alarm.id)
            putExtra(EXTRA_REMINDER_KIND, alarm.kind)
            putExtra(EXTRA_REMINDER_REPEAT_DAILY, alarm.repeatDaily)
            putExtra(EXTRA_REMINDER_HHMM, alarm.timeHhMm)
        }
        return PendingIntent.getBroadcast(
            context,
            stableRequestCode(alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadStoredAlarms(context: Context): List<ScheduledReminderAlarm> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SCHEDULED_ALARMS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ScheduledReminderAlarm>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun saveStoredAlarms(context: Context, alarms: List<ScheduledReminderAlarm>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = runCatching { json.encodeToString(alarms) }.getOrNull() ?: "[]"
        prefs.edit().putString(KEY_SCHEDULED_ALARMS, encoded).apply()
    }

    private fun parseHhMm(raw: String): LocalTime? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    fun stableRequestCode(key: String): Int = key.hashCode() and 0x7FFFFFFF
}
