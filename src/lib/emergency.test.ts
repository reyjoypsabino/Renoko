import { afterEach, describe, expect, it } from '@jest/globals';

import {
  cleanEmergencyNumber,
  customEmergencyNumber,
  emergencyNumberError,
  getEmergencyNumber,
  setCustomNumbers,
  standardEmergencyNumber,
} from './emergency';

afterEach(() => setCustomNumbers({}));

describe('emergency number', () => {
  it('uses the standard number for the region, else 112', () => {
    expect(getEmergencyNumber('PH')).toBe('911');
    expect(getEmergencyNumber('GB')).toBe('999');
    expect(getEmergencyNumber('ZZ')).toBe('112');
  });

  it("uses the user's own number for that region only", () => {
    setCustomNumbers({ PH: '117' });
    expect(getEmergencyNumber('PH')).toBe('117');
    expect(customEmergencyNumber('PH')).toBe('117');
    expect(standardEmergencyNumber('PH')).toBe('911');
    expect(getEmergencyNumber('US')).toBe('911');
  });

  it('keeps only what the dialer needs', () => {
    expect(cleanEmergencyNumber(' 1-1-7 ')).toBe('117');
    expect(cleanEmergencyNumber('+63 2 8888 0000')).toBe('+63288880000');
  });

  it('refuses numbers that cannot be dialed', () => {
    expect(emergencyNumberError('')).toBe('Enter a number');
    expect(emergencyNumberError('help')).toBe('Use numbers only, like 911 or 117');
    expect(emergencyNumberError('1')).toBe('Use 2 to 15 digits');
    expect(emergencyNumberError('1234567890123456')).toBe('Use 2 to 15 digits');
    expect(emergencyNumberError('117')).toBeUndefined();
    expect(emergencyNumberError('(02) 8888 0000')).toBeUndefined();
  });
});
