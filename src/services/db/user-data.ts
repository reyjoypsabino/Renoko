import {
  clearPersistence,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocFromServer,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  terminate,
  Timestamp,
  updateDoc,
  where,
  limit,
  type FirestoreError,
} from '@react-native-firebase/firestore';
import { useSyncExternalStore } from 'react';

import type { DoseRecord, EmergencyInfo, MedicineRecord, UserProfile, VitalRecord } from '@/data/records';
import type { Appointment } from '@/data/types';
import { addDays, toDateKey } from '@/features/today/schedule-logic';

import { db } from '../firebase';
import { toAppointment, toDoseRecord, toMedicineRecord, toUserProfile, toVitalRecord } from './converters';

// Writes are not awaited: offline, a write's promise only settles when the server confirms it, but
// the local snapshot (and so the screen) updates straight away.
//
// Live copy of the signed-in user's data (users/{uid}/...), shared by every screen.
// Firestore keeps an on-device cache, so this works offline and writes show up immediately
// (they sync when the phone is back online). Everything here is PHI:
// never log values, only error codes.

export type SyncStatus = 'idle' | 'loading' | 'ready' | 'error';

type Store<T> = { get: () => T; set: (v: T) => void; subscribe: (l: () => void) => () => void };

function createStore<T>(initial: T): Store<T> {
  let value = initial;
  const listeners = new Set<() => void>();
  return {
    get: () => value,
    set: (v) => {
      value = v;
      listeners.forEach((l) => l());
    },
    subscribe: (l) => {
      listeners.add(l);
      return () => listeners.delete(l);
    },
  };
}

const EMPTY: never[] = [];

export const stores = {
  profile: createStore<{ status: SyncStatus; profile?: UserProfile; exists: boolean }>({ status: 'idle', exists: false }),
  medicines: createStore<MedicineRecord[]>(EMPTY),
  doses: createStore<DoseRecord[]>(EMPTY),
  appointments: createStore<Appointment[]>(EMPTY),
  vitals: createStore<VitalRecord[]>(EMPTY),
};

const useStore = <T,>(store: Store<T>) => useSyncExternalStore(store.subscribe, store.get);

export const useProfileState = () => useStore(stores.profile);
export const useProfile = () => useStore(stores.profile).profile;
export const useMedicineRecords = () => useStore(stores.medicines);
export const useDoseRecords = () => useStore(stores.doses);
export const useAppointmentList = () => useStore(stores.appointments);
export const useVitalRecords = () => useStore(stores.vitals);

/** How many days of dose history to keep in sync (the week view needs 7). */
const DOSE_DAYS = 8;
/** Vitals readings kept in sync, newest first. */
const VITALS_LIMIT = 200;

let currentUid: string | undefined;
let stopFns: (() => void)[] = [];

/** Firestore error code such as "permission-denied". Never the message, which can echo paths or values. */
export function errorCode(error: unknown) {
  const code = (error as { code?: unknown } | null)?.code;
  return typeof code === 'string' ? code : 'unknown';
}

const onError = (what: string) => (error: FirestoreError) => {
  // Error code only. Never the data, path values or message text that could echo PHI.
  if (__DEV__) console.warn(`[firestore] ${what} listener failed: ${errorCode(error)}`);
};

const userDoc = (uid: string) => doc(db(), 'users', uid);
const sub = (uid: string, name: string) => collection(db(), 'users', uid, name);

function requireUid() {
  if (!currentUid) throw new Error('not-signed-in');
  return currentUid;
}

