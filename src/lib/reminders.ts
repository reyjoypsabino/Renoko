import { isRunningInExpoGo } from 'expo';
import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import { useRouter } from 'expo-router';
import { useEffect } from 'react';
import { Platform } from 'react-native';

import type { Dose } from '@/data/types';
import { doseReminderAt } from '@/features/today/dose-logic';

// Local reminder notifications, scheduled on this phone. Nothing is sent to a server.
// HIPAA: the notification text is always generic. No medicine name, dose or time in the title or body, since
// it shows on the lock screen. The medicine appears only after the app opens. `data` holds only the dose id
// so a tap can open the right reminder. Never log notification content.

// Expo Go manages its own channels and rejects custom ones, so there we use its default channel.
// Development and store builds get a dedicated "Reminders" channel.
const CHANNEL_ID = isRunningInExpoGo() ? undefined : 'reminders';
const GENERIC = { title: 'Renoko', body: 'You have a reminder' } as const;
type ReminderData = { kind: 'dose'; doseId: string };

let handlerSet = false;

/** Show reminders as a banner even while the app is open. */
function ensureHandler() {
  if (handlerSet) return;
  handlerSet = true;
  Notifications.setNotificationHandler({
    handleNotification: async () => ({
      shouldShowBanner: true,
      shouldShowList: true,
      shouldPlaySound: true,
      shouldSetBadge: false,
    }),
  });
}

/**
 * Create the Android channel (Android 13+ only asks for permission once a channel exists), then ask for
 * permission if needed. Returns whether reminders can be shown.
 */
export async function prepareReminders(): Promise<boolean> {
  try {
    ensureHandler();
    if (Platform.OS === 'android' && CHANNEL_ID) {
      await Notifications.setNotificationChannelAsync(CHANNEL_ID, {
        name: 'Reminders',
        importance: AndroidImportance.HIGH,
      });
    }
    const current = await Notifications.getPermissionsAsync();
    if (current.granted) return true;
    if (!current.canAskAgain) return false;
    return (await Notifications.requestPermissionsAsync()).granted;
  } catch {
    return false;
  }
}

const isDoseReminder = (data: unknown): data is ReminderData =>
  typeof data === 'object' && data !== null && (data as ReminderData).kind === 'dose';

/**
 * Replace all scheduled dose reminders with one per open dose of a medicine that has reminders on.
 * Reminders only repeat the schedule the user or their clinician set; this never changes a dose.
 */
export async function syncDoseReminders(doses: Dose[], remindersOn: ReadonlySet<string>, now = new Date()) {
  try {
    const scheduled = await Notifications.getAllScheduledNotificationsAsync();
    await Promise.all(
      scheduled
        .filter((n) => isDoseReminder(n.content.data))
        .map((n) => Notifications.cancelScheduledNotificationAsync(n.identifier)),
    );
    for (const dose of doses) {
      if (!remindersOn.has(dose.medicineId)) continue;
      const at = doseReminderAt(dose, now);
      if (!at) continue;
      await Notifications.scheduleNotificationAsync({
        content: { ...GENERIC, data: { kind: 'dose', doseId: dose.id } satisfies ReminderData },
        trigger: { type: Notifications.SchedulableTriggerInputTypes.DATE, date: at, channelId: CHANNEL_ID },
      });
    }
  } catch {
    // Reminders are best effort; the Today screen still shows every dose.
  }
}

/** Development only: a reminder for this dose in `seconds`, to check notifications without waiting. */
export async function sendTestReminder(doseId: string, seconds = 60) {
  if (!(await prepareReminders())) return false;
  await Notifications.scheduleNotificationAsync({
    content: { ...GENERIC, data: { kind: 'dose', doseId } satisfies ReminderData },
    trigger: { type: Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL, seconds, channelId: CHANNEL_ID },
  });
  return true;
}

/** Tapping a reminder opens its full-screen reminder, also when the tap started the app. */
export function useReminderTaps() {
  const router = useRouter();
  useEffect(() => {
    const open = (response: Notifications.NotificationResponse | null) => {
      const data = response?.notification.request.content.data;
      if (!isDoseReminder(data)) return;
      router.navigate({ pathname: '/reminder/[doseId]', params: { doseId: data.doseId } });
    };
    Notifications.getLastNotificationResponseAsync()
      .then((r) => {
        open(r);
        if (r) return Notifications.clearLastNotificationResponseAsync();
      })
      .catch(() => {});
    const sub = Notifications.addNotificationResponseReceivedListener(open);
    return () => sub.remove();
  }, [router]);
}
