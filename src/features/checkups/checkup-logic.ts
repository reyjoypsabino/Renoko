import type { Appointment, ReminderOffset } from '@/data/types';

import { formatTime } from '../today/dose-logic';

export const reminderOptions: { value: ReminderOffset; label: string }[] = [
  { value: '1d', label: '1 day before' },
  { value: '1h', label: '1 hour before' },
  { value: 'none', label: 'No reminder' },
];

const OFFSET_MS: Record<ReminderOffset, number | undefined> = {
  none: undefined,
  '1h': 60 * 60_000,
  '1d': 24 * 60 * 60_000,
};

const DAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** "Thu, Dec 3" — fixed format so labels and tests do not depend on the device locale. */
export function formatDay(date: Date) {
  return `${DAYS[date.getDay()]}, ${MONTHS[date.getMonth()]} ${date.getDate()}`;
}

/** "Thu, Dec 3 · 9:30 am" */
export function formatWhen(date: Date) {
  return `${formatDay(date)} · ${formatTime(date)}`;
}

/** The calendar day from `day` with the clock time from `time`. */
export function combineDayAndTime(day: Date, time: Date) {
  return new Date(day.getFullYear(), day.getMonth(), day.getDate(), time.getHours(), time.getMinutes());
}

export type CheckupDraft = { doctor: string; startsAt: Date };
export type CheckupErrors = { doctor?: string; when?: string };

/** Error text says how to fix it (WCAG 3.3.3). Empty object = valid. */
export function validateCheckup(draft: CheckupDraft, now: Date): CheckupErrors {
  const errors: CheckupErrors = {};
  if (!draft.doctor.trim()) errors.doctor = 'Enter the doctor or clinic, for example Dr. Reyes.';
  if (draft.startsAt.getTime() <= now.getTime()) errors.when = 'Choose a date and time later than now.';
  return errors;
}

/** When the reminder should fire, or undefined when there is none or it would already be in the past. */
export function reminderAt(appointment: Appointment, now: Date): Date | undefined {
  const offset = OFFSET_MS[appointment.reminder];
  if (offset === undefined) return undefined;
  const at = new Date(new Date(appointment.startsAt).getTime() - offset);
  return at.getTime() > now.getTime() ? at : undefined;
}

/** Check-ups that have not started yet, soonest first. */
export function upcomingCheckups(list: Appointment[], now: Date): Appointment[] {
  return list
    .filter((a) => new Date(a.startsAt).getTime() > now.getTime())
    .sort((a, b) => a.startsAt.localeCompare(b.startsAt));
}

/** One line for lists: "Thu, Dec 3 · 9:30 am · reminder 1 day before". */
export function checkupSubtitle(appointment: Appointment) {
  const parts = [formatWhen(new Date(appointment.startsAt))];
  if (appointment.place) parts.push(appointment.place);
  const reminder = reminderOptions.find((o) => o.value === appointment.reminder);
  parts.push(appointment.reminder === 'none' ? 'no reminder' : `reminder ${reminder?.label}`);
  return parts.join(' · ');
}

/** "Next check-up today / tomorrow / in 7 days", counted in calendar days on this phone. */
export function nextCheckupTitle(startsAt: Date, now: Date) {
  const day = (d: Date) => Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const days = Math.round((day(startsAt) - day(now)) / 86_400_000);
  if (days <= 0) return 'Next check-up today';
  if (days === 1) return 'Next check-up tomorrow';
  return `Next check-up in ${days} days`;
}
