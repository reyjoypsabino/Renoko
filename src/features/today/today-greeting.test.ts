import { describe, expect, it } from '@jest/globals';

import type { Dose } from '@/data/types';

import { greetingText, greetingTitle } from './today-greeting';

const dose = (state: Dose['state']): Dose => ({
  id: state,
  medicineId: 'm',
  medicineName: 'Sample',
  detail: '',
  scheduledAt: '08:00',
  timeLabel: '8:00 am',
  instructions: '',
  state,
});

describe('Today greeting', () => {
  it('greets by time of day, with the name when saved', () => {
    expect(greetingTitle(new Date(2026, 10, 26, 8), 'Sam')).toBe('Good morning, Sam');
    expect(greetingTitle(new Date(2026, 10, 26, 13), ' ')).toBe('Good afternoon');
    expect(greetingTitle(new Date(2026, 10, 26, 20))).toBe('Good evening');
  });

  it('describes today’s doses without judging them', () => {
    expect(greetingText([], false)).toMatch(/Add your medicines/);
    expect(greetingText([], true)).toBe('No medicines are due today.');
    expect(greetingText([dose('taken'), dose('missed'), dose('upcoming')], true)).toBe('1 of 3 doses taken today.');
    expect(greetingText([dose('next')], true)).toBe('0 of 1 dose taken today.');
    expect(greetingText([dose('taken'), dose('taken')], true)).toBe('All 2 doses taken today. Well done!');
  });
});
