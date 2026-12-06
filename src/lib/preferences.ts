import * as SecureStore from 'expo-secure-store';

import { setCustomNumbers, setRegionOverride } from './emergency';

// Small on-device settings. Kept in expo-secure-store (encrypted), never AsyncStorage (CLAUDE.md HIPAA).
// Nothing here is sent anywhere. Never log these values.
const KEYS = {
  region: 'renoko.region',
  appearance: 'renoko.appearance',
  /** JSON {region: number} of emergency numbers the user set. */
  emergencyNumbers: 'renoko.emergencyNumbers',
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
  setCustomNumbers(await loadCustomNumbers());
  return { region: region ?? undefined };
}

async function loadCustomNumbers(): Promise<Record<string, string>> {
  try {
    const parsed: unknown = JSON.parse((await SecureStore.getItemAsync(KEYS.emergencyNumbers)) ?? '{}');
    if (!parsed || typeof parsed !== 'object') return {};
    return Object.fromEntries(
      Object.entries(parsed).filter((e): e is [string, string] => typeof e[1] === 'string' && /^\+?\d{2,15}$/.test(e[1])),
    );
  } catch {
    return {};
  }
}

/**
 * Set (or with undefined, remove) the user's own emergency number for a region. Kept on this phone only,
 * so it works offline and signed out, and stays after sign-out like the region does.
 */
export async function saveCustomNumber(region: string | undefined, number: string | undefined) {
  const numbers = await loadCustomNumbers();
  const key = region ?? '';
  if (number) numbers[key] = number;
  else delete numbers[key];
  setCustomNumbers(numbers);
  await SecureStore.setItemAsync(KEYS.emergencyNumbers, JSON.stringify(numbers));
}

export async function saveRegion(region: string) {
  setRegionOverride(region);
  await SecureStore.setItemAsync(KEYS.region, region);
}

/** Sign out on this device: forget personal details. The region stays so Emergency keeps working. */
export async function clearAccountOnDevice() {
  await Promise.all(Object.values(LEGACY_KEYS).map((key) => SecureStore.deleteItemAsync(key)));
}
