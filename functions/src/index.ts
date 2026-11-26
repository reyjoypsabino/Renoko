import { initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import * as logger from 'firebase-functions/logger';
import { defineSecret } from 'firebase-functions/params';
import { HttpsError, onCall } from 'firebase-functions/v2/https';

import { askModel, ruleCheck, type AskResult, type SafetyLog } from './assistant';
import { buildContext, type RawDoc } from './context';
import { UNAVAILABLE_REPLY, parseAskInput } from './safety';

// Renoko assistant backend (CLAUDE.md "AI assistant guardrails").
// Order of checks, so nothing unchecked reaches the user:
//   1. signed in, valid request
//   2. rule-based red-flag check on the message: urgent/crisis returns at once, the model is not called
//   3. the user agreed to AI help (profile.aiConsent)
//   4. minimum-necessary summary of the user's own records (no name, email, doctor names, contacts)
//   5. model call with the server-side system prompt and structured output
//   6. output check on the reply; anything that fails is replaced with a safe message
//   7. any error: a safe "cannot answer" message (the app also shows the emergency options)
// Logs never contain message text, replies or records (no PHI). Safety events carry no user id;
// the audit entry records whose records were read and which kinds, not the values.
//
// Before real PHI: a signed BAA with the model provider is required (CLAUDE.md HIPAA).
// PLANNED: App Check, per-user rate limit, chat history storage, audit log in a retained store.

initializeApp();

/** Set with `firebase functions:secrets:set ANTHROPIC_API_KEY`; for the emulator, functions/.secret.local. */
const anthropicKey = defineSecret('ANTHROPIC_API_KEY');

const log: SafetyLog = (event, fields) => (event.endsWith('_failed') ? logger.error : logger.info)(event, fields);

/** How far back readings are read for the summary. */
const VITALS_DAYS = 30;

async function loadRecords(uid: string, now: Date) {
  const db = getFirestore();
  const user = db.collection('users').doc(uid);
  const since = new Date(now.getTime() - VITALS_DAYS * 24 * 60 * 60 * 1000);
  // Doses are keyed by local date; reading from yesterday on covers every time zone.
  const yesterday = new Date(now.getTime() - 36 * 60 * 60 * 1000).toISOString().slice(0, 10);
  const [profile, medicines, doses, vitals, appointments] = await Promise.all([
    user.get(),
    user.collection('medicines').limit(50).get(),
    user.collection('doses').where('date', '>=', yesterday).limit(200).get(),
    user.collection('vitals').where('measuredAt', '>=', since).orderBy('measuredAt', 'desc').limit(100).get(),
    user.collection('appointments').where('startsAt', '>=', now).orderBy('startsAt').limit(5).get(),
  ]);
  const docs = (s: FirebaseFirestore.QuerySnapshot): RawDoc[] => s.docs.map((d) => ({ id: d.id, data: d.data() }));
  return {
    profile: profile.data(),
    medicines: docs(medicines),
    doses: docs(doses),
    vitals: docs(vitals),
    appointments: docs(appointments),
  };
}

export const askRenoko = onCall(
  { secrets: [anthropicKey], region: 'us-central1', timeoutSeconds: 60, memory: '256MiB', maxInstances: 10 },
  async (request): Promise<AskResult> => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError('unauthenticated', 'Sign in to use the assistant.');
    const input = parseAskInput(request.data);
    if (!input) throw new HttpsError('invalid-argument', 'The message is empty or too long.');

    const flagged = ruleCheck(input, log);
    if (flagged) return flagged;

    const now = new Date();
    let records: Awaited<ReturnType<typeof loadRecords>>;
    try {
      records = await loadRecords(uid, now);
    } catch (e) {
      logger.error('ai_records_failed', { error: e instanceof Error ? e.name : 'unknown' });
      return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
    }

    if (records.profile?.aiConsent !== true) return { kind: 'consent' };

    const apiKey = anthropicKey.value();
    if (!apiKey) {
      logger.warn('ai_not_configured');
      return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
    }

    const context = buildContext(records, now);
    logger.info('audit_phi_read', { uid, purpose: 'assistant_reply', kinds: context.used });
    return askModel(input, context, apiKey, log);
  },
);
