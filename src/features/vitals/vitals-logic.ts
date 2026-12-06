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

/** Vitals stored as one number (everything except blood pressure). */
export type SingleVitalType = Exclude<VitalType, 'blood-pressure'>;

export const isSingleVital = (t: string): t is SingleVitalType =>
  t === 'blood-sugar' || t === 'weight' || t === 'heart-rate' || t === 'blood-oxygen';

/**
 * Units the user can type a reading in, with the allowed input range. The ranges only catch typos
 * (e.g. 6000 for 60.0); they are not medical judgments and Renoko never labels a value normal or high.
 */
export type VitalUnitSpec = { unit: string; min: number; max: number; decimals: 0 | 1 };

export const VITAL_UNITS: Record<SingleVitalType, VitalUnitSpec[]> = {
  'blood-sugar': [
    { unit: 'mg/dL', min: 20, max: 600, decimals: 0 },
    { unit: 'mmol/L', min: 1, max: 33.3, decimals: 1 },
  ],
  weight: [
    { unit: 'kg', min: 2, max: 300, decimals: 1 },
    { unit: 'lb', min: 5, max: 660, decimals: 1 },
  ],
  'heart-rate': [{ unit: 'bpm', min: 20, max: 250, decimals: 0 }],
  'blood-oxygen': [{ unit: '%', min: 50, max: 100, decimals: 0 }],
};

/** One plain sentence under the add form's title. */
export const VITAL_HELP: Record<SingleVitalType, string> = {
  'blood-sugar': 'Type the number from your glucose meter, in the unit your meter shows.',
  weight: 'Type the number from your scale.',
  'heart-rate': 'Type your pulse in beats per minute, from your monitor or watch.',
  'blood-oxygen': 'Type the number from your pulse oximeter (the clip on your finger).',
};

/** Field label for the number. */
export const VITAL_FIELD: Record<SingleVitalType, string> = {
  'blood-sugar': 'Blood sugar',
  weight: 'Weight',
  'heart-rate': 'Heart rate',
  'blood-oxygen': 'Blood oxygen',
};

// Countries where the usual units differ from kg and mg/dL. Only a starting choice: the user can switch.
const POUND_REGIONS = ['US', 'LR', 'MM'];
const MMOL_REGIONS = ['GB', 'IE', 'AU', 'NZ', 'CA', 'ZA', 'CN', 'HK', 'SG', 'MY', 'SE', 'NO', 'DK', 'FI', 'NL', 'CZ', 'RU'];

export function specFor(type: SingleVitalType, unit: string): VitalUnitSpec {
  return VITAL_UNITS[type].find((s) => s.unit === unit) ?? VITAL_UNITS[type][0];
}

/** The unit of the user's latest reading of this type, else the usual unit for their region. */
export function defaultUnit(type: SingleVitalType, records: VitalRecord[], region?: string): string {
  const units = VITAL_UNITS[type].map((s) => s.unit);
  const latest = records.filter((r) => r.type === type && units.includes(r.unit)).sort(newestFirst)[0];
  if (latest) return latest.unit;
  const r = region?.toUpperCase();
  if (type === 'weight' && r && POUND_REGIONS.includes(r)) return 'lb';
  if (type === 'blood-sugar' && r && MMOL_REGIONS.includes(r)) return 'mmol/L';
  return units[0];
}

/**
 * The typed text as a number, or undefined when it is empty, not a number, outside the range or has more
 * decimals than the unit allows. A comma works as the decimal mark ("68,4").
 */
export function parseReading(text: string, spec: VitalUnitSpec): number | undefined {
  const t = text.trim().replace(',', '.');
  const pattern = spec.decimals === 0 ? /^\d+$/ : /^\d+(\.\d)?$/;
  if (!pattern.test(t)) return undefined;
  const n = Number(t);
  return n >= spec.min && n <= spec.max ? n : undefined;
}

/** "Enter a whole number from 20 to 250", shown when parseReading fails. */
export function rangeHint(spec: VitalUnitSpec) {
  return `Enter a ${spec.decimals === 0 ? 'whole number' : 'number'} from ${spec.min} to ${spec.max}`;
}

export type ReadingRow = { id: string; value: string; unit: string; whenLabel: string; source: 'manual' | 'device' };

/** Single-value readings of one type, newest first. */
export function readingRows(records: VitalRecord[], type: SingleVitalType, now: Date): ReadingRow[] {
  return records
    .filter((r) => r.type === type && r.value !== undefined)
    .sort(newestFirst)
    .map((r) => ({ id: r.id, value: String(r.value), unit: r.unit, whenLabel: whenLabel(r.measuredAt, now), source: r.source }));
}

/** Chart values since a time, oldest first, only in one unit so kg and lb are never mixed on one line. */
export function chartValues(records: VitalRecord[], type: SingleVitalType, unit: string, since: number): number[] {
  return records
    .filter((r) => r.type === type && r.unit === unit && r.value !== undefined && r.measuredAt.getTime() >= since)
    .sort((a, b) => a.measuredAt.getTime() - b.measuredAt.getTime())
    .map((r) => r.value!);
}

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
