import { getApp } from '@react-native-firebase/app';
import { getAuth } from '@react-native-firebase/auth';
import { getFirestore } from '@react-native-firebase/firestore';
import Constants from 'expo-constants';

// One place that sets up Firebase for the app (React Native Firebase, modular API).
//
// - Only BAA-covered services are used for PHI: Auth and Firestore here (CLAUDE.md HIPAA).
//   Never add Analytics, Crashlytics, Remote Config or Performance Monitoring for PHI.
// - Firestore keeps an encrypted-at-rest server copy and an on-device cache, so Today and
//   medicines work offline. Offline persistence is on by default in the native SDK.

type FirebaseExtra = {
  firestoreDatabaseId?: string;
  googleWebClientId?: string;
};

export function firebaseExtra(): FirebaseExtra {
  const extra = Constants.expoConfig?.extra as { firebase?: FirebaseExtra } | undefined;
  return extra?.firebase ?? {};
}

export function firebaseProjectId() {
  return getApp().options.projectId;
}

export function firestoreDatabaseId(): string | undefined {
  return process.env.EXPO_PUBLIC_FIRESTORE_DATABASE_ID || firebaseExtra().firestoreDatabaseId;
}

/** HTTPS endpoint of a callable Cloud Function (region us-central1). */
export function functionsUrl(name: string) {
  return `https://us-central1-${firebaseProjectId()}.cloudfunctions.net/${name}`;
}

export function db() {
  const databaseId = firestoreDatabaseId();
  return databaseId ? getFirestore(getApp(), databaseId) : getFirestore();
}

export function auth() {
  return getAuth();
}
