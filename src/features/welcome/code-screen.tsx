import { useLocalSearchParams, useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Pressable, StyleSheet, TextInput, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withSequence,
  withTiming,
} from 'react-native-reanimated';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Icon } from '@/components/icon/icon';
import { authPreviewMode, CODE_LENGTH, CODE_TRIES, RESEND_SECONDS, sendEmailCode, verifyEmailCode } from '@/services/auth';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

/** Figma iOS "welcome / code" (64:227) and "welcome / code-wrong" (64:251). */
export function CodeScreen() {
  const router = useRouter();
  const { email = '' } = useLocalSearchParams<{ email: string }>();
  const { colors, radius, spacing, typography } = useAppTheme();
  const reduceMotion = useReducedMotion();
  const [code, setCode] = useState('');
  const [triesLeft, setTriesLeft] = useState(CODE_TRIES);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [seconds, setSeconds] = useState(RESEND_SECONDS);
  const shake = useSharedValue(0);

  useEffect(() => {
    if (seconds <= 0) return;
    const t = setTimeout(() => setSeconds((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [seconds]);

  const shakeStyle = useAnimatedStyle(() => ({ transform: [{ translateX: shake.value }] }));

  const verify = async () => {
    if (code.length !== CODE_LENGTH) {
      setError(`Enter all ${CODE_LENGTH} digits.`);
      return;
    }
    if (triesLeft <= 0) return;
    setBusy(true);
    try {
      const ok = await verifyEmailCode(email, code);
      if (ok) {
        router.replace('/welcome/consent');
        return;
      }
      const left = triesLeft - 1;
      setTriesLeft(left);
      setCode('');
      setError(
        left > 0
          ? `That code is not right. You have ${left} ${left === 1 ? 'try' : 'tries'} left.`
          : 'That code is not right. Ask for a new code.',
      );
      if (!reduceMotion) {
        // .set() instead of .value = … keeps React Compiler happy (Reanimated 4).
        shake.set(
          withSequence(
            withTiming(-8, { duration: 50 }),
            withTiming(8, { duration: 50 }),
            withTiming(-5, { duration: 50 }),
            withTiming(0, { duration: 50 }),
          ),
        );
      }
    } catch {
      setError('We could not check the code. Check your connection and try again.');
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    try {
      await sendEmailCode(email);
      setSeconds(RESEND_SECONDS);
      setTriesLeft(CODE_TRIES);
      setError(undefined);
      setCode('');
    } catch {
      setError('We could not send a new code. Try again in a moment.');
    }
  };

  const mm = Math.floor(seconds / 60);
  const ss = String(seconds % 60).padStart(2, '0');

  return (
    <OnboardingScreen back title="Check your email">
      <AppText color="onSurfaceVariant">
        We sent a 6-digit code to{' '}
        <AppText weight="bold" color="onSurface">
          {email}
        </AppText>
        . It works for 10 minutes.
      </AppText>

      {authPreviewMode && (
        <Banner text="Preview: sign-in is not connected, so no email was sent. Any 6 digits work. 000000 acts as a wrong code." />
      )}

      <View style={{ gap: spacing.xs }}>
        <AppText variant="secondary">6-digit code</AppText>
        <Animated.View style={shakeStyle}>
          <TextInput
            value={code}
            onChangeText={(t) => {
              setCode(t.replace(/\D/g, '').slice(0, CODE_LENGTH));
              if (error && triesLeft > 0) setError(undefined);
            }}
            accessibilityLabel="6-digit code"
            keyboardType="number-pad"
            textContentType="oneTimeCode"
            autoComplete="one-time-code"
            maxLength={CODE_LENGTH}
            placeholder="• • • • • •"
            placeholderTextColor={colors.onSurfaceVariant}
            editable={triesLeft > 0}
            autoFocus
            onSubmitEditing={verify}
            style={[
              styles.code,
              {
                fontSize: typography.title.fontSize,
                color: colors.onSurface,
                backgroundColor: colors.surface,
                borderColor: error ? colors.error : colors.outline,
                borderWidth: error ? 2 : 1,
                borderRadius: radius.md,
              },
            ]}
          />
        </Animated.View>
        {error && (
          <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="assertive">
            <Icon name="alert" size={20} color="error" />
            <AppText variant="secondary" weight="semibold" color="error" style={styles.fill}>
              {error}
            </AppText>
          </View>
        )}
      </View>

      <Button label="Verify" block busy={busy} disabled={triesLeft <= 0} onPress={verify} />

      <View style={styles.resendRow}>
        {seconds > 0 ? (
          <AppText variant="secondary" color="onSurfaceVariant" accessibilityLiveRegion="none">
            Resend code in {mm}:{ss}
          </AppText>
        ) : (
          <Pressable onPress={resend} accessibilityRole="button" hitSlop={10} style={styles.link}>
            <AppText variant="secondary" weight="semibold" color="primary">
              Send a new code
            </AppText>
          </Pressable>
        )}
        <Pressable onPress={() => router.back()} accessibilityRole="button" hitSlop={10} style={styles.link}>
          <AppText variant="secondary" weight="semibold" color="primary">
            Use a different email
          </AppText>
        </Pressable>
      </View>
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'flex-start' },
  code: { height: 64, textAlign: 'center', letterSpacing: 12, paddingHorizontal: 14 },
  resendRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' },
  link: { minHeight: 44, justifyContent: 'center' },
});
