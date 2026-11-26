// Incoming links before Expo Router handles them.
// A Firebase email sign-in link (https://<project>.firebaseapp.com/__/auth/links?... or a link that carries
// "mode=signIn" and an "oobCode") is sent to the "Check your email" screen, which finishes sign-in.
// Never log the URL: it signs a person in.

const SIGN_IN = /[?&]mode=signIn\b|\/__\/auth\/links|[?&]oobCode=/;

export function redirectSystemPath({ path }: { path: string; initial: boolean }) {
  try {
    if (SIGN_IN.test(path) || SIGN_IN.test(decodeURIComponent(path))) {
      return `/welcome/code?link=${encodeURIComponent(path)}`;
    }
    return path;
  } catch {
    return path;
  }
}
