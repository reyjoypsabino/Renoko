import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Icon, type IconName } from '@/components/icon/icon';
import type { Dose, DoseState } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

/** Status is always icon + words, never color alone (WCAG 1.4.1). */
const stateLook: Record<DoseState, { label: string; icon: IconName; color: ColorToken }> = {
  taken: { label: 'Taken', icon: 'check', color: 'success' },
  missed: { label: 'Missed', icon: 'alert', color: 'error' },
  skipped: { label: 'Skipped', icon: 'clock', color: 'onSurfaceVariant' },
  next: { label: 'Next', icon: 'clock', color: 'onSurfaceVariant' },
  upcoming: { label: 'Upcoming', icon: 'clock', color: 'onSurfaceVariant' },
};

type DoseRowProps = {
  dose: Dose;
  onTakeNow?: (dose: Dose) => void;
};

/** Figma "Dose row" (State = Taken | Missed | Next | Upcoming). */
export function DoseRow({ dose, onTakeNow }: DoseRowProps) {
  const { spacing } = useAppTheme();
  const look = stateLook[dose.state];

  return (
    <View
      style={[styles.row, { paddingHorizontal: spacing.lg, paddingVertical: spacing.md }]}
      accessible={dose.state !== 'missed'}
      accessibilityLabel={`${dose.medicineName}, ${dose.detail}. ${look.label}`}>
      <View style={styles.text}>
        <AppText>{dose.medicineName}</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {dose.detail}
        </AppText>
      </View>
      <View style={[styles.status, { gap: spacing.sm }]}>
        <View style={[styles.tag, { gap: spacing.xs }]}>
          <Icon name={look.icon} size={18} color={look.color} />
          <AppText variant="button" color={look.color}>
            {look.label}
          </AppText>
        </View>
        {dose.state === 'missed' && (
          <Button
            label="Take now"
            variant="outlined"
            onPress={() => onTakeNow?.(dose)}
            accessibilityHint={`Marks ${dose.medicineName} as taken now`}
          />
        )}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12 },
  text: { flexShrink: 1 },
  status: { alignItems: 'flex-end' },
  tag: { flexDirection: 'row', alignItems: 'center' },
});
