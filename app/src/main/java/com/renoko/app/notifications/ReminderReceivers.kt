package com.renoko.app.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fires local medicine or check-up reminder notifications (with ringtone & vibration) even when
 * Renoko is closed. If the alarm is a daily recurring medicine reminder, schedules the next day's
 * alarm automatically.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val kind = intent.getStringExtra(EXTRA_REMINDER_KIND) ?: KIND_MEDICINE
        val repeatDaily = intent.getBooleanExtra(EXTRA_REMINDER_REPEAT_DAILY, false)
        val timeHhMm = intent.getStringExtra(EXTRA_REMINDER_HHMM)

        RenokoReminderScheduler.showReminderNotification(
            context = context,
            reminderId = reminderId,
            kind = kind
        )

        if (repeatDaily && kind == KIND_MEDICINE && !timeHhMm.isNullOrBlank()) {
            RenokoReminderScheduler.scheduleNextDailyOccurrence(
                context = context,
                alarmId = reminderId,
                timeHhMm = timeHhMm
            )
        }
    }
}

/**
 * Handles interactive notification action buttons ("Stop" and "Snooze 10 min") directly from
 * the notification shade so ringing & vibration stop immediately.
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        when (intent.action) {
            ACTION_DISMISS_REMINDER -> {
                RenokoReminderScheduler.dismissReminderNotification(context, notificationId)
            }
            ACTION_SNOOZE_REMINDER -> {
                RenokoReminderScheduler.dismissReminderNotification(context, notificationId)
                val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: "snooze"
                val kind = intent.getStringExtra(EXTRA_REMINDER_KIND) ?: KIND_MEDICINE
                RenokoReminderScheduler.scheduleQuickSnooze(
                    context = context,
                    reminderId = reminderId,
                    kind = kind,
                    delayMinutes = 10L
                )
            }
        }
    }
}

/**
 * Re-registers all persisted upcoming Renoko reminder alarms after a phone reboot, app update,
 * exact-alarm permission change, or system clock/timezone change.
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                RenokoReminderScheduler.reschedulePersistedAlarms(context)
            }
        }
    }
}
