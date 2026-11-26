// The red-flag rules live in one file shared with the Cloud Function, so the app (offline) and the
// server (before any model call) escalate the same messages. See functions/src/red-flags.ts.
export { checkRedFlags, type RedFlagResult } from '../../../functions/src/red-flags';
