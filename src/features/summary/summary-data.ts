// Synthetic sample data for the weekly summary (Figma 23:2). Never put real patient data here.
import type { VitalReading } from '@/data/types';

export type DayTally = { day: string; due: number; taken: number; missed: number; skipped: number };

export type NotTakenItem = {
  id: string;
  medicineName: string;
  whenLabel: string;
  state: 'missed' | 'skipped';
};

export type MedicineTally = { name: string; taken: number; due: number };

export type ReadingSummary = {
  type: VitalReading['type'];
  label: string;
  latest: string;
  unit: string;
  /** Oldest first, for the chart. */
  values: number[];
  low: number;
  high: number;
  /** Undefined when the user has no target for this vital. */
  inTarget?: number;
  above?: number;
  note?: string;
  sourceLabel: string;
  sourceKind: 'watch' | 'cuff' | 'scale' | 'manual';
};

export const sampleWeek: DayTally[] = [
  { day: 'Tue', due: 4, taken: 4, missed: 0, skipped: 0 },
  { day: 'Wed', due: 4, taken: 4, missed: 0, skipped: 0 },
  { day: 'Thu', due: 4, taken: 3, missed: 1, skipped: 0 },
  { day: 'Fri', due: 4, taken: 4, missed: 0, skipped: 0 },
  { day: 'Sat', due: 4, taken: 3, missed: 0, skipped: 1 },
  { day: 'Sun', due: 3, taken: 2, missed: 1, skipped: 0 },
  { day: 'Mon', due: 3, taken: 2, missed: 1, skipped: 0 },
];

export const sampleNotTaken: NotTakenItem[] = [
  { id: 'n1', medicineName: 'Vitamin D 1000 IU', whenLabel: 'Thu, Oct 8 · 1:00 pm', state: 'missed' },
  { id: 'n2', medicineName: 'Metformin 500 mg', whenLabel: 'Sat, Oct 10 · 8:00 pm', state: 'skipped' },
  { id: 'n3', medicineName: 'Vitamin D 1000 IU', whenLabel: 'Sun, Oct 11 · 1:00 pm', state: 'missed' },
  { id: 'n4', medicineName: 'Vitamin D 1000 IU', whenLabel: 'Mon, Oct 12 · 1:00 pm', state: 'missed' },
];

export const sampleByMedicine: MedicineTally[] = [
  { name: 'Amlodipine 5 mg', taken: 7, due: 7 },
  { name: 'Vitamin D 1000 IU', taken: 4, due: 7 },
  { name: 'Metformin 500 mg', taken: 5, due: 6 },
  { name: 'Atorvastatin 20 mg', taken: 6, due: 6 },
];

export const sampleReadingSummaries: ReadingSummary[] = [
  {
    type: 'blood-pressure',
    label: 'Blood pressure',
    latest: '128/82',
    unit: 'mmHg',
    values: [129, 124, 130, 138, 126, 132, 128],
    low: 124,
    high: 138,
    inTarget: 5,
    above: 2,
    note: 'Chart shows the top number',
    sourceLabel: 'Omron cuff',
    sourceKind: 'cuff',
  },
  {
    type: 'blood-sugar',
    label: 'Blood sugar',
    latest: '104',
    unit: 'mg/dL',
    values: [98, 92, 110, 135, 101, 96, 104],
    low: 92,
    high: 135,
    inTarget: 6,
    above: 1,
    sourceLabel: 'Typed by you',
    sourceKind: 'manual',
  },
  {
    type: 'heart-rate',
    label: 'Heart rate (resting)',
    latest: '62',
    unit: 'bpm',
    values: [63, 61, 65, 62, 64, 61, 62],
    low: 61,
    high: 65,
    inTarget: 7,
    above: 0,
    sourceLabel: 'Apple Watch',
    sourceKind: 'watch',
  },
  {
    type: 'weight',
    label: 'Weight',
    latest: '68.4',
    unit: 'kg',
    values: [69.0, 68.9, 68.9, 68.7, 68.6, 68.5, 68.4],
    low: 68.4,
    high: 69.0,
    sourceLabel: 'Withings scale',
    sourceKind: 'scale',
  },
];
