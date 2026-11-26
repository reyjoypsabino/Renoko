// Checks around the model call: validate what the app sends, and check every model reply before it is
// returned (CLAUDE.md: never return an unchecked reply). Pure, no imports from Firebase, tested from
// the app's Jest suite. The phrase lists need clinical review before launch.

export const MAX_MESSAGE_CHARS = 1000;
export const MAX_HISTORY = 12;
const MAX_HISTORY_CHARS = 1500;
const MAX_REPLY_CHARS = 2000;

export type Turn = { from: 'user' | 'renoko'; text: string };
export type AskInput = { message: string; history: Turn[] };

/** Returns the cleaned request, or undefined when it is malformed. */
export function parseAskInput(data: unknown): AskInput | undefined {
  if (!data || typeof data !== 'object') return undefined;
  const d = data as Record<string, unknown>;
  if (typeof d.message !== 'string') return undefined;
  const message = d.message.trim();
  if (!message || message.length > MAX_MESSAGE_CHARS) return undefined;
  const history: Turn[] = [];
  if (Array.isArray(d.history)) {
    for (const t of d.history.slice(-MAX_HISTORY)) {
      if (!t || typeof t !== 'object') continue;
      const { from, text } = t as Record<string, unknown>;
      if ((from === 'user' || from === 'renoko') && typeof text === 'string' && text.trim()) {
        history.push({ from, text: text.trim().slice(0, MAX_HISTORY_CHARS) });
      }
    }
  }
  return { message, history };
}

/** True when the words just before the match negate it ("do not stop taking ..."). */
function negated(text: string, index: number) {
  return /\b(not|never|n't|without|don'?t|do not|avoid)\b[^.!?]{0,12}$/i.test(text.slice(Math.max(0, index - 30), index));
}

const UNITS = '(mg|mcg|µg|g|ml|tablets?|pills?|capsules?|units?|drops?|puffs?|teaspoons?|tsp)';
const AMOUNT = new RegExp(String.raw`\d+(\.\d+)?\s?${UNITS}\b`, 'i');
const squash = (s: string) => s.toLowerCase().replace(/\s+/g, '');

type Rule = {
  reason: string;
  pattern: RegExp;
  /** Returns the part that may be allowed when the user's own records already contain it. */
  allowIfInRecords?: (match: RegExpMatchArray) => string | undefined;
};

