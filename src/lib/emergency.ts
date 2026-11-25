import { Linking } from 'react-native';

// Emergency numbers must follow the user's region (CLAUDE.md safety rules).
// Needs clinical/regional review before launch; extend the table as regions are added.
const byRegion: Record<string, string> = {
  US: '911',
  CA: '911',
  PH: '911',
  MX: '911',
  GB: '999',
  AU: '000',
  NZ: '111',
  IN: '112',
  JP: '119',
};
const fallback = '112';

export function getRegion(): string | undefined {
  try {
    const locale = Intl.DateTimeFormat().resolvedOptions().locale;
    return new Intl.Locale(locale).region;
  } catch {
    return undefined;
  }
}

export function getEmergencyNumber(region = getRegion()): string {
  return (region && byRegion[region]) ?? fallback;
}

/** Works offline and without an account: it only opens the phone dialer. */
export function callEmergency(number = getEmergencyNumber()) {
  return Linking.openURL(`tel:${number}`);
}