/** Start listening to a user's data. Called by the session when someone signs in. */
export function startUserSync(uid: string) {
  if (currentUid === uid) return;
  stopUserSync();
  currentUid = uid;
  stores.profile.set({ status: 'loading', exists: false });

  stopFns.push(
    onSnapshot(
      userDoc(uid),
      (snap) => {
        const exists = snap.exists();
        const data = exists ? (snap.data() as Record<string, unknown>) : undefined;
        stores.profile.set({ status: 'ready', exists, profile: data ? toUserProfile(data) : undefined });
      },
      (e) => {
        onError('profile')(e);
        stores.profile.set({ status: 'error', exists: false });
      },
    ),
    onSnapshot(
      sub(uid, 'medicines'),
      (snap) => stores.medicines.set(snap.docs.flatMap((d) => toMedicineRecord(d.id, d.data()) ?? [])),
      onError('medicines'),
    ),
    onSnapshot(
      query(sub(uid, 'doses'), where('date', '>=', toDateKey(addDays(new Date(), -DOSE_DAYS)))),
      (snap) => stores.doses.set(snap.docs.flatMap((d) => toDoseRecord(d.id, d.data()) ?? [])),
      onError('doses'),
    ),
    onSnapshot(
      sub(uid, 'appointments'),
      (snap) => stores.appointments.set(snap.docs.flatMap((d) => toAppointment(d.id, d.data()) ?? [])),
      onError('appointments'),
    ),
    onSnapshot(
      query(sub(uid, 'vitals'), orderBy('measuredAt', 'desc'), limit(VITALS_LIMIT)),
      (snap) => stores.vitals.set(snap.docs.flatMap((d) => toVitalRecord(d.id, d.data()) ?? [])),
      onError('vitals'),
    ),
  );
}

export function stopUserSync() {
  stopFns.forEach((stop) => stop());
  stopFns = [];
  currentUid = undefined;
  stores.profile.set({ status: 'idle', exists: false });
  stores.medicines.set(EMPTY);
  stores.doses.set(EMPTY);
  stores.appointments.set(EMPTY);
  stores.vitals.set(EMPTY);
}

/**
 * Remove this user's data from the phone after sign-out (HIPAA: no PHI left in local caches).
 * Firestore must be shut down before its cache can be cleared; the next db() call starts a fresh one.
 */
export async function clearLocalData() {
  stopUserSync();
  const firestore = db();
  await terminate(firestore);
  // Runs on the fresh (not yet started) instance, before anything else uses it.
  await clearPersistence(firestore);
}

// ---------- profile ----------

/**
 * Make sure users/{uid} exists right after sign-in (the phone is online then).
 * Returns whether the user already finished the welcome flow.
 */
