import { useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BackButton } from '@/components/back-button';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import { sampleBpReadings, sampleBpTarget } from '@/data/mock';
import { useAppTheme } from '@/theme/theme-provider';

import { AddBpSheet } from './add-bp-sheet';
import { BpChart, type BpTarget } from './bp-chart';

type BpRow = { systolic: number; diastolic: number; whenLabel: string };

const inTarget = (r: BpRow, t: BpTarget) =>
  r.systolic >= t.sysMin && r.systolic <= t.sysMax && r.diastolic >= t.diaMin && r.diastolic <= t.diaMax;

/**
 * Figma iOS "vitals / add" (22:146): blood pressure history plus the add sheet.
 * Other vital types reuse this layout once their designs are confirmed.
 */
export function VitalDetailScreen() {
  const { type } = useLocalSearchParams<{ type: string }>();
  const { spacing } = useAppTheme();
  const [range, setRange] = useState<'week' | 'month'>('week');
  const [sheet, setSheet] = useState(false);
  const [readings, setReadings] = useState<BpRow[]>(sampleBpReadings);
  const target = sampleBpTarget;

  if (type !== 'blood-pressure') {
    return (
      <Screen title="Coming soon" toolbar={<BackButton />}>
        <AppText color="onSurfaceVariant">This view is only designed for blood pressure so far.</AppText>
      </Screen>
    );
  }

  const latest = readings[0];
  const latestOk = inTarget(latest, target);

  return (
    <>
      <Screen
        title="Blood pressure"
        toolbar={
          <>
            <BackButton />
            <Button label="Add" icon="plus" onPress={() => setSheet(true)} accessibilityHint="Add a blood pressure reading" />
          </>
        }>
        <View accessible accessibilityLabel={`Latest ${latest.systolic} over ${latest.diastolic} mmHg, ${latest.whenLabel}`}>
          <View style={[styles.baseline, { gap: spacing.sm }]}>
            <AppText variant="largeTitle">
              {latest.systolic}/{latest.diastolic}
            </AppText>
            <AppText color="onSurfaceVariant">mmHg</AppText>
          </View>
          <AppText variant="secondary" color="onSurfaceVariant">
            {latest.whenLabel}
          </AppText>
          <Status ok={latestOk} long />
        </View>

        <View style={{ marginTop: spacing.xl, gap: spacing.md }}>
          <SegmentedControl
            value={range}
            onChange={setRange}
            options={[
              { value: 'week', label: 'Week' },
              { value: 'month', label: 'Month' },
            ]}
          />
          <Card style={{ padding: spacing.md, gap: spacing.sm }}>
            <BpChart points={[...readings].reverse()} target={target} />
            <AppText variant="secondary" color="onSurfaceVariant">
              Solid line: top number. Dashed line: bottom number. Shaded band: your target. Ringed dots: outside your
              target.
            </AppText>
          </Card>
          <Card>
            <ListRow
              title="Your target"
              subtitle={`${target.sysMin} to ${target.sysMax} over ${target.diaMin} to ${target.diaMax}. Set by you and your doctor.`}
              divider={false}
              onPress={() => {}}
            />
          </Card>
        </View>

        <SectionTitle>Readings</SectionTitle>
        <Card>
          {readings.map((r, i) => (
            <View
              key={`${r.whenLabel}-${i}`}
              accessible
              accessibilityLabel={`${r.systolic} over ${r.diastolic} mmHg, ${r.whenLabel}, ${inTarget(r, target) ? 'in target' : 'above target'}`}
              style={[styles.reading, { paddingHorizontal: spacing.lg, paddingVertical: spacing.md }]}>
              <View>
                <View style={[styles.baseline, { gap: spacing.xs }]}>
                  <AppText weight="bold">
                    {r.systolic}/{r.diastolic}
                  </AppText>
                  <AppText color="onSurfaceVariant">mmHg</AppText>
                </View>
                <AppText variant="secondary" color="onSurfaceVariant">
                  {r.whenLabel}
                </AppText>
              </View>
              <Status ok={inTarget(r, target)} />
            </View>
          ))}
        </Card>
      </Screen>

      <AddBpSheet
        visible={sheet}
        onClose={() => setSheet(false)}
        onSave={(r) => {
          setReadings((list) => [{ systolic: r.systolic, diastolic: r.diastolic, whenLabel: 'Just now' }, ...list]);
          setSheet(false);
        }}
      />
    </>
  );
}

/** Figma "Status tag": In target / Above target, always icon + words. */
function Status({ ok, long }: { ok: boolean; long?: boolean }) {
  const { spacing } = useAppTheme();
  const label = ok ? (long ? 'In your target range' : 'In target') : long ? 'Outside your target range' : 'Above';
  return (
    <View style={[styles.status, { gap: spacing.xs, marginTop: long ? spacing.sm : 0 }]}>
      <Icon name={ok ? 'check' : 'alert'} size={18} color={ok ? 'success' : 'warning'} />
      <AppText variant="secondary" weight="semibold" color={ok ? 'success' : 'warning'}>
        {label}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  baseline: { flexDirection: 'row', alignItems: 'baseline' },
  reading: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', minHeight: 72 },
  status: { flexDirection: 'row', alignItems: 'center' },
});
