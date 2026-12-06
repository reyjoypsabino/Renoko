import { describe, expect, it } from '@jest/globals';

import type { VitalRecord } from '@/data/records';

import {
  bpInTarget,
  bpRows,
  bpTodayLabel,
  chartValues,
  defaultUnit,
  isSingleVital,
  latestVitals,
  parseReading,
  rangeHint,
  readingRows,
  specFor,
  whenLabel,
} from './vitals-logic';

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

describe('one-number vitals', () => {
  const sugar = (id: string, value: number, unit: string, when: Date): VitalRecord => ({
    id,
    type: 'blood-sugar',
    value,
    unit,
    measuredAt: when,
    source: 'manual',
  });

  it('knows which types are one number', () => {
    expect(isSingleVital('weight')).toBe(true);
    expect(isSingleVital('blood-oxygen')).toBe(true);
    expect(isSingleVital('blood-pressure')).toBe(false);
    expect(isSingleVital('mood')).toBe(false);
  });

  it('parses whole numbers and one decimal, with a dot or a comma', () => {
    const kg = specFor('weight', 'kg');
    expect(parseReading('68', kg)).toBe(68);
    expect(parseReading('68.4', kg)).toBe(68.4);
    expect(parseReading(' 68,4 ', kg)).toBe(68.4);
    expect(parseReading('68.45', kg)).toBeUndefined();
    const bpm = specFor('heart-rate', 'bpm');
    expect(parseReading('72', bpm)).toBe(72);
    expect(parseReading('72.5', bpm)).toBeUndefined();
  });

  it('rejects empty, non-numbers and typos outside the range', () => {
    const mg = specFor('blood-sugar', 'mg/dL');
    expect(parseReading('', mg)).toBeUndefined();
    expect(parseReading('abc', mg)).toBeUndefined();
    expect(parseReading('-5', mg)).toBeUndefined();
    expect(parseReading('1200', mg)).toBeUndefined();
    expect(parseReading('19', mg)).toBeUndefined();
    expect(parseReading('600', mg)).toBe(600);
    const spo2 = specFor('blood-oxygen', '%');
    expect(parseReading('101', spo2)).toBeUndefined();
    expect(parseReading('97', spo2)).toBe(97);
  });

  it('allows a decimal in mmol/L but not in mg/dL', () => {
    expect(parseReading('5.6', specFor('blood-sugar', 'mmol/L'))).toBe(5.6);
    expect(parseReading('5.6', specFor('blood-sugar', 'mg/dL'))).toBeUndefined();
  });

  it('explains the allowed range in plain words', () => {
    expect(rangeHint(specFor('heart-rate', 'bpm'))).toBe('Enter a whole number from 20 to 250');
    expect(rangeHint(specFor('weight', 'kg'))).toBe('Enter a number from 2 to 300');
  });

  it('falls back to the first unit for an unknown one', () => {
    expect(specFor('weight', 'stone').unit).toBe('kg');
  });

  it('starts with the unit of the latest reading, else the region usual unit', () => {
    expect(defaultUnit('weight', [], 'PH')).toBe('kg');
    expect(defaultUnit('weight', [], 'US')).toBe('lb');
    expect(defaultUnit('blood-sugar', [], 'GB')).toBe('mmol/L');
    expect(defaultUnit('blood-sugar', [], undefined)).toBe('mg/dL');
    const records = [sugar('a', 100, 'mg/dL', at(20, 8)), sugar('b', 5.4, 'mmol/L', at(24, 8))];
    expect(defaultUnit('blood-sugar', records, 'US')).toBe('mmol/L');
    expect(defaultUnit('weight', [weight('w', 150, at(24, 8))], 'US')).toBe('kg');
  });

  it('lists readings of one type, newest first, with their own unit', () => {
    const records = [sugar('a', 100, 'mg/dL', at(23, 8)), sugar('b', 5.4, 'mmol/L', at(25, 8)), weight('w', 68, at(25, 9))];
    expect(readingRows(records, 'blood-sugar', now)).toEqual([
      { id: 'b', value: '5.4', unit: 'mmol/L', whenLabel: 'Today, 8:00 am', source: 'manual' },
      { id: 'a', value: '100', unit: 'mg/dL', whenLabel: 'Mon, Nov 23, 8:00 am', source: 'manual' },
    ]);
  });

  it('charts one unit only, oldest first, within the time range', () => {
    const records = [
      sugar('old', 90, 'mg/dL', at(1, 8)),
      sugar('a', 110, 'mg/dL', at(24, 8)),
      sugar('b', 5.4, 'mmol/L', at(24, 9)),
      sugar('c', 95, 'mg/dL', at(22, 8)),
    ];
    const weekAgo = now.getTime() - 7 * 24 * 60 * 60_000;
    expect(chartValues(records, 'blood-sugar', 'mg/dL', weekAgo)).toEqual([95, 110]);
  });
});
