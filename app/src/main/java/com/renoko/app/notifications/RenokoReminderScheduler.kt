package com.renoko.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val TAG = "RenokoReminders"
private const val PREFS_NAME = "renoko_reminder_alarms"
private const val KEY_SCHEDULED_ALARMS = "scheduled_alarms_v1"
private const val KEY_RINGTONE_URI = "reminder_ringtone_uri"
private const val KEY_VIBRATE_ENABLED = "reminder_vibrate_enabled"
private const val KEY_KEEP_RINGING = "reminder_keep_ringing"
private const val KEY_CHANNEL_VERSION = "reminder_channel_version"

private const val LEGACY_REMINDER_CHANNEL_ID = "renoko_reminders"
const val REMINDER_CHANNEL_PREFIX = "renoko_reminders_ring_v"
const val REMINDER_CHANNEL_ID = "${REMINDER_CHANNEL_PREFIX}1"

const val ACTION_FIRE_REMINDER = "com.renoko.app.ACTION_FIRE_REMINDER"
const val ACTION_DISMISS_REMINDER = "com.renoko.app.ACTION_DISMISS_REMINDER"
const val ACTION_SNOOZE_REMINDER = "com.renoko.app.ACTION_SNOOZE_REMINDER"

const val EXTRA_REMINDER_ID = "renoko_reminder_id"
const val EXTRA_REMINDER_KIND = "renoko_reminder_kind"
const val EXTRA_REMINDER_REPEAT_DAILY = "renoko_reminder_repeat_daily"
const val EXTRA_REMINDER_HHMM = "renoko_reminder_hhmm"
const val EXTRA_NOTIFICATION_ID = "renoko_notification_id"
const val EXTRA_OPEN_DESTINATION = "renoko_open_destination"

const val DEST_TODAY = "today"
const val DEST_CHECKUPS = "checkups"

const val KIND_MEDICINE = "medicine"
const val KIND_CHECKUP = "checkup"

val REMINDER_VIBRATION_PATTERN = longArrayOf(0L, 700L, 350L, 700L, 350L, 700L, 350L, 900L)

@Serializable
data class ScheduledReminderAlarm(
    val id: String,
    val kind: String,
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val timeHhMm: String? = null
)

data class ReminderAlertSettings(
    val ringtoneUri: String? = null,
    val vibrateEnabled: Boolean = true,
    val keepRingingUntilDismissed: Boolean = true,
    val channelVersion: Int = 1
) {
    val activeChannelId: String
        get() = "$REMINDER_CHANNEL_PREFIX$channelVersion"
}

/**
 * Native Android local reminder scheduler for Renoko.
 *
 * Uses a dedicated high-importance ringing & vibrating notification channel (with user-selectable
 * phone ringtone, strong rhythmic vibration pattern, optional insistent ringing, and Stop/Snooze
 * actions) plus AlarmManager alarm-clock scheduling for exact on-time medicine and check-up alerts.
 *
 * Privacy guarantee: notifications never include medicine names, doses, or clinician names
 * on the lock screen — only generic copy ("You have a medicine reminder" /
 * "You have an upcoming check-up reminder"). Tapping opens Renoko to the relevant tab.
 */
object RenokoReminderScheduler {

