import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { TextField } from '@/components/text-field';
import { getEmergencyNumber, getRegion, pickableRegions, regionName } from '@/lib/emergency';
import { saveFirstName, saveRegion } from '@/lib/preferences';
import { useAppTheme } from '@/theme/theme-provider';

import { OnboardingScreen } from './onboarding-screen';

/** Figma iOS "welcome / name" (64:308): optional first name and the region for the emergency number. */
export function DetailsScreen() {
  const router = useRouter();
  const { colors, radius, spacing } = useAppTheme();
  const [name, setName] = useState('');
  const [region, setRegion] = useState(getRegion());
  const [picking, setPicking] = useState(false);

  const pick = async (r: string) => {
    setRegion(r);
    setPicking(false);
    await saveRegion(r);
  };

  const next = async () => {
    await saveFirstName(name);
    // Save the region on the device even if the user kept the detected one, so it works offline.
    if (region) await saveRegion(region);
    router.push('/welcome/done');
  };

  return (
    <OnboardingScreen step="Step 2 of 2" title="A few quick details">
      <TextField
        label="What should we call you? (optional)"
        value={name}
        onChangeText={setName}
        placeholder="First name"
        autoComplete="given-name"
        textContentType="givenName"
        autoCapitalize="words"
        returnKeyType="done"
      />

      <Pressable
        onPress={() => setPicking(true)}
        accessibilityRole="button"
        accessibilityLabel={`Region: ${regionName(region)}. Emergency number ${getEmergencyNumber(region)}`}
        accessibilityHint="Change your region">
        <Card style={[styles.row, { padding: spacing.lg - 2, gap: spacing.md }]}>
          <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
            <Icon name="map-pin" size={20} color="onPrimaryContainer" />
          </View>
          <View style={styles.fill}>
            <AppText>{regionName(region)}</AppText>
            <AppText variant="secondary" color="onSurfaceVariant">
              Emergency number {getEmergencyNumber(region)}
            </AppText>
          </View>
          <Icon name="chevron-right" size={20} color="onSurface" />
        </Card>
      </Pressable>

      <AppText variant="secondary" color="onSurfaceVariant">
        We use your region to show the right emergency number. It is saved on this device, so it works without a
        signal. Check that it is correct.
      </AppText>

      <Button label="Continue" block onPress={next} />

      <BottomSheet visible={picking} title="Your region" onClose={() => setPicking(false)}>
        {pickableRegions.map((r) => (
          <Pressable
            key={r}
            onPress={() => pick(r)}
            accessibilityRole="radio"
            accessibilityState={{ selected: r === region }}
            style={[styles.option, { gap: spacing.md, borderBottomColor: colors.divider }]}>
            <View style={styles.fill}>
              <AppText>{regionName(r)}</AppText>
              <AppText variant="secondary" color="onSurfaceVariant">
                Emergency number {getEmergencyNumber(r)}
              </AppText>
            </View>
            {r === region && <Icon name="check" size={22} color="primary" />}
          </Pressable>
        ))}
        <AppText variant="secondary" color="onSurfaceVariant">
          Not listed? Renoko uses 112, which works in many countries. Check your local number.
        </AppText>
      </BottomSheet>
    </OnboardingScreen>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'center' },
  avatar: { width: 32, height: 32, alignItems: 'center', justifyContent: 'center' },
  option: { flexDirection: 'row', alignItems: 'center', minHeight: 56, borderBottomWidth: StyleSheet.hairlineWidth },
});
