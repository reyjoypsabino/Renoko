import { Alert, Share } from 'react-native';

import { stores } from './db/user-data';

// "Download a copy of your data" (CLAUDE.md HIPAA user rights). Built on the phone from the user's own
// synced records and handed to the system share sheet, so the user chooses where it goes. Nothing is
// uploaded by Renoko and nothing is logged.

const plain = (value: unknown): unknown =>
  JSON.parse(JSON.stringify(value, (_k, v) => (v && typeof v.toDate === 'function' ? v.toDate().toISOString() : v)));

export function buildExport(now = new Date()) {
  const { profile } = stores.profile.get();
  return plain({
    exportedAt: now.toISOString(),
    note: 'A copy of your Renoko data. Keep it somewhere private.',
    profile,
    medicines: stores.medicines.get(),
    doses: stores.doses.get(),
    vitals: stores.vitals.get(),
    appointments: stores.appointments.get(),
  });
}

export async function shareMyData() {
  try {
    await Share.share({ title: 'My Renoko data', message: JSON.stringify(buildExport(), null, 2) });
  } catch {
    Alert.alert('Could not share', 'Try again in a moment.');
  }
}
