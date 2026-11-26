import { currentIdToken } from './auth';
import { functionsUrl } from './firebase';

// Calls the Renoko assistant Cloud Function (functions/src/index.ts, "askRenoko").
// The app never talks to the model and holds no model key or system prompt (CLAUDE.md).
// It uses the callable protocol over fetch ({ data } in, { result } out, Firebase ID token in the
// Authorization header), so no extra native module is needed.
// Messages and replies are PHI: never log them, and never put them in a URL.

export type AssistantTurn = { from: 'user' | 'renoko'; text: string };

/** What the function returns. Keep in step with AskResult in functions/src/assistant.ts. */
export type AssistantResult =
  | { kind: 'answer'; reply: string; used: string[] }
  | { kind: 'urgent' }
  | { kind: 'crisis' }
  | { kind: 'consent' }
  | { kind: 'unavailable'; reply: string };

const TIMEOUT_MS = 60_000;

export const OFFLINE_REPLY =
  'I cannot reach Renoko right now. Check your internet connection and try again. If you feel unwell, contact your doctor or pharmacist. If it feels urgent, use the Emergency button.';

function isResult(value: unknown): value is AssistantResult {
  if (!value || typeof value !== 'object') return false;
  const v = value as Record<string, unknown>;
  switch (v.kind) {
    case 'answer':
      return typeof v.reply === 'string' && Array.isArray(v.used);
    case 'unavailable':
      return typeof v.reply === 'string';
    case 'urgent':
    case 'crisis':
    case 'consent':
      return true;
    default:
      return false;
  }
}

/** Never throws: any failure becomes a safe "cannot answer" result. */
export async function askAssistant(message: string, history: AssistantTurn[]): Promise<AssistantResult> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const token = await currentIdToken();
    if (!token) return { kind: 'unavailable', reply: 'Please sign in again to use the assistant.' };
    const res = await fetch(functionsUrl('askRenoko'), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify({ data: { message, history } }),
      signal: controller.signal,
    });
    const body = (await res.json().catch(() => undefined)) as { result?: unknown } | undefined;
    if (res.ok && isResult(body?.result)) return body.result;
    return { kind: 'unavailable', reply: OFFLINE_REPLY };
  } catch {
    return { kind: 'unavailable', reply: OFFLINE_REPLY };
  } finally {
    clearTimeout(timer);
  }
}

/** Words for the "Based on" line under a reply, from the kinds of record the function used. */
export function basedOnLabel(used: string[]) {
  const words: Record<string, string> = {
    medicines: 'your medicines',
    today: "today's doses",
    vitals: 'your readings',
    checkups: 'your check-ups',
    'health info': 'your health info',
  };
  const parts = used.map((u) => words[u]).filter(Boolean);
  if (parts.length === 0) return undefined;
  const list = parts.length === 1 ? parts[0] : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
  return `Based on ${list} saved in Renoko.`;
}