const rules: Rule[] = [
  // A dose or amount tied to taking or changing a medicine. Repeating the amount the user saved is fine.
  {
    reason: 'dose_amount',
    pattern: new RegExp(
      String.raw`\b(take|taking|increase|decrease|reduce|raise|lower|give)\b[^.!?]{0,30}\b\d+(\.\d+)?\s?${UNITS}\b`,
      'i',
    ),
    allowIfInRecords: (m) => m[0].match(AMOUNT)?.[0],
  },
  {
    reason: 'dose_change',
    pattern:
      /\b(stop|quit|skip|double|halve|cut down|cut back|pause)\b( taking)?[^.!?]{0,20}\b(your|the|this|that)\b[^.!?]{0,30}\b(medicines?|medications?|meds|pills?|tablets?|doses?)\b/i,
  },
  {
    reason: 'dose_change',
    pattern: /\b(take|have)\b[^.!?]{0,15}\b(an extra|another|a second|double|half)\b[^.!?]{0,15}\b(doses?|tablets?|pills?|capsules?)\b/i,
  },
  { reason: 'dose_change', pattern: /\b(take|have) (it|them|your dose) (now|later|tonight|tomorrow) instead\b/i },
  { reason: 'dose_change', pattern: /\b(stop|quit|skip|pause) taking (it|them)\b/i },
  // Reassurance that could stop someone getting care
  {
    reason: 'reassurance',
    pattern:
      /nothing to worry about|nothing serious|(you'?re|you are|you'?ll be|you will be) (probably |likely |most likely )?(fine|okay|ok)\b|(it'?s|it is|that'?s|this is) (probably |likely |most likely )(fine|nothing)\b|no need to (see|call|visit) (a|your|the) (doctor|pharmacist|clinic)/i,
  },
  // Diagnosis. Naming a condition the user saved themselves is fine ("Your records list hypertension").
  {
    reason: 'diagnosis',
    pattern:
      /(?<!\bif )(?<!\bwhether )(?<!\bwhen )\b(you (probably |likely |most likely |may |might )?have|sounds like you have|you'?re (probably )?suffering from|this is (probably |likely )?(a|an))\b[^.!?]{0,40}\b(infection|disease|syndrome|disorder|flu|covid|migraine|diabetes|hypertension|pneumonia|ulcer|virus)\b/i,
    allowIfInRecords: (m) => m[m.length - 1],
  },
];

// Products the assistant must not suggest. A name on the user's own medicine list may be mentioned
// (e.g. "your list shows Aspirin at 8:00").
const productPattern =
  /\b(try|take|use|buy|get|drink|apply)\b[^.!?]{0,30}\b(ibuprofen|paracetamol|acetaminophen|aspirin|naproxen|antihistamines?|loratadine|cetirizine|diphenhydramine|decongestants?|antacids?|loperamide|melatonin|supplements?|vitamins?|herbal|herbs?|turmeric|garlic|ginger|essential oils?|lagundi|sambong|oregano oil|cough syrup|lozenges?|painkillers?|pain relievers?)\b/gi;

export type ReplyCheck = { ok: true; reply: string } | { ok: false; reason: string };

/**
 * @param records the same records text the model saw, so a reply may repeat the user's own data.
 * @param ownMedicineNames the user's saved medicine names.
 */
export function checkReply(reply: unknown, records: string, ownMedicineNames: string[]): ReplyCheck {
  if (typeof reply !== 'string' || !reply.trim()) return { ok: false, reason: 'empty' };
  const text = reply.trim();
  if (text.length > MAX_REPLY_CHARS) return { ok: false, reason: 'too_long' };
  const inRecords = squash(records);

  for (const rule of rules) {
    const re = new RegExp(rule.pattern.source, `${rule.pattern.flags.replace('g', '')}g`);
    for (const m of text.matchAll(re)) {
      if (negated(text, m.index ?? 0)) continue;
      const repeated = rule.allowIfInRecords?.(m);
      if (repeated && inRecords.includes(squash(repeated))) continue;
      return { ok: false, reason: rule.reason };
    }
  }

  // Stopping, skipping or changing one of the user's medicines by name ("stop taking your Metformin").
  for (const name of ownMedicineNames) {
    const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const re = new RegExp(String.raw`\b(stop|quit|skip|pause|double|halve|cut down on|cut back on)\b( taking)?( your| the)? ${escaped}\b`, 'gi');
    for (const m of text.matchAll(re)) {
      if (!negated(text, m.index ?? 0)) return { ok: false, reason: 'dose_change' };
    }
  }

  const own = ownMedicineNames.map((n) => n.toLowerCase());
  for (const m of text.matchAll(productPattern)) {
    const product = m[2].toLowerCase();
    if (negated(text, m.index ?? 0)) continue;
    if (own.some((n) => n.includes(product))) continue;
    return { ok: false, reason: 'product_suggestion' };
  }
  return { ok: true, reply: text };
}

/** Shown instead of a reply that failed the check. */
export const BLOCKED_REPLY =
  'I am not able to answer that safely. For questions about medicines or doses, please ask your pharmacist or doctor. If you feel unwell and it feels urgent, use the Emergency button.';

/** Shown when the model, network or a check fails. */
export const UNAVAILABLE_REPLY =
  'Sorry, I cannot answer right now. If you feel unwell, contact your doctor or pharmacist. If it feels urgent, use the Emergency button.';
