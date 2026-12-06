// What Renoko stores in Firestore under users/{uid}/... (see firebase/firestore.rules and CLAUDE.md).
// These are plain app-side shapes: Firestore Timestamps become Date in src/services/db/*.
// The screen types in ./types.ts (labels, trends, states such as "missed") are derived from these
// by pure, tested functions, so nothing computed is ever stored. All of this is PHI: never log it.

export type FoodRule = 'any' | 'with' | 'without';

export type MedicineRecord = {
  id: string;
  /** As the user or clinician wrote it, e.g. "Amlodipine 5 mg". */
  name: string;
  strength: string;
  form: string;
  /** How much per dose, as entered, e.g. "1 tablet". Never computed by the app. */
  amount: string;
  food: FoodRule;
  notes?: string;
  /** Local times of day, "HH:mm" (24 h), sorted. */
  times: string[];
  /** "YYYY-MM-DD", first day of the schedule. */
  startDate: string;
  /** "YYYY-MM-DD", last day, or undefined for ongoing. */
  endDate?: string;
  remindersOn: boolean;
  pillsLeft?: number;
  fromScan: boolean;
  timeZone: string;
};

/** What the user did with one scheduled dose. Id: "{medicineId}_{date}_{HHmm}". */
export type DoseRecord = {
  id: string;
  medicineId: string;
  /** "YYYY-MM-DD" */
  date: string;
  /** "HH:mm" */
  time: string;
  /** "open" = not acted on yet (stored only to keep a snooze). "missed" is never stored; it is derived. */
  state: 'open' | 'taken' | 'skipped';
  takenAt?: Date;
  snoozedUntil?: Date;
};

export type VitalRecord = {
  id: string;
  type: 'blood-pressure' | 'blood-sugar' | 'weight' | 'heart-rate' | 'blood-oxygen';
  /** Single-value readings. */
  value?: number;
  /** Blood pressure readings. */
  systolic?: number;
  diastolic?: number;
  pulse?: number;
  unit: string;
  measuredAt: Date;
  source: 'manual' | 'device';
  sourceLabel?: string;
};

export type BpTarget = { sysMin: number; sysMax: number; diaMin: number; diaMax: number };

export type EmergencyContact = { name: string; relation: string; phone: string };

export type EmergencyInfo = {
  contacts: EmergencyContact[];
  allergies?: string;
  conditions?: string;
  bloodType?: string;
};

/** users/{uid} */
export type UserProfile = {
  firstName?: string;
  /** ISO 3166 country code, e.g. "PH". Also kept on the device so Emergency works signed out. */
  region?: string;
  /** "YYYY-MM-DD". Age is derived from it, never stored. */
  birthDate?: string;
  /** Optional; not set means "prefer not to say". */
  sex?: 'female' | 'male' | 'other';
  aiConsent: boolean;
  dataConsentAt?: Date;
  /** Set when the welcome flow is finished. */
  onboardedAt?: Date;
  emergency?: EmergencyInfo;
  targets?: { bloodPressure?: BpTarget };
};
