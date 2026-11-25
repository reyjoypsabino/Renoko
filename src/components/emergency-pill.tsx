import { Pressable, StyleSheet, type ViewStyle } from 'react-native';

import { callEmergency, getEmergencyNumber } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

/**
 * Figma "Emergency" pill, shown top-right on splash and sign-up screens so help is reachable
 * before an account exists (WCAG 3.2.6, CLAUDE.md safety rules). Only opens the dialer; works offline.
 */
export function EmergencyPill({ style }: { style?: ViewStyle }) {
  const { colors, radius, spacing } = useAppTheme();
  const number = getEmergencyNumber();
  return (
    <Pressable
      onPress={() => callEmergency(number)}
      accessibilityRole="button"
      accessibilityLabel={`Emergency, call ${number}`}
      style={({ pressed }) => [
        styles.pill,
        { backgroundColor: colors.critical, borderRadius: radius.full, gap: spacing.sm, opacity: pressed ? 0.85 : 1 },
        style,
      ]}>
      <Icon name="phone" size={18} color="onCritical" />
      <AppText variant="secondary" weight="semibold" color="onCritical">
        Emergency
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  pill: {
    minHeight: 44,
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-end',
    paddingLeft: 14,
    paddingRight: 16,
  },
});
