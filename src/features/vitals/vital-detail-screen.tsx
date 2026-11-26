import { useLocalSearchParams } from 'expo-router';
import { useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import type { BpTarget } from '@/data/records';
import { addBloodPressure, useProfile, useVitalRecords } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { AddBpSheet } from './add-bp-sheet';
import { BpChart } from './bp-chart';
import { bpInTarget, bpRows, type BpRow } from './vitals-logic';

const WEEK_MS = 7 * 24 * 60 * 60_000;
const MONTH_MS = 30 * 24 * 60 * 60_000;

/** "in target", "outside target", or nothing when the user has no target. */
const statusOf = (r: BpRow, target?: BpTarget) => (target ? bpInTarget(r, target) : undefined);

/**
 * Figma iOS "vitals / add" (22:146): blood pressure history plus the add sheet.
 * Readings come from Firestore users/{uid}/vitals; the target from users/{uid}.targets.
 * Other vital types reuse this layout once their designs are confirmed.
 */
export function VitalDetailScreen() {
  const { type } = useLocalSearchParams<{ type: string }>();
  const { spacing } = useAppTheme();
  const [range, setRange] = useState<'week' | 'month'>('week');
  const [sheet, setSheet] = useState(false);
  const records = useVitalRecords();
  const target = useProfile()?.targets?.bloodPressure;

  const { readings, chartPoints } = useMemo(() => {
    const now = new Date();
    const rows = bpRows(records, now);
    const since = now.getTime() - (range === 'week' ? WEEK_MS : MONTH_MS);
    const inRange = records
      .filter((r) => r.type === 'blood-pressure' && r.measuredAt.getTime() >= since)
      .sort((a, b) => a.measuredAt.getTime() - b.measuredAt.getTime())
      .map((r) => ({ systolic: r.systolic!, diastolic: r.diastolic! }));
    return { readings: rows, chartPoints: inRange };
  }, [records, range]);

  if (type !== 'blood-pressure') {
    return (
      <Screen title="Coming soon" back>
        <AppText color="onSurfaceVariant">This view is only designed for blood pressure so far.</AppText>
      </Screen>
    );
  }

  const latest = readings[0];
  const addButton = <Button label="Add" icon="plus" onPress={() => setSheet(true)} accessibilityHint="Add a blood pressure reading" />;

  return (
    <>
      <Screen title="Blood pressure" back actions={addButton}>
        {latest ? (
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
            <Status ok={statusOf(latest, target)} long />
          </View>
        ) : (
          <AppText color="onSurfaceVariant">No readings yet. Tap Add to save your first blood pressure reading.</AppText>
        )}

        <View style={{ marginTop: spacing.xl, gap: spacing.md }}>
          <SegmentedControl
            value={range}
            onChange={setRange}
            options={[
              { value: 'week', label: 'Week' },
              { value: 'month', label: 'Month' },
            ]}
          />
          {chartPoints.length > 0 && (
            <Card style={{ padding: spacing.md, gap: spacing.sm }}>
              <BpChart points={chartPoints} target={target} />
              <AppText variant="secondary" color="onSurfaceVariant">
                {target
                  ? 'Solid line: top number. Dashed line: bottom number. Shaded band: your target. Ringed dots: outside your target.'
                  : 'Solid line: top number. Dashed line: bottom number.'}
              </AppText>
            </Card>
          )}
          <Card>
            <ListRow
              title="Your target"
              subtitle={
                target
                  ? `${target.sysMin} to ${target.sysMax} over ${target.diaMin} to ${target.diaMax}. Set by you and your doctor.`
                  : 'Not set. Ask your doctor what range is right for you.'
              }
              divider={false}
              onPress={() => {}}
            />
          </Card>
        </View>

        {readings.length > 0 && (
          <>
            <SectionTitle>Readings</SectionTitle>
            <Card>
              {readings.map((r) => {
                const ok = statusOf(r, target);
                const status = ok === undefined ? '' : ok ? ', in target' : ', outside target';
                return (
                  <View
                    key={r.id}
                    accessible
                    accessibilityLabel={`${r.systolic} over ${r.diastolic} mmHg, ${r.whenLabel}${status}`}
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
                    <Status ok={ok} />
                  </View>
                );
              })}
            </Card>
          </>
        )}
      </Screen>

      <AddBpSheet
        visible={sheet}
        onClose={() => setSheet(false)}
        onSave={(r) => {
          // Saved to the phone's Firestore cache at once and synced when online.
          addBloodPressure(r);
          setSheet(false);
        }}
      />
    </>
  );
}

/** Figma "Status tag": In target / Outside target, always icon + words. Nothing when there is no target. */
function Status({ ok, long }: { ok: boolean | undefined; long?: boolean }) {
  const { spacing } = useAppTheme();
  if (ok === undefined) return null;
  const label = ok ? (long ? 'In your target range' : 'In target') : long ? 'Outside your target range' : 'Outside';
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
