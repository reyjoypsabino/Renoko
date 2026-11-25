import { useRouter } from 'expo-router';
import { Alert, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { sampleAccount } from '@/data/mock';
import { healthAppName } from '@/lib/health-platform';
import { useSession } from '@/lib/session';
import { useAppTheme } from '@/theme/theme-provider';

/** Figma iOS "profile / hub" (22:273). Opened from the profile chip on Today. */
export function ProfileScreen() {
  const router = useRouter();
  const { colors, radius, spacing } = useAppTheme();
  const account = sampleAccount;
  const { signOut } = useSession();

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
            {account.initials}
          </AppText>
        </View>
        <View style={styles.flex}>
          <AppText variant="section">{account.name}</AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            {account.email}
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

      <SectionTitle>Privacy</SectionTitle>
      <Card>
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
        <ListRow icon="globe" title="Language, region, units" subtitle={account.localeLabel} onPress={() => {}} />
        <ListRow icon="moon" title="Appearance" subtitle="System" onPress={() => {}} divider={false} />
      </Card>

      <SectionTitle>Help</SectionTitle>
      <Card>
        <ListRow icon="lifebuoy" title="Help and support" onPress={() => {}} />
        <ListRow icon="info" title="About Renoko" subtitle="Version 1.0.0" onPress={() => {}} divider={false} />
      </Card>

      <Button label="Sign out" variant="outlined" icon="sign-out" block style={{ marginTop: spacing.sm }} onPress={confirmSignOut} />
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  bigAvatar: { width: 56, height: 56, alignItems: 'center', justifyContent: 'center' },
});
