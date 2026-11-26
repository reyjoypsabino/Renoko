// Test Google accounts for the Firebase Auth emulator (development builds only).
// The emulator accepts an unsigned JSON "ID token" for the Google provider, so no Google servers or
// real accounts are involved. Use synthetic addresses only (CLAUDE.md: never real PHI in development).

/** Suggested synthetic account shown in the picker. */
export const SAMPLE_GOOGLE_TEST_EMAIL = 'sam.test@example.com';

/** Unsigned Google ID token the Auth emulator understands. Same email always gives the same Google id. */
export function emulatorGoogleIdToken(email: string) {
  const normalized = email.trim().toLowerCase();
  const name = normalized.split('@')[0].replace(/[._-]+/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase());
  return JSON.stringify({
    sub: `emulator-google-${normalized}`,
    email: normalized,
    email_verified: true,
    name,
  });
}
