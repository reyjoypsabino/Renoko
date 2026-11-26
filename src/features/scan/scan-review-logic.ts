import type { FoodRule, MedicineRecord } from '@/data/records';
import { addDays, toDateKey } from '@/features/today/schedule-logic';

import type { ScannedMedicine } from './prescription-parser';

/** One medicine on the "Check the details" step, as the user edits it. */
export type Draft = {
  key: string;
  name: string;
  strength: string;
  form: string;
  amount: string;
  food: FoodRule;
  times: string[];
  /** The times came from "twice a day" etc., so the screen asks the user to set the real ones. */
  timesSuggested: boolean;
  durationDays?: number;
  quantity?: number;
  asNeeded: boolean;
  /** What the photo said, for comparing. Empty for a medicine the user added by hand. */
  source: string[];
};

export type DraftErrors = Partial<Record<'name' | 'amount' | 'times', string>>;

let nextKey = 0;
const newKey = () => `draft-${nextKey++}`;

export function draftFromScan(m: ScannedMedicine): Draft {
  return {
    key: newKey(),
    name: m.name,
    strength: m.strength,
    form: m.form,
    amount: m.amount,
    food: m.food,
    times: m.times,
    timesSuggested: m.timesSuggested,
    durationDays: m.durationDays,
    quantity: m.quantity,
    asNeeded: m.asNeeded,
    source: m.source,
  };
}

export function emptyDraft(): Draft {
  return { key: newKey(), name: '', strength: '', form: '', amount: '', food: 'any', times: [], timesSuggested: false, asNeeded: false, source: [] };
}

/** Required to save a reminder: a name, how much (copied from the prescription), and at least one time. */
export function validateDraft(d: Draft): DraftErrors {
  const errors: DraftErrors = {};
  if (!d.name.trim()) errors.name = 'Enter the medicine name from your prescription.';
  if (!d.amount.trim()) errors.amount = 'Enter how much to take each time, as your prescription says (for example, 1 tablet).';
  if (d.times.length === 0) {
    errors.times = d.asNeeded
      ? 'This medicine is taken only when needed. Add a time if you want a reminder, or remove it.'
      : 'Add at least one time to take it.';
  }
  return errors;
}

export const hasErrors = (e: DraftErrors) => Object.values(e).some(Boolean);

/** Adds a time, keeping the list sorted and without repeats (at most 8, the rules' limit). */
export function addTime(times: string[], time: string) {
  return [...new Set([...times, time])].sort().slice(0, 8);
}

/** "HH:mm" from a Date's local hours and minutes. */
export function timeKey(date: Date) {
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}

/** The medicine to save. Starts today; ends after the written number of days, if any. */
export function medicineFromDraft(d: Draft, today: Date, timeZone: string): Omit<MedicineRecord, 'id'> {
  const strength = d.strength.trim();
  const name = d.name.trim();
  return {
    // "Amlodipine 5 mg", like medicines added elsewhere.
    name: strength && !name.toLowerCase().includes(strength.toLowerCase()) ? `${name} ${strength}` : name,
    strength,
    form: d.form.trim(),
    amount: d.amount.trim(),
    food: d.food,
    times: [...d.times].sort(),
    startDate: toDateKey(today),
    endDate: d.durationDays ? toDateKey(addDays(today, d.durationDays - 1)) : undefined,
    remindersOn: true,
    pillsLeft: d.quantity,
    fromScan: d.source.length > 0,
    timeZone,
  };
}
