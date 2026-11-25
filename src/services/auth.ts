// Sign-in service. PLANNED: Firebase Auth (email one-time code via a Cloud Function, Sign in with
// Apple, Google). Nothing is wired up yet, so this file only defines the shape the screens use.
//
// In development builds (__DEV__) a clearly labelled preview mode lets the flow be tried:
// no email is sent, any 6 digits work except 000000, which acts as a wrong code.
// In release builds every call fails with AuthNotConnectedError, so nobody is "signed in" by accident.

export class AuthNotConnectedError extends Error {
  constructor() {
    super('Sign-in is not connected yet.');
  }
}

export const authPreviewMode = __DEV__;

export const CODE_LENGTH = 6;
export const CODE_TRIES = 3;
export const RESEND_SECONDS = 30;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export function isValidEmail(email: string) {
  return EMAIL.test(email.trim());
}

export async function sendEmailCode(email: string): Promise<void> {
  if (!authPreviewMode) throw new AuthNotConnectedError();
  if (!isValidEmail(email)) throw new Error('invalid-email');
}

/** Resolves true when the code is right, false when it is wrong. */
export async function verifyEmailCode(_email: string, code: string): Promise<boolean> {
  if (!authPreviewMode) throw new AuthNotConnectedError();
  return code.length === CODE_LENGTH && code !== '000000';
}
