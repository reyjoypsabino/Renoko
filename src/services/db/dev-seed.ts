import { doc, collection, serverTimestamp, Timestamp, writeBatch } from '@react-native-firebase/firestore';

import { addDays, atTime, doseId, toDateKey } from '@/features/today/schedule-logic';

import { db, usingEmulators } from '../firebase';

// Development only: fill the signed-in emulator account with SYNTHETIC data so every screen has
// something to show. Never runs against a real project and never uses real patient data.

type SeedMedicine = {
  id: string;
  name: string;
  strength: string;
  form: string;
  amount: string;
  food: 'any' | 'with' | 'without';
  times: string[];
  remindersOn: boolean;
  pillsLeft?: number;
  notes?: string;
  fromScan?: boolean;
};

const MEDICINES: SeedMedicine[] = [
  { id: 'dev-amlo', name: 'Amlodipine 5 mg', strength: '5 mg', form: 'tablet', amount: '1 tablet', food: 'any', times: ['08:00'], remindersOn: false },
  { id: 'dev-vitd', name: 'Vitamin D 1000 IU', strength: '1000 IU', form: 'capsule', amount: '1 capsule', food: 'with', times: ['13:00'], remindersOn: true },
  { id: 'dev-metf', name: 'Metformin 500 mg', strength: '500 mg', form: 'tablet', amount: '1 tablet', food: 'with', times: ['20:00'], remindersOn: false },
  {
    id: 'dev-ator',
    name: 'Atorvastatin 20 mg',
    strength: '20 mg',
    form: 'tablet',
    amount: '1 tablet',
    food: 'any',
    times: ['21:00'],
    remindersOn: true,
    pillsLeft: 9,
    notes: 'Take at night.',
    fromScan: true,
  },
];

const BP: [number, number][] = [
  [129, 83],
  [124, 79],
  [130, 84],
  [138, 88],
  [126, 80],
  [132, 84],
  [128, 82],
];

export async function seedSampleData(uid: string) {
  if (!usingEmulators) throw new Error('Sample data is only for the emulator.');
  const firestore = db();
  const batch = writeBatch(firestore);
  const now = new Date();
  const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  const stamps = { createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
  const userRef = doc(firestore, 'users', uid);

  batch.update(userRef, {
    emergency: {
      contacts: [{ name: 'Sample Contact', relation: 'Sister', phone: '(555) 010-1122' }],
      allergies: 'Penicillin',
      conditions: 'High blood pressure',
      bloodType: 'O+',
    },
    targets: { bloodPressure: { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 } },
    updatedAt: serverTimestamp(),
  });

  const start = toDateKey(addDays(now, -14));
  for (const m of MEDICINES) {
    const { id, ...fields } = m;
    batch.set(doc(firestore, 'users', uid, 'medicines', id), {
      ...fields,
      fromScan: m.fromScan ?? false,
      pillsLeft: m.pillsLeft ?? null,
      notes: m.notes ?? null,
      startDate: start,
      endDate: null,
      timeZone,
      ...stamps,
    });

    // The last 6 days: mostly taken, one missed (no record) and one skipped, so the week view has variety.
    for (let i = 6; i >= 1; i--) {
      const day = addDays(now, -i);
      const date = toDateKey(day);
      for (const time of m.times) {
        if (m.id === 'dev-vitd' && i === 3) continue; // missed
        const skipped = m.id === 'dev-metf' && i === 4;
        batch.set(doc(firestore, 'users', uid, 'doses', doseId(m.id, date, time)), {
          medicineId: m.id,
          date,
          time,
          state: skipped ? 'skipped' : 'taken',
          takenAt: skipped ? null : Timestamp.fromDate(new Date(atTime(day, time).getTime() + 3 * 60_000)),
          snoozedUntil: null,
          updatedAt: serverTimestamp(),
        });
      }
    }
  }

  BP.forEach(([systolic, diastolic], i) => {
    const when = new Date(atTime(addDays(now, -(BP.length - 1 - i)), '08:10'));
    batch.set(doc(collection(firestore, 'users', uid, 'vitals')), {
      type: 'blood-pressure',
      systolic,
      diastolic,
      unit: 'mmHg',
      measuredAt: Timestamp.fromDate(when),
      source: 'manual',
      ...stamps,
    });
  });
  [69.4, 69.2, 68.9, 68.4].forEach((value, i) => {
    batch.set(doc(collection(firestore, 'users', uid, 'vitals')), {
      type: 'weight',
      value,
      unit: 'kg',
      measuredAt: Timestamp.fromDate(atTime(addDays(now, -(3 - i)), '07:20')),
      source: 'manual',
      ...stamps,
    });
  });

  const checkup = addDays(now, 8);
  batch.set(doc(collection(firestore, 'users', uid, 'appointments')), {
    doctor: 'Dr. Sample',
    reason: 'Blood pressure follow-up',
    place: 'City Health Center',
    startsAt: Timestamp.fromDate(atTime(checkup, '09:30')),
    timeZone,
    reminder: '1d',
    ...stamps,
  });

  await batch.commit();
}
