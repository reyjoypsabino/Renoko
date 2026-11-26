import { useMemo } from 'react';

import { useDoseRecords, useMedicineRecords } from '@/services/db/user-data';

import { buildWeekSummary } from './summary-logic';

/** The last 7 days of doses, from Firestore (cached on the phone, works offline). */
export function useWeekSummary() {
  const medicines = useMedicineRecords();
  const doses = useDoseRecords();
  return useMemo(() => buildWeekSummary(medicines, doses, new Date()), [medicines, doses]);
}
