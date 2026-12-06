import type { Dose } from '@/data/types';

// Pure dose-state rules for Today. They only record what the user did with the schedule the user or
// their clinician set; they never suggest, add or change a dose (CLAUDE.md safety rules).

export const SNOOZE_MINUTES = 10;

/** "8:02 am" style, fixed format so it does not depend on the device locale. */
export function formatTime(date: Date) {
  const h = date.getHours();
  const m = String(date.getMinutes()).padStart(2, '0');
  return `${h % 12 === 0 ? 12 : h % 12}:${m} ${h < 12 ? 'am' : 'pm'}`;
}

const hhmm = (date: Date) =>
  `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;

const isOpen = (d: Dose) => d.state === 'next' || d.state === 'upcoming';

/**
 * The earliest dose that is still open becomes "next"; later open doses are "upcoming".
 * Taken, skipped and missed doses are left as they are.
 */
export function assignNext(doses: Dose[]): Dose[] {
  const nextId = [...doses].filter(isOpen).sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt))[0]?.id;
  return doses.map((d) => {
    if (!isOpen(d)) return d;
    const state = d.id === nextId ? 'next' : 'upcoming';
    return d.state === state ? d : { ...d, state };
  });
}

export function nextDose(doses: Dose[]): Dose | undefined {
  return doses.find((d) => d.state === 'next');
}

/** Record a dose as taken (also used for "Take now" on a missed dose). */
export function markTaken(doses: Dose[], id: string, now: Date): Dose[] {
  return assignNext(
    doses.map((d) =>
      d.id === id && d.state !== 'taken'
        ? { ...d, state: 'taken', detail: `${d.detail} · taken ${formatTime(now)}`, snoozedUntil: undefined, snoozeAt: undefined }
        : d,
    ),
  );
}

export function skipDose(doses: Dose[], id: string): Dose[] {
  return assignNext(
    doses.map((d) => (d.id === id && isOpen(d) ? { ...d, state: 'skipped', snoozedUntil: undefined, snoozeAt: undefined } : d)),
  );
}

/** Today's date at the dose's "HH:mm" time. */
function scheduledToday(scheduledAt: string, now: Date) {
  const [h, m] = scheduledAt.split(':').map(Number);
  return new Date(now.getFullYear(), now.getMonth(), now.getDate(), h, m);
}

/**
 * Snooze only moves the reminder; the dose stays next. The delay counts from the later of now and the
 * scheduled time, so snoozing early never reminds before the dose is due.
 * PLANNED: reschedule the local notification.
 */
export function snoozeDose(doses: Dose[], id: string, now: Date, minutes = SNOOZE_MINUTES): Dose[] {
  return doses.map((d) => {
    if (d.id !== id || !isOpen(d)) return d;
    const from = Math.max(now.getTime(), scheduledToday(d.scheduledAt, now).getTime());
    const until = new Date(from + minutes * 60_000);
    return { ...d, snoozedUntil: formatTime(until), snoozeAt: hhmm(until) };
  });
}

/**
 * When the phone should show this dose's reminder today: the snooze time if snoozed, otherwise the
 * scheduled time. Undefined when the dose is no longer open or that time has already passed.
 */
export function doseReminderAt(dose: Dose, now: Date): Date | undefined {
  if (!isOpen(dose)) return undefined;
  const at = scheduledToday(dose.snoozeAt ?? dose.scheduledAt, now);
  return at.getTime() > now.getTime() ? at : undefined;
}

/**
 * The line under the reminder mascot on Today's schedule. Counts only; never names a medicine.
 * Skipped doses count as handled, so a day with skips can still be "all done".
 */
export function scheduleSummary(doses: Dose[]): { title: string; text: string } {
  const taken = doses.filter((d) => d.state === 'taken').length;
  const handled = taken + doses.filter((d) => d.state === 'skipped').length;
  const missed = doses.filter((d) => d.state === 'missed').length;
  const left = doses.length - handled;
  const count = `${taken} of ${doses.length} taken`;
  if (left === 0) return { title: 'All done for today', text: count };
  if (missed > 0) return { title: 'Time for your medicine', text: `${count} · ${missed} missed` };
  return { title: 'Time for your medicine', text: `${count} · ${left} still to take` };
}
