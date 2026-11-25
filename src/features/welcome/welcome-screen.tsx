import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Platform, Pressable, StyleSheet, View } from 'react-native';
import Animated, { FadeInDown, ReduceMotion, ZoomIn } from 'react-native-reanimated';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { BrandHeart } from '@/components/brand-heart';
import { Button } from '@/components/button';
import { Icon, type IconName } from '@/components/icon/icon';
import { authPreviewMode } from '@/services/auth';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

const points: { icon: IconName; text: string }[] = [
  { icon: 'bell', text: 'Reminders for medicines and check-ups' },
  { icon: 'scan', text: 'Scan a prescription and check it' },
  { icon: 'chat', text: 'Ask health questions, with safe guidance' },
];

const enter = (i: number) => FadeInDown.delay(120 + i * 70).duration(400).reduceMotion(ReduceMotion.System);

/** Figma iOS "welcome / welcome" (64:129) with "sign-in options" (64:163). */
export function WelcomeScreen() {
  const router = useRouter();
  const { colors, radius, spacing } = useAppTheme();
  const [notice, setNotice] = useState<string>();

  // PLANNED: Sign in with Apple (iOS) and Google via Firebase Auth. Not connected yet.
  const notConnected = (provider: string) =>
    setNotice(`${provider} sign-in is not connected yet.${authPreviewMode ? ' Use email to try the flow.' : ''}`);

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
        {Platform.OS === 'ios' && (
          // Apple's own style for Sign in with Apple: black button with white text.
          <Pressable
            onPress={() => notConnected('Apple')}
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
        <Button label="Continue with Google" variant="outlined" block onPress={() => notConnected('Google')} />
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
        {/* PLANNED: link to the published Terms and Privacy Policy once legal review is done. */}
        <Pressable accessibilityRole="link" hitSlop={10} style={styles.link}>
          <AppText variant="secondary" weight="semibold" color="primary">
            Terms
          </AppText>
        </Pressable>
        <Pressable accessibilityRole="link" hitSlop={10} style={styles.link}>
          <AppText variant="secondary" weight="semibold" color="primary">
            Privacy Policy
          </AppText>
        </Pressable>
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
