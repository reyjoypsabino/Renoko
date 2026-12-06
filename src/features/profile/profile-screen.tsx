import Constants from 'expo-constants';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Alert, StyleSheet, View } from 'react-native';

import { AppearancePicker, appearanceLabel } from '@/components/appearance-picker';
import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { displayName } from '@/lib/display-name';
import { regionName } from '@/lib/emergency';
import { useSession } from '@/lib/session';
import { useAppTheme } from '@/theme/theme-provider';

import { AiHelpRow } from './ai-help-row';
import { profileSummary } from './profile-logic';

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
            {profileSummary(profile, user?.email ?? undefined, new Date())}
          </AppText>
        </View>
        <Button
          label="Edit"
          variant="outlined"
          onPress={() => router.push('/profile/edit')}
          accessibilityHint="Edit your name, birthday and region"
        />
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
        <ListRow icon="people" title="People" subtitle="Just you" onPress={() => router.push('/profile/people')} />
        <ListRow
          icon="phone"
          title="Emergency"
          subtitle="Contacts, medical info, number"
          onPress={() => router.push('/profile/emergency')}
        />
        <ListRow
          icon="watch"
          title="Connected devices"
          subtitle="Not yet available"
          onPress={() => router.push('/vitals/devices')}
          divider={false}
        />
      </Card>

      <SectionTitle>Alerts</SectionTitle>
      <Card>
        <ListRow
          icon="bell"
          title="Notifications"
          subtitle="Reminders, lock screen, snooze"
          onPress={() => router.push('/profile/notifications')}
          divider={false}
        />
      </Card>

      <SectionTitle>Privacy</SectionTitle>
      <Card>
        <AiHelpRow on={profile?.aiConsent === true} />
        <ListRow
          icon="lock"
          title="Privacy and data"
          subtitle="AI, photos, your data, delete account"
          onPress={() => router.push('/profile/privacy')}
          divider={false}
        />
      </Card>

      <SectionTitle>App</SectionTitle>
      <Card>
        <ListRow
          icon="globe"
          title="Region and details"
          subtitle={`English · ${regionLabel}`}
          onPress={() => router.push('/profile/edit')}
        />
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
        <ListRow icon="lifebuoy" title="Help and support" onPress={() => router.push('/profile/support')} />
        <ListRow
          icon="info"
          title="About Renoko"
          subtitle={`Version ${Constants.expoConfig?.version ?? '1.0.0'}`}
          onPress={() => router.push('/profile/about')}
          divider={false}
        />
      </Card>

      <Button label="Sign out" variant="outlined" icon="sign-out" block style={{ marginTop: spacing.sm }} onPress={confirmSignOut} />

      <AppearancePicker visible={appearanceOpen} onClose={() => setAppearanceOpen(false)} />
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  bigAvatar: { width: 56, height: 56, alignItems: 'center', justifyContent: 'center' },
});
