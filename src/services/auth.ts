import {
  GoogleAuthProvider,
  OAuthProvider,
  getIdToken,
  isSignInWithEmailLink,
  onAuthStateChanged,
  sendSignInLinkToEmail,
  signInWithCredential,
  signInWithEmailLink,
  signOut as firebaseSignOut,
  type User,
} from '@react-native-firebase/auth';
import {
  GoogleSignin,
  isCancelledResponse,
  isErrorWithCode,
  isSuccessResponse,
  statusCodes,
} from '@react-native-google-signin/google-signin';
import * as AppleAuthentication from 'expo-apple-authentication';
import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';

import { auth, firebaseExtra, firebaseProjectId } from './firebase';

// Sign-in with Firebase Auth: a passwordless email link (no password or code to remember, WCAG 3.3.8)
// or Google. Never log email addresses, tokens or links (they sign a person in).

export type AuthUser = {
  uid: string;
  email?: string;
  /** First name from the sign-in provider (Google), used to prefill the details step. */
  givenName?: string;
};

/** Why Google sign-in failed, so the screen can say what to do. Never carries tokens or emails. */
export type GoogleFailure =
  /** No web client ID in this build (EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID). */
  | 'not-configured'
  /** Google rejected the app: client ID, SHA-1 fingerprint or package name does not match the project. */
  | 'setup'
  /** Google Play services is missing or out of date on the phone. */
  | 'play-services'
  /** A sign-in is already open. */
  | 'in-progress'
  | 'network'
  | 'other';

export class GoogleSignInError extends Error {
  constructor(readonly reason: GoogleFailure) {
    super(`google-sign-in-${reason}`);
  }
}

const PENDING_EMAIL_KEY = 'renoko.pendingEmail';
export const RESEND_SECONDS = 30;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export function isValidEmail(email: string) {
  return EMAIL.test(email.trim());
}

const toAuthUser = (u: User): AuthUser => ({
  uid: u.uid,
  email: u.email ?? undefined,
  givenName: u.displayName?.trim().split(/\s+/)[0] || undefined,
});

export function onAuthChange(listener: (user: AuthUser | null) => void) {
  return onAuthStateChanged(auth(), (u) => listener(u ? toAuthUser(u) : null));
}

export function currentUser(): AuthUser | null {
  const u = auth().currentUser;
  return u ? toAuthUser(u) : null;
}

/** Short-lived ID token for calling Cloud Functions. Never log it. */
export async function currentIdToken(): Promise<string | undefined> {
  const u = auth().currentUser;
  return u ? getIdToken(u) : undefined;
}

// ---------- email link ----------

/**
 * Where the link in the email points. The Firebase Hosting domain opens the app through
 * Android App Links / iOS Universal Links (configured in app.json).
 */
function actionCodeSettings() {
  return {
    url: `https://${firebaseProjectId()}.firebaseapp.com/finish-sign-in`,
    handleCodeInApp: true,
    android: { packageName: 'com.renoko.app', installApp: true },
    iOS: { bundleId: 'com.renoko.app' },
  };
}

/** Email the user a sign-in link. The address is kept on this phone (encrypted) to finish sign-in. */
export async function sendEmailLink(email: string) {
  const trimmed = email.trim();
  if (!isValidEmail(trimmed)) throw new Error('invalid-email');
  await sendSignInLinkToEmail(auth(), trimmed, actionCodeSettings());
  await SecureStore.setItemAsync(PENDING_EMAIL_KEY, trimmed);
}

export function getPendingEmail() {
  return SecureStore.getItemAsync(PENDING_EMAIL_KEY);
}

export function isEmailSignInLink(url: string) {
  try {
    return isSignInWithEmailLink(auth(), url);
  } catch {
    return false;
  }
}

/** Finish signing in from the link. Needs the same email the link was sent to. */
export async function completeEmailLink(email: string, link: string): Promise<AuthUser> {
  const result = await signInWithEmailLink(auth(), email.trim(), link);
  await SecureStore.deleteItemAsync(PENDING_EMAIL_KEY);
  return toAuthUser(result.user);
}

