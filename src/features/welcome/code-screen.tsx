import { useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Icon } from '@/components/icon/icon';
import { TextField } from '@/components/text-field';
import {
  completeEmailLink,
  fetchEmulatorEmailLink,
  getPendingEmail,
  isEmailSignInLink,
  isValidEmail,
  RESEND_SECONDS,
  sendEmailLink,
} from '@/services/auth';
import { ensureProfile } from '@/services/db/user-data';
import { usingEmulators } from '@/services/firebase';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

/**
 * "Check your email" (adapted from Figma iOS "welcome / code", 64:227). Renoko emails a sign-in link
 * (Firebase passwordless email link). Opening it on this phone brings the user back here with ?link=...
 * (see src/app/+native-intent.tsx) and sign-in finishes. No password or code to remember (WCAG 3.3.8).
 * Never log the email address or the link.
 */
export function CodeScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ email?: string; link?: string }>();
  const { spacing } = useAppTheme();
  const [email, setEmail] = useState(params.email ?? '');
  const [askEmail, setAskEmail] = useState(false);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [seconds, setSeconds] = useState(params.email ? RESEND_SECONDS : 0);
  const [sent, setSent] = useState<string>();
  const handled = useRef<string | undefined>(undefined);

  // Opened from the link on a phone where the email is not known yet (for example a fresh install).
  useEffect(() => {
    if (params.email) return;
    getPendingEmail()
      .then((saved) => {
        if (saved) setEmail(saved);
        else setAskEmail(true);
      })
      .catch(() => setAskEmail(true));
  }, [params.email]);

  useEffect(() => {
    if (seconds <= 0) return;
    const t = setTimeout(() => setSeconds((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [seconds]);

  const finish = useCallback(
    async (link: string, address: string) => {
      if (!isValidEmail(address)) {
        setAskEmail(true);
        setError('Enter the email address the link was sent to.');
        return;
      }
      setBusy(true);
      setError(undefined);
      try {
        const user = await completeEmailLink(address, link);
        const { onboarded } = await ensureProfile(user.uid);
        // Already set up on another phone: the session moves straight to Today.
        if (!onboarded) router.replace('/welcome/consent');
      } catch (e) {
        const code = (e as { code?: string })?.code ?? '';
        setError(
          code.includes('invalid-action-code') || code.includes('expired')
            ? 'This link has expired or was already used. Ask for a new one.'
            : code.includes('invalid-email')
              ? 'This link was sent to a different email. Check the address and try again.'
              : 'We could not sign you in. Check your connection and try again.',
        );
      } finally {
        setBusy(false);
      }
    },
    [router],
  );

  const badLink = Boolean(params.link) && !isEmailSignInLink(params.link!);

  // Finish as soon as the link arrives and we know the email.
  useEffect(() => {
    const link = params.link;
    if (!link || badLink || handled.current === link || !email || askEmail) return;
    handled.current = link;
    void finish(link, email);
  }, [params.link, badLink, email, askEmail, finish]);

  const resend = async () => {
    try {
      await sendEmailLink(email);
      setSeconds(RESEND_SECONDS);
      setError(undefined);
      setSent('We sent a new link. Use the newest email.');
    } catch {
      setError('We could not send a new link. Try again in a moment.');
    }
  };

  /** Development only: the Auth emulator does not send email, so fetch the link it would have sent. */
  const openEmulatorLink = async () => {
    setError(undefined);
    try {
      const link = await fetchEmulatorEmailLink(email);
      if (!link) {
        setError('No link found in the emulator yet. Send one first.');
        return;
      }
      handled.current = link;
      await finish(link, email);
    } catch {
      setError('Could not reach the Auth emulator. Is `npm run emulators` running?');
    }
  };

  const mm = Math.floor(seconds / 60);
  const ss = String(seconds % 60).padStart(2, '0');

  return (
    <OnboardingScreen back title="Check your email">
      {askEmail ? (
        <>
          <AppText color="onSurfaceVariant">To finish signing in, enter the email address the link was sent to.</AppText>
          <TextField
            label="Email"
            value={email}
            onChangeText={(t) => {
              setEmail(t);
              if (error) setError(undefined);
            }}
            placeholder="name@example.com"
            keyboardType="email-address"
            autoCapitalize="none"
            autoCorrect={false}
            autoComplete="email"
            textContentType="emailAddress"
          />
          <Button
            label="Continue"
            block
            busy={busy}
            onPress={() => {
              if (!params.link) return;
              setAskEmail(false);
              handled.current = params.link;
              void finish(params.link, email);
            }}
          />
        </>
      ) : (
        <AppText color="onSurfaceVariant">
          We sent a sign-in link to{' '}
          <AppText weight="bold" color="onSurface">
            {email || 'your email'}
          </AppText>
          . Open the email on this phone and tap the link. It works for a limited time.
        </AppText>
      )}

      {busy && !askEmail && (
        <AppText color="onSurfaceVariant" accessibilityLiveRegion="polite">
          Signing you in…
        </AppText>
      )}

      {sent && !error && <Banner text={sent} />}

      {(error || badLink) && (
        <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="assertive">
          <Icon name="alert" size={20} color="error" />
          <AppText variant="secondary" weight="semibold" color="error" style={styles.fill}>
            {error ?? 'This link is not a Renoko sign-in link. Ask for a new one.'}
          </AppText>
        </View>
      )}

      {usingEmulators && !askEmail && (
        <>
          <Banner text="Development: the Firebase emulator does not send email. Use the button below to open the link it created." />
          <Button label="Open sign-in link (emulator)" variant="outlined" block busy={busy} onPress={openEmulatorLink} />
        </>
      )}

      {!askEmail && (
        <View style={styles.resendRow}>
          {seconds > 0 ? (
            <AppText variant="secondary" color="onSurfaceVariant" accessibilityLiveRegion="none">
              Send again in {mm}:{ss}
            </AppText>
          ) : (
            <Pressable onPress={resend} accessibilityRole="button" hitSlop={10} style={styles.link} disabled={!email}>
              <AppText variant="secondary" weight="semibold" color="primary">
                Send a new link
              </AppText>
            </Pressable>
          )}
          <Pressable onPress={() => router.replace('/welcome/email')} accessibilityRole="button" hitSlop={10} style={styles.link}>
            <AppText variant="secondary" weight="semibold" color="primary">
              Use a different email
            </AppText>
          </Pressable>
        </View>
      )}
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'flex-start' },
  resendRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' },
  link: { minHeight: 44, justifyContent: 'center' },
});
