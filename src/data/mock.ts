// Synthetic sample data matching the Figma screens. Never put real patient data here.
import type { Dose, Medicine, UpcomingItem, VitalReading } from './types';

const week = (states: Medicine['history'][number]['state'][]) =>
  ['T', 'W', 'T', 'F', 'S', 'S', 'M'].map((day, i) => ({ day, state: states[i] }));

// Same four medicines as Today's schedule. Two have reminders on, which is the free-plan limit
// (sampleReminderQuota); the other two still appear on Today without a reminder.
export const sampleMedicines: Medicine[] = [
  {
    id: 'm3',
    name: 'Amlodipine 5 mg',
    schedule: 'Every day · 8:00 am',
    strength: '5 mg',
    form: 'tablet',
    amount: '1 tablet',
    food: 'No preference',
    dates: 'From Mon, Jun 1 · ongoing',
    reminderTime: '8:00 am',
    remindersOn: false,
    history: week(['taken', 'taken', 'taken', 'taken', 'taken', 'taken', 'taken']),
  },
  {
    id: 'm1',
    name: 'Vitamin D 1000 IU',
    schedule: 'Every day · 1:00 pm',
    strength: '1000 IU',
    form: 'capsule',
    amount: '1 capsule',
    food: 'With food',
    dates: 'From Mon, Jul 6 · ongoing',
    reminderTime: '1:00 pm',
    remindersOn: true,
    history: week(['taken', 'taken', 'taken', 'taken', 'missed', 'taken', 'taken']),
  },
  {
    id: 'm4',
    name: 'Metformin 500 mg',
    schedule: 'Every day · 8:00 pm',
    strength: '500 mg',
    form: 'tablet',
    amount: '1 tablet',
    food: 'With food',
    dates: 'From Mon, Jun 1 · ongoing',
    reminderTime: '8:00 pm',
    remindersOn: false,
    history: week(['taken', 'taken', 'taken', 'skipped', 'taken', 'taken', 'taken']),
  },
  {
    id: 'm2',
    name: 'Atorvastatin 20 mg',
    schedule: 'Every day · 9:00 pm',
    pillsLeft: 9,
    strength: '20 mg',
    form: 'tablet',
    amount: '1 tablet',
    food: 'No preference',
    dates: 'From Mon, Aug 3 · ongoing',
    reminderTime: '9:00 pm',
    remindersOn: true,
    notes: 'Take at night.',
    fromScan: true,
    history: week(['taken', 'taken', 'missed', 'taken', 'taken', 'taken', 'skipped']),
  },
];

/** Readings synced from the phone's health app (Figma "devices / connected"). */
export const sampleSyncedVitals: VitalReading[] = [
  { type: 'heart-rate', label: 'Heart rate (resting)', value: '62', unit: 'bpm', takenAtLabel: 'Today, 7:05 am', trend: [], source: 'device', sourceLabel: 'Apple Watch', sourceKind: 'watch' },
  { type: 'blood-pressure', label: 'Blood pressure', value: '126/80', unit: 'mmHg', takenAtLabel: 'Today, 8:10 am', trend: [], source: 'device', sourceLabel: 'Omron cuff', sourceKind: 'cuff' },
  { type: 'blood-oxygen', label: 'Blood oxygen', value: '97', unit: '%', takenAtLabel: 'Last night, 2:10 am', trend: [], source: 'device', sourceLabel: 'Apple Watch', sourceKind: 'watch' },
  { type: 'weight', label: 'Weight', value: '68.4', unit: 'kg', takenAtLabel: 'Today, 7:20 am', trend: [], source: 'device', sourceLabel: 'Withings scale', sourceKind: 'scale' },
];

export const sampleBpTarget = { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 };

/** Newest first. */
export const sampleBpReadings = [
  { systolic: 128, diastolic: 82, whenLabel: 'Today, 8:10 am' },
  { systolic: 132, diastolic: 84, whenLabel: 'Yesterday, 8:05 am' },
  { systolic: 126, diastolic: 80, whenLabel: 'Mon, 8:20 am' },
  { systolic: 138, diastolic: 88, whenLabel: 'Sun, 8:00 am' },
  { systolic: 130, diastolic: 84, whenLabel: 'Sat, 8:15 am' },
  { systolic: 124, diastolic: 79, whenLabel: 'Fri, 8:10 am' },
  { systolic: 129, diastolic: 83, whenLabel: 'Thu, 8:05 am' },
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

export const sampleAccount = {
  name: 'Maria Santos',
  initials: 'MS',
  email: 'maria@example.com',
  localeLabel: 'English · Philippines',
};

export const sampleDevices = {
  /** Set connected: true to see the Figma "devices / connected" variant of Vitals. */
  healthApp: { connected: false, lastSync: '9:41 am' },
  bluetooth: [{ name: 'Omron BP7000', kind: 'Blood pressure cuff' }],
};

export const sampleEmergencyInfo = {
  contacts: [{ name: 'Ana Santos', relation: 'Sister', phone: '(555) 010-1122' }],
  allergies: 'Penicillin',
  conditions: 'High blood pressure',
  bloodType: 'O+',
};

export const sampleDoses: Dose[] = [
  {
    id: 'd1',
    medicineName: 'Amlodipine 5 mg',
    detail: '8:00 am · 1 tablet · taken 8:02 am',
    scheduledAt: '08:00',
    timeLabel: '8:00 am',
    instructions: '1 tablet',
    state: 'taken',
  },
  {
    id: 'd2',
    medicineName: 'Vitamin D 1000 IU',
    detail: '1:00 pm · 1 capsule',
    scheduledAt: '13:00',
    timeLabel: '1:00 pm',
    instructions: '1 capsule, with food',
    state: 'missed',
  },
  {
    id: 'd3',
    medicineName: 'Metformin 500 mg',
    detail: '8:00 pm · 1 tablet, with food',
    scheduledAt: '20:00',
    timeLabel: '8:00 pm',
    instructions: '1 tablet, with food',
    state: 'next',
  },
  {
    id: 'd4',
    medicineName: 'Atorvastatin 20 mg',
    detail: '9:00 pm · 1 tablet',
    scheduledAt: '21:00',
    timeLabel: '9:00 pm',
    instructions: '1 tablet',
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
