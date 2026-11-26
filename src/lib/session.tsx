import NetInfo from '@react-native-community/netinfo';
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import type { UserProfile } from '@/data/records';
import { type AuthUser, onAuthChange, signOutOfAuth } from '@/services/auth';
import {
  clearLocalData,
  ensureProfile,
  startUserSync,
  stopUserSync,
  updateProfile,
  useProfileState,
} from '@/services/db/user-data';

import { clearAccountOnDevice, loadPreferences, type Preferences } from './preferences';

/** How long the splash animation plays at least, so it never flashes. */
const MIN_SPLASH_MS = 3200;
/** After this, the splash says "Getting things ready…" and shows Emergency. */
const SLOW_MS = 6000;

type StartupStatus = 'loading' | 'ready' | 'error';

type SessionValue = {
  status: StartupStatus;
  slow: boolean;
  offline: boolean;
  prefs?: Preferences;
  /** Firebase Auth user, or null when signed out. */
  user: AuthUser | null;
  profile?: UserProfile;
  /** Signed in and finished the welcome flow: the app's tabs are shown. */
  onboarded: boolean;
  retry: () => void;
  completeOnboarding: () => void;
  signOut: () => Promise<void>;
};

const SessionContext = createContext<SessionValue | null>(null);

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * App startup and the signed-in session (Firebase Auth + the user's Firestore profile).
 * Emergency never depends on this: it works signed out, offline and without the network.
 */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [attempt, setAttempt] = useState(0);
  const [bootDone, setBootDone] = useState(false);
  const [bootError, setBootError] = useState(false);
  const [slow, setSlow] = useState(false);
  const [offline, setOffline] = useState(false);
  const [prefs, setPrefs] = useState<Preferences>();
  /** undefined until Firebase Auth has reported the first state. */
  const [user, setUser] = useState<AuthUser | null | undefined>(undefined);
  const profileState = useProfileState();

  // Auth state: start or stop syncing the user's data.
  useEffect(() => {
    const unsubscribe = onAuthChange((u) => {
      setUser(u);
      if (u) startUserSync(u.uid);
      else stopUserSync();
    });
    return unsubscribe;
  }, []);

  // A signed-in user without a profile document (for example sign-in finished but the app closed
  // before it was created): create it now.
  useEffect(() => {
    if (user && profileState.status === 'ready' && !profileState.exists) {
      ensureProfile(user.uid).catch(() => {});
    }
  }, [user, profileState.status, profileState.exists]);

  // Splash: local preferences and a minimum display time.
  useEffect(() => {
    let alive = true;
    const slowTimer = setTimeout(() => alive && setSlow(true), SLOW_MS);
    NetInfo.fetch()
      .then((s) => alive && setOffline(s.isConnected === false))
      .catch(() => {});
    Promise.all([loadPreferences(), wait(MIN_SPLASH_MS)])
      .then(([p]) => {
        if (!alive) return;
        setPrefs(p);
        setBootDone(true);
      })
      .catch(() => alive && setBootError(true))
      .finally(() => clearTimeout(slowTimer));
    return () => {
      alive = false;
      clearTimeout(slowTimer);
    };
  }, [attempt]);

  const authKnown = user !== undefined;
  // Wait for the profile only when signed in. It comes from the on-device cache, so this is quick offline.
  const profileKnown = !user || profileState.status === 'ready' || profileState.status === 'error';
  const status: StartupStatus = bootError ? 'error' : bootDone && authKnown && profileKnown ? 'ready' : 'loading';
  const onboarded = Boolean(user && profileState.profile?.onboardedAt);

  const retry = useCallback(() => {
    setBootError(false);
    setBootDone(false);
    setSlow(false);
    setAttempt((a) => a + 1);
  }, []);

  // Applied locally at once (and synced later if offline); the profile snapshot then flips `onboarded`.
  const completeOnboarding = useCallback(() => {
    updateProfile({ onboardedAt: new Date() });
  }, []);

  const signOut = useCallback(async () => {
    // Remove PHI from the phone: stop listeners, clear Firestore's offline cache, forget local details.
    await clearLocalData().catch(() => {});
    await clearAccountOnDevice();
    await signOutOfAuth();
  }, []);

  const value = useMemo<SessionValue>(
    () => ({
      status,
      slow,
      offline,
      prefs,
      user: user ?? null,
      profile: profileState.profile,
      onboarded,
      retry,
      completeOnboarding,
      signOut,
    }),
    [status, slow, offline, prefs, user, profileState.profile, onboarded, retry, completeOnboarding, signOut],
  );
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession() {
  const value = useContext(SessionContext);
  if (!value) throw new Error('useSession must be used inside SessionProvider');
  return value;
}
