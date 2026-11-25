import { getLocales } from 'expo-localization';
import { Linking } from 'react-native';

// Emergency numbers must follow the user's region (CLAUDE.md safety rules).
// Needs clinical/regional review before launch; extend the table as regions are added.
const byRegion: Record<string, { name: string; number: string }> = {
  US: { name: 'United States', number: '911' },
  CA: { name: 'Canada', number: '911' },
  PH: { name: 'Philippines', number: '911' },
  MX: { name: 'Mexico', number: '911' },
  GB: { name: 'United Kingdom', number: '999' },
  AU: { name: 'Australia', number: '000' },
  NZ: { name: 'New Zealand', number: '111' },
  IN: { name: 'India', number: '112' },
  JP: { name: 'Japan', number: '119' },
};
const fallback = '112';

/** Regions the user can pick by hand (sign-up details, Emergency settings). */
export const pickableRegions = Object.keys(byRegion);

// The user's own choice wins over the phone's locale. Loaded from the device at startup
// (see src/lib/preferences.ts) so it works offline.
let regionOverride: string | undefined;

export function setRegionOverride(region: string | undefined) {
  regionOverride = region;
}

// Hermes has no Intl.DisplayNames, so names come from the table above.
export function regionName(region: string | undefined) {
  if (!region) return 'Choose your region';
  return byRegion[region]?.name ?? region;
}

/** The user's chosen region, else the phone's region setting (read on device, works offline). */
export function getRegion(): string | undefined {
  if (regionOverride) return regionOverride;
  try {
    return getLocales()[0]?.regionCode ?? undefined;
  } catch {
    return undefined;
  }
}

export function getEmergencyNumber(region = getRegion()): string {
  return (region && byRegion[region]?.number) || fallback;
}

/** Works offline and without an account: it only opens the phone dialer. */
export function callEmergency(number = getEmergencyNumber()) {
  return Linking.openURL(`tel:${number}`);
}
