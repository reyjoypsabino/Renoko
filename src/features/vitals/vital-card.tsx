import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { Sparkline } from '@/components/sparkline';
import type { VitalReading, VitalType } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

export const vitalIcons: Record<VitalType, IconName> = {
  'blood-pressure': 'heart',
  'blood-sugar': 'drop',
  weight: 'scale',
  'heart-rate': 'pulse',
  'blood-oxygen': 'drop',
};

const sourceIcons: Record<NonNullable<VitalReading['sourceKind']>, IconName> = {
  watch: 'watch',
  cuff: 'device',
  scale: 'scale',
};

/** Figma "Lists and rows/Vital reading card". Shows readings only; never interprets them as a diagnosis. */
export function VitalCard({ reading, onPress }: { reading: VitalReading; onPress?: () => void }) {
  const { colors, radius, spacing } = useAppTheme();
  const status =
    reading.inTarget === undefined ? '' : reading.inTarget ? 'In your target range' : 'Outside your target range';

  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      accessibilityLabel={`${reading.label}: ${reading.value} ${reading.unit}, ${reading.takenAtLabel}. ${status}`}
      style={({ pressed }) => ({ opacity: pressed ? 0.8 : 1 })}>
    <Card style={[styles.card, { padding: spacing.lg, gap: spacing.md }]}>
      <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
        <Icon name={vitalIcons[reading.type]} size={20} color="onPrimaryContainer" />
      </View>
      <View style={styles.text}>
        <AppText variant="secondary" color="onSurfaceVariant">
          {reading.label}
        </AppText>
        <View style={[styles.value, { gap: spacing.xs }]}>
          <AppText variant="title" weight="bold">
            {reading.value}
          </AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            {reading.unit}
          </AppText>
        </View>
        <AppText variant="secondary" color="onSurfaceVariant">
          {reading.takenAtLabel}
        </AppText>
        {reading.inTarget !== undefined && (
          <View style={[styles.status, { gap: spacing.xs, marginTop: spacing.xs }]}>
            <Icon
              name={reading.inTarget ? 'check' : 'alert'}
              size={18}
              color={reading.inTarget ? 'success' : 'warning'}
            />
            <AppText variant="secondary" weight="semibold" color={reading.inTarget ? 'success' : 'warning'}>
              {status}
            </AppText>
          </View>
        )}
        {reading.sourceLabel && (
          <View style={[styles.status, { gap: spacing.xs, marginTop: spacing.xs }]}>
            <Icon name={sourceIcons[reading.sourceKind ?? 'watch']} size={16} color="onSurfaceVariant" />
            <AppText variant="secondary" weight="semibold" color="onSurfaceVariant">
              {reading.sourceLabel}
            </AppText>
          </View>
        )}
      </View>
      {reading.trend.length > 1 ? (
        <Sparkline values={reading.trend} />
      ) : (
        onPress && <Icon name="chevron-right" size={20} color="onSurface" />
      )}
    </Card>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: { flexDirection: 'row', alignItems: 'center' },
  avatar: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  text: { flex: 1 },
  value: { flexDirection: 'row', alignItems: 'baseline' },
  status: { flexDirection: 'row', alignItems: 'center' },
});
