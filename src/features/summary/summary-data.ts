// Screen shapes for the weekly summary (Figma 23:2). Built from the user's saved data in summary-logic.ts.
import type { VitalReading } from '@/data/types';

export type DayTally = {
  /** "Mon", "Tue", ... */
  day: string;
  /** Doses scheduled that day, including ones not due yet. */
  due: number;
  taken: number;
  missed: number;
  skipped: number;
  /** Doses later today that are not due yet. */
  pending?: number;
};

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
  /** Readings outside the target (above or below). */
  outside?: number;
  note?: string;
  sourceLabel: string;
  sourceKind: 'watch' | 'cuff' | 'scale' | 'manual';
};
