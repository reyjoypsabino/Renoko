import type { Firestore } from 'firebase-admin/firestore';
import { HttpsError } from 'firebase-functions/v2/https';

import { nextWindow } from './window';

// Per-user rate limit and the audit trail. Both live in collections that only the Cloud Functions can reach
// (the Firestore rules deny every client). Neither stores health information: only the user id, what kind of
// action happened, which kinds of records were read, and when.

/** Throws resource-exhausted when this user has asked too many questions in the current window. */
export async function enforceAskLimit(db: Firestore, uid: string, now = Date.now()) {
  const ref = db.collection('rateLimits').doc(uid);
  const allowed = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const data = snap.data() as { start?: number; count?: number } | undefined;
    const step = nextWindow(data?.start != null && data.count != null ? { start: data.start, count: data.count } : undefined, now);
    if (step.allowed) tx.set(ref, step.state);
    return step.allowed;
  });
  if (!allowed) throw new HttpsError('resource-exhausted', 'You have asked a lot of questions. Try again in a little while.');
}

/** HIPAA documentation is kept for six years; set a Firestore TTL policy on `expireAt` to apply it. */
const RETAIN_MS = 6 * 365 * 24 * 60 * 60 * 1000;

/** Record that PHI was read or changed. Never put message text, replies or record values in `detail`. */
export async function writeAudit(
  db: Firestore,
  entry: { uid: string; action: 'assistant_read' | 'account_deleted'; kinds?: string[] },
  now = new Date(),
) {
  await db.collection('auditLogs').add({
    uid: entry.uid,
    action: entry.action,
    kinds: entry.kinds ?? [],
    at: now,
    expireAt: new Date(now.getTime() + RETAIN_MS),
  });
}