// ---------- Google ----------

/** Web client id from the Firebase project (OAuth client type 3). Not a secret. */
const googleWebClientId =
  process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID || firebaseExtra().googleWebClientId;

let googleConfigured = false;

/** Turns Google and Firebase errors into a reason the screen can explain. */
function googleFailure(e: unknown): GoogleFailure {
  if (e instanceof GoogleSignInError) return e.reason;
  if (isErrorWithCode(e)) {
    if (e.code === statusCodes.PLAY_SERVICES_NOT_AVAILABLE) return 'play-services';
    if (e.code === statusCodes.IN_PROGRESS) return 'in-progress';
    // Android DEVELOPER_ERROR (10): the app's SHA-1 or package is not registered for this client.
    if (e.code === '10' || e.code === 'DEVELOPER_ERROR') return 'setup';
    if (e.code === 'auth/network-request-failed' || e.code === '7') return 'network';
    if (e.code === 'auth/invalid-credential' || e.code === 'auth/operation-not-allowed') return 'setup';
  }
  return 'other';
}

/** Resolves with the user, or null when they closed the Google sheet. Throws GoogleSignInError. */
export async function signInWithGoogle(): Promise<AuthUser | null> {
  try {
    if (!googleWebClientId) throw new GoogleSignInError('not-configured');
    if (!googleConfigured) {
      GoogleSignin.configure({ webClientId: googleWebClientId });
      googleConfigured = true;
    }
    await GoogleSignin.hasPlayServices({ showPlayServicesUpdateDialog: true });
    const response = await GoogleSignin.signIn();
    if (isCancelledResponse(response) || !isSuccessResponse(response)) return null;
    const idToken = response.data.idToken;
    if (!idToken) throw new GoogleSignInError('setup');
    const result = await signInWithCredential(auth(), GoogleAuthProvider.credential(idToken));
    return toAuthUser(result.user);
  } catch (e) {
    if (isErrorWithCode(e) && e.code === statusCodes.SIGN_IN_CANCELLED) return null;
    throw new GoogleSignInError(googleFailure(e));
  }
}

// ---------- Apple (iOS) ----------

/** Whether Sign in with Apple can be offered on this phone (iOS 13 or later). */
export const appleSignInAvailable = () => AppleAuthentication.isAvailableAsync().catch(() => false);

/** Resolves with the user, or null when they closed the Apple sheet. Never log the token or nonce. */
export async function signInWithApple(): Promise<AuthUser | null> {
  try {
    // Apple gets the hash of a one-time value; Firebase gets the value itself, so a stolen token cannot be replayed.
    const rawNonce = Array.from(await Crypto.getRandomBytesAsync(16), (b) => b.toString(16).padStart(2, '0')).join('');
    const nonce = await Crypto.digestStringAsync(Crypto.CryptoDigestAlgorithm.SHA256, rawNonce);
    const apple = await AppleAuthentication.signInAsync({
      requestedScopes: [AppleAuthentication.AppleAuthenticationScope.FULL_NAME, AppleAuthentication.AppleAuthenticationScope.EMAIL],
      nonce,
    });
    if (!apple.identityToken) throw new GoogleSignInError('setup');
    const credential = new OAuthProvider('apple.com').credential({ idToken: apple.identityToken, rawNonce });
    const result = await signInWithCredential(auth(), credential);
    const given = apple.fullName?.givenName?.trim();
    return { ...toAuthUser(result.user), givenName: given || toAuthUser(result.user).givenName };
  } catch (e) {
    if (isErrorWithCode(e) && e.code === statusCodes.SIGN_IN_CANCELLED) return null;
    if ((e as { code?: string })?.code === 'ERR_REQUEST_CANCELED') return null;
    throw new GoogleSignInError(googleFailure(e));
  }
}

// ---------- sign out ----------

export async function signOutOfAuth() {
  await SecureStore.deleteItemAsync(PENDING_EMAIL_KEY).catch(() => {});
  if (googleConfigured) await GoogleSignin.signOut().catch(() => {});
  await firebaseSignOut(auth());
}
