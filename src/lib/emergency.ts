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

// Numbers the user set themselves, by region ("" key = no region). Loaded from the device at startup
// (src/lib/preferences.ts), so the emergency button uses them offline and signed out.
let customNumbers: Record<string, string> = {};

export function setCustomNumbers(numbers: Record<string, string>) {
  customNumbers = { ...numbers };
}

/** Renoko's standard number for the region (or 112), ignoring the user's own setting. */
export function standardEmergencyNumber(region = getRegion()): string {
  return (region && byRegion[region]?.number) || fallback;
}

/** The user's own number for this region, if they set one. */
export function customEmergencyNumber(region = getRegion()): string | undefined {
  return customNumbers[region ?? ''];
}

/** What the emergency button calls: the user's own number for the region, else the standard one. */
export function getEmergencyNumber(region = getRegion()): string {
  return customEmergencyNumber(region) ?? standardEmergencyNumber(region);
}

/** Digits only, with an optional leading +; spaces and dashes removed. */
export function cleanEmergencyNumber(text: string) {
  const t = text.trim();
  return (t.startsWith('+') ? '+' : '') + t.replace(/\D/g, '');
}

/** An error to show, or undefined when the number can be dialed (2 to 15 digits). */
export function emergencyNumberError(text: string): string | undefined {
  if (!text.trim()) return 'Enter a number';
  if (/[^\d\s+()-]/.test(text)) return 'Use numbers only, like 911 or 117';
  const digits = cleanEmergencyNumber(text).replace('+', '');
  if (digits.length < 2 || digits.length > 15) return 'Use 2 to 15 digits';
  return undefined;
}

// Suicide and crisis lines, shown with the emergency card for self-harm or suicide (CLAUDE.md).
// Needs regional review before launch. Regions without an entry show only the emergency number.
const crisisByRegion: Record<string, { name: string; number: string }> = {
  US: { name: '988 Suicide & Crisis Lifeline', number: '988' },
  CA: { name: '9-8-8 Suicide Crisis Helpline', number: '988' },
  GB: { name: 'Samaritans', number: '116 123' },
  AU: { name: 'Lifeline', number: '13 11 14' },
  NZ: { name: 'Need to talk? 1737', number: '1737' },
  PH: { name: 'NCMH Crisis Hotline', number: '1553' },
  IN: { name: 'Tele MANAS', number: '14416' },
};

/** The crisis line for the user's region, if Renoko knows one. Works offline. */
export function getCrisisLine(region = getRegion()) {
  return region ? crisisByRegion[region] : undefined;
}

/** Works offline and without an account: it only opens the phone dialer. */
export function callEmergency(number = getEmergencyNumber()) {
  return Linking.openURL(`tel:${number}`);
}
