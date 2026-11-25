import { StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

import { AppText } from './app-text';
import { Icon, type IconName } from './icon/icon';

type Kind = 'info' | 'warning' | 'critical';

const looks: Record<Kind, { bg: ColorToken; fg: ColorToken; icon: IconName }> = {
  info: { bg: 'infoContainer', fg: 'onInfoContainer', icon: 'info' },
  warning: { bg: 'secondaryContainer', fg: 'onSecondaryContainer', icon: 'alert' },
  critical: { bg: 'critical', fg: 'onCritical', icon: 'alert' },
};

/** Figma "Banner" (Kind = Info | Warning | Critical). */
export function Banner({ kind = 'info', text, icon }: { kind?: Kind; text: string; icon?: IconName }) {
  const { colors, radius, spacing } = useAppTheme();
  const look = looks[kind];
  return (
    <View
      accessibilityRole={kind === 'critical' ? 'alert' : undefined}
      style={[styles.row, { backgroundColor: colors[look.bg], borderRadius: radius.md, padding: spacing.md, gap: spacing.sm }]}>
      <View style={styles.icon}>
        <Icon name={icon ?? look.icon} size={20} color={look.fg} />
      </View>
      <AppText variant="secondary" color={look.fg} style={styles.text}>
        {text}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start' },
  icon: { paddingTop: 1 },
  text: { flex: 1 },
});
