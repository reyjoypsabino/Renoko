import { View } from 'react-native';

import type { ColorToken } from '@/theme/tokens';
import { useAppTheme } from '@/theme/theme-provider';

type ProgressBarProps = { value: number; label: string; track?: ColorToken };

/** Figma "Inputs and controls/Progress bar". `value` is 0..1. */
export function ProgressBar({ value, label, track = 'divider' }: ProgressBarProps) {
  const { colors, radius } = useAppTheme();
  const clamped = Math.max(0, Math.min(1, value));
  return (
    <View
      accessibilityRole="progressbar"
      accessibilityLabel={label}
      accessibilityValue={{ min: 0, max: 100, now: Math.round(clamped * 100) }}
      style={{ height: 8, borderRadius: radius.xs, backgroundColor: colors[track], overflow: 'hidden' }}>
      <View style={{ height: 8, width: `${clamped * 100}%`, backgroundColor: colors.primary }} />
    </View>
  );
}
