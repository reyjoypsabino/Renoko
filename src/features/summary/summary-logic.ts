import type { DayTally } from './summary-data';

export type DayStatus = 'all-taken' | 'missed' | 'skipped' | 'pending';

/** Status for one day of the "Day by day" strip. Missed wins over skipped. */
export function dayStatus(d: DayTally): DayStatus {
  if (d.missed > 0) return 'missed';
  if (d.skipped > 0) return 'skipped';
  if (d.taken < d.due) return 'pending';
  return 'all-taken';
}

/** Short words under each day; status is never shown by color alone. */
export function dayCaption(d: DayTally): string {
  switch (dayStatus(d)) {
    case 'missed':
      return `${d.missed} missed`;
    case 'skipped':
      return 'skipped';
    case 'pending':
      return `${d.taken}/${d.due} so far`;
    default:
      return `${d.taken}/${d.due}`;
  }
}

export function weekTotals(days: DayTally[]) {
  const due = days.reduce((n, d) => n + d.due, 0);
  const taken = days.reduce((n, d) => n + d.taken, 0);
  return { due, taken, notTaken: due - taken, ratio: due === 0 ? 0 : taken / due };
}
