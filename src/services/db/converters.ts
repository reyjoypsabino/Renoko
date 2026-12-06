import type {
  BpTarget,
  DoseRecord,
  EmergencyInfo,
  FoodRule,
  MedicineRecord,
  UserProfile,
  VitalRecord,
} from '@/data/records';
import type { Appointment, ReminderOffset } from '@/data/types';

// Firestore document data -> app records. Defensive: a malformed document is dropped (returns undefined)
// instead of crashing a screen. Never log the data itself (PHI); callers may log the document id only.

type Data = Record<string, unknown>;

/** Firestore Timestamp (anything with toDate) or Date -> Date. */
export function toDate(value: unknown): Date | undefined {
  if (value instanceof Date) return value;
  if (value && typeof (value as { toDate?: unknown }).toDate === 'function') {
    const d = (value as { toDate: () => Date }).toDate();
    return Number.isNaN(d.getTime()) ? undefined : d;
  }
  return undefined;
}

const str = (v: unknown) => (typeof v === 'string' ? v : undefined);
const num = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? v : undefined);
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;
const DATE = /^\d{4}-\d{2}-\d{2}$/;
const FOODS: FoodRule[] = ['any', 'with', 'without'];
const REMINDERS: ReminderOffset[] = ['none', '1h', '1d'];
const VITAL_TYPES: VitalRecord['type'][] = ['blood-pressure', 'blood-sugar', 'weight', 'heart-rate', 'blood-oxygen'];

export function toMedicineRecord(id: string, d: Data): MedicineRecord | undefined {
  const name = str(d.name);
  const times = Array.isArray(d.times) ? d.times.filter((t): t is string => typeof t === 'string' && TIME.test(t)) : [];
  const startDate = str(d.startDate);
  if (!name || times.length === 0 || !startDate || !DATE.test(startDate)) return undefined;
  const endDate = str(d.endDate);
  return {
    id,
    name,
    strength: str(d.strength) ?? '',
    form: str(d.form) ?? '',
    amount: str(d.amount) ?? '',
    food: FOODS.includes(d.food as FoodRule) ? (d.food as FoodRule) : 'any',
    notes: str(d.notes) || undefined,
    times: [...times].sort(),
    startDate,
    endDate: endDate && DATE.test(endDate) ? endDate : undefined,
    remindersOn: d.remindersOn === true,
    pillsLeft: num(d.pillsLeft),
    fromScan: d.fromScan === true,
    timeZone: str(d.timeZone) ?? 'UTC',
  };
}

export function toDoseRecord(id: string, d: Data): DoseRecord | undefined {
  const medicineId = str(d.medicineId);
  const date = str(d.date);
  const time = str(d.time);
  const state = d.state;
  if (!medicineId || !date || !time || !(state === 'open' || state === 'taken' || state === 'skipped')) return undefined;
  return { id, medicineId, date, time, state, takenAt: toDate(d.takenAt), snoozedUntil: toDate(d.snoozedUntil) };
}

export function toAppointment(id: string, d: Data): Appointment | undefined {
  const doctor = str(d.doctor);
  const startsAt = toDate(d.startsAt);
  if (!doctor || !startsAt) return undefined;
  return {
    id,
    doctor,
    reason: str(d.reason) || undefined,
    place: str(d.place) || undefined,
    startsAt: startsAt.toISOString(),
    timeZone: str(d.timeZone) ?? 'UTC',
    reminder: REMINDERS.includes(d.reminder as ReminderOffset) ? (d.reminder as ReminderOffset) : 'none',
  };
}

export function toVitalRecord(id: string, d: Data): VitalRecord | undefined {
  const type = d.type as VitalRecord['type'];
  const measuredAt = toDate(d.measuredAt);
  if (!VITAL_TYPES.includes(type) || !measuredAt) return undefined;
  const record: VitalRecord = {
    id,
    type,
    unit: str(d.unit) ?? '',
    measuredAt,
    source: d.source === 'device' ? 'device' : 'manual',
    sourceLabel: str(d.sourceLabel) || undefined,
  };
  if (type === 'blood-pressure') {
    const systolic = num(d.systolic);
    const diastolic = num(d.diastolic);
    if (systolic === undefined || diastolic === undefined) return undefined;
    return { ...record, systolic, diastolic, pulse: num(d.pulse) };
  }
  const value = num(d.value);
  return value === undefined ? undefined : { ...record, value };
}

function toBpTarget(v: unknown): BpTarget | undefined {
  if (!v || typeof v !== 'object') return undefined;
  const t = v as Data;
  const [sysMin, sysMax, diaMin, diaMax] = [num(t.sysMin), num(t.sysMax), num(t.diaMin), num(t.diaMax)];
  if (sysMin === undefined || sysMax === undefined || diaMin === undefined || diaMax === undefined) return undefined;
  return { sysMin, sysMax, diaMin, diaMax };
}

function toEmergency(v: unknown): EmergencyInfo | undefined {
  if (!v || typeof v !== 'object') return undefined;
  const e = v as Data;
  const contacts = Array.isArray(e.contacts)
    ? e.contacts.flatMap((c) => {
        const x = (c ?? {}) as Data;
        const name = str(x.name);
        return name ? [{ name, relation: str(x.relation) ?? '', phone: str(x.phone) ?? '' }] : [];
      })
    : [];
  return {
    contacts,
    allergies: str(e.allergies) || undefined,
    conditions: str(e.conditions) || undefined,
    bloodType: str(e.bloodType) || undefined,
  };
}

export function toUserProfile(d: Data): UserProfile {
  const targets = d.targets && typeof d.targets === 'object' ? (d.targets as Data) : undefined;
  const bloodPressure = toBpTarget(targets?.bloodPressure);
  return {
    firstName: str(d.firstName) || undefined,
    region: str(d.region) || undefined,
    birthDate: /^\d{4}-\d{2}-\d{2}$/.test(str(d.birthDate) ?? '') ? str(d.birthDate) : undefined,
    sex: d.sex === 'female' || d.sex === 'male' || d.sex === 'other' ? d.sex : undefined,
    aiConsent: d.aiConsent === true,
    dataConsentAt: toDate(d.dataConsentAt),
    onboardedAt: toDate(d.onboardedAt),
    emergency: toEmergency(d.emergency),
    targets: bloodPressure ? { bloodPressure } : undefined,
  };
}
