import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { Sparkline } from '@/components/sparkline';
import { useAppTheme } from '@/theme/theme-provider';

import type { ReadingSummary } from './summary-data';

const vitalIcons: Record<ReadingSummary['type'], IconName> = {
  'blood-pressure': 'heart',
  'blood-sugar': 'drop',
  weight: 'scale',
  'heart-rate': 'pulse',
  'blood-oxygen': 'drop',
};

const sourceIcons: Record<ReadingSummary['sourceKind'], IconName> = {
  watch: 'watch',
  cuff: 'device',
  scale: 'scale',
  manual: 'edit',
};

/** One card in the summary "Readings" section. Shows counts against the user's own target, never a verdict. */
export function ReadingSummaryCard({ summary: s, onPress }: { summary: ReadingSummary; onPress?: () => void }) {
  const { colors, radius, spacing } = useAppTheme();
  const [chartWidth, setChartWidth] = useState(0);
  const total = s.values.length;
  const hasTarget = s.inTarget !== undefined;
  const allIn = hasTarget && s.inTarget === total;

  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      accessibilityLabel={`${s.label}, latest ${s.latest} ${s.unit}`}
      style={({ pressed }) => ({ opacity: pressed ? 0.8 : 1 })}>
      <Card style={{ padding: spacing.lg, gap: spacing.sm }}>
        <View style={[styles.row, { gap: spacing.md }]}>
          <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
            <Icon name={vitalIcons[s.type]} size={20} color="onPrimaryContainer" />
          </View>
          <View style={styles.flex}>
            <AppText variant="secondary" color="onSurfaceVariant">
              {s.label}
            </AppText>
            <View style={[styles.baseline, { gap: spacing.xs }]}>
              <AppText variant="title" weight="bold">
                {s.latest}
              </AppText>
              <AppText variant="secondary" weight="semibold" color="onSurfaceVariant">
                {s.unit}
              </AppText>
            </View>
          </View>
          {onPress && <Icon name="chevron-right" size={20} color="onSurface" />}
        </View>

        <View
          onLayout={(e) => setChartWidth(Math.floor(e.nativeEvent.layout.width))}
          accessible
          accessibilityLabel={`Chart of ${total} readings, from ${s.low} to ${s.high} ${s.unit}`}>
          {chartWidth > 0 && <Sparkline values={s.values} width={chartWidth} height={64} />}
        </View>

        <AppText variant="secondary">
          {hasTarget ? (
            <>
              <AppText variant="secondary" weight="bold">
                {s.inTarget} of {total}
              </AppText>{' '}
              readings in your target range{s.note ? `. ${s.note}` : ''}
            </>
          ) : (
            `${total} ${total === 1 ? 'reading' : 'readings'}`
          )}
        </AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          Lowest {s.low} · highest {s.high} {s.unit}
        </AppText>

        {hasTarget ? (
          <View style={[styles.row, { gap: spacing.sm }]}>
            <Icon name={allIn ? 'check' : 'alert'} size={18} color={allIn ? 'success' : 'warning'} />
            <AppText variant="secondary" weight="semibold" color={allIn ? 'success' : 'warning'}>
              {allIn ? 'All in your target range' : `${s.outside} outside your target`}
            </AppText>
          </View>
        ) : (
          <AppText variant="secondary" color="onSurfaceVariant">
            No target set
          </AppText>
        )}

        <View style={[styles.row, { gap: spacing.sm }]}>
          <Icon name={sourceIcons[s.sourceKind]} size={16} color="onSurfaceVariant" />
          <AppText variant="secondary" weight="semibold" color="onSurfaceVariant">
            {s.sourceLabel}
          </AppText>
        </View>
      </Card>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  baseline: { flexDirection: 'row', alignItems: 'baseline' },
  flex: { flex: 1 },
  avatar: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
});
