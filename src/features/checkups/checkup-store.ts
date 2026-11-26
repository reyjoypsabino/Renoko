import type { Appointment } from '@/data/types';
import { addAppointmentDoc, removeAppointmentDoc, useAppointmentList } from '@/services/db/user-data';

// Check-ups shared by Meds › Check-ups, Add check-up and Today › Coming up.
// Stored in Firestore users/{uid}/appointments (cached on the phone, so it works offline).
// Appointments are PHI: never log them, and reminder notifications must say only
// "You have a reminder" (no doctor or reason).

export function useAppointments(): Appointment[] {
  return useAppointmentList();
}

export function addAppointment(input: Omit<Appointment, 'id'>) {
  addAppointmentDoc(input);
}

export function removeAppointment(id: string) {
  removeAppointmentDoc(id);
}
