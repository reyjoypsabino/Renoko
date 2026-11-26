import { describe, expect, it } from '@jest/globals';

import { emulatorGoogleIdToken } from './google-emulator';

describe('emulator Google token', () => {
  it('is a stable, verified test identity for the email', () => {
    const token = JSON.parse(emulatorGoogleIdToken('  Sam.Test@Example.com '));
    expect(token).toEqual({
      sub: 'emulator-google-sam.test@example.com',
      email: 'sam.test@example.com',
      email_verified: true,
      name: 'Sam Test',
    });
    expect(emulatorGoogleIdToken('sam.test@example.com')).toBe(emulatorGoogleIdToken('SAM.TEST@example.com'));
  });
});
