import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { EmptyState } from '@/components/empty-state';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen } from '@/components/screen';
import { useProfile, useVitalRecords } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { VitalCard, vitalIcons } from './vital-card';
import { VITAL_LABEL, VITAL_ORDER, latestVitals } from './vitals-logic';

/** Plain words under each choice in the Add picker. */
const pickerHint: Record<(typeof VITAL_ORDER)[number], string> = {
  'blood-pressure': 'Top and bottom number, from a cuff',
  'blood-sugar': 'From a glucose meter',
  weight: 'From a scale',
  'heart-rate': 'Pulse, beats per minute',
  'blood-oxygen': 'From a finger clip (pulse oximeter)',
};

/** Figma iOS "vitals / default" (22:2). */
export function VitalsScreen() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const records = useVitalRecords();
  const targets = useProfile()?.targets;
  const vitals = useMemo(() => latestVitals(records, targets, new Date()), [records, targets]);
  // Only say "all in target" when at least one reading has a target and none are outside it.
  const allInTarget = vitals.some((v) => v.inTarget === true) && vitals.every((v) => v.inTarget !== false);
  const [picker, setPicker] = useState(false);

  const addReading = (type: (typeof VITAL_ORDER)[number]) => {
    setPicker(false);
    router.push({ pathname: '/vitals/[type]', params: { type, add: '1' } });
  };

  return (
    <Screen
      title="Vitals"
      actions={
          <Button label="Add" icon="plus" onPress={() => setPicker(true)} accessibilityHint="Choose what kind of reading to add" />
      }>
      {allInTarget && (
        <Card style={{ padding: spacing.md, gap: spacing.sm }}>
          <Image
            source={require('@/assets/images/mascot/vitals-good.png')}
            style={styles.mascot}
            contentFit="contain"
            accessibilityIgnoresInvertColors
            accessible={false}
          />
          <View style={[styles.row, { gap: spacing.sm }]}>
            <Icon name="check-circle" size={20} color="success" />
            <AppText weight="bold" color="success">
              All in your target range
            </AppText>
          </View>
          <AppText variant="secondary" color="onSurfaceVariant">
            Your latest readings are all inside the ranges you and your doctor set. Renoko does not diagnose. Keep
            following your doctor’s advice.
          </AppText>
        </Card>
      )}

      <View style={{ marginTop: spacing.md }}>
        <ListRow
          icon="watch"
          title="Connect a watch or health app"
          subtitle="Not yet available"
          onPress={() => router.push('/vitals/devices')}
        />
      </View>

      <View style={{ gap: spacing.md, marginTop: spacing.xl }}>
        {vitals.length === 0 && (
          <EmptyState title="No readings yet" text="Tap Add to save your first reading: blood pressure, blood sugar, weight, heart rate or blood oxygen." />
        )}
        {vitals.map((reading) => (
          <VitalCard
            key={reading.type}
            reading={reading}
            onPress={() => router.push({ pathname: '/vitals/[type]', params: { type: reading.type } })}
          />
        ))}
      </View>

      <Card style={{ marginTop: spacing.xl }}>
        <ListRow icon="chart-bars" title="See your week" subtitle="Doses taken and readings, last 7 days" onPress={() => router.push('/vitals/summary')} />
        <ListRow
          icon="share"
          title="Share readings with my doctor"
          subtitle="Make a PDF of the last 30 days"
          onPress={() => router.push({ pathname: '/vitals/summary', params: { share: '1' } })}
          divider={false}
        />
      </Card>

      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.xl }}>
        Renoko shows your readings. It does not diagnose. Your target ranges are set by you and your doctor.
      </AppText>

      <BottomSheet visible={picker} title="What do you want to add?" onClose={() => setPicker(false)}>
        <Card>
          {VITAL_ORDER.map((type, i) => (
            <ListRow
              key={type}
              icon={vitalIcons[type]}
              title={VITAL_LABEL[type]}
              subtitle={pickerHint[type]}
              onPress={() => addReading(type)}
              divider={i < VITAL_ORDER.length - 1}
            />
          ))}
        </Card>
        <Button label="Cancel" variant="text" onPress={() => setPicker(false)} style={{ alignSelf: 'center' }} />
      </BottomSheet>
    </Screen>
  );
}

const styles = StyleSheet.create({
  mascot: { width: 200, height: 208, alignSelf: 'center' },
  row: { flexDirection: 'row', alignItems: 'center' },
});
