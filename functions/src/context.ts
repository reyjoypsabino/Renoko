// Builds the short summary of the user's own records that the model sees with each question.
// Pure (no Firebase imports) so it is tested from the app's Jest suite.
//
// Minimum necessary (CLAUDE.md HIPAA): no name, email, uid, doctor names, places, phone numbers,
// emergency contacts or free-text medicine notes. Only what helps answer a health question:
// medicines and their schedule, today's doses, recent readings and targets, upcoming check-up dates
// and reasons, allergies and conditions the user saved.
// All of this is PHI. Never log the output.

type Data = Record<string, unknown>;

export type RawDoc = { id: string; data: Data };

export type RawRecords = {
  profile?: Data;
  medicines: RawDoc[];
  doses: RawDoc[];
  vitals: RawDoc[];
  appointments: RawDoc[];
};

const str = (v: unknown) => (typeof v === 'string' && v.trim() ? v.trim() : undefined);
const num = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? v : undefined);

/** Firestore Timestamp (anything with toDate) or Date -> Date. */
export function toDate(value: unknown): Date | undefined {
  if (value instanceof Date) return value;
  if (value && typeof (value as { toDate?: unknown }).toDate === 'function') {
    const d = (value as { toDate: () => Date }).toDate();
    return Number.isNaN(d.getTime()) ? undefined : d;
  }
  return undefined;
}

/** Free text the user typed, cut short and flattened so it cannot pose as structure. */
const clip = (v: unknown, max = 80) => {
  const s = str(v);
  return s ? s.replace(/[\r\n<>]+/g, ' ').slice(0, max) : undefined;
};

const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;
const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Local date "YYYY-MM-DD" and time "HH:mm" in an IANA zone. Falls back to UTC for a bad zone. */
export function localParts(date: Date, timeZone: string) {
  let parts: Intl.DateTimeFormatPart[];
  try {
    parts = new Intl.DateTimeFormat('en-CA', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    }).formatToParts(date);
  } catch {
    return localParts(date, 'UTC');
  }
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? '00';
  return { date: `${get('year')}-${get('month')}-${get('day')}`, time: `${get('hour')}:${get('minute')}` };
}

const minutes = (hhmm: string) => {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
};

/** Same rule as the app (schedule-logic.ts): an open dose this late counts as missed. */
const MISSED_AFTER_MINUTES = 60;

const FOOD: Record<string, string> = { with: 'with food', without: 'without food' };

const VITAL_LABEL: Record<string, string> = {
  'blood-pressure': 'Blood pressure',
  'blood-sugar': 'Blood sugar',
  weight: 'Weight',
  'heart-rate': 'Heart rate',
  'blood-oxygen': 'Blood oxygen',
};

export type ContextSummary = {
  /** Text block given to the model. */
  text: string;
  /** Which kinds of record were included, for the "Based on" line in the app (no values). */
  used: ('medicines' | 'today' | 'vitals' | 'checkups' | 'health info')[];
  /** Medicine names, so the output check can tell the user's own medicines from new suggestions. */
  medicineNames: string[];
};

/** How many recent readings of each type the model sees. */
const READINGS_PER_TYPE = 5;

