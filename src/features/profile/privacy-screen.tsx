import { useState } from 'react';
import { Alert, Platform, StyleSheet, Switch, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { Screen, SectionTitle } from '@/components/screen';
import { useAppLock } from '@/lib/app-lock';
import { useSession } from '@/lib/session';
import { deleteMyAccount } from '@/services/account';
import { shareMyData } from '@/services/export-data';
import { useAppTheme } from '@/theme/theme-provider';

import { AiHelpRow } from './ai-help-row';

const kept: { icon: IconName; text: string }[] = [
  { icon: 'pill', text: 'Medicines, dose times and which doses you took' },
  { icon: 'heart', text: 'Readings you add, like blood pressure' },
  { icon: 'calendar', text: 'Check-ups you add' },
  { icon: 'phone', text: 'Emergency contacts and medical info, if you add them' },
  { icon: 'people', text: 'Your first name, birthday and region, if you add them' },
];

/**
 * Privacy and data (CLAUDE.md HIPAA): AI consent, what is stored, scan photos, and account deletion.
 * App lock and a copy of your data are here too.
 */
export function PrivacyScreen() {
  const { colors, spacing } = useAppTheme();
  const { profile } = useSession();
  const [deleteOpen, setDeleteOpen] = useState(false);

  return (
    <Screen title="Privacy and data" back withTabBar={false}>
      <AppText color="onSurfaceVariant">
        Your health information is yours. It is stored in your private account, sent securely, and never sold or used
        for ads.
      </AppText>

      <SectionTitle>AI help</SectionTitle>
      <Card>
        <AiHelpRow on={profile?.aiConsent === true} divider={false} />
      </Card>
      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.sm }}>
        The AI gets your question and a short summary of your medicines and readings. It never gets your name, email,
        contacts or notes.
      </AppText>

      <SectionTitle>What Renoko keeps</SectionTitle>
      <Card style={{ padding: spacing.lg, gap: spacing.md }}>
        {kept.map((k) => (
          <View key={k.text} style={[styles.row, { gap: spacing.md }]}>
            <Icon name={k.icon} size={20} color="primary" />
            <AppText style={styles.flex}>{k.text}</AppText>
          </View>
        ))}
        <AppText variant="secondary" color="onSurfaceVariant">
          Only you can see it. When you sign out, Renoko removes it from this phone.
        </AppText>
      </Card>

      <SectionTitle>Prescription photos</SectionTitle>
      <Card style={[styles.row, { padding: spacing.lg, gap: spacing.md }]}>
        <Icon name="scan" size={20} color="primary" />
        <AppText style={styles.flex}>
          Photos are read on your phone and never uploaded. Renoko deletes its copy as soon as you save the medicine.
        </AppText>
      </Card>

      <SectionTitle>Lock and your copy</SectionTitle>
      <Card>
        <AppLockRow />
        <View style={{ padding: spacing.lg, gap: spacing.md }}>
          <AppText>Get a copy of everything Renoko keeps for you. You choose where it goes.</AppText>
          <Button label="Share a copy of my data" variant="outlined" icon="share" block onPress={shareMyData} />
        </View>
      </Card>

      <SectionTitle>Delete account</SectionTitle>
      <Card style={{ padding: spacing.lg, gap: spacing.md, borderColor: colors.error }}>
        <AppText>
          Permanently delete your account and everything in it: medicines, doses, readings, check-ups and emergency
          info.
        </AppText>
        <Button label="Delete my account" variant="danger" block onPress={() => setDeleteOpen(true)} />
      </Card>

      <DeleteAccountSheet visible={deleteOpen} onClose={() => setDeleteOpen(false)} />
    </Screen>
  );
}

/** Lock Renoko with Face ID, fingerprint or the phone passcode after it has been away for a minute. */
function AppLockRow() {
  const { colors, spacing } = useAppTheme();
  const { enabled, setEnabled } = useAppLock();
  const [busy, setBusy] = useState(false);
  const change = async (on: boolean) => {
    setBusy(true);
    try {
      const ok = await setEnabled(on);
      if (!ok && on) {
        Alert.alert('Could not turn on app lock', 'Set up Face ID, a fingerprint or a screen lock in your phone settings first.');
      }
    } finally {
      setBusy(false);
    }
  };
  return (
    <View style={[styles.row, { padding: spacing.lg, gap: spacing.md, minHeight: 72, borderBottomWidth: 1, borderBottomColor: colors.divider }]}>
      <View style={[styles.flex, { gap: 2 }]}>
        <AppText>App lock</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {enabled ? 'On. Renoko asks for Face ID, fingerprint or your passcode after a minute away.' : 'Off. Anyone who opens your phone can open Renoko.'}
        </AppText>
      </View>
      <Switch
        value={enabled}
        disabled={busy}
        onValueChange={change}
        accessibilityLabel="App lock"
        trackColor={{ false: colors.outline, true: colors.primary }}
        thumbColor={Platform.OS === 'android' ? colors.surface : undefined}
        ios_backgroundColor={colors.outline}
      />
    </View>
  );
}

/** Explains what goes, then a system confirm, then the server deletes and the phone signs out. */
function DeleteAccountSheet({ visible, onClose }: { visible: boolean; onClose: () => void }) {
  const { spacing } = useAppTheme();
  const { signOut } = useSession();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  const run = async () => {
    setBusy(true);
    setError(undefined);
    const result = await deleteMyAccount();
    if (result === 'deleted') {
      // The account is gone on the server; this clears the phone's offline copy and returns to Welcome.
      await signOut();
      return;
    }
    setBusy(false);
    setError(
      result === 'offline'
        ? 'You need an internet connection to delete your account. Nothing was deleted.'
        : 'Could not delete your account. Nothing was deleted. Try again later.',
    );
  };

  // System alert for a destructive confirmation (HIG / Material dialog).
  const confirm = () =>
    Alert.alert('Delete your account?', 'This cannot be undone.', [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete', style: 'destructive', onPress: run },
    ]);

  return (
    <BottomSheet visible={visible} title="Delete your account?" onClose={busy ? () => {} : onClose}>
      <View style={{ gap: spacing.sm }}>
        {[
          'Your medicines, doses, readings and check-ups are deleted.',
          'Your emergency contacts and medical info are deleted.',
          'Your reminders stop and you are signed out.',
          'This cannot be undone.',
        ].map((line) => (
          <View key={line} style={[styles.row, { gap: spacing.sm }]}>
            <Icon name="alert" size={18} color="error" />
            <AppText style={styles.flex}>{line}</AppText>
          </View>
        ))}
      </View>
      <AppText variant="secondary" color="onSurfaceVariant">
        Emergency help keeps working on this phone without an account.
      </AppText>
      {error && (
        <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
          <Icon name="alert" size={16} color="error" />
          <AppText variant="secondary" color="error" style={styles.flex}>
            {error}
          </AppText>
        </View>
      )}
      <Button label="Delete my account" variant="danger" block busy={busy} onPress={confirm} />
      <Button label="Keep my account" variant="text" disabled={busy} onPress={onClose} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
});
