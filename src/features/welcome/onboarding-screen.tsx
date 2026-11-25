import type { ReactNode } from 'react';
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/app-text';
import { BackButton } from '@/components/back-button';
import { EmergencyPill } from '@/components/emergency-pill';
import { useAppTheme } from '@/theme/theme-provider';

type OnboardingScreenProps = {
  title?: string;
  /** "Step 1 of 2" style label shown where Back would be. */
  step?: string;
  back?: boolean;
  /** Hide the Emergency pill (only the final "done" screen does this, matching Figma). */
  noEmergency?: boolean;
  center?: boolean;
  children: ReactNode;
};

/** Shared frame for Figma "welcome / *" screens: Back or step on the left, Emergency on the right. */
export function OnboardingScreen({ title, step, back, noEmergency, center, children }: OnboardingScreenProps) {
  const { colors, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();

  return (
    <KeyboardAvoidingView
      style={[styles.fill, { backgroundColor: colors.background }]}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
      <ScrollView
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={{
          flexGrow: 1,
          paddingTop: insets.top + spacing.sm,
          paddingBottom: insets.bottom + spacing.xl,
          paddingHorizontal: 17,
        }}>
        <View style={[styles.header, { minHeight: 48 }]}>
          {back ? (
            <BackButton />
          ) : step ? (
            <AppText variant="secondary" color="onSurfaceVariant">
              {step}
            </AppText>
          ) : (
            <View />
          )}
          {!noEmergency && <EmergencyPill />}
        </View>
        <View style={[styles.fill, { gap: spacing.lg, marginTop: spacing.lg }, center && styles.center]}>
          {title && (
            <AppText variant="title" accessibilityRole="header" align={center ? 'center' : undefined}>
              {title}
            </AppText>
          )}
          {children}
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  center: { justifyContent: 'center', marginTop: 0 },
});
