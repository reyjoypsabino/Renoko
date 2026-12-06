import * as LocalAuthentication from 'expo-local-authentication';
import * as ScreenCapture from 'expo-screen-capture';
import * as SecureStore from 'expo-secure-store';
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { AppState, Platform, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { callEmergency } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

// App lock (CLAUDE.md HIPAA): Face ID / fingerprint, or the phone's own passcode, after the app has been
// away for a short time. The choice is stored on this phone only (expo-secure-store). While the app is not
// in front, a plain cover hides the screen in the app switcher. Emergency help stays one tap away, locked or not.

const KEY = 'renoko.appLock';
/** Locks when the app was away at least this long. */
const LOCK_AFTER_MS = 60_000;

type AppLockValue = {
  enabled: boolean;
  /** Turn the lock on (asks the phone to confirm first) or off. Resolves false when it could not be turned on. */
  setEnabled: (on: boolean) => Promise<boolean>;
};

const AppLockContext = createContext<AppLockValue | null>(null);

export const useAppLock = () => {
  const value = useContext(AppLockContext);
  if (!value) throw new Error('useAppLock must be used inside AppLockProvider');
  return value;
};

const authenticate = (promptMessage: string) =>
  LocalAuthentication.authenticateAsync({ promptMessage, cancelLabel: 'Cancel' }).then((r) => r.success);

/** Wrap the signed-in app. `active` is false on the welcome flow, where nothing private is shown. */
export function AppLockProvider({ active, children }: { active: boolean; children: ReactNode }) {
  const { colors, spacing } = useAppTheme();
  const [enabled, setEnabledState] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [locked, setLocked] = useState(false);
  const [covered, setCovered] = useState(false);
  const awaySince = useRef<number | undefined>(undefined);
  const prompting = useRef(false);

  useEffect(() => {
    SecureStore.getItemAsync(KEY)
      .then((v) => {
        const on = v === '1';
        setEnabledState(on);
        setLocked(on); // a fresh start is locked too
      })
      .catch(() => {})
      .finally(() => setLoaded(true));
  }, []);

  // Block screenshots and screen recording, and blur the app switcher preview, while health data can be on screen.
  useEffect(() => {
    if (!active) return;
    ScreenCapture.preventScreenCaptureAsync('renoko').catch(() => {});
    if (Platform.OS === 'ios') ScreenCapture.enableAppSwitcherProtectionAsync(1).catch(() => {});
    return () => {
      ScreenCapture.allowScreenCaptureAsync('renoko').catch(() => {});
      if (Platform.OS === 'ios') ScreenCapture.disableAppSwitcherProtectionAsync().catch(() => {});
    };
  }, [active]);

  const unlock = useCallback(async () => {
    if (prompting.current) return;
    prompting.current = true;
    try {
      if (await authenticate('Unlock Renoko')) setLocked(false);
    } catch {
      // Stay locked; the button tries again.
    } finally {
      prompting.current = false;
    }
  }, []);

  useEffect(() => {
    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        setCovered(false);
        const away = awaySince.current;
        awaySince.current = undefined;
        // The system prompt itself makes the app inactive for a moment; that is not "away".
        if (enabled && active && away !== undefined && Date.now() - away >= LOCK_AFTER_MS) {
          setLocked(true);
          void unlock();
        }
      } else {
        setCovered(true);
        if (state === 'background' && awaySince.current === undefined && !prompting.current) awaySince.current = Date.now();
      }
    });
    return () => sub.remove();
  }, [enabled, active, unlock]);

  // Ask as soon as a locked app is on screen.
  useEffect(() => {
    if (!(loaded && active && enabled && locked && AppState.currentState === 'active')) return;
    const t = setTimeout(() => void unlock(), 0);
    return () => clearTimeout(t);
  }, [loaded, active, enabled, locked, unlock]);

  const setEnabled = useCallback(async (on: boolean) => {
    if (on) {
      const ready = (await LocalAuthentication.hasHardwareAsync()) && (await LocalAuthentication.isEnrolledAsync());
      if (!ready) return false;
      prompting.current = true;
      try {
        if (!(await authenticate('Turn on app lock'))) return false;
      } finally {
        prompting.current = false;
      }
      await SecureStore.setItemAsync(KEY, '1');
    } else {
      await SecureStore.deleteItemAsync(KEY);
      setLocked(false);
    }
    setEnabledState(on);
    return true;
  }, []);

  const value = useMemo(() => ({ enabled, setEnabled }), [enabled, setEnabled]);
  const showLock = active && enabled && locked;
  const showCover = active && (covered || !loaded) && !showLock;

  return (
    <AppLockContext.Provider value={value}>
      {children}
      {(showLock || showCover) && (
        <View
          style={[StyleSheet.absoluteFill, styles.overlay, { backgroundColor: colors.background, padding: spacing.xl, gap: spacing.lg }]}
          accessibilityViewIsModal
          importantForAccessibility="yes">
          <AppText variant="title" align="center" accessibilityRole="header">
            Renoko
          </AppText>
          {showLock && (
            <>
              <AppText align="center" color="onSurfaceVariant">
                Renoko is locked to keep your health information private.
              </AppText>
              <Button label="Unlock" icon="lock" block onPress={() => void unlock()} />
              <Button label="Call emergency" variant="emergency" icon="phone" block onPress={() => callEmergency()} />
            </>
          )}
        </View>
      )}
    </AppLockContext.Provider>
  );
}

const styles = StyleSheet.create({
  overlay: { zIndex: 100, alignItems: 'stretch', justifyContent: 'center' },
});
