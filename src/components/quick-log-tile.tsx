import { StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Button } from './button';
import { Card } from './card';
import { Icon, type IconName } from './icon/icon';

type QuickLogTileProps = {
  icon: IconName;
  label: string;
  value: string;
  /** Show the value large (logged) or as body text (not logged yet). */
  emphasized?: boolean;
  /** Small extra line under the value, e.g. "Not saved yet". */
  note?: string;
  actionLabel: string;
  onAction?: () => void;
};

/** Figma "Cards and banners/Quick log tile". */
export function QuickLogTile({ icon, label, value, emphasized, note, actionLabel, onAction }: QuickLogTileProps) {
  const { spacing } = useAppTheme();
  return (
    <Card style={[styles.tile, { padding: spacing.md }]}>
      <Icon name={icon} size={22} color="onSurfaceVariant" />
      <View style={{ marginTop: spacing.sm, flex: 1 }}>
        <AppText variant="secondary" color="onSurfaceVariant">
          {label}
        </AppText>
        <AppText variant={emphasized ? 'section' : 'body'}>{value}</AppText>
        {note && (
          <AppText variant="secondary" color="onSurfaceVariant">
            {note}
          </AppText>
        )}
      </View>
      <Button
        label={actionLabel}
        variant="outlined"
        block
        onPress={onAction}
        accessibilityHint={`${label}: ${value}`}
        style={{ marginTop: spacing.sm }}
      />
    </Card>
  );
}

const styles = StyleSheet.create({
  tile: { flex: 1, minHeight: 170 },
});
