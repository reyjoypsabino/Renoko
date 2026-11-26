import type { BpTarget, DoseRecord, MedicineRecord, VitalRecord } from '@/data/records';

import { formatDay } from '../checkups/checkup-logic';
import { formatTime } from '../today/dose-logic';
import { MISSED_AFTER_MINUTES, addDays, atTime, doseId, isDueOn, toDateKey } from '../today/schedule-logic';
import { VITAL_LABEL, VITAL_ORDER, bpInTarget, displayValue, newestFirst, trendValue } from '../vitals/vitals-logic';

import type { DayTally, MedicineTally, NotTakenItem, ReadingSummary } from './summary-data';

// Builds the weekly summary from what the user saved. Pure and tested. It only counts what happened to
// the doses the user scheduled; it never judges or changes a dose (CLAUDE.md safety rules).

export type DayStatus = 'all-taken' | 'missed' | 'skipped' | 'pending' | 'none';

/** Status for one day of the "Day by day" strip. Missed wins over skipped. */
export function dayStatus(d: DayTally): DayStatus {
  if (d.due === 0) return 'none';
  if (d.missed > 0) return 'missed';
  if (d.skipped > 0) return 'skipped';
  if (d.taken < d.due) return 'pending';
  return 'all-taken';
}

/** Short words under each day; status is never shown by color alone. */
export function dayCaption(d: DayTally): string {
  switch (dayStatus(d)) {
    case 'none':
      return 'none due';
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

/** Totals for doses that are due so far. Doses later today are not counted as "not taken". */
export function weekTotals(days: DayTally[]) {
  const due = days.reduce((n, d) => n + d.due - (d.pending ?? 0), 0);
  const taken = days.reduce((n, d) => n + d.taken, 0);
  return { due, taken, notTaken: due - taken, ratio: due === 0 ? 0 : taken / due };
}

/** "22 of 26 doses taken · last 7 days", for the Today screen. */
export function weekSubtitle(days: DayTally[]) {
  const { due, taken } = weekTotals(days);
  return due === 0 ? 'No doses due yet · last 7 days' : `${taken} of ${due} doses taken · last 7 days`;
}

const DAY_NAME = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

export type WeekSummary = { days: DayTally[]; notTaken: NotTakenItem[]; byMedicine: MedicineTally[] };

/**
 * The last 7 days, oldest first, ending today. A dose is taken or skipped when the user said so; an open
 * dose more than MISSED_AFTER_MINUTES late is missed; a dose that is not that late yet is pending.
 */
export function buildWeekSummary(medicines: MedicineRecord[], records: DoseRecord[], now: Date): WeekSummary {
  const byId = new Map(records.map((r) => [r.id, r]));
  const days: DayTally[] = [];
  const notTaken: NotTakenItem[] = [];
  const perMed = new Map<string, MedicineTally>();

  for (let i = 6; i >= 0; i--) {
    const day = addDays(now, -i);
    const key = toDateKey(day);
    const tally: DayTally = { day: DAY_NAME[day.getDay()], due: 0, taken: 0, missed: 0, skipped: 0, pending: 0 };

    for (const med of medicines) {
      if (!isDueOn(med, key)) continue;
      for (const time of med.times) {
        tally.due++;
        const record = byId.get(doseId(med.id, key, time));
        const at = atTime(day, time);
        let state: 'taken' | 'skipped' | 'missed' | 'pending';
        if (record?.state === 'taken' || record?.state === 'skipped') state = record.state;
        else state = now.getTime() - at.getTime() > MISSED_AFTER_MINUTES * 60_000 ? 'missed' : 'pending';

        if (state === 'pending') {
          tally.pending = (tally.pending ?? 0) + 1;
          continue;
        }
        tally[state]++;
        const m = perMed.get(med.id) ?? { name: med.name, taken: 0, due: 0 };
        m.due++;
        if (state === 'taken') m.taken++;
        perMed.set(med.id, m);
        if (state !== 'taken') {
          notTaken.push({
            id: doseId(med.id, key, time),
            medicineName: med.name,
            whenLabel: `${formatDay(day)} · ${formatTime(at)}`,
            state,
          });
        }
      }
    }
    days.push(tally);
  }

  const byMedicine = [...perMed.values()].sort((a, b) => a.name.localeCompare(b.name));
  return { days, notTaken, byMedicine };
}

const sourceKind = (r: VitalRecord): ReadingSummary['sourceKind'] => {
  if (r.source === 'manual') return 'manual';
  if (r.type === 'weight') return 'scale';
  if (r.type === 'blood-pressure') return 'cuff';
  return 'watch';
};

/**
 * One summary per vital type with readings in the last 7 days. Counts readings inside and outside the
 * user's own target; inTarget stays undefined when there is no target. Never a verdict.
 */
export function buildReadingSummaries(
  records: VitalRecord[],
  targets: { bloodPressure?: BpTarget } | undefined,
  now: Date,
): ReadingSummary[] {
  const from = addDays(now, -6).getTime();
  const recent = records.filter((r) => r.measuredAt.getTime() >= from && r.measuredAt.getTime() <= now.getTime());

  return VITAL_ORDER.flatMap((type) => {
    const ofType = recent.filter((r) => r.type === type).sort(newestFirst);
    const latest = ofType[0];
    if (!latest) return [];
    const values = ofType.map(trendValue).reverse();
    const target = type === 'blood-pressure' ? targets?.bloodPressure : undefined;
    const inTarget = target
      ? ofType.filter((r) => r.systolic != null && r.diastolic != null && bpInTarget({ systolic: r.systolic, diastolic: r.diastolic }, target)).length
      : undefined;
    const summary: ReadingSummary = {
      type,
      label: VITAL_LABEL[type],
      latest: displayValue(latest),
      unit: latest.unit,
      values,
      low: Math.min(...values),
      high: Math.max(...values),
      inTarget,
      outside: inTarget === undefined ? undefined : ofType.length - inTarget,
      note: type === 'blood-pressure' ? 'Chart shows the top number' : undefined,
      sourceLabel: latest.sourceLabel ?? (latest.source === 'manual' ? 'Typed by you' : 'From a device'),
      sourceKind: sourceKind(latest),
    };
    return [summary];
  });
}
