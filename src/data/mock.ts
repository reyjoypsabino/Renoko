// Synthetic sample data matching the Figma screens. Never put real patient data here.
import type { Dose, Medicine, NextDose, UpcomingItem, VitalReading } from './types';

export const sampleMedicines: Medicine[] = [
  { id: 'm1', name: 'Vitamin D 1000 IU', schedule: 'Every day · 8:00 am' },
  { id: 'm2', name: 'Atorvastatin 20 mg', schedule: 'Every day · 9:00 pm', pillsLeft: 9 },
];

export const sampleReminderQuota = { used: 2, limit: 2 };

export const sampleVitals: VitalReading[] = [
  {
    type: 'blood-pressure',
    label: 'Blood pressure',
    value: '128/82',
    unit: 'mmHg',
    takenAtLabel: 'Today, 8:10 am',
    inTarget: true,
    trend: [124, 120, 126, 132, 122, 127, 125],
    source: 'manual',
  },
  {
    type: 'blood-sugar',
    label: 'Blood sugar',
    value: '104',
    unit: 'mg/dL',
    takenAtLabel: 'Today, 8:10 am',
    inTarget: true,
    trend: [108, 100, 104, 110, 106, 101, 103],
    source: 'manual',
  },
  {
    type: 'weight',
    label: 'Weight',
    value: '68.4',
    unit: 'kg',
    takenAtLabel: 'Today, 8:10 am',
    trend: [69.4, 69.2, 69.3, 68.9, 69.0, 68.6, 68.4],
    source: 'manual',
  },
  {
    type: 'heart-rate',
    label: 'Heart rate',
    value: '72',
    unit: 'bpm',
    takenAtLabel: 'Today, 8:10 am',
    inTarget: true,
    trend: [70, 66, 69, 75, 72, 68, 70],
    source: 'device',
  },
];

export const sampleProfile = { name: 'Me', initial: 'M' };

export const sampleNextDose: NextDose = {
  doseId: 'd3',
  medicineName: 'Metformin 500 mg',
  instructions: '1 tablet, with food',
  timeLabel: '8:00 pm',
};

export const sampleDoses: Dose[] = [
  {
    id: 'd1',
    medicineName: 'Amlodipine 5 mg',
    detail: '8:00 am · 1 tablet · taken 8:02 am',
    scheduledAt: '08:00',
    state: 'taken',
  },
  {
    id: 'd2',
    medicineName: 'Vitamin D 1000 IU',
    detail: '1:00 pm · 1 capsule',
    scheduledAt: '13:00',
    state: 'missed',
  },
  {
    id: 'd3',
    medicineName: 'Metformin 500 mg',
    detail: '8:00 pm · 1 tablet, with food',
    scheduledAt: '20:00',
    state: 'next',
  },
  {
    id: 'd4',
    medicineName: 'Atorvastatin 20 mg',
    detail: '9:00 pm · 1 tablet',
    scheduledAt: '21:00',
    state: 'upcoming',
  },
];

export const sampleUpcoming: UpcomingItem[] = [
  {
    id: 'u1',
    kind: 'appointment',
    title: 'Check-up with Dr. Santos',
    subtitle: 'Thu, Oct 15 · 9:30 am · reminder 24 h before',
  },
  {
    id: 'u2',
    kind: 'weekly-summary',
    title: 'Your week',
    subtitle: '22 of 26 doses taken · last 7 days',
  },
];

export const sampleWater = { glasses: 3, goal: 8 };