export function buildContext(raw: RawRecords, now: Date): ContextSummary {
  const lines: string[] = [];
  const used: ContextSummary['used'] = [];

  // Medicines that are active today, in the user's own words.
  type Med = { id: string; name: string; times: string[]; timeZone: string; line: string };
  const meds: Med[] = [];
  for (const { id, data: d } of raw.medicines) {
    const name = clip(d.name, 60);
    const times = Array.isArray(d.times) ? d.times.filter((t): t is string => typeof t === 'string' && TIME.test(t)).sort() : [];
    const startDate = str(d.startDate);
    if (!name || times.length === 0 || !startDate || !DATE.test(startDate)) continue;
    const timeZone = str(d.timeZone) ?? 'UTC';
    const today = localParts(now, timeZone).date;
    const endDate = str(d.endDate);
    if (startDate > today || (endDate && DATE.test(endDate) && endDate < today)) continue;
    const details = [
      clip(d.strength, 30),
      clip(d.form, 30),
      clip(d.amount, 40) && `${clip(d.amount, 40)} per dose`,
      FOOD[String(d.food)],
      `at ${times.join(', ')}`,
      endDate && DATE.test(endDate) ? `until ${endDate}` : undefined,
      d.fromScan === true ? 'added from a prescription scan' : undefined,
      num(d.pillsLeft) !== undefined ? `${num(d.pillsLeft)} left` : undefined,
    ].filter(Boolean);
    meds.push({ id, name, times, timeZone, line: `- ${name}: ${details.join(', ')}` });
  }

  lines.push('Medicines (as the user or their clinician entered them):');
  if (meds.length > 0) {
    used.push('medicines');
    lines.push(...meds.map((m) => m.line));
  } else {
    lines.push('- None saved.');
  }

  // Today's doses: taken / skipped / missed / still to come, in each medicine's own time zone.
  const doseState = new Map<string, string>();
  for (const { data: d } of raw.doses) {
    const key = `${d.medicineId}_${d.date}_${d.time}`;
    if (d.state === 'taken' || d.state === 'skipped' || d.state === 'open') doseState.set(key, String(d.state));
  }
  const todayLines: string[] = [];
  for (const m of meds) {
    const local = localParts(now, m.timeZone);
    for (const t of m.times) {
      const stored = doseState.get(`${m.id}_${local.date}_${t}`);
      const late = minutes(local.time) - minutes(t);
      const state =
        stored === 'taken' ? 'taken' : stored === 'skipped' ? 'skipped' : late > MISSED_AFTER_MINUTES ? 'missed (not marked taken)' : late >= 0 ? 'due now' : 'later today';
      todayLines.push(`- ${t} ${m.name}: ${state}`);
    }
  }
  if (meds.length > 0) {
    const tz = meds[0].timeZone;
    lines.push('', `Today's doses (user's local time now: ${localParts(now, tz).time}):`);
    if (todayLines.length > 0) {
      used.push('today');
      lines.push(...todayLines.sort());
    }
  }

  // Recent readings, newest first, plus the target the user and their doctor set.
  const byType = new Map<string, { at: Date; text: string; source: string }[]>();
  for (const { data: d } of raw.vitals) {
    const type = str(d.type);
    const at = toDate(d.measuredAt);
    if (!type || !VITAL_LABEL[type] || !at) continue;
    const unit = clip(d.unit, 10) ?? '';
    let value: string | undefined;
    if (type === 'blood-pressure') {
      const sys = num(d.systolic);
      const dia = num(d.diastolic);
      if (sys === undefined || dia === undefined) continue;
      const pulse = num(d.pulse);
      value = `${sys}/${dia} ${unit}${pulse !== undefined ? `, pulse ${pulse}` : ''}`;
    } else {
      const v = num(d.value);
      if (v === undefined) continue;
      value = `${v} ${unit}`;
    }
    const list = byType.get(type) ?? [];
    list.push({ at, text: value.trim(), source: d.source === 'device' ? 'device' : 'typed' });
    byType.set(type, list);
  }
  lines.push('', 'Recent readings (newest first):');
  if (byType.size > 0) {
    used.push('vitals');
    for (const [type, list] of byType) {
      list.sort((a, b) => b.at.getTime() - a.at.getTime());
      const shown = list.slice(0, READINGS_PER_TYPE).map((r) => `${r.text} (${r.at.toISOString().slice(0, 16)}Z, ${r.source})`);
      lines.push(`- ${VITAL_LABEL[type]}: ${shown.join('; ')}`);
    }
  } else {
    lines.push('- None saved.');
  }
  const bp = (raw.profile?.targets as Data | undefined)?.bloodPressure as Data | undefined;
  if (bp && [bp.sysMin, bp.sysMax, bp.diaMin, bp.diaMax].every((v) => num(v) !== undefined)) {
    lines.push(`- Blood pressure target set by the user and their doctor: ${bp.sysMin}-${bp.sysMax} / ${bp.diaMin}-${bp.diaMax} mmHg`);
  } else {
    lines.push('- No blood pressure target saved.');
  }

  // Upcoming check-ups: date and reason only (no doctor name or place).
  const upcoming = raw.appointments
    .map(({ data: d }) => ({ at: toDate(d.startsAt), reason: clip(d.reason, 60) }))
    .filter((a): a is { at: Date; reason: string | undefined } => !!a.at && a.at.getTime() >= now.getTime())
    .sort((a, b) => a.at.getTime() - b.at.getTime())
    .slice(0, 3);
  lines.push('', 'Upcoming check-ups:');
  if (upcoming.length > 0) {
    used.push('checkups');
    lines.push(...upcoming.map((a) => `- ${a.at.toISOString().slice(0, 10)}${a.reason ? `: ${a.reason}` : ''}`));
  } else {
    lines.push('- None saved.');
  }

  // Allergies and conditions the user chose to save (never contacts or blood type).
  const emergency = raw.profile?.emergency as Data | undefined;
  const allergies = clip(emergency?.allergies, 200);
  const conditions = clip(emergency?.conditions, 200);
  lines.push('', 'Health info the user saved:');
  lines.push(`- Allergies: ${allergies ?? 'not saved'}`);
  lines.push(`- Conditions: ${conditions ?? 'not saved'}`);
  if (allergies || conditions) used.push('health info');

  lines.push('', 'Prescription scans: only medicines added from a scan are marked above. Scan images are not available.');

  return { text: lines.join('\n'), used, medicineNames: meds.map((m) => m.name) };
}
