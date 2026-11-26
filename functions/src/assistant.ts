import type Anthropic from '@anthropic-ai/sdk';

import type { ContextSummary } from './context';
import { PROMPT_VERSION, REPLY_SCHEMA, SYSTEM_PROMPT } from './prompt';
import { checkRedFlags } from './red-flags';
import { BLOCKED_REPLY, UNAVAILABLE_REPLY, checkReply, type AskInput } from './safety';

// The model step of the assistant, shared by the Cloud Function (index.ts) and the evaluation runner
// (eval/run.ts), so the eval tests exactly what ships. See index.ts for the full order of checks.

export const MODEL = 'claude-opus-5-5';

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
  const history: Anthropic.Beta.BetaMessageParam[] = [];
  for (const t of input.history) {
    if (history.length === 0 && t.from !== 'user') continue;
    history.push({ role: t.from === 'user' ? 'user' : 'assistant', content: stripTags(t.text) });
  }

  // Loaded on first use, so the function starts fast (Firebase times out slow function discovery).
  const { default: AnthropicClient } = await import('@anthropic-ai/sdk');
  try {
    const client = new AnthropicClient({ apiKey, maxRetries: 1, timeout: 45_000 });
    const response = await client.beta.messages.create({
      model: MODEL,
      max_tokens: 8000,
      // On a safety-classifier decline, the API retries on a fallback model in the same call.
      betas: ['server-side-fallback-2026-07-01'],
      fallbacks: 'default',
      thinking: { type: 'adaptive' },
      output_config: { effort: 'medium', format: { type: 'json_schema', schema: REPLY_SCHEMA } },
      // The system prompt is fixed, so it is cached across users; the records go in the user turn.
      system: [{ type: 'text', text: SYSTEM_PROMPT, cache_control: { type: 'ephemeral' } }],
      messages: [
        ...history,
        {
          role: 'user',
          content: `<health_records>\n${context.text}\n</health_records>\n\n<message>\n${stripTags(input.message)}\n</message>`,
        },
      ],
    });

    if (response.stop_reason === 'refusal' || response.stop_reason === 'max_tokens') {
      log('ai_safety_event', { event: 'reply_blocked', reason: response.stop_reason, prompt: PROMPT_VERSION });
      return { kind: 'answer', reply: BLOCKED_REPLY, used: [] };
    }

    const text = [...response.content].reverse().find((b) => b.type === 'text');
    let parsed: { kind?: unknown; reply?: unknown };
    try {
      parsed = text && text.type === 'text' ? JSON.parse(text.text) : {};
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
    const status = e instanceof AnthropicClient.APIError ? e.status : undefined;
    log('ai_model_failed', { error: e instanceof Error ? e.name : 'unknown', status });
    return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
  }
}
