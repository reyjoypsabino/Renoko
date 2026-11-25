import { useRouter } from 'expo-router';
import { useState } from 'react';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { TextField } from '@/components/text-field';
import { AuthNotConnectedError, isValidEmail, sendEmailCode } from '@/services/auth';

import { OnboardingScreen } from './onboarding-screen';

/** Figma iOS "welcome / email" (64:179) and "welcome / email-error" (64:201). No password (WCAG 3.3.8). */
export function EmailScreen() {
  const router = useRouter();
  const [email, setEmail] = useState('');
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [notConnected, setNotConnected] = useState(false);

  const submit = async () => {
    if (!isValidEmail(email)) {
      setError('Enter an email like name@example.com.');
      return;
    }
    setError(undefined);
    setBusy(true);
    try {
      await sendEmailCode(email.trim());
      router.push({ pathname: '/welcome/code', params: { email: email.trim() } });
    } catch (e) {
      // Never put the email address in logs or error reports (PII).
      if (e instanceof AuthNotConnectedError) setNotConnected(true);
      else setError('We could not send the code. Check your connection and try again.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <OnboardingScreen back title="What is your email?">
      <AppText color="onSurfaceVariant">We will send you a 6-digit code. There is no password to remember.</AppText>
      <TextField
        label="Email"
        value={email}
        onChangeText={(t) => {
          setEmail(t);
          if (error) setError(undefined);
        }}
        placeholder="name@example.com"
        error={error}
        keyboardType="email-address"
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="email"
        textContentType="emailAddress"
        returnKeyType="send"
        onSubmitEditing={submit}
        autoFocus
      />
      {notConnected && <Banner kind="info" text="Sign-in is not connected yet. Please try again later." />}
      <Button label="Send code" block busy={busy} onPress={submit} />
      <AppText variant="secondary" color="onSurfaceVariant">
        By continuing you are asked to agree to our Terms and Privacy Policy on the next steps.
      </AppText>
    </OnboardingScreen>
  );
}
