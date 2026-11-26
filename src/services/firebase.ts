import { getApp } from '@react-native-firebase/app';
import { connectAuthEmulator, getAuth } from '@react-native-firebase/auth';
import { connectFirestoreEmulator, getFirestore } from '@react-native-firebase/firestore';
import { Platform } from 'react-native';

// One place that sets up Firebase for the app (React Native Firebase, modular API).
//
// - Only BAA-covered services are used for PHI: Auth and Firestore here (CLAUDE.md HIPAA).
//   Never add Analytics, Crashlytics, Remote Config or Performance Monitoring for PHI.
// - Firestore keeps an encrypted-at-rest server copy and an on-device cache, so Today and
//   medicines work offline. Offline persistence is on by default in the native SDK.
// - In development builds everything talks to the local Firebase Emulator Suite (`npm run emulators`),
//   never to a real project. The bundled config is the placeholder project "demo-renoko".

/** The Android emulator reaches the computer at 10.0.2.2. Set EXPO_PUBLIC_EMULATOR_HOST for a physical phone. */
const emulatorHost =
  process.env.EXPO_PUBLIC_EMULATOR_HOST || (Platform.OS === 'android' ? '10.0.2.2' : '127.0.0.1');

export const usingEmulators = __DEV__;
export const AUTH_EMULATOR_URL = `http://${emulatorHost}:9099`;

let authConnected = false;
let firestoreConnected = false;

/** Call before any Auth or Firestore use. Safe to call again. */
export function initFirebase() {
  if (!usingEmulators) return;
  if (!authConnected) {
    authConnected = true;
    connectAuthEmulator(getAuth(), AUTH_EMULATOR_URL);
  }
  if (!firestoreConnected) {
    firestoreConnected = true;
    connectFirestoreEmulator(getFirestore(), emulatorHost, 8080);
  }
}

/**
 * After Firestore is terminated (sign-out clears its cache) the native side starts a new instance,
 * which must be pointed at the emulator again before it is used.
 */
export function firestoreWasTerminated() {
  firestoreConnected = false;
}

export function firebaseProjectId() {
  return getApp().options.projectId ?? 'demo-renoko';
}

/** HTTPS endpoint of a callable Cloud Function (region us-central1). Development builds use the emulator. */
export function functionsUrl(name: string) {
  const project = firebaseProjectId();
  return usingEmulators
    ? `http://${emulatorHost}:5001/${project}/us-central1/${name}`
    : `https://us-central1-${project}.cloudfunctions.net/${name}`;
}

export function db() {
  initFirebase();
  return getFirestore();
}

export function auth() {
  initFirebase();
  return getAuth();
}
