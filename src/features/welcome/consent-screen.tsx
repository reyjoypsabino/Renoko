import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Platform, StyleSheet, Switch, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { CheckboxRow } from '@/components/checkbox-row';
import { Icon } from '@/components/icon/icon';
import { getEmergencyNumber } from '@/lib/emergency';
import { updateProfile } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

/**
 * Figma iOS "welcome / consent" (64:278). Terms and health-data storage are required; AI is optional
 * and off by default (CLAUDE.md HIPAA: explicit consent, minimum necessary).
 * PLANNED: record consent with a timestamp server-side when the account is created.
 */
export function ConsentScreen() {
  const router = useRouter();
  const { colors, spacing } = useAppTheme();
  const [terms, setTerms] = useState(false);
  const [storage, setStorage] = useState(false);
  const [ai, setAi] = useState(false);
  const [tried, setTried] = useState(false);
  const missing = !terms || !storage;

  const next = async () => {
    setTried(true);
    if (missing) return;
    // Saved to the user's profile; the AI backend (planned) checks it before any chat call.
    updateProfile({ aiConsent: ai, dataConsentAt: new Date() });
    router.push('/welcome/details');
  };

  return (
    <OnboardingScreen step="Step 1 of 2" title="Before you start">
      <Banner
        icon="shield"
        text={`Renoko gives general health guidance. It does not diagnose, and it does not replace a doctor. In an emergency, call ${getEmergencyNumber()}.`}
      />

      <View style={{ gap: spacing.sm }}>
        <CheckboxRow checked={terms} onChange={setTerms} label="I am 18 or older, and I agree to the Terms and Privacy Policy." />
        <CheckboxRow
          checked={storage}
          onChange={setStorage}
          label="I agree that Renoko saves my health information (medicines, check-ups, scans) in my account."
        />
      </View>

      <Card style={[styles.row, { padding: spacing.lg - 2, gap: spacing.md }]}>
        <View style={[styles.fill, { gap: 2 }]}>
          <AppText nativeID="ai-title">Let AI features help me</AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            Prescription photos and your questions are sent securely to an AI service to answer you. You can turn this
            off in Settings. Optional.
          </AppText>
        </View>
        <Switch
          value={ai}
          onValueChange={setAi}
          accessibilityLabel="Let AI features help me"
          accessibilityHint="Optional"
          trackColor={{ false: colors.outline, true: colors.primary }}
          thumbColor={Platform.OS === 'android' ? colors.surface : undefined}
          ios_backgroundColor={colors.outline}
        />
      </Card>

      {tried && missing && (
        <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="assertive">
          <Icon name="alert" size={20} color="error" />
          <AppText variant="secondary" weight="semibold" color="error" style={styles.fill}>
            Tick both boxes to continue. The AI switch is optional.
          </AppText>
        </View>
      )}

      <Button label="Continue" block onPress={next} />
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'center' },
});
