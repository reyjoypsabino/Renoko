import { useLocalSearchParams } from 'expo-router';
import { Pressable, StyleSheet, Switch, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { DoseDot } from '@/components/dose-dot';
import { Icon } from '@/components/icon/icon';
import { Screen } from '@/components/screen';
import { setMedicineReminders } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { useMedicines, useReminderQuota } from './medicine-store';

/** Figma iOS "meds / detail" (21:290). Shows the user's own instructions; never suggests dose changes. */
export function MedDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { colors, spacing } = useAppTheme();
  const med = useMedicines().find((m) => m.id === id);
  const quota = useReminderQuota();
  const remind = med?.remindersOn ?? false;
  // Free plan: turning on another reminder is blocked once the limit is used (Renoko Plus is planned).
  const blocked = !remind && quota.full;
  const setRemind = (on: boolean) => {
    if (!med || (on && blocked)) return;
    setMedicineReminders(med.id, on);
  };

  if (!med) {
    return (
      <Screen title="Not found" back>
        <AppText color="onSurfaceVariant">This medicine is no longer in your list.</AppText>
      </Screen>
    );
  }

  const baseName = med.name.replace(` ${med.strength}`, '');
  const taken = med.history.filter((h) => h.state === 'taken').length;
  const fields = [
    ['How much', med.amount],
    ['When', med.schedule],
    ['Food', med.food],
    ['Dates', med.dates],
  ];

  return (
    <Screen
      title={baseName}
      back
      actions={
          <Pressable accessibilityRole="button" accessibilityLabel="Edit medicine" hitSlop={10} style={styles.iconBtn}>
            <Icon name="edit" size={24} color="primary" />
          </Pressable>
      }>
      <AppText variant="section" style={{ marginTop: -spacing.sm, marginBottom: spacing.md }}>
        {med.strength} · {med.form}
      </AppText>

      <View style={{ gap: spacing.md }}>
        <Card style={{ padding: spacing.lg, gap: spacing.lg }}>
          {fields.map(([label, value]) => (
            <View key={label} accessible accessibilityLabel={`${label}: ${value}`}>
              <AppText variant="secondary" color="onSurfaceVariant">
                {label}
              </AppText>
              <AppText>{value}</AppText>
            </View>
          ))}
        </Card>

        <Card style={[styles.row, { padding: spacing.lg }]}>
          <View style={styles.flex}>
            <AppText>Remind me</AppText>
            <AppText variant="secondary" color="onSurfaceVariant">
              {remind
                ? `Alerts at ${med.reminderTime}`
                : blocked
                  ? `You are using ${quota.used} of ${quota.limit} free reminders. Turn one off, or get Renoko Plus.`
                  : 'Reminders are off'}
            </AppText>
          </View>
          <Switch
            value={remind}
            onValueChange={setRemind}
            disabled={blocked}
            accessibilityLabel="Remind me"
            trackColor={{ true: colors.primary, false: colors.divider }}
            thumbColor={colors.surface}
            ios_backgroundColor={colors.divider}
          />
        </Card>

        {med.pillsLeft !== undefined && (
          <Card style={{ padding: spacing.lg, gap: spacing.sm }}>
            <AppText weight="semibold">
              {med.pillsLeft} {med.form}s left · about {med.pillsLeft} days
            </AppText>
            <View style={styles.row}>
              <AppText variant="secondary" color="onSurfaceVariant" style={styles.flex}>
                Refill reminder is on
              </AppText>
              <Button label="I refilled" variant="outlined" />
            </View>
          </Card>
        )}

        <Card style={{ padding: spacing.lg, gap: spacing.md }}>
          <AppText variant="section" accessibilityRole="header">
            Last 7 days
          </AppText>
          <View
            style={styles.week}
            accessible
            accessibilityLabel={med.history.map((h) => `${h.day}: ${h.state}`).join(', ')}>
            {med.history.map((h, i) => (
              <View key={i} style={[styles.day, { gap: spacing.xs }]}>
                <AppText variant="label">{h.day}</AppText>
                <DoseDot state={h.state} />
              </View>
            ))}
          </View>
          <AppText variant="secondary" color="onSurfaceVariant">
            Taken {taken} of 7. Check mark: taken. X: missed. Dash: skipped.
          </AppText>
        </Card>

        {med.notes && (
          <Card style={{ padding: spacing.lg }}>
            <AppText variant="secondary" color="onSurfaceVariant">
              Notes
            </AppText>
            <AppText>{med.notes}</AppText>
          </Card>
        )}

        {med.fromScan && (
          <AppText variant="secondary" color="onSurfaceVariant">
            Added from a prescription scan. You checked these details.
          </AppText>
        )}

        <Banner text="Renoko does not check how medicines work together. Ask your pharmacist or doctor about doses, missed doses, and mixing medicines." />

        {remind && <Button label="Pause reminders" variant="outlined" block onPress={() => setRemind(false)} />}
        <DeleteButton />
      </View>
    </Screen>
  );
}

/** Figma "Inputs and controls/Delete button": outlined in the error color. Needs a confirm step once data is real. */
function DeleteButton() {
  const { colors, radius } = useAppTheme();
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel="Delete medicine"
      style={[styles.delete, { borderColor: colors.error, borderRadius: radius.full }]}>
      <AppText weight="bold" color="error">
        Delete medicine
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  iconBtn: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  flex: { flex: 1 },
  week: { flexDirection: 'row', justifyContent: 'space-between' },
  day: { alignItems: 'center' },
  delete: { minHeight: 48, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
});
