import { describe, expect, it } from '@jest/globals';

import type { DoseRecord, MedicineRecord } from '@/data/records';

import {
  buildTodayDoses,
  datesLabel,
  doseId,
  doseInstructions,
  isDueOn,
  scheduleLabel,
  toDateKey,
  toMedicine,
  weekHistory,
} from './schedule-logic';

// Synthetic medicines only.
const med = (over: Partial<MedicineRecord> = {}): MedicineRecord => ({
  id: 'm1',
  name: 'Testamol 5 mg',
  strength: '5 mg',
  form: 'tablet',
  amount: '1 tablet',
  food: 'any',
  times: ['08:00'],
  startDate: '2026-11-01',
  remindersOn: true,
  fromScan: false,
  timeZone: 'Asia/Manila',
  ...over,
});

const at = (d: number, h: number, m = 0) => new Date(2026, 10, d, h, m);
const record = (medicineId: string, date: string, time: string, over: Partial<DoseRecord> = {}): DoseRecord => ({
  id: doseId(medicineId, date, time),
  medicineId,
  date,
  time,
  state: 'taken',
  takenAt: at(25, 8, 2),
  ...over,
});

describe('keys and labels', () => {
  it('uses local calendar days', () => {
    expect(toDateKey(at(5, 23, 59))).toBe('2026-11-05');
  });

  it('builds a stable dose id', () => {
    expect(doseId('m1', '2026-11-25', '08:00')).toBe('m1_2026-11-25_0800');
  });

  it('describes the schedule and dates', () => {
    expect(scheduleLabel(med({ times: ['08:00', '20:00'] }))).toBe('Every day · 8:00 am, 8:00 pm');
    expect(datesLabel(med())).toBe('From Sun, Nov 1 · ongoing');
    expect(datesLabel(med({ endDate: '2026-11-12' }))).toBe('From Sun, Nov 1 · until Thu, Nov 12');
  });

  it('repeats the entered instructions without changing them', () => {
    expect(doseInstructions(med())).toBe('1 tablet');
    expect(doseInstructions(med({ food: 'with' }))).toBe('1 tablet, with food');
  });

  it('knows when a medicine is due', () => {
    const m = med({ startDate: '2026-11-10', endDate: '2026-11-20' });
    expect(isDueOn(m, '2026-11-09')).toBe(false);
    expect(isDueOn(m, '2026-11-10')).toBe(true);
    expect(isDueOn(m, '2026-11-20')).toBe(true);
    expect(isDueOn(m, '2026-11-21')).toBe(false);
  });
});

describe('buildTodayDoses', () => {
  const meds = [
    med({ id: 'a', name: 'A', times: ['08:00'] }),
    med({ id: 'b', name: 'B', times: ['13:00'] }),
    med({ id: 'c', name: 'C', times: ['20:00', '21:00'] }),
  ];

  it('marks taken, missed, next and upcoming', () => {
    const doses = buildTodayDoses(meds, [record('a', '2026-11-25', '08:00')], at(25, 15));
    expect(doses.map((d) => [d.id, d.state])).toEqual([
      ['a_2026-11-25_0800', 'taken'],
      ['b_2026-11-25_1300', 'missed'],
      ['c_2026-11-25_2000', 'next'],
      ['c_2026-11-25_2100', 'upcoming'],
    ]);
    expect(doses[0].detail).toBe('8:00 am · 1 tablet · taken 8:02 am');
  });

  it('keeps a just-due dose as next until it is an hour late', () => {
    const doses = buildTodayDoses([meds[1]], [], at(25, 13, 59));
    expect(doses[0].state).toBe('next');
    expect(buildTodayDoses([meds[1]], [], at(25, 14, 1))[0].state).toBe('missed');
  });

  it('shows skipped doses', () => {
    const doses = buildTodayDoses([meds[0]], [record('a', '2026-11-25', '08:00', { state: 'skipped', takenAt: undefined })], at(25, 9));
    expect(doses[0].state).toBe('skipped');
  });

  it('keeps an active snooze and ignores an expired one', () => {
    const snoozed = record('b', '2026-11-25', '13:00', { state: 'open', takenAt: undefined, snoozedUntil: at(25, 14, 30) });
    const doses = buildTodayDoses([meds[1]], [snoozed], at(25, 14, 20));
    expect(doses[0]).toMatchObject({ state: 'next', snoozedUntil: '2:30 pm', snoozeAt: '14:30' });
    expect(buildTodayDoses([meds[1]], [snoozed], at(25, 14, 40))[0].state).toBe('missed');
  });

  it('leaves out medicines that are not due today', () => {
    expect(buildTodayDoses([med({ startDate: '2026-11-26' })], [], at(25, 9))).toEqual([]);
    expect(buildTodayDoses([med({ endDate: '2026-11-24' })], [], at(25, 9))).toEqual([]);
  });

  it('ignores records from other days', () => {
    const doses = buildTodayDoses([meds[0]], [record('a', '2026-11-24', '08:00')], at(25, 7));
    expect(doses[0].state).toBe('next');
  });
});

describe('weekHistory', () => {
  it('summarises the last 7 days, oldest first', () => {
    const m = med({ startDate: '2026-11-20', times: ['08:00', '20:00'] });
    const records = [
      record('m1', '2026-11-20', '08:00'),
      record('m1', '2026-11-20', '20:00'),
      record('m1', '2026-11-21', '08:00'),
      // 21st 20:00 missing -> missed
      record('m1', '2026-11-22', '08:00', { state: 'skipped', takenAt: undefined }),
      record('m1', '2026-11-22', '20:00'),
      record('m1', '2026-11-23', '08:00'),
      record('m1', '2026-11-23', '20:00'),
      record('m1', '2026-11-24', '08:00'),
      record('m1', '2026-11-24', '20:00'),
      record('m1', '2026-11-25', '08:00'),
      // 25th 20:00 not due yet
    ];
    const history = weekHistory(m, records, at(25, 12));
    expect(history.map((h) => h.state)).toEqual(['empty', 'taken', 'missed', 'skipped', 'taken', 'taken', 'taken']);
    expect(history[6].day).toBe('W');
  });

  it('shows today as empty before the first dose is due', () => {
    expect(weekHistory(med({ startDate: '2026-11-25' }), [], at(25, 7)).at(-1)?.state).toBe('empty');
  });
});

describe('toMedicine', () => {
  it('builds the screen shape with labels', () => {
    const m = toMedicine(med({ food: 'with', pillsLeft: 9, notes: 'Take at night.' }), [], at(25, 7));
    expect(m).toMatchObject({
      id: 'm1',
      schedule: 'Every day · 8:00 am',
      food: 'With food',
      reminderTime: '8:00 am',
      pillsLeft: 9,
      notes: 'Take at night.',
    });
    expect(m.history).toHaveLength(7);
  });
});
