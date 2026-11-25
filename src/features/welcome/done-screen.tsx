import { Image } from 'expo-image';
import { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, {
  FadeInDown,
  ReduceMotion,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withDelay,
  withRepeat,
  withSequence,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { useSession } from '@/lib/session';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

/** Figma iOS "welcome / done" (64:336). A small celebration: the mascot pops in and waves. */
export function DoneScreen() {
  const { colors, radius, spacing } = useAppTheme();
  const { completeOnboarding } = useSession();
  const reduceMotion = useReducedMotion();
  const [busy, setBusy] = useState(false);
  const pop = useSharedValue(reduceMotion ? 1 : 0);
  const sway = useSharedValue(0);

  useEffect(() => {
    if (reduceMotion) return;
    pop.value = withSpring(1, { damping: 8, stiffness: 120 });
    sway.value = withDelay(
      500,
      withSequence(
        withRepeat(withSequence(withTiming(-6, { duration: 160 }), withTiming(6, { duration: 160 })), 3),
        withTiming(0, { duration: 160 }),
      ),
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [reduceMotion]);

  const heroStyle = useAnimatedStyle(() => ({
    opacity: pop.value,
    transform: [{ scale: 0.6 + 0.4 * pop.value }, { rotate: `${sway.value}deg` }],
  }));

  const enter = (i: number) => FadeInDown.delay(250 + i * 90).duration(400).reduceMotion(ReduceMotion.System);

  // Switching the session flag moves the app from the welcome flow to Today (protected routes in src/app/_layout.tsx).
  const finish = async () => {
    setBusy(true);
    await completeOnboarding();
  };

  return (
    <OnboardingScreen noEmergency center>
      <Animated.View style={[styles.hero, heroStyle]}>
        <View style={[styles.glow, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]} />
        <Image
          source={require('@/assets/images/mascot/ai-companion.png')}
          style={styles.mascot}
          contentFit="contain"
          accessible={false}
        />
      </Animated.View>
      <Animated.View entering={enter(0)}>
        <AppText variant="title" align="center" accessibilityRole="header">
          You are all set
        </AppText>
      </Animated.View>
      <Animated.View entering={enter(1)}>
        <AppText color="onSurfaceVariant" align="center">
          Next, add your first medicine or check-up. Renoko will remind you.
        </AppText>
      </Animated.View>
      <Animated.View entering={enter(2)} style={{ marginTop: spacing.sm }}>
        <Button label="Go to Today" block busy={busy} onPress={finish} />
      </Animated.View>
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  hero: { height: 200, alignItems: 'center', justifyContent: 'center' },
  glow: { position: 'absolute', width: 190, height: 190 },
  mascot: { width: 171, height: 200 },
});
