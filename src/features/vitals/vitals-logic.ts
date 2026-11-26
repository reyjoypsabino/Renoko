import type { BpTarget, VitalRecord } from '@/data/records';
import type { VitalReading, VitalType } from '@/data/types';

import { formatDay } from '../checkups/checkup-logic';
import { formatTime } from '../today/dose-logic';
import { addDays, toDateKey } from '../today/schedule-logic';

// Turns stored readings into what the Vitals screens show. Pure and tested.
// Renoko shows readings and the target the user and their doctor set. It never diagnoses.

export const VITAL_ORDER: VitalType[] = ['blood-pressure', 'blood-sugar', 'weight', 'heart-rate', 'blood-oxygen'];

export const VITAL_LABEL: Record<VitalType, string> = {
  'blood-pressure': 'Blood pressure',
  'blood-sugar': 'Blood sugar',
  weight: 'Weight',
  'heart-rate': 'Heart rate',
  'blood-oxygen': 'Blood oxygen',
};

/** "Today, 8:10 am", "Yesterday, 8:05 am", or "Mon, Nov 23, 8:20 am". */
export function whenLabel(date: Date, now: Date) {
  const key = toDateKey(date);
  const time = formatTime(date);
  if (key === toDateKey(now)) return `Today, ${time}`;
  if (key === toDateKey(addDays(now, -1))) return `Yesterday, ${time}`;
  return `${formatDay(date)}, ${time}`;
}

/** Today's quick-log line: the latest blood pressure measured today, else "Not logged today". */
export function bpTodayLabel(records: VitalRecord[], now: Date) {
  const today = toDateKey(now);
  const latest = records
    .filter((r) => r.type === 'blood-pressure' && r.systolic != null && r.diastolic != null && toDateKey(r.measuredAt) === today)
    .sort(newestFirst)[0];
  return latest ? `${latest.systolic}/${latest.diastolic} at ${formatTime(latest.measuredAt)}` : 'Not logged today';
}

export function bpInTarget(r: { systolic: number; diastolic: number }, t: BpTarget) {
  return r.systolic >= t.sysMin && r.systolic <= t.sysMax && r.diastolic >= t.diaMin && r.diastolic <= t.diaMax;
}

export const newestFirst = (a: VitalRecord, b: VitalRecord) => b.measuredAt.getTime() - a.measuredAt.getTime();

export const displayValue = (r: VitalRecord) =>
  r.type === 'blood-pressure' ? `${r.systolic}/${r.diastolic}` : String(r.value ?? '');

/** The number used for the small trend line (top number for blood pressure). */
export const trendValue = (r: VitalRecord) => (r.type === 'blood-pressure' ? (r.systolic ?? 0) : (r.value ?? 0));

/**
 * One card per vital type that has readings: latest value, last 7 readings for the trend (oldest first),
 * and whether the latest is in target. inTarget stays undefined when the user has no target for that type.
 */
export function latestVitals(records: VitalRecord[], targets: { bloodPressure?: BpTarget } | undefined, now: Date): VitalReading[] {
  const sorted = [...records].sort(newestFirst);
  return VITAL_ORDER.flatMap((type) => {
    const ofType = sorted.filter((r) => r.type === type);
    const latest = ofType[0];
    if (!latest) return [];
    const target = type === 'blood-pressure' ? targets?.bloodPressure : undefined;
    const reading: VitalReading = {
      type,
      label: VITAL_LABEL[type],
      value: displayValue(latest),
      unit: latest.unit,
      takenAtLabel: whenLabel(latest.measuredAt, now),
      inTarget:
        target && latest.systolic !== undefined && latest.diastolic !== undefined
          ? bpInTarget({ systolic: latest.systolic, diastolic: latest.diastolic }, target)
          : undefined,
      trend: ofType.slice(0, 7).map(trendValue).reverse(),
      source: latest.source,
      sourceLabel: latest.sourceLabel,
    };
    return [reading];
  });
}

export type BpRow = { id: string; systolic: number; diastolic: number; whenLabel: string };

/** Blood pressure readings, newest first. */
export function bpRows(records: VitalRecord[], now: Date): BpRow[] {
  return records
    .filter((r) => r.type === 'blood-pressure' && r.systolic !== undefined && r.diastolic !== undefined)
    .sort(newestFirst)
    .map((r) => ({ id: r.id, systolic: r.systolic!, diastolic: r.diastolic!, whenLabel: whenLabel(r.measuredAt, now) }));
}
