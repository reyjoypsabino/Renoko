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
import { getRegion } from '@/lib/emergency';
import { addBloodPressure, addReading, useProfile, useVitalRecords } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { AddBpSheet } from './add-bp-sheet';
import { AddReadingSheet } from './add-reading-sheet';
import { BpChart } from './bp-chart';
import { ValueChart } from './value-chart';
import {
  VITAL_LABEL,
  bpInTarget,
  bpRows,
  chartValues,
  defaultUnit,
  isSingleVital,
  readingRows,
  type BpRow,
  type SingleVitalType,
} from './vitals-logic';

const WEEK_MS = 7 * 24 * 60 * 60_000;
const MONTH_MS = 30 * 24 * 60 * 60_000;

/** "in target", "outside target", or nothing when the user has no target. */
const statusOf = (r: BpRow, target?: BpTarget) => (target ? bpInTarget(r, target) : undefined);

/**
 * One vital's history plus its add sheet. Route /vitals/[type]; `add=1` opens the sheet at once
 * (from the Vitals "Add" picker). Readings come from Firestore users/{uid}/vitals.
 */
export function VitalDetailScreen() {
  const { type, add } = useLocalSearchParams<{ type: string; add?: string }>();
  if (type === 'blood-pressure') return <BpDetail openAdd={add === '1'} />;
  if (isSingleVital(type)) return <SingleVitalDetail type={type} openAdd={add === '1'} />;
  return (
    <Screen title="Not found" back>
      <AppText color="onSurfaceVariant">This kind of reading is not in Renoko.</AppText>
    </Screen>
  );
}

/**
 * Figma iOS "vitals / add" (22:146): blood pressure history plus the add sheet.
 * The target comes from users/{uid}.targets.
 */
function BpDetail({ openAdd }: { openAdd: boolean }) {
  const { spacing } = useAppTheme();
  const [range, setRange] = useState<'week' | 'month'>('week');
  const [sheet, setSheet] = useState(openAdd);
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

/**
 * Blood sugar, weight, heart rate and blood oxygen: same layout as blood pressure, one number per reading.
 * No targets yet and no "normal" or "high" labels: Renoko shows readings and does not judge them.
 */
function SingleVitalDetail({ type, openAdd }: { type: SingleVitalType; openAdd: boolean }) {
  const { spacing } = useAppTheme();
  const [range, setRange] = useState<'week' | 'month'>('week');
  const [sheet, setSheet] = useState(openAdd);
  const records = useVitalRecords();
  const region = useProfile()?.region ?? getRegion();
  const label = VITAL_LABEL[type];

  const { rows, values, unit } = useMemo(() => {
    const now = new Date();
    const rows = readingRows(records, type, now);
    // The chart uses the latest reading's unit, so kg and lb are never on one line.
    const unit = rows[0]?.unit ?? defaultUnit(type, records, region);
    const since = now.getTime() - (range === 'week' ? WEEK_MS : MONTH_MS);
    return { rows, values: chartValues(records, type, unit, since), unit };
  }, [records, type, range, region]);

  const latest = rows[0];
  const addButton = (
    <Button label="Add" icon="plus" onPress={() => setSheet(true)} accessibilityHint={`Add a ${label.toLowerCase()} reading`} />
  );

  return (
    <>
      <Screen title={label} back actions={addButton}>
        {latest ? (
          <View accessible accessibilityLabel={`Latest ${latest.value} ${latest.unit}, ${latest.whenLabel}`}>
            <View style={[styles.baseline, { gap: spacing.sm }]}>
              <AppText variant="largeTitle">{latest.value}</AppText>
              <AppText color="onSurfaceVariant">{latest.unit}</AppText>
            </View>
            <AppText variant="secondary" color="onSurfaceVariant">
              {latest.whenLabel}
            </AppText>
          </View>
        ) : (
          <AppText color="onSurfaceVariant">No readings yet. Tap Add to save your first {label.toLowerCase()} reading.</AppText>
        )}

        {rows.length > 0 && (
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
              {values.length > 0 ? (
                <>
                  <ValueChart values={values} />
                  <AppText variant="secondary" color="onSurfaceVariant">
                    Your readings in {unit}, oldest on the left.
                  </AppText>
                </>
              ) : (
                <AppText variant="secondary" color="onSurfaceVariant">
                  No readings in {unit} in this time.
                </AppText>
              )}
            </Card>
          </View>
        )}

        {rows.length > 0 && (
          <>
            <SectionTitle>Readings</SectionTitle>
            <Card>
              {rows.map((r) => (
                <View
                  key={r.id}
                  accessible
                  accessibilityLabel={`${r.value} ${r.unit}, ${r.whenLabel}${r.source === 'device' ? ', from a device' : ''}`}
                  style={[styles.reading, { paddingHorizontal: spacing.lg, paddingVertical: spacing.md }]}>
                  <View>
                    <View style={[styles.baseline, { gap: spacing.xs }]}>
                      <AppText weight="bold">{r.value}</AppText>
                      <AppText color="onSurfaceVariant">{r.unit}</AppText>
                    </View>
                    <AppText variant="secondary" color="onSurfaceVariant">
                      {r.whenLabel}
                    </AppText>
                  </View>
                </View>
              ))}
            </Card>
          </>
        )}

        <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.xl }}>
          Renoko shows your readings. It does not diagnose. Ask your doctor or pharmacist what your numbers mean.
        </AppText>
      </Screen>

      <AddReadingSheet
        type={type}
        initialUnit={defaultUnit(type, records, region)}
        visible={sheet}
        onClose={() => setSheet(false)}
        onSave={(r) => {
          // Saved to the phone's Firestore cache at once and synced when online.
          addReading(r);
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
