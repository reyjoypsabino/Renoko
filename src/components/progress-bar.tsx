import { View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

/** Figma "Inputs and controls/Progress bar". `value` is 0..1. */
export function ProgressBar({ value, label }: { value: number; label: string }) {
  const { colors, radius } = useAppTheme();
  const clamped = Math.max(0, Math.min(1, value));
  return (
    <View
      accessibilityRole="progressbar"
      accessibilityLabel={label}
      accessibilityValue={{ min: 0, max: 100, now: Math.round(clamped * 100) }}
      style={{ height: 8, borderRadius: radius.xs, backgroundColor: colors.divider, overflow: 'hidden' }}>
      <View style={{ height: 8, width: `${clamped * 100}%`, backgroundColor: colors.primary }} />
    </View>
  );
}