export async function ensureProfile(uid: string): Promise<{ onboarded: boolean }> {
  const ref = userDoc(uid);
  let snap;
  try {
    snap = await getDocFromServer(ref);
  } catch {
    snap = await getDoc(ref);
  }
  if (snap.exists()) {
    return { onboarded: toUserProfile(snap.data() as Record<string, unknown>).onboardedAt !== undefined };
  }
  await setDoc(ref, { aiConsent: false, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
  return { onboarded: false };
}

type ProfilePatch = Partial<{
  firstName: string | null;
  region: string | null;
  birthDate: string | null;
  sex: 'female' | 'male' | 'other' | null;
  aiConsent: boolean;
  dataConsentAt: Date;
  onboardedAt: Date;
  emergency: EmergencyInfo;
}>;

/** Update the profile. Dates are the phone's clock (works offline); updatedAt is the server's. */
export function updateProfile(patch: ProfilePatch) {
  const uid = requireUid();
  const data: Record<string, unknown> = { updatedAt: serverTimestamp() };
  for (const [key, value] of Object.entries(patch)) {
    if (value === undefined) continue;
    data[key] = value instanceof Date ? Timestamp.fromDate(value) : value;
  }
  void updateDoc(userDoc(uid), data).catch(onWriteError('profile'));
}

/**
 * Turn AI help on or off (users/{uid}.aiConsent). Unlike other writes this one is awaited: the
 * assistant's Cloud Function reads the server copy, so the change must reach the server first.
 */
export function setAiConsent(on: boolean) {
  return updateDoc(userDoc(requireUid()), { aiConsent: on, updatedAt: serverTimestamp() });
}

// ---------- medicines ----------

/** Save a medicine the user checked (for example from a scan). Returns the new id. */
export function addMedicineDoc(input: Omit<MedicineRecord, 'id'>) {
  const ref = doc(sub(requireUid(), 'medicines'));
  const data: Record<string, unknown> = {
    name: input.name,
    strength: input.strength,
    form: input.form,
    amount: input.amount,
    food: input.food,
    times: input.times,
    startDate: input.startDate,
    remindersOn: input.remindersOn,
    fromScan: input.fromScan,
    timeZone: input.timeZone,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (input.notes) data.notes = input.notes;
  if (input.endDate) data.endDate = input.endDate;
  if (input.pillsLeft !== undefined) data.pillsLeft = input.pillsLeft;
  void setDoc(ref, data).catch(onWriteError('medicine'));
  return ref.id;
}

export function setMedicineReminders(medicineId: string, on: boolean) {
  void updateDoc(doc(sub(requireUid(), 'medicines'), medicineId), { remindersOn: on, updatedAt: serverTimestamp() }).catch(
    onWriteError('medicine'),
  );
}

// ---------- doses ----------

type DoseKey = { id: string; medicineId: string; date: string; time: string };

/** Record what the user did with a dose. The id is fixed per dose, so repeating a write is harmless. */
export function writeDose(
  key: DoseKey,
  change: { state: 'taken'; takenAt: Date } | { state: 'skipped' } | { state: 'open'; snoozedUntil: Date },
) {
  void setDoc(doc(sub(requireUid(), 'doses'), key.id), {
    medicineId: key.medicineId,
    date: key.date,
    time: key.time,
    state: change.state,
    takenAt: change.state === 'taken' ? Timestamp.fromDate(change.takenAt) : null,
    snoozedUntil: change.state === 'open' ? Timestamp.fromDate(change.snoozedUntil) : null,
    updatedAt: serverTimestamp(),
  }).catch(onWriteError('dose'));
}

// ---------- appointments ----------

export function addAppointmentDoc(input: Omit<Appointment, 'id'>) {
  const ref = doc(sub(requireUid(), 'appointments'));
  const data: Record<string, unknown> = {
    doctor: input.doctor,
    startsAt: Timestamp.fromDate(new Date(input.startsAt)),
    timeZone: input.timeZone,
    reminder: input.reminder,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (input.reason) data.reason = input.reason;
  if (input.place) data.place = input.place;
  void setDoc(ref, data).catch(onWriteError('appointment'));
  return ref.id;
}

export function removeAppointmentDoc(id: string) {
  void deleteDoc(doc(sub(requireUid(), 'appointments'), id)).catch(onWriteError('appointment'));
}

// ---------- vitals ----------

export function addBloodPressure(r: { systolic: number; diastolic: number; pulse?: number }, measuredAt = new Date()) {
  const ref = doc(sub(requireUid(), 'vitals'));
  const data: Record<string, unknown> = {
    type: 'blood-pressure',
    systolic: r.systolic,
    diastolic: r.diastolic,
    unit: 'mmHg',
    measuredAt: Timestamp.fromDate(measuredAt),
    source: 'manual',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (r.pulse !== undefined) data.pulse = r.pulse;
  void setDoc(ref, data).catch(onWriteError('vital'));
  return ref.id;
}

/** A one-number reading (blood sugar, weight, heart rate, blood oxygen). The form checks the range first. */
export function addReading(
  r: { type: 'blood-sugar' | 'weight' | 'heart-rate' | 'blood-oxygen'; value: number; unit: string },
  measuredAt = new Date(),
) {
  const ref = doc(sub(requireUid(), 'vitals'));
  void setDoc(ref, {
    type: r.type,
    value: r.value,
    unit: r.unit,
    measuredAt: Timestamp.fromDate(measuredAt),
    source: 'manual',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }).catch(onWriteError('vital'));
  return ref.id;
}

function onWriteError(what: string) {
  return (error: FirestoreError) => {
    if (__DEV__) console.warn(`[firestore] ${what} write failed: ${errorCode(error)}`);
  };
}
