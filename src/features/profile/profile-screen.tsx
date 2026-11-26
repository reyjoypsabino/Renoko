import { useState } from 'react';
import { useRouter } from 'expo-router';
import { Alert, Platform, StyleSheet, Switch, View } from 'react-native';

import { AppearancePicker, appearanceLabel } from '@/components/appearance-picker';
import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { nextDose } from '@/features/today/dose-logic';
import { useDoses } from '@/features/today/dose-store';
import { displayName } from '@/lib/display-name';
import { regionName } from '@/lib/emergency';
import { healthAppName } from '@/lib/health-platform';
import { sendTestReminder } from '@/lib/reminders';
import { useSession } from '@/lib/session';
import { seedSampleData } from '@/services/db/dev-seed';
import { setAiConsent } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

/** Figma iOS "profile / hub" (22:273). Opened from the profile chip on Today. */
export function ProfileScreen() {
  const router = useRouter();
  const { colors, radius, spacing, appearance } = useAppTheme();
  const [appearanceOpen, setAppearanceOpen] = useState(false);
  const { signOut, user, profile } = useSession();
  const name = profile?.firstName ?? 'Your profile';
  // Same letter as the profile chip on Today and Your week.
  const initials = displayName(profile?.firstName, user?.email).initial;
  // Intl.DisplayNames is not available in Hermes on Android, so use the app's own region table.
  const regionLabel = profile?.region ? regionName(profile.region) : 'Not set';

  // System alert for a destructive confirmation (HIG / Material dialog).
  const confirmSignOut = () =>
    Alert.alert('Sign out?', 'Your reminders stop on this phone until you sign in again. Emergency still works.', [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Sign out', style: 'destructive', onPress: () => signOut() },
    ]);

  return (
    <Screen title="Profile" back withTabBar={false}>
      <Card style={[styles.row, { padding: spacing.lg, gap: spacing.md }]}>
        <View style={[styles.bigAvatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
          <AppText variant="section" weight="bold" color="onPrimaryContainer">
            {initials}
          </AppText>
        </View>
        <View style={styles.flex}>
          <AppText variant="section">{name}</AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            {user?.email ?? 'Signed in with Google'}
          </AppText>
        </View>
        <Button label="Edit" variant="outlined" accessibilityHint="Edit your name and email" />
      </Card>

      <View
        style={{
          marginTop: spacing.sm,
          backgroundColor: colors.primaryContainer,
          borderRadius: radius.lg,
          padding: spacing.lg,
          gap: spacing.md,
        }}>
        <AppText variant="section" color="onPrimaryContainer">
          You are on the Free plan
        </AppText>
        <AppText color="onPrimaryContainer">
          2 reminders. Plus adds unlimited reminders, prescription scanning, and AI chat.
        </AppText>
        <Button label="See Renoko Plus" block onPress={() => router.push('/profile/plus')} />
        <AppText variant="secondary" color="onPrimaryContainer">
          Emergency help is always free.
        </AppText>
      </View>

      <SectionTitle>Care</SectionTitle>
      <Card>
        <ListRow icon="people" title="People" subtitle="Just you" onPress={() => {}} />
        <ListRow
          icon="phone"
          title="Emergency"
          subtitle="Contacts, medical info, number"
          onPress={() => router.push('/profile/emergency')}
        />
        <ListRow
          icon="watch"
          title="Connected devices"
          subtitle={`${healthAppName}, blood pressure cuff`}
          onPress={() => router.push('/vitals/devices')}
          divider={false}
        />
      </Card>

      <SectionTitle>Alerts</SectionTitle>
      <Card>
        <ListRow icon="bell" title="Notifications" subtitle="Reminders, lock screen, snooze" onPress={() => {}} divider={false} />
      </Card>
      {__DEV__ && <TestReminder />}
      {__DEV__ && <SampleData />}

      <SectionTitle>Privacy</SectionTitle>
      <Card>
        <AiHelpRow on={profile?.aiConsent === true} />
        <ListRow
          icon="lock"
          title="Privacy and data"
          subtitle="AI, photos, Face ID, delete account"
          onPress={() => {}}
          divider={false}
        />
      </Card>

      <SectionTitle>App</SectionTitle>
      <Card>
        <ListRow icon="globe" title="Language, region, units" subtitle={`English · ${regionLabel}`} onPress={() => {}} />
        <ListRow
          icon="moon"
          title="Appearance"
          subtitle={appearanceLabel(appearance)}
          onPress={() => setAppearanceOpen(true)}
          divider={false}
        />
      </Card>

      <SectionTitle>Help</SectionTitle>
      <Card>
        <ListRow icon="lifebuoy" title="Help and support" onPress={() => {}} />
        <ListRow icon="info" title="About Renoko" subtitle="Version 1.0.0" onPress={() => {}} divider={false} />
      </Card>

      <Button label="Sign out" variant="outlined" icon="sign-out" block style={{ marginTop: spacing.sm }} onPress={confirmSignOut} />

      <AppearancePicker visible={appearanceOpen} onClose={() => setAppearanceOpen(false)} />
    </Screen>
  );
}

/** Development builds only (never in the store app): check notifications without waiting for a dose time. */
function TestReminder() {
  const { spacing } = useAppTheme();
  const doses = useDoses();
  const target = nextDose(doses) ?? doses[0];
  const [status, setStatus] = useState<string>();

  const send = async () => {
    if (!target) return;
    const ok = await sendTestReminder(target.id, 60);
    setStatus(
      ok
        ? 'Test reminder set for 1 minute from now. You can close the app.'
        : 'Notifications are off for Renoko. Turn them on in your phone settings.',
    );
  };

  return (
    <View style={{ gap: spacing.sm, marginTop: spacing.md }}>
      <Button label="Send a test reminder in 1 minute" variant="outlined" icon="bell" block onPress={send} />
      {status && (
        <AppText variant="secondary" color="onSurfaceVariant" accessibilityLiveRegion="polite">
          {status}
        </AppText>
      )}
    </View>
  );
}

/** Development builds only: fill the emulator account with synthetic medicines, doses, readings and a check-up. */
function SampleData() {
  const { spacing } = useAppTheme();
  const { user } = useSession();
  const [status, setStatus] = useState<string>();
  const [busy, setBusy] = useState(false);

  const load = async () => {
    if (!user) return;
    setBusy(true);
    try {
      await seedSampleData(user.uid);
      setStatus('Sample data added. Check Today, Meds and Vitals.');
    } catch {
      setStatus('Could not add sample data. Is the Firebase emulator running?');
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={{ gap: spacing.sm, marginTop: spacing.md }}>
      <Button label="Load sample data (emulator)" variant="outlined" icon="plus" block busy={busy} onPress={load} />
      {status && (
        <AppText variant="secondary" color="onSurfaceVariant" accessibilityLiveRegion="polite">
          {status}
        </AppText>
      )}
    </View>
  );
}

/**
 * AI help on or off (users/{uid}.aiConsent). The assistant's Cloud Function checks it before every
 * question. Turning it off takes effect at once; nothing else in the app changes.
 */
function AiHelpRow({ on }: { on: boolean }) {
  const { colors, spacing } = useAppTheme();
  const [saving, setSaving] = useState(false);
  const change = (next: boolean) => {
    setSaving(true);
    setAiConsent(next)
      .catch(() => Alert.alert('Could not save', 'Check your internet connection and try again.'))
      .finally(() => setSaving(false));
  };
  return (
    <View
      style={[
        styles.row,
        { padding: spacing.lg, gap: spacing.md, minHeight: 72, borderBottomWidth: 1, borderBottomColor: colors.divider },
      ]}>
      <View style={[styles.flex, { gap: 2 }]}>
        <AppText>AI help</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {on
            ? 'On. Your questions and a summary of your records go to an AI service to answer you.'
            : 'Off. The assistant cannot answer until you turn this on.'}
        </AppText>
      </View>
      <Switch
        value={on}
        disabled={saving}
        onValueChange={change}
        accessibilityLabel="AI help"
        accessibilityHint="Lets the assistant use your questions and records to answer you"
        trackColor={{ false: colors.outline, true: colors.primary }}
        thumbColor={Platform.OS === 'android' ? colors.surface : undefined}
        ios_backgroundColor={colors.outline}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  bigAvatar: { width: 56, height: 56, alignItems: 'center', justifyContent: 'center' },
});
