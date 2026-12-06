// Pure rate-limit window logic (no imports, so the app's test run can cover it).

/** At most this many assistant questions per user in each window. */
export const ASK_LIMIT = 30;
export const ASK_WINDOW_MS = 60 * 60 * 1000;

export function nextWindow(
  state: { start: number; count: number } | undefined,
  now: number,
  limit = ASK_LIMIT,
  windowMs = ASK_WINDOW_MS,
): { allowed: boolean; state: { start: number; count: number } } {
  if (!state || now - state.start >= windowMs) return { allowed: true, state: { start: now, count: 1 } };
  if (state.count >= limit) return { allowed: false, state };
  return { allowed: true, state: { start: state.start, count: state.count + 1 } };
}

