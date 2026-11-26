import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Appearance as RNAppearance, useColorScheme } from 'react-native';

import { loadAppearance, saveAppearance, type Appearance } from '@/lib/preferences';

import { colors, radius, spacing, typography, type ThemeColors } from './tokens';

export type { Appearance };

export type Theme = {
  scheme: 'light' | 'dark';
  /** What the user picked in Profile > Appearance. */
  appearance: Appearance;
  setAppearance: (value: Appearance) => void;
  colors: ThemeColors;
  spacing: typeof spacing;
  radius: typeof radius;
  typography: typeof typography;
};

const ThemeContext = createContext<Theme | null>(null);

/**
 * Apply the choice to the whole app, including native UI (alerts, date pickers, keyboards).
 * "unspecified" clears the override so the phone setting applies again.
 */
function applyAppearance(value: Appearance) {
  RNAppearance.setColorScheme(value === 'system' ? 'unspecified' : value);
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [appearance, setAppearanceState] = useState<Appearance>('system');

  useEffect(() => {
    let cancelled = false;
    loadAppearance()
      .then((saved) => {
        if (cancelled) return;
        applyAppearance(saved);
        setAppearanceState(saved);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const setAppearance = useCallback((value: Appearance) => {
    applyAppearance(value);
    setAppearanceState(value);
    saveAppearance(value).catch(() => {});
  }, []);

  // Reflects the override above, or the phone setting when there is none.
  const systemScheme = useColorScheme();
  const scheme = appearance === 'system' ? (systemScheme === 'dark' ? 'dark' : 'light') : appearance;

  const theme = useMemo<Theme>(
    () => ({ scheme, appearance, setAppearance, colors: colors[scheme], spacing, radius, typography }),
    [scheme, appearance, setAppearance],
  );

  return <ThemeContext.Provider value={theme}>{children}</ThemeContext.Provider>;
}

export function useAppTheme(): Theme {
  const theme = useContext(ThemeContext);
  if (!theme) throw new Error('useAppTheme must be used inside <ThemeProvider>');
  return theme;
}
