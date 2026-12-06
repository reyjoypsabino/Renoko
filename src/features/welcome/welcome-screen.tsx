import { Image } from 'expo-image';
import { Redirect, useRouter } from 'expo-router';
import { useState } from 'react';
import { Linking, Platform, Pressable, StyleSheet, View } from 'react-native';
import Animated, { FadeInDown, ReduceMotion, ZoomIn } from 'react-native-reanimated';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { BrandHeart } from '@/components/brand-heart';
import { Button } from '@/components/button';
import { Icon, type IconName } from '@/components/icon/icon';
import { useSession } from '@/lib/session';
import { isTestBuild, TEST_BUILD_NOTICE } from '@/lib/test-build';
import {
  GoogleSignInError,
  signInWithApple,
  signInWithGoogle,
  type AuthUser,
  type GoogleFailure,
} from '@/services/auth';
import { ensureProfile } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

const points: { icon: IconName; text: string }[] = [
  { icon: 'bell', text: 'Reminders for medicines and check-ups' },
  { icon: 'scan', text: 'Scan a prescription and check it' },
  { icon: 'chat', text: 'Ask health questions, with safe guidance' },
];

/** What to tell the user for each Google failure: what happened and what to do. */
const googleMessage: Record<GoogleFailure, string> = {
  'not-configured': 'Google sign-in is not set up in this build yet. Use email for now.',
  setup: 'Google sign-in is not set up correctly for this app yet. Use email for now.',
  'play-services': 'Google sign-in needs Google Play services. Update it from the Play Store, or use email.',
  'in-progress': 'Google sign-in is already open. Finish it there, or try again.',
  network: 'We could not reach Google. Check your internet connection and try again.',
  other: 'We could not sign you in with Google. Try again, or use email.',
};

/** Published pages (set per build in EAS). A link is hidden until its address is set. */
const legalLinks = [
  { label: 'Terms', url: process.env.EXPO_PUBLIC_TERMS_URL },
  { label: 'Privacy Policy', url: process.env.EXPO_PUBLIC_PRIVACY_URL },
];

const enter = (i: number) => FadeInDown.delay(120 + i * 70).duration(400).reduceMotion(ReduceMotion.System);

/** Figma iOS "welcome / welcome" (64:129) with "sign-in options" (64:163). */
export function WelcomeScreen() {
  const router = useRouter();
  const { colors, radius, spacing } = useAppTheme();
  const { user } = useSession();
  const [notice, setNotice] = useState<string>();
  const [googleBusy, setGoogleBusy] = useState(false);

  const afterSignIn = async (signedIn: AuthUser) => {
    const { onboarded } = await ensureProfile(signedIn.uid);
    if (!onboarded) router.replace('/welcome/consent');
  };

  const run = async (signIn: () => Promise<AuthUser | null>) => {
    setNotice(undefined);
    setGoogleBusy(true);
    try {
      const signedIn = await signIn();
      if (signedIn) await afterSignIn(signedIn); // null: the user closed the Google sheet.
    } catch (e) {
      setNotice(googleMessage[e instanceof GoogleSignInError ? e.reason : 'other']);
    } finally {
      setGoogleBusy(false);
    }
  };

  const google = () => void run(signInWithGoogle);
  const apple = () => void run(signInWithApple);

  // Signed in but the welcome steps are not finished (for example the app was closed): carry on with them.
  if (user) return <Redirect href="/welcome/consent" />;

  return (
    <OnboardingScreen>
      <Animated.View entering={ZoomIn.duration(450).reduceMotion(ReduceMotion.System)} style={styles.hero}>
        <View style={[styles.glow, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]} />
        <Image
          source={require('@/assets/images/mascot/ai-companion.png')}
          style={styles.mascot}
          contentFit="contain"
          accessible={false}
        />
      </Animated.View>

      <Animated.View entering={enter(0)} style={[styles.brand, { gap: spacing.sm }]} accessible accessibilityLabel="Renoko">
        <BrandHeart size={30} />
        <AppText weight="bold" style={styles.wordmark}>
          Renoko
        </AppText>
      </Animated.View>
      <Animated.View entering={enter(1)}>
        <AppText variant="title" align="center" accessibilityRole="header">
          Your health, in one calm place
        </AppText>
      </Animated.View>

      <View style={{ gap: spacing.xs }}>
        {points.map((p, i) => (
          <Animated.View key={p.icon} entering={enter(2 + i)} style={[styles.point, { gap: spacing.md }]}>
            <View style={[styles.pointIcon, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
              <Icon name={p.icon} size={20} color="onPrimaryContainer" />
            </View>
            <AppText style={styles.fill}>{p.text}</AppText>
          </Animated.View>
        ))}
      </View>

      <Animated.View entering={enter(5)} style={{ gap: spacing.md }}>
        {isTestBuild && <Banner kind="warning" text={TEST_BUILD_NOTICE} />}
        {Platform.OS === 'ios' && (
          // Apple's own style for Sign in with Apple: black button with white text.
          <Pressable
            onPress={apple}
            accessibilityRole="button"
            style={({ pressed }) => [
              styles.provider,
              { backgroundColor: colors.onSurface, borderRadius: radius.full, opacity: pressed ? 0.85 : 1 },
            ]}>
            <AppText variant="button" style={{ color: colors.surface }}>
              Continue with Apple
            </AppText>
          </Pressable>
        )}
        <Button label="Continue with Google" variant="outlined" block busy={googleBusy} onPress={google} />
        <View style={[styles.or, { gap: spacing.md }]} accessible={false} importantForAccessibility="no-hide-descendants">
          <View style={[styles.line, { backgroundColor: colors.divider }]} />
          <AppText variant="secondary" color="onSurfaceVariant">
            or
          </AppText>
          <View style={[styles.line, { backgroundColor: colors.divider }]} />
        </View>
        <Button label="Continue with email" icon="mail" block onPress={() => router.push('/welcome/email')} />
        {notice && <Banner kind="info" text={notice} />}
      </Animated.View>

      <View style={[styles.legal, { gap: spacing.xl }]}>
        {legalLinks.map((l) =>
          l.url ? (
            <Pressable
              key={l.label}
              accessibilityRole="link"
              accessibilityLabel={l.label}
              hitSlop={10}
              style={styles.link}
              onPress={() => void Linking.openURL(l.url!)}>
              <AppText variant="secondary" weight="semibold" color="primary">
                {l.label}
              </AppText>
            </Pressable>
          ) : null,
        )}
      </View>
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  hero: { height: 150, alignItems: 'center', justifyContent: 'center' },
  glow: { position: 'absolute', width: 150, height: 150 },
  mascot: { width: 120, height: 140 },
  brand: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center' },
  wordmark: { fontSize: 28, lineHeight: 34 },
  point: { flexDirection: 'row', alignItems: 'center', minHeight: 44 },
  pointIcon: { width: 32, height: 32, alignItems: 'center', justifyContent: 'center' },
  provider: { minHeight: 48, alignItems: 'center', justifyContent: 'center' },
  or: { flexDirection: 'row', alignItems: 'center' },
  line: { flex: 1, height: 1 },
  legal: { flexDirection: 'row', justifyContent: 'center' },
  link: { minHeight: 44, justifyContent: 'center' },
});
