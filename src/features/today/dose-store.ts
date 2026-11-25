import { useSyncExternalStore } from 'react';

import { sampleDoses } from '@/data/mock';
import type { Dose } from '@/data/types';

import { markTaken, skipDose, snoozeDose } from './dose-logic';

// Today's doses, shared by Today and the full-screen reminder so both always agree.
// In memory until Firestore is wired up (users/{uid}/doses). Dose data is PHI: never log it.
// The rules live in dose-logic.ts (tested); this file only holds the list.

let doses: Dose[] = sampleDoses;
const listeners = new Set<() => void>();

function set(next: Dose[]) {
  doses = next;
  listeners.forEach((l) => l());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useDoses() {
  return useSyncExternalStore(subscribe, () => doses);
}

export const doseActions = {
  take: (id: string) => set(markTaken(doses, id, new Date())),
  skip: (id: string) => set(skipDose(doses, id)),
  snooze: (id: string) => set(snoozeDose(doses, id, new Date())),
};
