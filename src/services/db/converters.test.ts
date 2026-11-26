import { describe, expect, it } from '@jest/globals';

import { toAppointment, toDate, toDoseRecord, toMedicineRecord, toUserProfile, toVitalRecord } from './converters';

// Synthetic documents only.
const ts = (iso: string) => ({ toDate: () => new Date(iso) });

describe('toDate', () => {
  it('reads Firestore timestamps and rejects other values', () => {
    expect(toDate(ts('2026-11-25T08:00:00Z'))?.toISOString()).toBe('2026-11-25T08:00:00.000Z');
    expect(toDate('2026-11-25')).toBeUndefined();
    expect(toDate(null)).toBeUndefined();
  });
});

describe('toMedicineRecord', () => {
  const doc = {
    name: 'Testamol 5 mg',
    strength: '5 mg',
    form: 'tablet',
    amount: '1 tablet',
    food: 'with',
    times: ['20:00', '08:00', 'bad'],
    startDate: '2026-11-01',
    endDate: null,
    remindersOn: true,
    pillsLeft: 9,
    fromScan: false,
    timeZone: 'Asia/Manila',
  };

  it('keeps valid times, sorted', () => {
    expect(toMedicineRecord('m1', doc)).toMatchObject({ id: 'm1', times: ['08:00', '20:00'], food: 'with', endDate: undefined });
  });

  it('drops documents without a name, times or start date', () => {
    expect(toMedicineRecord('m1', { ...doc, name: '' })).toBeUndefined();
    expect(toMedicineRecord('m1', { ...doc, times: [] })).toBeUndefined();
    expect(toMedicineRecord('m1', { ...doc, startDate: 'soon' })).toBeUndefined();
  });

  it('falls back safely for unknown values', () => {
    expect(toMedicineRecord('m1', { ...doc, food: 'maybe', remindersOn: 'yes' })).toMatchObject({ food: 'any', remindersOn: false });
  });
});

describe('toDoseRecord', () => {
  it('reads taken doses and rejects unknown states', () => {
    const d = { medicineId: 'm1', date: '2026-11-25', time: '08:00', state: 'taken', takenAt: ts('2026-11-25T00:02:00Z') };
    expect(toDoseRecord('m1_2026-11-25_0800', d)?.takenAt).toBeInstanceOf(Date);
    expect(toDoseRecord('x', { ...d, state: 'missed' })).toBeUndefined();
  });
});

describe('toAppointment', () => {
  it('turns startsAt into an ISO string', () => {
    const a = toAppointment('a1', { doctor: 'Dr. Test', startsAt: ts('2026-12-03T01:30:00Z'), timeZone: 'Asia/Manila', reminder: '1d' });
    expect(a).toMatchObject({ startsAt: '2026-12-03T01:30:00.000Z', reminder: '1d', reason: undefined });
    expect(toAppointment('a1', { doctor: '', startsAt: ts('2026-12-03T01:30:00Z') })).toBeUndefined();
  });
});

describe('toVitalRecord', () => {
  it('reads blood pressure and single values', () => {
    const when = ts('2026-11-25T00:10:00Z');
    expect(toVitalRecord('v1', { type: 'blood-pressure', systolic: 120, diastolic: 80, unit: 'mmHg', measuredAt: when, source: 'manual' })).toMatchObject({
      systolic: 120,
      diastolic: 80,
    });
    expect(toVitalRecord('v2', { type: 'weight', value: 68.4, unit: 'kg', measuredAt: when, source: 'device' })).toMatchObject({ value: 68.4, source: 'device' });
    expect(toVitalRecord('v3', { type: 'blood-pressure', value: 5, unit: 'mmHg', measuredAt: when })).toBeUndefined();
    expect(toVitalRecord('v4', { type: 'mood', value: 5, measuredAt: when })).toBeUndefined();
  });
});

describe('toUserProfile', () => {
  it('reads consent, emergency info and targets', () => {
    const p = toUserProfile({
      firstName: 'Test',
      aiConsent: true,
      onboardedAt: ts('2026-11-25T00:00:00Z'),
      emergency: { contacts: [{ name: 'Contact', relation: 'Sibling', phone: '555-0100' }, { phone: 'no name' }], allergies: 'None known' },
      targets: { bloodPressure: { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 } },
    });
    expect(p.onboardedAt).toBeInstanceOf(Date);
    expect(p.emergency?.contacts).toHaveLength(1);
    expect(p.targets?.bloodPressure?.sysMax).toBe(130);
  });

  it('defaults AI consent to off', () => {
    expect(toUserProfile({}).aiConsent).toBe(false);
  });
});
