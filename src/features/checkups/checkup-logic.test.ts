import { describe, expect, it } from '@jest/globals';

import type { Appointment } from '@/data/types';

import {
  nextCheckupTitle,
  checkupSubtitle,
  combineDayAndTime,
  formatWhen,
  reminderAt,
  upcomingCheckups,
  validateCheckup,
} from './checkup-logic';

// Synthetic appointments only.
const at = (month: number, day: number, h = 9, m = 0) => new Date(2026, month, day, h, m);
const now = at(10, 25, 8, 0); // Wed, Nov 25 2026, 8:00 am

const appt = (id: string, startsAt: Date, extra: Partial<Appointment> = {}): Appointment => ({
  id,
  doctor: `Dr. Test ${id}`,
  startsAt: startsAt.toISOString(),
  timeZone: 'UTC',
  reminder: '1d',
  ...extra,
});

describe('formatWhen', () => {
  it('uses a short, fixed format', () => {
    expect(formatWhen(at(11, 3, 9, 30))).toBe('Thu, Dec 3 · 9:30 am');
    expect(formatWhen(at(11, 3, 14, 5))).toBe('Thu, Dec 3 · 2:05 pm');
  });
});

describe('combineDayAndTime', () => {
  it('takes the day from one date and the time from the other', () => {
    expect(combineDayAndTime(at(11, 3, 0, 0), at(0, 1, 14, 45))).toEqual(at(11, 3, 14, 45));
  });
});

describe('validateCheckup', () => {
  it('accepts a doctor and a future time', () => {
    expect(validateCheckup({ doctor: 'Dr. Reyes', startsAt: at(11, 3) }, now)).toEqual({});
  });

  it('asks for the doctor when it is empty or only spaces', () => {
    expect(validateCheckup({ doctor: '   ', startsAt: at(11, 3) }, now).doctor).toMatch(/doctor or clinic/);
  });

  it('rejects a time that has already passed', () => {
    expect(validateCheckup({ doctor: 'Dr. Reyes', startsAt: at(10, 25, 7, 59) }, now).when).toMatch(/later than now/);
    expect(validateCheckup({ doctor: 'Dr. Reyes', startsAt: now }, now).when).toBeDefined();
  });
});

describe('reminderAt', () => {
  it('fires one day or one hour before', () => {
    expect(reminderAt(appt('a', at(11, 3, 9)), now)).toEqual(at(11, 2, 9));
    expect(reminderAt(appt('a', at(11, 3, 9), { reminder: '1h' }), now)).toEqual(at(11, 3, 8));
  });

  it('has no reminder when turned off or when it would be in the past', () => {
    expect(reminderAt(appt('a', at(11, 3), { reminder: 'none' }), now)).toBeUndefined();
    // Appointment at 10 am today: "1 day before" would have been yesterday.
    expect(reminderAt(appt('a', at(10, 25, 10)), now)).toBeUndefined();
  });
});

describe('upcomingCheckups', () => {
  it('drops past ones and sorts soonest first', () => {
    const list = [appt('late', at(11, 20)), appt('past', at(10, 1)), appt('soon', at(11, 1))];
    expect(upcomingCheckups(list, now).map((a) => a.id)).toEqual(['soon', 'late']);
  });
});

describe('checkupSubtitle', () => {
  it('includes the place and reminder', () => {
    const a = appt('a', at(11, 3, 9, 30), { place: 'City Health Center', reminder: '1h' });
    expect(checkupSubtitle(a)).toBe('Thu, Dec 3 · 9:30 am · City Health Center · reminder 1 hour before');
  });

  it('says when there is no reminder', () => {
    expect(checkupSubtitle(appt('a', at(11, 3, 9, 30), { reminder: 'none' }))).toBe('Thu, Dec 3 · 9:30 am · no reminder');
  });
});

describe('nextCheckupTitle', () => {
  const now = new Date(2026, 10, 26, 22, 0);
  it('counts calendar days, not hours', () => {
    expect(nextCheckupTitle(new Date(2026, 10, 26, 23, 0), now)).toBe('Next check-up today');
    expect(nextCheckupTitle(new Date(2026, 10, 27, 8, 0), now)).toBe('Next check-up tomorrow');
    expect(nextCheckupTitle(new Date(2026, 11, 3, 9, 30), now)).toBe('Next check-up in 7 days');
  });
});
