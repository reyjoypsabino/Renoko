export type DoseState = 'taken' | 'missed' | 'skipped' | 'next' | 'upcoming';

export type Dose = {
  id: string;
  medicineName: string;
  /** e.g. "8:00 am · 1 tablet · taken 8:02 am" */
  detail: string;
  scheduledAt: string;
  state: DoseState;
};

export type NextDose = {
  doseId: string;
  medicineName: string;
  instructions: string;
  timeLabel: string;
};

export type Medicine = {
  id: string;
  name: string;
  /** e.g. "Every day · 8:00 am" */
  schedule: string;
  pillsLeft?: number;
};

export type VitalType = 'blood-pressure' | 'blood-sugar' | 'weight' | 'heart-rate';

export type VitalReading = {
  type: VitalType;
  label: string;
  value: string;
  unit: string;
  takenAtLabel: string;
  /** Whether it is inside the target range the user and their doctor set. Undefined = no range set. */
  inTarget?: boolean;
  trend: number[];
  source: 'manual' | 'device';
};

export type UpcomingItem = {
  id: string;
  kind: 'appointment' | 'weekly-summary';
  title: string;
  subtitle: string;
};
