import type { FoodRule } from '@/data/records';

// Turns the text that on-device OCR read from a prescription photo into medicine *suggestions*.
// Rules, not a model: every result is shown to the user to check and fix before anything is saved
// (CLAUDE.md: scan results are suggestions, never auto-saved).
//
// What it does NOT do:
// - It never invents a dose. Amount and strength are copied from the text or left empty.
// - It does not read the patient's or doctor's name, address or licence numbers (minimum necessary).
// Times are only filled when the prescription says how often ("twice a day" -> 08:00 and 20:00), and
// are marked as suggested so the screen asks the user to set them to when they actually take it.

export type ScanField = 'name' | 'strength' | 'amount' | 'times';

export type ScannedMedicine = {
  name: string;
  strength: string;
  form: string;
  amount: string;
  /** "HH:mm", sorted. Empty when the text does not say how often (for example "as needed"). */
  times: string[];
  /** True when the times come from a frequency like "twice a day", not from clock times in the text. */
  timesSuggested: boolean;
  food: FoodRule;
  /** Days to take it, when written ("for 7 days"). */
  durationDays?: number;
  /** Number dispensed, when written ("#30", "Qty: 30"). */
  quantity?: number;
  asNeeded: boolean;
  /** Fields the text did not give, so the screen can ask for them. */
  missing: ScanField[];
  /** The lines this suggestion came from, shown so the user can compare. */
  source: string[];
};

export type ScanResult = { medicines: ScannedMedicine[]; lineCount: number };

// Longer units first, so "15 mg/5 ml" is not cut at "mg".
const UNIT = String.raw`(?:mg\s?\/\s?\d*\s?ml|mcg|mg|µg|ug|g|ml|iu|units?|%)`;
const STRENGTH = new RegExp(String.raw`(\d+(?:[.,]\d+)?(?:\s?\/\s?\d+(?:[.,]\d+)?)?)\s?(${UNIT})(?![a-z])`, 'i');

const FORMS: [RegExp, string][] = [
  [/\b(tab|tabs|tablet|tablets|tablt)\b/i, 'tablet'],
  [/\b(cap|caps|capsule|capsules)\b/i, 'capsule'],
  [/\b(syr|syrup|susp|suspension)\b/i, 'syrup'],
  [/\b(drop|drops|gtt|gtts)\b/i, 'drops'],
  [/\b(inhaler|puff|puffs)\b/i, 'inhaler'],
  [/\b(cream|ointment|oint|gel)\b/i, 'cream'],
  [/\b(inj|injection)\b/i, 'injection'],
  [/\b(sachet|sachets)\b/i, 'sachet'],
];

/** Lines that hold personal or clinic details, never medicines. */
const SKIP =
  /^\s*(patient|name|pangalan|age|edad|sex|gender|date|petsa|address|tirahan|dob|birth|dr\.?\s|doctor|physician|clinic|hospital|signature|lic(ense)?\.?|prc|ptr|s2|tel|phone|mobile|email|follow.?up|diagnosis|dx)\b/i;

const NUMBER_WORDS: Record<string, string> = { one: '1', two: '2', three: '3', four: '4', half: '½', isa: '1', dalawa: '2' };

const AMOUNT = new RegExp(
  String.raw`\b(\d+(?:[.,]\d+)?|½|1\/2|one|two|three|four|half|isa|dalawa)\s*(tab(?:let)?s?|cap(?:sule)?s?|ml|mL|drops?|puffs?|sachets?|teaspoons?|tsp|tbsp|patch(?:es)?|application)\b`,
  'i',
);

const UNIT_NAMES: [RegExp, string, string][] = [
  [/^tab/i, 'tablet', 'tablets'],
  [/^cap/i, 'capsule', 'capsules'],
  [/^ml$/i, 'ml', 'ml'],
  [/^drop/i, 'drop', 'drops'],
  [/^puff/i, 'puff', 'puffs'],
  [/^sachet/i, 'sachet', 'sachets'],
  [/^(teaspoon|tsp)/i, 'teaspoon', 'teaspoons'],
  [/^tbsp/i, 'tablespoon', 'tablespoons'],
  [/^patch/i, 'patch', 'patches'],
  [/^application/i, 'application', 'applications'],
];

/** How many times a day, from the usual English, Latin and Filipino wording. */
const FREQUENCY: [RegExp, number][] = [
  [/\b(qid|q\.i\.d\.?|four times (a|per) day|4\s?x\s?(a\s)?day|4\s?x\s?daily|every 6 ?(hours|hrs|h)|q6h|apat na beses)\b/i, 4],
  [/\b(tid|t\.i\.d\.?|thrice (a |per )?day|thrice daily|three times (a|per) day|3\s?x\s?(a\s)?day|3\s?x\s?daily|every 8 ?(hours|hrs|h)|q8h|tatlong beses)\b/i, 3],
  [/\b(bid|b\.i\.d\.?|twice (a |per )?day|twice daily|two times (a|per) day|2\s?x\s?(a\s)?day|2\s?x\s?daily|every 12 ?(hours|hrs|h)|q12h|dalawang beses)\b/i, 2],
  [/\b(od|o\.d\.?|qd|q\.d\.?|once (a |per )?day|once daily|daily|every day|1\s?x\s?(a\s)?day|1\s?x\s?daily|every 24 ?(hours|hrs|h)|isang beses|araw.?araw)\b/i, 1],
];

