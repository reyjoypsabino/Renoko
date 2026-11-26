export type DoseState = 'taken' | 'missed' | 'skipped' | 'next' | 'upcoming';

export type Dose = {
  id: string;
  medicineId: string;
  medicineName: string;
  /** e.g. "8:00 am · 1 tablet · taken 8:02 am" */
  detail: string;
  /** Local time of day, "HH:mm" (24 h). */
  scheduledAt: string;
  /** e.g. "8:00 pm" */
  timeLabel: string;
  /** As the user or clinician entered it, e.g. "1 tablet, with food". Never computed by the app. */
  instructions: string;
  state: DoseState;
  /** e.g. "8:10 pm" while a snooze is active. */
  snoozedUntil?: string;
  /** Same moment as snoozedUntil, as local "HH:mm", for scheduling the reminder. */
  snoozeAt?: string;
};

export type Medicine = {
  id: string;
  name: string;
  /** e.g. "Every day · 8:00 am" */
  schedule: string;
  pillsLeft?: number;
  strength: string;
  form: string;
  amount: string;
  food: string;
  dates: string;
  reminderTime: string;
  remindersOn: boolean;
  notes?: string;
  fromScan?: boolean;
  /** Last 7 days, oldest first. */
  history: { day: string; state: 'taken' | 'missed' | 'skipped' | 'empty' }[];
};

export type VitalType = 'blood-pressure' | 'blood-sugar' | 'weight' | 'heart-rate' | 'blood-oxygen';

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
  /** Device name for synced readings, e.g. "Apple Watch". */
  sourceLabel?: string;
  sourceKind?: 'watch' | 'cuff' | 'scale';
};

export type ReminderOffset = 'none' | '1h' | '1d';

/** A doctor's appointment the user added by hand (Firestore: users/{uid}/appointments/{id}, planned). */
export type Appointment = {
  id: string;
  /** Doctor or clinic, as the user typed it. */
  doctor: string;
  reason?: string;
  place?: string;
  /** UTC ISO timestamp. */
  startsAt: string;
  /** IANA zone the user picked the time in, e.g. "Asia/Manila". */
  timeZone: string;
  reminder: ReminderOffset;
};

