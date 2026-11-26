import { useMemo } from 'react';

import type { Medicine } from '@/data/types';
import { useDoseRecords, useMedicineRecords } from '@/services/db/user-data';

import { toMedicine } from '../today/schedule-logic';

/** Free plan: reminders for this many medicines. Renoko Plus removes the limit (planned). */
export const FREE_REMINDER_LIMIT = 2;

/** The user's medicines for the Meds screens, from Firestore (cached on the phone), sorted by name. */
export function useMedicines(): Medicine[] {
  const records = useMedicineRecords();
  const doses = useDoseRecords();
  return useMemo(() => {
    const now = new Date();
    return records.map((m) => toMedicine(m, doses, now)).sort((a, b) => a.name.localeCompare(b.name));
  }, [records, doses]);
}

export function useReminderQuota() {
  const records = useMedicineRecords();
  const used = records.filter((m) => m.remindersOn).length;
  return { used, limit: FREE_REMINDER_LIMIT, full: used >= FREE_REMINDER_LIMIT };
}
