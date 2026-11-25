import * as SecureStore from 'expo-secure-store';

import { setRegionOverride } from './emergency';

// Small on-device settings. Kept in expo-secure-store (encrypted), never AsyncStorage (CLAUDE.md HIPAA).
// Nothing here is sent anywhere. Never log these values.
const KEYS = {
  onboarded: 'renoko.onboarded',
  region: 'renoko.region',
  firstName: 'renoko.firstName',
  aiConsent: 'renoko.aiConsent',
} as const;

export type Preferences = {
  onboarded: boolean;
  region?: string;
  firstName?: string;
  aiConsent: boolean;
};

export async function loadPreferences(): Promise<Preferences> {
  const [onboarded, region, firstName, aiConsent] = await Promise.all([
    SecureStore.getItemAsync(KEYS.onboarded),
    SecureStore.getItemAsync(KEYS.region),
    SecureStore.getItemAsync(KEYS.firstName),
    SecureStore.getItemAsync(KEYS.aiConsent),
  ]);
  setRegionOverride(region ?? undefined);
  return {
    onboarded: onboarded === '1',
    region: region ?? undefined,
    firstName: firstName ?? undefined,
    aiConsent: aiConsent === '1',
  };
}

export async function saveRegion(region: string) {
  setRegionOverride(region);
  await SecureStore.setItemAsync(KEYS.region, region);
}

export async function saveFirstName(name: string) {
  const trimmed = name.trim();
  if (trimmed) await SecureStore.setItemAsync(KEYS.firstName, trimmed);
  else await SecureStore.deleteItemAsync(KEYS.firstName);
}

export async function saveAiConsent(on: boolean) {
  await SecureStore.setItemAsync(KEYS.aiConsent, on ? '1' : '0');
}

export async function setOnboarded(done: boolean) {
  if (done) await SecureStore.setItemAsync(KEYS.onboarded, '1');
  else await SecureStore.deleteItemAsync(KEYS.onboarded);
}

/** Sign out on this device: forget the session flag and personal details. The region stays so Emergency keeps working. */
export async function clearAccountOnDevice() {
  await Promise.all([
    SecureStore.deleteItemAsync(KEYS.onboarded),
    SecureStore.deleteItemAsync(KEYS.firstName),
    SecureStore.deleteItemAsync(KEYS.aiConsent),
  ]);
}
