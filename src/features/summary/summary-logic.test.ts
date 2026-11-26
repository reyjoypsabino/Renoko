import { describe, expect, it } from '@jest/globals';

import type { DoseRecord, MedicineRecord, VitalRecord } from '@/data/records';

import { doseId } from '../today/schedule-logic';
import {
  buildReadingSummaries,
  buildWeekSummary,
  dayCaption,
  dayStatus,
  weekSubtitle,
  weekTotals,
} from './summary-logic';

// Synthetic data only.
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
const dose = (medicineId: string, date: string, time: string, state: DoseRecord['state']): DoseRecord => ({
  id: doseId(medicineId, date, time),
  medicineId,
  date,
  time,
  state,
});

// Thursday, Nov 26 2026, 10:00. The week is Fri Nov 20 .. Thu Nov 26.
const now = at(26, 10);

describe('buildWeekSummary', () => {
  it('is empty when there are no medicines', () => {
    const week = buildWeekSummary([], [], now);
    expect(week.days.map((d) => d.day)).toEqual(['Fri', 'Sat', 'Sun', 'Mon', 'Tue', 'Wed', 'Thu']);
    expect(week.days.every((d) => d.due === 0)).toBe(true);
    expect(week.notTaken).toEqual([]);
    expect(week.byMedicine).toEqual([]);
    expect(weekTotals(week.days)).toEqual({ due: 0, taken: 0, notTaken: 0, ratio: 0 });
    expect(weekSubtitle(week.days)).toBe('No doses due yet · last 7 days');
  });

  it('counts taken, skipped and missed doses, and leaves later doses today as pending', () => {
    const m = med({ times: ['08:00', '20:00'], startDate: '2026-11-25' });
    const records = [
      dose('m1', '2026-11-25', '08:00', 'taken'),
      dose('m1', '2026-11-25', '20:00', 'skipped'),
      // Today 08:00 has no record and is 2 hours late: missed. Today 20:00 is not due yet: pending.
    ];
    const week = buildWeekSummary([m], records, now);

    const [wed, thu] = week.days.slice(-2);
    expect(wed).toMatchObject({ day: 'Wed', due: 2, taken: 1, skipped: 1, missed: 0, pending: 0 });
    expect(thu).toMatchObject({ day: 'Thu', due: 2, taken: 0, skipped: 0, missed: 1, pending: 1 });
    // Days before the start date have nothing due.
    expect(week.days.slice(0, 5).every((d) => d.due === 0)).toBe(true);

    expect(weekTotals(week.days)).toEqual({ due: 3, taken: 1, notTaken: 2, ratio: 1 / 3 });
    expect(weekSubtitle(week.days)).toBe('1 of 3 doses taken · last 7 days');
    expect(week.notTaken).toEqual([
      { id: 'm1_2026-11-25_2000', medicineName: 'Testamol 5 mg', whenLabel: 'Wed, Nov 25 · 8:00 pm', state: 'skipped' },
      { id: 'm1_2026-11-26_0800', medicineName: 'Testamol 5 mg', whenLabel: 'Thu, Nov 26 · 8:00 am', state: 'missed' },
    ]);
    expect(week.byMedicine).toEqual([{ name: 'Testamol 5 mg', taken: 1, due: 3 }]);
  });

  it('does not count a dose as missed within the grace period', () => {
    const m = med({ times: ['09:30'], startDate: '2026-11-26' });
    const week = buildWeekSummary([m], [], now);
    expect(week.days[6]).toMatchObject({ due: 1, missed: 0, pending: 1 });
    expect(week.notTaken).toEqual([]);
  });
});

describe('day status and caption', () => {
  it('says when nothing was due', () => {
    const d = { day: 'Mon', due: 0, taken: 0, missed: 0, skipped: 0 };
    expect(dayStatus(d)).toBe('none');
    expect(dayCaption(d)).toBe('none due');
  });

  it('shows progress so far for today', () => {
    const d = { day: 'Thu', due: 2, taken: 1, missed: 0, skipped: 0, pending: 1 };
    expect(dayStatus(d)).toBe('pending');
    expect(dayCaption(d)).toBe('1/2 so far');
  });
});

describe('buildReadingSummaries', () => {
  const bp = (id: string, day: number, systolic: number, diastolic: number): VitalRecord => ({
    id,
    type: 'blood-pressure',
    systolic,
    diastolic,
    unit: 'mmHg',
    measuredAt: at(day, 8),
    source: 'manual',
  });

  it('is empty without readings in the last 7 days', () => {
    expect(buildReadingSummaries([], undefined, now)).toEqual([]);
    expect(buildReadingSummaries([bp('old', 10, 120, 80)], undefined, now)).toEqual([]);
  });

  it('summarises the week against the user target', () => {
    const records = [bp('a', 24, 128, 82), bp('b', 25, 141, 88), bp('c', 26, 122, 79), bp('old', 10, 150, 95)];
    const target = { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 };
    const [s] = buildReadingSummaries(records, { bloodPressure: target }, now);
    expect(s).toMatchObject({
      type: 'blood-pressure',
      latest: '122/79',
      values: [128, 141, 122],
      low: 122,
      high: 141,
      inTarget: 2,
      outside: 1,
      sourceLabel: 'Typed by you',
      sourceKind: 'manual',
    });
  });

  it('leaves target counts out when no target is set', () => {
    const [s] = buildReadingSummaries([bp('a', 26, 128, 82)], undefined, now);
    expect(s.inTarget).toBeUndefined();
    expect(s.outside).toBeUndefined();
  });
});