    private val json = Json { ignoreUnknownKeys = true }
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun getAlertSettings(context: Context): ReminderAlertSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ReminderAlertSettings(
            ringtoneUri = prefs.getString(KEY_RINGTONE_URI, null)?.takeIf { it.isNotBlank() },
            vibrateEnabled = prefs.getBoolean(KEY_VIBRATE_ENABLED, true),
            keepRingingUntilDismissed = prefs.getBoolean(KEY_KEEP_RINGING, true),
            channelVersion = prefs.getInt(KEY_CHANNEL_VERSION, 1).coerceAtLeast(1)
        )
    }

    fun updateAlertSettings(
        context: Context,
        ringtoneUri: String? = getAlertSettings(context).ringtoneUri,
        vibrateEnabled: Boolean = getAlertSettings(context).vibrateEnabled,
        keepRingingUntilDismissed: Boolean = getAlertSettings(context).keepRingingUntilDismissed
    ): ReminderAlertSettings {
        val appContext = context.applicationContext
        val current = getAlertSettings(appContext)
        val channelChanged = current.ringtoneUri != ringtoneUri ||
            current.vibrateEnabled != vibrateEnabled
        val nextVersion = if (channelChanged) current.channelVersion + 1 else current.channelVersion

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_RINGTONE_URI, ringtoneUri)
            .putBoolean(KEY_VIBRATE_ENABLED, vibrateEnabled)
            .putBoolean(KEY_KEEP_RINGING, keepRingingUntilDismissed)
            .putInt(KEY_CHANNEL_VERSION, nextVersion)
            .apply()

        val updated = ReminderAlertSettings(
            ringtoneUri = ringtoneUri?.takeIf { it.isNotBlank() },
            vibrateEnabled = vibrateEnabled,
            keepRingingUntilDismissed = keepRingingUntilDismissed,
            channelVersion = nextVersion
        )
        ensureNotificationChannel(appContext, previousChannelId = if (channelChanged) current.activeChannelId else null)
        return updated
    }

    fun resolveRingtoneUri(context: Context, settings: ReminderAlertSettings = getAlertSettings(context)): Uri? {
        val custom = settings.ringtoneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (custom != null) return custom
        return runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()
    }

    fun getRingtoneDisplayName(context: Context, settings: ReminderAlertSettings = getAlertSettings(context)): String {
        val uri = resolveRingtoneUri(context, settings) ?: return "Phone default ringtone"
        val title = runCatching {
            RingtoneManager.getRingtone(context.applicationContext, uri)?.getTitle(context.applicationContext)
        }.getOrNull()?.trim()
        return when {
            !title.isNullOrBlank() && settings.ringtoneUri == null -> "Default ringtone ($title)"
            !title.isNullOrBlank() -> title
            settings.ringtoneUri == null -> "Default phone ringtone"
            else -> "Custom ringtone"
        }
    }

    fun activeChannelId(context: Context): String = getAlertSettings(context).activeChannelId

    fun ensureNotificationChannel(context: Context, previousChannelId: String? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val settings = getAlertSettings(appContext)
        val channelId = settings.activeChannelId

        // Clean up legacy quiet channel and any superseded channel version so Android applies the new sound/vibration.
        runCatching { manager.deleteNotificationChannel(LEGACY_REMINDER_CHANNEL_ID) }
        if (!previousChannelId.isNullOrBlank() && previousChannelId != channelId) {
            runCatching { manager.deleteNotificationChannel(previousChannelId) }
        }

        val ringtoneUri = resolveRingtoneUri(appContext, settings)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            channelId,
            "Medicine & check-up alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Ringtone and vibration alerts for medicine doses and doctor check-ups"
            enableLights(true)
            enableVibration(settings.vibrateEnabled)
            if (settings.vibrateEnabled) {
                vibrationPattern = REMINDER_VIBRATION_PATTERN
            }
            setSound(ringtoneUri, audioAttributes)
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

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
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
            if (med.isCourseCompleted(doseRecords, today)) continue
            val endStr = med.endDate?.trim().orEmpty()
            val startStr = med.startDate.trim()
            val activeToday = (startStr.isEmpty() || startStr <= todayStr) &&
                (endStr.isEmpty() || endStr >= todayStr)
            val activeTomorrow = (startStr.isEmpty() || startStr <= tomorrowStr) &&
                (endStr.isEmpty() || endStr >= tomorrowStr) &&
                (med.pillsLeft == null || med.pillsLeft > 0)

            val uniqueTimes = med.times.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            for (timeStr in uniqueTimes) {
                val localTime = parseHhMm(timeStr) ?: continue

                // Today's slot
                if (activeToday) {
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
                }

                // Tomorrow's slot (guaranteed even if user doesn't reopen the app overnight)
                if (activeTomorrow) {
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
        }

        // 2. Check-up / appointment reminders
        for (appt in appointments) {
            if (appt.id.isBlank()) continue
            val startsAtMillis = appt.startsAt?.toDate()?.time ?: continue
            val leadMillis = appointmentReminderLeadMillis(appt.reminder) ?: continue
            if (startsAtMillis <= nowMillis) continue
            val leadTriggerMillis = startsAtMillis - leadMillis
            // If the lead time already elapsed (e.g. booked < 1h before visit), still alert at visit time.
            val triggerMillis = if (leadTriggerMillis > nowMillis) leadTriggerMillis else startsAtMillis
            planned += ScheduledReminderAlarm(
                id = "appt_${appt.id}_${appt.reminder}",
                kind = KIND_CHECKUP,
                triggerAtMillis = triggerMillis,
                repeatDaily = false
            )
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
        val preservedSnoozes = loadStoredAlarms(appContext)
            .filter { it.id.startsWith("snooze_") && it.triggerAtMillis > nowMillis }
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
        val combined = (upcoming + preservedSnoozes)
            .distinctBy { it.id }
            .sortedBy { it.triggerAtMillis }
        combined.forEach { scheduleSingleAlarm(appContext, it) }
        saveStoredAlarms(appContext, combined)
        return combined.size
    }

    /** Cancels every scheduled reminder alarm and clears local schedule storage (e.g. on sign-out). */
    fun cancelAllReminders(context: Context) {
        val appContext = context.applicationContext
        cancelStoredAlarms(appContext)
        saveStoredAlarms(appContext, emptyList())
    }

    /** Re-registers all future alarms from local storage after device reboot, update, or time change. */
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
        val canonicalPrefix = extractMedicineAlarmPrefix(alarmId)
        val nextId = "${canonicalPrefix}_${tomorrow.format(dateFormatter)}_$timeHhMm"

        val nextAlarm = ScheduledReminderAlarm(
            id = nextId,
            kind = KIND_MEDICINE,
            triggerAtMillis = nextTrigger,
            repeatDaily = true,
            timeHhMm = timeHhMm
        )
        val appContext = context.applicationContext
        val existingFuture = loadStoredAlarms(appContext)
            .filter { it.triggerAtMillis > nowMillis && it.id != nextAlarm.id }
        // Avoid scheduling a duplicate alarm if tomorrow's slot is already registered.
        val alreadyScheduled = existingFuture.any {
            it.kind == KIND_MEDICINE && it.triggerAtMillis == nextTrigger && it.timeHhMm == timeHhMm &&
                extractMedicineAlarmPrefix(it.id) == canonicalPrefix
        }
        if (alreadyScheduled) return

        scheduleSingleAlarm(appContext, nextAlarm)
        saveStoredAlarms(appContext, (existingFuture + nextAlarm).sortedBy { it.triggerAtMillis })
    }

    internal fun extractMedicineAlarmPrefix(alarmId: String): String {
        // Canonical format: med_<medicineId>_<yyyy-MM-dd>_<HH:mm>
        val withoutTime = alarmId.substringBeforeLast("_")
        val withoutDate = withoutTime.substringBeforeLast("_")
        return if (withoutDate.startsWith("med_") && withoutDate.length > 4) withoutDate else withoutTime
    }

    /** Schedules a quick 10-minute snooze alarm directly from a ringing notification action. */
    fun scheduleQuickSnooze(
        context: Context,
        reminderId: String,
        kind: String,
        delayMinutes: Long = 10L,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return
        ensureNotificationChannel(appContext)

        val snoozeAlarm = ScheduledReminderAlarm(
            id = "snooze_${kind}_${stableRequestCode(reminderId)}",
            kind = kind,
            triggerAtMillis = nowMillis + delayMinutes * 60_000L,
            repeatDaily = false
        )
        scheduleSingleAlarm(appContext, snoozeAlarm)
        val updated = (loadStoredAlarms(appContext)
            .filter { it.triggerAtMillis > nowMillis && it.id != snoozeAlarm.id }) + snoozeAlarm
        saveStoredAlarms(appContext, updated)
    }

    fun dismissReminderNotification(context: Context, notificationId: Int) {
        if (notificationId == 0) return
        runCatching {
            NotificationManagerCompat.from(context.applicationContext).cancel(notificationId)
        }
    }

    fun showReminderNotification(
        context: Context,
        reminderId: String,
        kind: String
    ): Boolean {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return false
        ensureNotificationChannel(appContext)

        val settings = getAlertSettings(appContext)
        val channelId = settings.activeChannelId
        val ringtoneUri = resolveRingtoneUri(appContext, settings)

        val isCheckup = kind == KIND_CHECKUP
        val destination = if (isCheckup) DEST_CHECKUPS else DEST_TODAY
        val titleText = if (isCheckup) "Renoko · Check-up reminder" else "Renoko · Medicine reminder"
        val bodyText = if (isCheckup) {
            "You have an upcoming check-up reminder. Open Renoko to view details."
        } else {
            "It is time for a medicine reminder. Open Renoko to see what is due."
        }

        val notificationId = stableRequestCode(reminderId)

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DESTINATION, destination)
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            stableRequestCode("open_$reminderId"),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(appContext, ReminderActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_REMINDER_KIND, kind)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            appContext,
            stableRequestCode("snooze_action_$reminderId"),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(appContext, ReminderActionReceiver::class.java).apply {
            action = ACTION_DISMISS_REMINDER
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            appContext,
            stableRequestCode("dismiss_action_$reminderId"),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_renoko)
            .setContentTitle("Renoko")
            .setContentText("You have a reminder")
            .build()

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_renoko)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setContentIntent(contentIntent)
            .addAction(0, "Snooze 10 min", snoozePendingIntent)
            .addAction(0, "Stop", dismissPendingIntent)
            .extend(
                NotificationCompat.WearableExtender()
                    .addAction(NotificationCompat.Action.Builder(0, "Snooze 10 min", snoozePendingIntent).build())
                    .addAction(NotificationCompat.Action.Builder(0, "Stop", dismissPendingIntent).build())
            )

        if (ringtoneUri != null) {
            builder.setSound(ringtoneUri)
        }
        if (settings.vibrateEnabled) {
            builder.setVibrate(REMINDER_VIBRATION_PATTERN)
        }

        val notification = builder.build()
        if (settings.keepRingingUntilDismissed) {
            notification.flags = notification.flags or Notification.FLAG_INSISTENT
        }

        return try {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when posting reminder: ${se.message}")
            false
        }
    }

    private fun scheduleSingleAlarm(context: Context, alarm: ScheduledReminderAlarm) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, alarm)
        try {
            if (canScheduleExactAlarms(context)) {
                val destination = if (alarm.kind == KIND_CHECKUP) DEST_CHECKUPS else DEST_TODAY
                val showIntent = PendingIntent.getActivity(
                    context,
                    stableRequestCode("clock_show_${alarm.id}"),
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(EXTRA_OPEN_DESTINATION, destination)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                AlarmManagerCompat.setAlarmClock(
                    alarmManager,
                    alarm.triggerAtMillis,
                    showIntent,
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
            action = ACTION_FIRE_REMINDER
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
