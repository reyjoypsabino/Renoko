import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Alert, Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import type { Appointment } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

import { checkupSubtitle, upcomingCheckups } from './checkup-logic';
import { removeAppointment, useAppointments } from './checkup-store';

/** Meds › Check-ups: upcoming appointments the user added, plus "Add check-up". */
export function CheckupsList() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const all = useAppointments();
  const [now] = useState(() => new Date());
  const list = upcomingCheckups(all, now);

  return (
    <View style={{ gap: spacing.md }}>
      {list.length === 0 ? (
        <Card style={{ padding: spacing.lg, gap: spacing.sm }}>
          <AppText weight="semibold">No check-ups yet</AppText>
          <AppText color="onSurfaceVariant">Add your next doctor visit and Renoko will remind you before it.</AppText>
        </Card>
      ) : (
        <Card>
          {list.map((a, i) => (
            <CheckupRow key={a.id} appointment={a} divider={i < list.length - 1} />
          ))}
        </Card>
      )}
      <Button label="Add check-up" icon="plus" block onPress={() => router.push('/meds/add-checkup')} />
    </View>
  );
}

function CheckupRow({ appointment, divider }: { appointment: Appointment; divider: boolean }) {
  const { colors, radius, spacing } = useAppTheme();
  const title = `Check-up with ${appointment.doctor}`;
  const subtitle = checkupSubtitle(appointment);

  // System confirmation (HIG alert / Material dialog) before removing.
  const confirmRemove = () =>
    Alert.alert('Remove this check-up?', `${title}, ${subtitle}`, [
      { text: 'Keep', style: 'cancel' },
      { text: 'Remove', style: 'destructive', onPress: () => removeAppointment(appointment.id) },
    ]);

  return (
    <View
      style={[
        styles.row,
        {
          gap: spacing.md,
          paddingLeft: spacing.lg,
          paddingRight: spacing.xs,
          paddingVertical: spacing.md,
          borderBottomWidth: divider ? 1 : 0,
          borderBottomColor: colors.divider,
        },
      ]}>
      <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
        <Icon name="calendar" size={20} color="onPrimaryContainer" />
      </View>
      <View style={styles.text} accessible accessibilityLabel={`${title}, ${appointment.reason ? `${appointment.reason}, ` : ''}${subtitle}`}>
        <AppText>{title}</AppText>
        {appointment.reason && <AppText variant="secondary">{appointment.reason}</AppText>}
        <AppText variant="secondary" color="onSurfaceVariant">
          {subtitle}
        </AppText>
      </View>
      <Pressable
        onPress={confirmRemove}
        accessibilityRole="button"
        accessibilityLabel={`Remove ${title}`}
        hitSlop={4}
        style={({ pressed }) => [styles.remove, { opacity: pressed ? 0.6 : 1 }]}>
        <Icon name="close" size={20} color="onSurfaceVariant" />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  avatar: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  text: { flex: 1 },
  remove: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
