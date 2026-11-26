import * as SecureStore from 'expo-secure-store';

import { setRegionOverride } from './emergency';

// Small on-device settings. Kept in expo-secure-store (encrypted), never AsyncStorage (CLAUDE.md HIPAA).
// Nothing here is sent anywhere. Never log these values.
const KEYS = {
  region: 'renoko.region',
  appearance: 'renoko.appearance',
} as const;

/**
 * Keys from before Firebase. Sign-in now comes from Firebase Auth, and name and AI consent live in the
 * user's Firestore profile. Kept only so sign-out removes them from phones that still have them.
 */
const LEGACY_KEYS = {
  onboarded: 'renoko.onboarded',
  firstName: 'renoko.firstName',
  aiConsent: 'renoko.aiConsent',
} as const;

/** Light or dark look. "system" follows the phone setting. */
export type Appearance = 'system' | 'light' | 'dark';

export async function loadAppearance(): Promise<Appearance> {
  const value = await SecureStore.getItemAsync(KEYS.appearance);
  return value === 'light' || value === 'dark' ? value : 'system';
}

export async function saveAppearance(value: Appearance) {
  if (value === 'system') await SecureStore.deleteItemAsync(KEYS.appearance);
  else await SecureStore.setItemAsync(KEYS.appearance, value);
}

/** Settings kept on this phone (not in the account), so they work signed out and offline. */
export type Preferences = {
  region?: string;
};

export async function loadPreferences(): Promise<Preferences> {
  const region = await SecureStore.getItemAsync(KEYS.region);
  setRegionOverride(region ?? undefined);
  return { region: region ?? undefined };
}

export async function saveRegion(region: string) {
  setRegionOverride(region);
  await SecureStore.setItemAsync(KEYS.region, region);
}

/** Sign out on this device: forget personal details. The region stays so Emergency keeps working. */
export async function clearAccountOnDevice() {
  await Promise.all(Object.values(LEGACY_KEYS).map((key) => SecureStore.deleteItemAsync(key)));
}
