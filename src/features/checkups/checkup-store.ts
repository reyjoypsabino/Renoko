import { useSyncExternalStore } from 'react';

import type { Appointment } from '@/data/types';

// In-memory list shared by Meds › Check-ups, Add check-up and Today › Coming up.
// PLANNED: Firestore users/{uid}/appointments with offline persistence. Appointments are PHI:
// never log them, and reminder notifications must say only "You have a reminder" (no doctor or reason).

const inDays = (days: number, h: number, m: number) => {
  const d = new Date();
  d.setDate(d.getDate() + days);
  d.setHours(h, m, 0, 0);
  return d.toISOString();
};

/** Synthetic sample so the list is not empty in development. */
let appointments: Appointment[] = [
  {
    id: 'a1',
    doctor: 'Dr. Santos',
    reason: 'Blood pressure follow-up',
    place: 'City Health Center',
    startsAt: inDays(8, 9, 30),
    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    reminder: '1d',
  },
];

const listeners = new Set<() => void>();
const emit = () => listeners.forEach((l) => l());

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useAppointments() {
  return useSyncExternalStore(subscribe, () => appointments);
}

let nextId = 2;

export function addAppointment(input: Omit<Appointment, 'id'>) {
  appointments = [...appointments, { ...input, id: `a${nextId++}` }];
  emit();
}

export function removeAppointment(id: string) {
  appointments = appointments.filter((a) => a.id !== id);
  emit();
}