const SUGGESTED_TIMES: Record<number, string[]> = {
  1: ['08:00'],
  2: ['08:00', '20:00'],
  3: ['08:00', '14:00', '20:00'],
  4: ['08:00', '12:00', '16:00', '20:00'],
};

const BEDTIME = /\b(bedtime|at night|night time|nighttime|hs|h\.s\.?|before (sleep|bed)|bago matulog|sa gabi)\b/i;
const MORNING = /\b(morning|in the am|every am|sa umaga|upon waking)\b/i;
const AS_NEEDED = /\b(prn|p\.r\.n\.?|as needed|when needed|if needed|as required|kung kailangan)\b/i;
const WITH_FOOD = /\b(after (meals?|eating|food|breakfast|lunch|dinner)|with (meals?|food)|pc|p\.c\.?|pagkatapos kumain)\b/i;
const WITHOUT_FOOD = /\b(before (meals?|eating|food|breakfast|lunch|dinner)|empty stomach|ac|a\.c\.?|bago kumain)\b/i;
const DURATION = /\b(?:for|x|times|in)\s*(\d{1,3})\s*(days?|d|araw|weeks?|wks?|linggo)\b/i;
const QUANTITY = /(?:#\s?(\d{1,4})\b|\b(?:qty|quantity|dispense|disp)\.?\s*:?\s*#?\s*(\d{1,4})\b)/i;
const CLOCK = /\b([01]?\d|2[0-3])[:.]([0-5]\d)\s*(am|pm)?\b|\b(1[0-2]|0?[1-9])\s*(am|pm)\b/gi;

function normalizeLines(raw: string[]) {
  return raw
    .flatMap((block) => block.split(/\r?\n/))
    .map((l) => l.replace(/\s+/g, ' ').trim())
    .filter((l) => l.length > 0);
}

function formOf(text: string) {
  return FORMS.find(([re]) => re.test(text))?.[1] ?? '';
}

/** "Rx 1. Tab. Amlodipine 5 mg" -> "Amlodipine" (letters only, 2 to 4 words). */
function nameBefore(text: string) {
  const cleaned = text
    .replace(/^\s*(rx|℞)\s*[:.]?\s*/i, '')
    .replace(/^\s*\(?\d{1,2}[.)]\s*/, '')
    .replace(/^\s*[-•*]\s*/, '')
    .replace(/\b(tab|tabs|tablet|tablets|cap|caps|capsule|capsules|syr|syrup|susp|inj|sig)\b\.?/gi, ' ')
    .replace(/[^A-Za-zÀ-ÿ\s\-+]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  const words = cleaned.split(' ').filter((w) => w.length > 1);
  if (words.length === 0) return '';
  const name = words.slice(0, 4).join(' ');
  return name.length >= 3 && name.length <= 60 ? capitalize(name) : '';
}

const capitalize = (s: string) => s.replace(/\b([a-zà-ÿ])/g, (c) => c.toUpperCase());

function amountOf(text: string) {
  const m = AMOUNT.exec(text);
  if (!m) return '';
  const count = NUMBER_WORDS[m[1].toLowerCase()] ?? (m[1] === '1/2' ? '½' : m[1].replace(',', '.'));
  const unit = UNIT_NAMES.find(([re]) => re.test(m[2]));
  if (!unit) return `${count} ${m[2]}`;
  const plural = Number(count) > 1;
  return `${count} ${plural ? unit[2] : unit[1]}`;
}

function clockTimes(text: string) {
  const out = new Set<string>();
  for (const m of text.matchAll(CLOCK)) {
    let hour: number;
    let minute = 0;
    let ampm: string | undefined;
    if (m[1] !== undefined) {
      hour = Number(m[1]);
      minute = Number(m[2]);
      ampm = m[3];
    } else {
      hour = Number(m[4]);
      ampm = m[5];
    }
    if (ampm) {
      const pm = ampm.toLowerCase() === 'pm';
      if (hour === 12) hour = pm ? 12 : 0;
      else if (pm) hour += 12;
    } else if (m[1] !== undefined && !/[:]/.test(m[0])) {
      continue; // "5.5" is more likely a number than a time when there is no am/pm.
    }
    out.add(`${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`);
  }
  return [...out].sort();
}

function timesOf(text: string): { times: string[]; suggested: boolean; asNeeded: boolean } {
  const asNeeded = AS_NEEDED.test(text);
  const written = clockTimes(text);
  if (written.length > 0) return { times: written, suggested: false, asNeeded };
  const perDay = FREQUENCY.find(([re]) => re.test(text))?.[1];
  if (perDay === 1 && BEDTIME.test(text)) return { times: ['21:00'], suggested: true, asNeeded };
  if (perDay) return { times: SUGGESTED_TIMES[perDay], suggested: true, asNeeded };
  if (BEDTIME.test(text)) return { times: ['21:00'], suggested: true, asNeeded };
  if (MORNING.test(text)) return { times: ['08:00'], suggested: true, asNeeded };
  return { times: [], suggested: false, asNeeded };
}

function foodOf(text: string): FoodRule {
  if (WITHOUT_FOOD.test(text)) return 'without';
  if (WITH_FOOD.test(text)) return 'with';
  return 'any';
}

function durationOf(text: string) {
  const m = DURATION.exec(text);
  if (!m) return undefined;
  const n = Number(m[1]);
  const weeks = /^(w|linggo)/i.test(m[2]);
  const days = weeks ? n * 7 : n;
  return days >= 1 && days <= 365 ? days : undefined;
}

function quantityOf(text: string) {
  const m = QUANTITY.exec(text);
  const n = m ? Number(m[1] ?? m[2]) : NaN;
  return Number.isFinite(n) && n > 0 && n <= 1000 ? n : undefined;
}

/** A line that starts a medicine: has a strength (5 mg), or a form word plus a name. */
function startsMedicine(line: string) {
  if (SKIP.test(line)) return false;
  const strength = STRENGTH.exec(line);
  if (strength) return nameBefore(line.slice(0, strength.index)).length > 0;
  return /^\s*(rx|℞|\(?\d{1,2}[.)])?\s*(tab|tabs|tablet|cap|caps|capsule|syr|syrup)\b\.?\s+[A-Za-z]{3,}/i.test(line);
}

function buildMedicine(head: string, rest: string[]): ScannedMedicine | undefined {
  const strengthMatch = STRENGTH.exec(head);
  const name = nameBefore(strengthMatch ? head.slice(0, strengthMatch.index) : head);
  if (!name) return undefined;
  const strength = strengthMatch ? `${strengthMatch[1].replace(/\s/g, '').replace(',', '.')} ${normalizeUnit(strengthMatch[2])}` : '';
  const all = [head, ...rest].join(' ');
  const { times, suggested, asNeeded } = timesOf(all);
  const amount = amountOf(strengthMatch ? head.slice(strengthMatch.index + strengthMatch[0].length) + ' ' + rest.join(' ') : all);
  const form = formOf(all) || formFromAmount(amount);
  const missing: ScanField[] = [];
  if (!strength) missing.push('strength');
  if (!amount) missing.push('amount');
  if (times.length === 0) missing.push('times');
  return {
    name,
    strength,
    form,
    amount,
    times,
    timesSuggested: suggested,
    food: foodOf(all),
    durationDays: durationOf(all),
    quantity: quantityOf(all),
    asNeeded,
    missing,
    source: [head, ...rest],
  };
}

function normalizeUnit(unit: string) {
  const u = unit.toLowerCase().replace(/\s/g, '');
  if (u === 'ug' || u === 'µg') return 'mcg';
  if (u === 'ml') return 'ml';
  if (u.startsWith('unit')) return 'units';
  if (u === 'iu') return 'IU';
  return u;
}

function formFromAmount(amount: string) {
  if (/tablet/.test(amount)) return 'tablet';
  if (/capsule/.test(amount)) return 'capsule';
  if (/\bml\b|teaspoon|tablespoon/.test(amount)) return 'syrup';
  if (/drop/.test(amount)) return 'drops';
  if (/puff/.test(amount)) return 'inhaler';
  return '';
}

/**
 * Reads medicines from OCR text. Each medicine starts at a line with a name and strength
 * ("Amlodipine 5 mg") and takes the following instruction lines ("1 tab once a day after meals")
 * until the next medicine. At most 8 medicines.
 */
/** Units that only medicines use. Grams and millilitres also appear on food and product labels. */
const DRUG_UNITS = /\b(mg|mcg|µg|ug|iu|units?)\b|%|\/\s?\d*\s?ml/i;

/**
 * Keeps a line only when something says it is a medicine: a drug unit, a dose form, how much, how
 * often, as needed, a food rule, a duration or a quantity. "Canned goods 155 g" on a shopping list has none.
 */
function looksLikeMedicine(m: ScannedMedicine) {
  return (
    DRUG_UNITS.test(m.strength) ||
    !!m.form ||
    !!m.amount ||
    m.times.length > 0 ||
    m.asNeeded ||
    m.food !== 'any' ||
    m.durationDays !== undefined ||
    m.quantity !== undefined
  );
}

export function parsePrescription(ocrBlocks: string[]): ScanResult {
  const lines = normalizeLines(ocrBlocks);
  const medicines: ScannedMedicine[] = [];
  let head: string | undefined;
  let rest: string[] = [];
  const flush = () => {
    if (head) {
      const med = buildMedicine(head, rest);
      if (med && looksLikeMedicine(med)) medicines.push(med);
    }
    head = undefined;
    rest = [];
  };
  for (const line of lines) {
    if (startsMedicine(line)) {
      flush();
      head = line;
    } else if (head && !SKIP.test(line) && rest.length < 4) {
      rest.push(line);
    }
  }
  flush();
  return { medicines: medicines.slice(0, 8), lineCount: lines.length };
}
