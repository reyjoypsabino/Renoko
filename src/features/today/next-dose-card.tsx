import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Icon } from '@/components/icon/icon';
import type { Dose } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

type NextDoseCardProps = {
  dose: Dose;
  onTaken?: () => void;
  onSnooze?: () => void;
  onSkip?: () => void;
};

/** Figma "Cards and banners/Hero card" as used on Today. Repeats the user's own schedule; never changes doses. */
export function NextDoseCard({ dose, onTaken, onSnooze, onSkip }: NextDoseCardProps) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View
      style={{
        backgroundColor: colors.primaryContainer,
        borderRadius: radius.lg,
        padding: spacing.lg,
        gap: spacing.md,
      }}>
      <View accessible accessibilityRole="header">
        <AppText variant="secondary" weight="semibold" color="onPrimaryContainer">
          Next dose at {dose.timeLabel}
        </AppText>
        <AppText variant="title" color="onPrimaryContainer" style={{ marginTop: spacing.sm }}>
          {dose.medicineName}
        </AppText>
        <AppText color="onPrimaryContainer" style={{ marginTop: spacing.xs }}>
          {dose.instructions}
        </AppText>
      </View>
      {dose.snoozedUntil && (
        <View style={[styles.snoozed, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
          <Icon name="bell" size={18} color="onPrimaryContainer" />
          <AppText variant="secondary" weight="semibold" color="onPrimaryContainer">
            Snoozed. We will remind you again at {dose.snoozedUntil}.
          </AppText>
        </View>
      )}
      <Button label="Mark as taken" block onPress={onTaken} />
      <View style={[styles.secondaryActions, { gap: spacing.lg }]}>
        <Button label="Snooze 10 min" variant="outlined" tone="onPrimaryContainer" onPress={onSnooze} />
        <Button label="Skip this dose" variant="text" tone="onPrimaryContainer" onPress={onSkip} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  secondaryActions: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap' },
  snoozed: { flexDirection: 'row', alignItems: 'center' },
});
