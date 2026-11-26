import type { DoseRecord, FoodRule, MedicineRecord } from '@/data/records';
import type { Dose, Medicine } from '@/data/types';

import { formatDay } from '../checkups/checkup-logic';
import { assignNext, formatTime } from './dose-logic';

// Turns what is stored (medicines with their schedule, and what the user did with each dose) into what
// the screens show. Pure and tested. It only repeats the schedule the user or clinician entered; it
// never adds, removes or changes a dose (CLAUDE.md safety rules).

/** An open dose this long after its time counts as missed. The user can still mark it taken. */
export const MISSED_AFTER_MINUTES = 60;

const pad = (n: number) => String(n).padStart(2, '0');

/** Local calendar day as "YYYY-MM-DD". */
export function toDateKey(date: Date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** "YYYY-MM-DD" to a local Date at midnight. */
export function fromDateKey(key: string) {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
}

export function addDays(date: Date, days: number) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

/** Stable id, so the same dose is recorded once even when two phones are offline. */
export function doseId(medicineId: string, date: string, time: string) {
  return `${medicineId}_${date}_${time.replace(':', '')}`;
}

/** "08:00" on the given day, as a local Date. */
export function atTime(date: Date, time: string) {
  const [h, m] = time.split(':').map(Number);
  return new Date(date.getFullYear(), date.getMonth(), date.getDate(), h, m);
}

export function isDueOn(med: MedicineRecord, dateKey: string) {
  return med.startDate <= dateKey && (!med.endDate || dateKey <= med.endDate);
}

const FOOD_LABEL: Record<FoodRule, string> = {
  any: 'No preference',
  with: 'With food',
  without: 'Without food',
};

export function foodLabel(food: FoodRule) {
  return FOOD_LABEL[food];
}

/** "1 tablet, with food" — the user's own instructions, never computed. */
export function doseInstructions(med: MedicineRecord) {
  return med.food === 'any' ? med.amount : `${med.amount}, ${FOOD_LABEL[med.food].toLowerCase()}`;
}

const timeLabel = (time: string) => formatTime(atTime(new Date(2000, 0, 1), time));

/** "Every day · 8:00 am" or "Every day · 8:00 am, 8:00 pm" */
export function scheduleLabel(med: MedicineRecord) {
  return `Every day · ${med.times.map(timeLabel).join(', ')}`;
}

/** "From Mon, Jun 1 · ongoing" or "From Mon, Jun 1 · until Fri, Jun 12" */
export function datesLabel(med: MedicineRecord) {
  const from = `From ${formatDay(fromDateKey(med.startDate))}`;
  return med.endDate ? `${from} · until ${formatDay(fromDateKey(med.endDate))}` : `${from} · ongoing`;
}

/** Today's doses for every medicine that is due, earliest first, with taken/skipped/missed/next/upcoming. */
export function buildTodayDoses(medicines: MedicineRecord[], records: DoseRecord[], now: Date): Dose[] {
  const today = toDateKey(now);
  const byId = new Map(records.map((r) => [r.id, r]));
  const doses: Dose[] = [];

  for (const med of medicines) {
    if (!isDueOn(med, today)) continue;
    for (const time of med.times) {
      const id = doseId(med.id, today, time);
      const record = byId.get(id);
      const label = timeLabel(time);
      const instructions = doseInstructions(med);
      const base = {
        id,
        medicineId: med.id,
        medicineName: med.name,
        scheduledAt: time,
        timeLabel: label,
        instructions,
      };

      if (record?.state === 'taken') {
        const taken = record.takenAt ? ` · taken ${formatTime(record.takenAt)}` : '';
        doses.push({ ...base, state: 'taken', detail: `${label} · ${instructions}${taken}` });
        continue;
      }
      if (record?.state === 'skipped') {
        doses.push({ ...base, state: 'skipped', detail: `${label} · ${instructions} · skipped` });
        continue;
      }

      const late = now.getTime() - atTime(now, time).getTime() > MISSED_AFTER_MINUTES * 60_000;
      const snooze = record?.snoozedUntil && record.snoozedUntil.getTime() > now.getTime() ? record.snoozedUntil : undefined;
      doses.push({
        ...base,
        state: late && !snooze ? 'missed' : 'upcoming',
        detail: `${label} · ${instructions}`,
        snoozedUntil: snooze ? formatTime(snooze) : undefined,
        snoozeAt: snooze ? `${pad(snooze.getHours())}:${pad(snooze.getMinutes())}` : undefined,
      });
    }
  }

  doses.sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt) || a.medicineName.localeCompare(b.medicineName));
  return assignNext(doses);
}

const DAY_LETTER = ['S', 'M', 'T', 'W', 'T', 'F', 'S'];

/**
 * The last 7 days for one medicine, oldest first, ending today.
 * A day is "taken" when every due dose was taken, "missed" if any dose was missed, otherwise "skipped"
 * if any was skipped. Days before the start date, and today's doses that are not due yet, show "empty".
 */
export function weekHistory(med: MedicineRecord, records: DoseRecord[], now: Date): Medicine['history'] {
  const byId = new Map(records.map((r) => [r.id, r]));
  const history: Medicine['history'] = [];

  for (let i = 6; i >= 0; i--) {
    const day = addDays(now, -i);
    const key = toDateKey(day);
    const letter = DAY_LETTER[day.getDay()];
    if (!isDueOn(med, key)) {
      history.push({ day: letter, state: 'empty' });
      continue;
    }
    const states = med.times
      .map((time) => {
        const record = byId.get(doseId(med.id, key, time));
        if (record?.state === 'taken' || record?.state === 'skipped') return record.state;
        const overdue = now.getTime() - atTime(day, time).getTime() > MISSED_AFTER_MINUTES * 60_000;
        return overdue ? 'missed' : 'pending';
      })
      .filter((s) => s !== 'pending');

    let state: Medicine['history'][number]['state'] = 'empty';
    if (states.includes('missed')) state = 'missed';
    else if (states.includes('skipped')) state = 'skipped';
    // Every dose that is due so far was taken (later doses today may still be pending).
    else if (states.length > 0) state = 'taken';
    history.push({ day: letter, state });
  }
  return history;
}

/** The screen shape for Meds and the medicine detail page. */
export function toMedicine(med: MedicineRecord, records: DoseRecord[], now: Date): Medicine {
  return {
    id: med.id,
    name: med.name,
    schedule: scheduleLabel(med),
    pillsLeft: med.pillsLeft,
    strength: med.strength,
    form: med.form,
    amount: med.amount,
    food: foodLabel(med.food),
    dates: datesLabel(med),
    reminderTime: med.times.map(timeLabel).join(', '),
    remindersOn: med.remindersOn,
    notes: med.notes,
    fromScan: med.fromScan,
    history: weekHistory(med, records, now),
  };
}
