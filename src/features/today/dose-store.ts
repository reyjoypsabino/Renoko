import { useSyncExternalStore } from 'react';

import type { Dose } from '@/data/types';
import { syncDoseReminders } from '@/lib/reminders';
import { stores, writeDose } from '@/services/db/user-data';

import { snoozeDose } from './dose-logic';
import { atTime, buildTodayDoses, toDateKey } from './schedule-logic';

// Today's doses, shared by Today and the full-screen reminder so both always agree.
// Built from the user's medicines and dose records in Firestore (users/{uid}/medicines and /doses,
// cached on the phone so it works offline). The rules live in schedule-logic.ts and dose-logic.ts
// (tested); this file derives the list, writes what the user did, and keeps the phone's scheduled
// reminders in step. Dose data is PHI: never log it.

let doses: Dose[] = [];
let builtFor = '';
const listeners = new Set<() => void>();
let started = false;
let minuteTimer: ReturnType<typeof setInterval> | undefined;

/** Medicines with reminders turned on. */
const remindersOn = () => new Set(stores.medicines.get().filter((m) => m.remindersOn).map((m) => m.id));

/** Re-schedule the phone's reminders from the current list. */
export function syncReminders() {
  return syncDoseReminders(doses, remindersOn());
}

/** Rebuild when medicines or dose records change, or when the minute changes (a dose can become missed). */
function rebuild() {
  const now = new Date();
  const medicines = stores.medicines.get();
  const records = stores.doses.get();
  const next = buildTodayDoses(medicines, records, now);
  const key = JSON.stringify(next);
  if (key === builtFor) return;
  builtFor = key;
  doses = next;
  listeners.forEach((l) => l());
  void syncReminders();
}

function start() {
  if (started) return;
  started = true;
  stores.medicines.subscribe(rebuild);
  stores.doses.subscribe(rebuild);
  rebuild();
}

function subscribe(listener: () => void) {
  start();
  listeners.add(listener);
  if (!minuteTimer) minuteTimer = setInterval(rebuild, 60_000);
  return () => {
    listeners.delete(listener);
    if (listeners.size === 0 && minuteTimer) {
      clearInterval(minuteTimer);
      minuteTimer = undefined;
    }
  };
}

export function useDoses() {
  return useSyncExternalStore(subscribe, () => {
    start();
    return doses;
  });
}

/** The day is part of the dose id ("{medicineId}_{date}_{HHmm}"), so an action just after midnight still matches. */
function keyOf(dose: Dose) {
  const date = /_(\d{4}-\d{2}-\d{2})_\d{4}$/.exec(dose.id)?.[1] ?? toDateKey(new Date());
  return { id: dose.id, medicineId: dose.medicineId, date, time: dose.scheduledAt };
}

const find = (id: string) => doses.find((d) => d.id === id);

export const doseActions = {
  take: (id: string) => {
    const dose = find(id);
    if (dose && dose.state !== 'taken') writeDose(keyOf(dose), { state: 'taken', takenAt: new Date() });
  },
  skip: (id: string) => {
    const dose = find(id);
    if (dose && (dose.state === 'next' || dose.state === 'upcoming')) writeDose(keyOf(dose), { state: 'skipped' });
  },
  snooze: (id: string) => {
    const now = new Date();
    const snoozed = snoozeDose(doses, id, now).find((d) => d.id === id);
    if (!snoozed?.snoozeAt) return;
    writeDose(keyOf(snoozed), { state: 'open', snoozedUntil: atTime(now, snoozed.snoozeAt) });
  },
};
