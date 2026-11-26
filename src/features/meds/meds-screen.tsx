import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { EmptyState } from '@/components/empty-state';
import { Icon } from '@/components/icon/icon';
import { ProgressBar } from '@/components/progress-bar';
import { Screen } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import type { Medicine } from '@/data/types';
import { CheckupsList } from '@/features/checkups/checkups-list';
import { useAppTheme } from '@/theme/theme-provider';

import { useMedicines, useReminderQuota } from './medicine-store';

type Tab = 'meds' | 'checkups';

/** Figma iOS "meds / list" (21:229). */
export function MedsScreen() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const params = useLocalSearchParams<{ tab?: Tab }>();
  const [tab, setTab] = useState<Tab>(params.tab === 'checkups' ? 'checkups' : 'meds');
  const medicines = useMedicines();
  const { used, limit } = useReminderQuota();

  return (
    <Screen title="Meds">
      <SegmentedControl<Tab>
        value={tab}
        onChange={setTab}
        options={[
          { value: 'meds', label: 'Medications' },
          { value: 'checkups', label: 'Check-ups' },
        ]}
      />

      {tab === 'meds' ? (
        <View style={{ gap: spacing.md, marginTop: spacing.xl }}>
          <Card style={{ padding: spacing.lg, gap: spacing.sm }}>
            <AppText variant="secondary" weight="semibold">
              {used} of {limit} free reminders used
            </AppText>
            <ProgressBar value={Math.min(1, used / limit)} label={`${used} of ${limit} free reminders used`} />
            <AppText variant="secondary" color="onSurfaceVariant">
              Renoko Plus gives you unlimited reminders.
            </AppText>
          </Card>

          {medicines.length > 0 ? (
            <Card>
              {medicines.map((med) => (
                <MedicineRow key={med.id} medicine={med} />
              ))}
            </Card>
          ) : (
            <EmptyState
              mascot="reminder"
              title="No medicines yet"
              text="Add one and Renoko will remind you when it is time to take it."
            />
          )}

          <Button
            label="Add medicine"
            icon="plus"
            block
            onPress={() => router.push('/scan')}
            accessibilityHint="Scan a prescription or choose a photo"
          />
        </View>
      ) : (
        <View style={{ marginTop: spacing.xl }}>
          <CheckupsList />
        </View>
      )}
    </Screen>
  );
}

function MedicineRow({ medicine }: { medicine: Medicine }) {
  const { colors, radius, spacing } = useAppTheme();
  const router = useRouter();
  const lowStock = medicine.pillsLeft !== undefined && medicine.pillsLeft <= 10;

  return (
    <Pressable
      onPress={() => router.push({ pathname: '/meds/[id]', params: { id: medicine.id } })}
      accessibilityRole="button"
      accessibilityLabel={`${medicine.name}, ${medicine.schedule}${lowStock ? `, ${medicine.pillsLeft} left` : ''}`}
      style={({ pressed }) => [
        styles.row,
        { gap: spacing.md, paddingHorizontal: spacing.lg, paddingVertical: spacing.lg, opacity: pressed ? 0.7 : 1 },
      ]}>
      <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
        <Icon name="pill" size={20} color="onPrimaryContainer" />
      </View>
      <View style={styles.text}>
        <AppText>{medicine.name}</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {medicine.schedule}
        </AppText>
      </View>
      {lowStock && (
        <View style={[styles.stock, { gap: spacing.xs }]}>
          <Icon name="alert" size={16} color="warning" />
          <AppText variant="label" weight="semibold" color="warning">
            {medicine.pillsLeft} left
          </AppText>
        </View>
      )}
      <Icon name="chevron-right" size={20} color="onSurface" />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  avatar: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  text: { flex: 1 },
  stock: { flexDirection: 'row', alignItems: 'center' },
});
