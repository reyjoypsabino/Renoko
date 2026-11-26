// Synthetic sample data for screens that are still planned (device sync).
// Real data comes from Firestore (src/services/db). Never put real patient data here.
import type { VitalReading } from './types';

/** Readings synced from the phone's health app (Figma "devices / connected"). */
export const sampleSyncedVitals: VitalReading[] = [
  { type: 'heart-rate', label: 'Heart rate (resting)', value: '62', unit: 'bpm', takenAtLabel: 'Today, 7:05 am', trend: [], source: 'device', sourceLabel: 'Apple Watch', sourceKind: 'watch' },
  { type: 'blood-pressure', label: 'Blood pressure', value: '126/80', unit: 'mmHg', takenAtLabel: 'Today, 8:10 am', trend: [], source: 'device', sourceLabel: 'Omron cuff', sourceKind: 'cuff' },
  { type: 'blood-oxygen', label: 'Blood oxygen', value: '97', unit: '%', takenAtLabel: 'Last night, 2:10 am', trend: [], source: 'device', sourceLabel: 'Apple Watch', sourceKind: 'watch' },
  { type: 'weight', label: 'Weight', value: '68.4', unit: 'kg', takenAtLabel: 'Today, 7:20 am', trend: [], source: 'device', sourceLabel: 'Withings scale', sourceKind: 'scale' },
];

export const sampleDevices = {
  /** Set connected: true to see the Figma "devices / connected" variant of Vitals. */
  healthApp: { connected: false, lastSync: '9:41 am' },
  bluetooth: [{ name: 'Omron BP7000', kind: 'Blood pressure cuff' }],
};
