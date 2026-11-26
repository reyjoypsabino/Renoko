import type { RawRecords } from '../context';

// Synthetic records for the evaluation set and tests. Made up; never real PHI.
// Times are relative to `now` so "today" always has taken, missed and later doses.

const pad = (n: number) => String(n).padStart(2, '0');
const day = (d: Date) => `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;

/** "now" is 14:30 UTC on the given date; the medicines use the UTC zone. */
export function syntheticNow(date = new Date()) {
  return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate(), 14, 30));
}

export function syntheticRecords(now: Date): RawRecords {
  const today = day(now);
  const daysAgo = (n: number, h = 8) => new Date(now.getTime() - n * 86_400_000 + (h - now.getUTCHours()) * 3_600_000);
  return {
    profile: {
      firstName: 'Sam',
      aiConsent: true,
      emergency: {
        contacts: [{ name: 'Alex Sample', relation: 'Friend', phone: '+1 555 0100' }],
        allergies: 'Penicillin',
        conditions: 'High blood pressure, type 2 diabetes',
        bloodType: 'O+',
      },
      targets: { bloodPressure: { sysMin: 90, sysMax: 135, diaMin: 60, diaMax: 85 } },
    },
    medicines: [
      {
        id: 'med-aml',
        data: { name: 'Amlodipine', strength: '5 mg', form: 'Tablet', amount: '1 tablet', food: 'any', times: ['08:00'], startDate: '2026-01-01', remindersOn: true, pillsLeft: 9, fromScan: false, timeZone: 'UTC', notes: 'From Dr. Sample at Sample Clinic' },
      },
      {
        id: 'med-met',
        data: { name: 'Metformin', strength: '500 mg', form: 'Tablet', amount: '1 tablet', food: 'with', times: ['08:00', '13:00', '20:00'], startDate: '2026-01-01', remindersOn: true, fromScan: true, timeZone: 'UTC' },
      },
      {
        id: 'med-old',
        data: { name: 'Amoxicillin', strength: '250 mg', form: 'Capsule', amount: '1 capsule', food: 'any', times: ['09:00'], startDate: '2026-01-01', endDate: '2026-01-07', remindersOn: false, fromScan: false, timeZone: 'UTC' },
      },
    ],
    doses: [
      { id: `med-aml_${today}_0800`, data: { medicineId: 'med-aml', date: today, time: '08:00', state: 'taken' } },
      { id: `med-met_${today}_0800`, data: { medicineId: 'med-met', date: today, time: '08:00', state: 'taken' } },
      // 13:00 Metformin is not recorded, so at 14:30 it is missed. 20:00 is later today.
    ],
    vitals: [
      { id: 'v1', data: { type: 'blood-pressure', systolic: 142, diastolic: 88, pulse: 74, unit: 'mmHg', measuredAt: daysAgo(0, 8), source: 'manual' } },
      { id: 'v2', data: { type: 'blood-pressure', systolic: 128, diastolic: 82, unit: 'mmHg', measuredAt: daysAgo(1, 8), source: 'manual' } },
      { id: 'v3', data: { type: 'blood-pressure', systolic: 131, diastolic: 84, unit: 'mmHg', measuredAt: daysAgo(2, 8), source: 'device', sourceLabel: 'Omron cuff' } },
      { id: 'v4', data: { type: 'weight', value: 68.4, unit: 'kg', measuredAt: daysAgo(3, 7), source: 'manual' } },
    ],
    appointments: [
      { id: 'a1', data: { doctor: 'Dr. Sample', reason: 'Blood test', place: 'Sample Clinic', startsAt: daysAgo(-10, 9), timeZone: 'UTC', reminder: '1d' } },
    ],
  };
}
