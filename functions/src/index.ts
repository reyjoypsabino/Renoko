import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import * as logger from 'firebase-functions/logger';
import { defineSecret, defineString } from 'firebase-functions/params';
import { HttpsError, onCall } from 'firebase-functions/v2/https';

import { askModel, ruleCheck, type AskResult, type SafetyLog } from './assistant';
import { buildContext, type RawDoc } from './context';
import { enforceAskLimit, writeAudit } from './limits';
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
// Per-user rate limit and the audit log live in server-only collections (rateLimits, auditLogs; see limits.ts).
// App Check is enforced when the ENFORCE_APP_CHECK parameter is "true" (needs App Check set up in the app first).
// PLANNED: chat history storage.

initializeApp();

/** Set with `firebase functions:secrets:set GEMINI_API_KEY`; for the emulator, functions/.secret.local. */
const geminiKey = defineSecret('GEMINI_API_KEY');

/** Set to "true" once the app sends App Check tokens, so only the real app can call these functions. */
const enforceAppCheck = defineString('ENFORCE_APP_CHECK', { default: 'false' });

/** Named Firestore database ID provisioned for Renoko. */
const firestoreDatabaseId = defineString('FIRESTORE_DATABASE_ID', {
  default: 'ai-studio-android-renoko-c31c69b6-58ab-47b1-b032-aa2231b94811',
});

const firestoreDb = () => {
  const id = firestoreDatabaseId.value();
  return id && id !== '(default)' ? getFirestore(id) : getFirestore();
};

const log: SafetyLog = (event, fields) => (event.endsWith('_failed') ? logger.error : logger.info)(event, fields);

/** How far back readings are read for the summary. */
const VITALS_DAYS = 30;

async function loadRecords(uid: string, now: Date) {
  const db = firestoreDb();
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
  { secrets: [geminiKey], region: 'us-central1', timeoutSeconds: 60, memory: '256MiB', maxInstances: 10, enforceAppCheck: enforceAppCheck.value() === 'true' },
  async (request): Promise<AskResult> => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError('unauthenticated', 'Sign in to use the assistant.');
    const input = parseAskInput(request.data);
    if (!input) throw new HttpsError('invalid-argument', 'The message is empty or too long.');

    // Urgent and crisis messages are answered below without limits, so help is never rate limited.
    const flagged = ruleCheck(input, log);
    if (flagged) return flagged;

    await enforceAskLimit(firestoreDb(), uid);

    const now = new Date();
    let records: Awaited<ReturnType<typeof loadRecords>>;
    try {
      records = await loadRecords(uid, now);
    } catch (e) {
      logger.error('ai_records_failed', { error: e instanceof Error ? e.name : 'unknown' });
      return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
    }

    if (records.profile?.aiConsent !== true) return { kind: 'consent' };

    const apiKey = geminiKey.value();
    if (!apiKey) {
      logger.warn('ai_not_configured');
      return { kind: 'unavailable', reply: UNAVAILABLE_REPLY };
    }

    const context = buildContext(records, now);
    logger.info('audit_phi_read', { uid, purpose: 'assistant_reply', kinds: context.used });
    await writeAudit(firestoreDb(), { uid, action: 'assistant_read', kinds: context.used }).catch((e) =>
      logger.error('audit_write_failed', { error: e instanceof Error ? e.name : 'unknown' }),
    );
    return askModel(input, context, apiKey, log);
  },
);

/**
 * Delete the caller's account (CLAUDE.md HIPAA "user rights"): every document under users/{uid} (profile,
 * medicines, doses, vitals, appointments, and any subcollection added later), then the sign-in account.
 * Only the signed-in user can delete their own account; the uid comes from the verified ID token, never
 * from the request. The audit entry records whose account was deleted, not what it held.
 * Storage has no user files yet (scan photos stay on the phone); when scans move to Storage, delete
 * users/{uid}/ there too. Backups age out within the retention window (policy, planned).
 * PLANNED: require a recent sign-in (re-authentication) before deleting.
 */
export const deleteAccount = onCall(
  { region: 'us-central1', timeoutSeconds: 120, memory: '256MiB', maxInstances: 5, enforceAppCheck: enforceAppCheck.value() === 'true' },
  async (request): Promise<{ deleted: true }> => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError('unauthenticated', 'Sign in to delete your account.');
    // A fixed word from the app's confirm step, so a stray call cannot delete an account.
    if ((request.data as { confirm?: unknown } | undefined)?.confirm !== 'DELETE') {
      throw new HttpsError('invalid-argument', 'Confirm the deletion first.');
    }
    try {
      const db = firestoreDb();
      await db.recursiveDelete(db.collection('users').doc(uid));
      await getAuth().deleteUser(uid);
    } catch (e) {
      logger.error('account_delete_failed', { uid, error: e instanceof Error ? e.name : 'unknown' });
      throw new HttpsError('internal', 'Could not delete the account. Try again.');
    }
    logger.info('audit_account_deleted', { uid });
    await writeAudit(firestoreDb(), { uid, action: 'account_deleted' }).catch(() => {});
    return { deleted: true };
  },
);
