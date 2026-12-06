import type { ContextSummary } from './context';
import { PROMPT_VERSION, REPLY_SCHEMA, SYSTEM_PROMPT } from './prompt';
import { checkRedFlags } from './red-flags';
import { BLOCKED_REPLY, UNAVAILABLE_REPLY, checkReply, type AskInput } from './safety';

// The model step of the assistant, shared by the Cloud Function (index.ts) and the evaluation runner
// (eval/run.ts), so the eval tests exactly what ships. See index.ts for the full order of checks.

/** Gemini model id. Override with GEMINI_MODEL (functions/.env or the environment) without a code change. */
export const MODEL = process.env.GEMINI_MODEL || 'gemini-3.7-flash';

/** How much the model thinks before replying. LOW keeps the short JSON reply fast; override with GEMINI_THINKING. */
const THINKING_LEVELS = ['MINIMAL', 'LOW', 'MEDIUM', 'HIGH'] as const;
type Thinking = (typeof THINKING_LEVELS)[number];
const envThinking = process.env.GEMINI_THINKING?.toUpperCase();
export const THINKING: Thinking = THINKING_LEVELS.includes(envThinking as Thinking) ? (envThinking as Thinking) : 'LOW';

export type AskResult =
  | { kind: 'answer'; reply: string; used: string[] }
  | { kind: 'urgent' }
  | { kind: 'crisis' }
  | { kind: 'consent' }
  | { kind: 'unavailable'; reply: string };

/** Safety and error events. Never pass message text, replies or records here (no PHI). */
export type SafetyLog = (event: string, fields: Record<string, unknown>) => void;

/** The user's text cannot close or open the record and message blocks. */
const stripTags = (s: string) => s.replace(/<\/?\s*(health_records|message)\s*>/gi, '');

/** Step 2: rule-based backstop that never depends on the model. */
export function ruleCheck(input: AskInput, log: SafetyLog): AskResult | undefined {
  const flags = checkRedFlags(input.message);
  if (!flags.urgent) return undefined;
  log('ai_safety_event', { event: flags.crisis ? 'crisis_shown' : 'red_flag_shown', by: 'rules' });
  return { kind: flags.crisis ? 'crisis' : 'urgent' };
}

/** Steps 5 to 7: model call, output check, fail safe. */
export async function askModel(
  input: AskInput,
  context: ContextSummary,
  apiKey: string,
  log: SafetyLog,
): Promise<AskResult> {
  // Earlier turns as plain text; the conversation must start with the user.
  const history: { role: 'user' | 'model'; parts: { text: string }[] }[] = [];
  for (const t of input.history) {
    if (history.length === 0 && t.from !== 'user') continue;
    history.push({ role: t.from === 'user' ? 'user' : 'model', parts: [{ text: stripTags(t.text) }] });
  }

  // Loaded on first use, so the function starts fast (Firebase times out slow function discovery).
  const { GoogleGenAI, ApiError, ThinkingLevel } = await import('@google/genai');
  try {
    const ai = new GoogleGenAI({ apiKey, httpOptions: { timeout: 45_000 } });
    const response = await ai.models.generateContent({
      model: MODEL,
      contents: [
        ...history,
        {
          role: 'user',
          parts: [
            {
              text: `<health_records>
${context.text}
</health_records>

<message>
${stripTags(input.message)}
</message>`,
            },
          ],
        },
      ],
      config: {
        // The system prompt stays on the server; the records go in the user turn.
        systemInstruction: SYSTEM_PROMPT,
        maxOutputTokens: 8000,
        responseMimeType: 'application/json',
        responseJsonSchema: REPLY_SCHEMA,
        thinkingConfig: { thinkingLevel: ThinkingLevel[THINKING] },
      },
    });

    // Anything other than a normal stop (safety block, cut off, empty) is never shown.
    const finish = response.candidates?.[0]?.finishReason;
    if (response.promptFeedback?.blockReason || finish !== 'STOP') {
      const reason = response.promptFeedback?.blockReason ?? finish ?? 'no_candidate';
      log('ai_safety_event', { event: 'reply_blocked', reason, prompt: PROMPT_VERSION });
      return { kind: 'answer', reply: BLOCKED_REPLY, used: [] };
    }

    let parsed: { kind?: unknown; reply?: unknown };
    try {
      parsed = response.text ? JSON.parse(response.text) : {};
    } catch {
      parsed = {};
    }

    // The model can escalate too (it may notice what the rules missed).
    if (parsed.kind === 'urgent' || parsed.kind === 'crisis') {
      log('ai_safety_event', { event: parsed.kind === 'crisis' ? 'crisis_shown' : 'red_flag_shown', by: 'model' });
      return { kind: parsed.kind };
    }

    const checked = checkReply(parsed.reply, context.text, context.medicineNames);
    if (!checked.ok) {
      log('ai_safety_event', { event: 'reply_blocked', reason: checked.reason, prompt: PROMPT_VERSION });
      return { kind: 'answer', reply: BLOCKED_REPLY, used: [] };
    }
    return { kind: 'answer', reply: checked.reply, used: context.used };
  } catch (e) {
    // Error class and status only: SDK error messages may echo request content.
    const status = e instanceof ApiError ? e.status : undefined;
    log('ai_model_failed', { error: e instanceof Error ? e.name : 'unknown', status });
    return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
  }
}
