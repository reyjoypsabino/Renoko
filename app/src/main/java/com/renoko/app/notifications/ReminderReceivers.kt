package com.renoko.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fires local medicine or check-up reminder notifications even when Renoko is closed.
 * If the alarm is a daily recurring medicine reminder, schedules the next day's alarm automatically.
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
 * Re-registers all persisted upcoming Renoko reminder alarms after a phone reboot
 * or system clock/timezone change.
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                RenokoReminderScheduler.reschedulePersistedAlarms(context)
            }
        }
    }
}
