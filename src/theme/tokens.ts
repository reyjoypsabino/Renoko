/**
 * Renoko design tokens, from Figma file 56CPtqmngRc4kcdfnuQoAp, page "Tokens".
 * Colors are light/dark pairs bound to the "Renoko colors" variable collection.
 */

export const colors = {
  light: {
    primary: '#1D58C9',
    onPrimary: '#FFFFFF',
    primaryContainer: '#DCE8FF',
    onPrimaryContainer: '#0A2A66',
    secondary: '#A8402A',
    secondaryContainer: '#FFE3DA',
    onSecondaryContainer: '#6B2112',

    critical: '#B3261E',
    onCritical: '#FFFFFF',
    success: '#177A4C',
    warning: '#8A5A00',
    error: '#C62828',
    info: '#0E7490',
    infoContainer: '#DDF4F8',
    onInfoContainer: '#07424F',

    background: '#F6F9FF',
    surface: '#FFFFFF',
    onSurface: '#141A24',
    onSurfaceVariant: '#4D5667',
    outline: '#69758A',
    divider: '#DCE4F2',
    focus: '#0A4DA2',
  },
  dark: {
    primary: '#8DB4FF',
    onPrimary: '#08224F',
    primaryContainer: '#1B3F85',
    onPrimaryContainer: '#D6E4FF',
    secondary: '#FFB4A1',
    secondaryContainer: '#5C2214',
    onSecondaryContainer: '#FFDBD1',

    critical: '#D32F2F',
    onCritical: '#FFFFFF',
    success: '#4CC38A',
    warning: '#E0A84B',
    error: '#FF6B6B',
    info: '#67D4E8',
    infoContainer: '#0B3A45',
    onInfoContainer: '#D0F3FA',

    background: '#0B1220',
    surface: '#131C2E',
    onSurface: '#E8EDF7',
    onSurfaceVariant: '#AAB4C6',
    outline: '#8791A5',
    divider: '#263149',
    focus: '#B8D0FF',
  },
} as const;

export type ColorToken = keyof typeof colors.light;
export type ThemeColors = { [K in ColorToken]: string };

/** Same sizes on iOS (SF Pro, Dynamic Type) and Android (Roboto, sp). Body never goes below 15. */
export const typography = {
  largeTitle: { fontSize: 34, lineHeight: 41, fontWeight: '700' },
  title: { fontSize: 26, lineHeight: 32, fontWeight: '600' },
  section: { fontSize: 21, lineHeight: 28, fontWeight: '600' },
  body: { fontSize: 17, lineHeight: 26, fontWeight: '400' },
  /** Button and status labels (16 semibold in Figma). */
  button: { fontSize: 16, lineHeight: 20, fontWeight: '600' },
  secondary: { fontSize: 15, lineHeight: 22, fontWeight: '400' },
  label: { fontSize: 13, lineHeight: 18, fontWeight: '400' },
} as const;

export type TypeToken = keyof typeof typography;

export const spacing = {
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 24,
  xxl: 32,
} as const;

export const radius = {
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 28,
  full: 9999,
} as const;
