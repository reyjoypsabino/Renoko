import NetInfo from '@react-native-community/netinfo';
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import { clearAccountOnDevice, loadPreferences, type Preferences, setOnboarded } from './preferences';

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
  onboarded: boolean;
  retry: () => void;
  completeOnboarding: () => Promise<void>;
  signOut: () => Promise<void>;
};

const SessionContext = createContext<SessionValue | null>(null);

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * App startup and the on-device session. PLANNED: replace the local "onboarded" flag with the
 * Firebase Auth session once sign-in is wired up. Emergency never depends on this.
 */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [attempt, setAttempt] = useState(0);
  const [status, setStatus] = useState<StartupStatus>('loading');
  const [slow, setSlow] = useState(false);
  const [offline, setOffline] = useState(false);
  const [prefs, setPrefs] = useState<Preferences>();
  const [onboarded, setOnboardedState] = useState(false);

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
        setOnboardedState(p.onboarded);
        setStatus('ready');
      })
      .catch(() => alive && setStatus('error'))
      .finally(() => clearTimeout(slowTimer));
    return () => {
      alive = false;
      clearTimeout(slowTimer);
    };
  }, [attempt]);

  const retry = useCallback(() => {
    setStatus('loading');
    setSlow(false);
    setAttempt((a) => a + 1);
  }, []);

  const completeOnboarding = useCallback(async () => {
    await setOnboarded(true);
    setOnboardedState(true);
  }, []);

  const signOut = useCallback(async () => {
    await clearAccountOnDevice();
    setOnboardedState(false);
  }, []);

  const value = useMemo(
    () => ({ status, slow, offline, prefs, onboarded, retry, completeOnboarding, signOut }),
    [status, slow, offline, prefs, onboarded, retry, completeOnboarding, signOut],
  );
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession() {
  const value = useContext(SessionContext);
  if (!value) throw new Error('useSession must be used inside SessionProvider');
  return value;
}
