import { describe, expect, it } from '@jest/globals';

import type { VitalRecord } from '@/data/records';

import { bpInTarget, bpRows, bpTodayLabel, latestVitals, whenLabel } from './vitals-logic';

// Synthetic readings only.
const at = (d: number, h: number, m = 0) => new Date(2026, 10, d, h, m);
const now = at(25, 12);
const target = { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 };

const bp = (id: string, systolic: number, diastolic: number, when: Date): VitalRecord => ({
  id,
  type: 'blood-pressure',
  systolic,
  diastolic,
  unit: 'mmHg',
  measuredAt: when,
  source: 'manual',
});

const weight = (id: string, value: number, when: Date): VitalRecord => ({
  id,
  type: 'weight',
  value,
  unit: 'kg',
  measuredAt: when,
  source: 'device',
  sourceLabel: 'Test scale',
});

describe('whenLabel', () => {
  it('says today, yesterday, or the day', () => {
    expect(whenLabel(at(25, 8, 10), now)).toBe('Today, 8:10 am');
    expect(whenLabel(at(24, 20, 5), now)).toBe('Yesterday, 8:05 pm');
    expect(whenLabel(at(23, 8, 20), now)).toBe('Mon, Nov 23, 8:20 am');
  });
});

describe('bpInTarget', () => {
  it('needs both numbers inside the range', () => {
    expect(bpInTarget({ systolic: 120, diastolic: 80 }, target)).toBe(true);
    expect(bpInTarget({ systolic: 131, diastolic: 80 }, target)).toBe(false);
    expect(bpInTarget({ systolic: 120, diastolic: 86 }, target)).toBe(false);
    expect(bpInTarget({ systolic: 85, diastolic: 70 }, target)).toBe(false);
  });
});

describe('latestVitals', () => {
  const records = [
    weight('w1', 69.0, at(23, 7)),
    bp('b1', 124, 79, at(23, 8)),
    bp('b2', 138, 88, at(25, 8, 10)),
    weight('w2', 68.4, at(25, 7, 20)),
    bp('b3', 126, 80, at(24, 8)),
  ];

  it('shows the latest per type in a fixed order with a trend', () => {
    const cards = latestVitals(records, { bloodPressure: target }, now);
    expect(cards.map((c) => c.type)).toEqual(['blood-pressure', 'weight']);
    expect(cards[0]).toMatchObject({ value: '138/88', unit: 'mmHg', takenAtLabel: 'Today, 8:10 am', inTarget: false, trend: [124, 126, 138] });
    expect(cards[1]).toMatchObject({ value: '68.4', trend: [69, 68.4], source: 'device', sourceLabel: 'Test scale', inTarget: undefined });
  });

  it('leaves inTarget unknown when there is no target', () => {
    expect(latestVitals(records, undefined, now)[0].inTarget).toBeUndefined();
  });

  it('keeps the trend to the last 7 readings', () => {
    const many = Array.from({ length: 10 }, (_, i) => weight(`w${i}`, 60 + i, at(10 + i, 7)));
    expect(latestVitals(many, undefined, now)[0].trend).toEqual([63, 64, 65, 66, 67, 68, 69]);
  });
});

describe('bpRows', () => {
  it('lists blood pressure newest first', () => {
    const rows = bpRows([bp('a', 120, 80, at(23, 8)), weight('w', 70, at(25, 7)), bp('b', 130, 84, at(25, 8))], now);
    expect(rows.map((r) => r.id)).toEqual(['b', 'a']);
    expect(rows[0].whenLabel).toBe('Today, 8:00 am');
  });
});

describe('bpTodayLabel', () => {
  it('says not logged when there is no reading today', () => {
    expect(bpTodayLabel([], now)).toBe('Not logged today');
    expect(bpTodayLabel([bp('y', 120, 80, at(24, 8))], now)).toBe('Not logged today');
  });

  it('shows the latest reading from today, ignoring other vitals', () => {
    const records = [bp('a', 128, 82, at(25, 8, 10)), bp('b', 131, 84, at(25, 11, 5)), weight('w', 68, at(25, 11, 30))];
    expect(bpTodayLabel(records, now)).toBe('131/84 at 11:05 am');
  });
});
