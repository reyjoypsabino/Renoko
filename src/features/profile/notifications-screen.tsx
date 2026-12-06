import * as Notifications from 'expo-notifications';
import { useFocusEffect, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { Linking, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { prepareReminders } from '@/lib/reminders';
import { useAppTheme } from '@/theme/theme-provider';

type Permission = 'checking' | 'on' | 'off' | 'blocked';

/**
 * Notifications: whether reminders can show, how to turn them on, and what they show on the lock screen.
 * Reminder text is always generic (CLAUDE.md HIPAA: no medicine names on the lock screen).
 */
export function NotificationsScreen() {
  const router = useRouter();
  const { spacing } = useAppTheme();
  const [permission, setPermission] = useState<Permission>('checking');

  const check = useCallback(() => {
    Notifications.getPermissionsAsync()
      .then((p) => setPermission(p.granted ? 'on' : p.canAskAgain ? 'off' : 'blocked'))
      .catch(() => setPermission('off'));
  }, []);

  // Check again each time the screen shows, e.g. after coming back from the phone's settings.
  useFocusEffect(check);

  const turnOn = async () => {
    const ok = await prepareReminders();
    if (ok) setPermission('on');
    else check();
  };

  const on = permission === 'on';

  return (
    <Screen title="Notifications" back withTabBar={false}>
      <Card style={{ padding: spacing.lg, gap: spacing.md }} accessibilityLiveRegion="polite">
        <View style={[styles.row, { gap: spacing.sm }]}>
          <Icon name={on ? 'check-circle' : 'alert'} size={22} color={on ? 'success' : 'warning'} />
          <AppText variant="section" color={on ? 'success' : 'onSurface'} style={styles.flex}>
            {permission === 'checking' ? 'Checking…' : on ? 'Reminders are on' : 'Reminders are off'}
          </AppText>
        </View>
        <AppText color="onSurfaceVariant">
          {on
            ? 'Renoko can remind you when it is time for a medicine or a check-up.'
            : permission === 'blocked'
              ? 'Notifications are turned off for Renoko in your phone settings. Turn them on there to get reminders.'
              : 'Turn on notifications so Renoko can remind you when it is time for a medicine.'}
        </AppText>
        {permission === 'off' && <Button label="Turn on reminders" icon="bell" block onPress={turnOn} />}
        {permission !== 'checking' && (
          <Button
            label="Open phone settings"
            variant="outlined"
            block
            onPress={() => Linking.openSettings()}
            accessibilityHint="Opens Renoko in your phone settings, for sound and lock screen options"
          />
        )}
      </Card>

      <SectionTitle>Which medicines remind you</SectionTitle>
      <Card>
        <ListRow
          icon="pill"
          title="Medicines"
          subtitle="Turn reminders on or off for each medicine"
          onPress={() => router.push('/meds')}
          divider={false}
        />
      </Card>

      <SectionTitle>On the lock screen</SectionTitle>
      <Card style={{ padding: spacing.lg, gap: spacing.sm }}>
        <View style={[styles.row, { gap: spacing.sm }]}>
          <Icon name="lock" size={20} color="primary" />
          <AppText weight="semibold" style={styles.flex}>
            “You have a reminder”
          </AppText>
        </View>
        <AppText color="onSurfaceVariant">
          To keep your health private, reminders never show the medicine name or dose. Open Renoko to see what is due.
        </AppText>
      </Card>

      <SectionTitle>Snooze</SectionTitle>
      <AppText color="onSurfaceVariant">
        When a reminder comes, open it and tap Snooze to be reminded again later. Your dose time stays the same.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
});
