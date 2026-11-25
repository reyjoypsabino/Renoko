import { describe, expect, it } from '@jest/globals';

import type { Dose } from '@/data/types';

import { assignNext, formatTime, markTaken, nextDose, skipDose, snoozeDose } from './dose-logic';

// Synthetic doses only.
const dose = (id: string, scheduledAt: string, state: Dose['state']): Dose => ({
  id,
  medicineName: `Medicine ${id}`,
  detail: `${scheduledAt} · 1 tablet`,
  scheduledAt,
  timeLabel: scheduledAt,
  instructions: '1 tablet',
  state,
});

const day = () => [
  dose('a', '08:00', 'taken'),
  dose('b', '13:00', 'missed'),
  dose('c', '20:00', 'next'),
  dose('d', '21:00', 'upcoming'),
];

const at = (h: number, m = 0) => new Date(2026, 10, 25, h, m);

describe('formatTime', () => {
  it('uses 12-hour time with am/pm', () => {
    expect(formatTime(at(0, 5))).toBe('12:05 am');
    expect(formatTime(at(8, 2))).toBe('8:02 am');
    expect(formatTime(at(12))).toBe('12:00 pm');
    expect(formatTime(at(20, 30))).toBe('8:30 pm');
  });
});

describe('assignNext', () => {
  it('makes the earliest open dose next, whatever the list order', () => {
    const doses = assignNext([dose('late', '21:00', 'upcoming'), dose('early', '09:00', 'upcoming')]);
    expect(nextDose(doses)?.id).toBe('early');
    expect(doses.find((d) => d.id === 'late')?.state).toBe('upcoming');
  });

  it('leaves taken, skipped and missed doses alone', () => {
    const doses = assignNext([dose('t', '07:00', 'taken'), dose('s', '08:00', 'skipped'), dose('m', '09:00', 'missed')]);
    expect(doses.map((d) => d.state)).toEqual(['taken', 'skipped', 'missed']);
    expect(nextDose(doses)).toBeUndefined();
  });
});

describe('markTaken', () => {
  it('records the time and moves next to the following dose', () => {
    const doses = markTaken(day(), 'c', at(20, 4));
    expect(doses.find((d) => d.id === 'c')).toMatchObject({ state: 'taken', detail: '20:00 · 1 tablet · taken 8:04 pm' });
    expect(nextDose(doses)?.id).toBe('d');
  });

  it('lets a missed dose be taken without changing which dose is next', () => {
    const doses = markTaken(day(), 'b', at(14));
    expect(doses.find((d) => d.id === 'b')?.state).toBe('taken');
    expect(nextDose(doses)?.id).toBe('c');
  });

  it('leaves no next dose after the last one is taken', () => {
    const doses = markTaken(markTaken(day(), 'c', at(20)), 'd', at(21));
    expect(nextDose(doses)).toBeUndefined();
  });

  it('does nothing to a dose that is already taken', () => {
    const doses = day();
    expect(markTaken(doses, 'a', at(9)).find((d) => d.id === 'a')).toEqual(doses[0]);
  });

  it('does not change the input list', () => {
    const doses = day();
    markTaken(doses, 'c', at(20));
    expect(doses[2].state).toBe('next');
  });
});

describe('skipDose', () => {
  it('marks the dose skipped and moves next on', () => {
    const doses = skipDose(day(), 'c');
    expect(doses.find((d) => d.id === 'c')?.state).toBe('skipped');
    expect(nextDose(doses)?.id).toBe('d');
  });

  it('cannot skip a dose that was already taken', () => {
    expect(skipDose(day(), 'a').find((d) => d.id === 'a')?.state).toBe('taken');
  });
});

describe('snoozeDose', () => {
  it('keeps the dose next and shows when the reminder comes back', () => {
    const doses = snoozeDose(day(), 'c', at(20, 5));
    expect(nextDose(doses)).toMatchObject({ id: 'c', snoozedUntil: '8:15 pm' });
  });

  it('never reminds before the dose is due when snoozed early', () => {
    const doses = snoozeDose(day(), 'c', at(8, 14));
    expect(nextDose(doses)?.snoozedUntil).toBe('8:10 pm');
  });

  it('clears the snooze once the dose is taken', () => {
    const doses = markTaken(snoozeDose(day(), 'c', at(20)), 'c', at(20, 12));
    expect(doses.find((d) => d.id === 'c')?.snoozedUntil).toBeUndefined();
  });
});
