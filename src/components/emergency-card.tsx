import { Pressable, StyleSheet, View } from 'react-native';

import { callEmergency, getEmergencyNumber } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Button } from './button';
import { Icon } from './icon/icon';

type EmergencyCardProps = {
  title?: string;
  onChangeRegion?: () => void;
  onShareLocation?: () => void;
};

/**
 * Figma "Emergency/Emergency card". Always free, works offline, no account needed:
 * the call button only opens the phone dialer.
 */
export function EmergencyCard({ title = 'Need help now?', onChangeRegion, onShareLocation }: EmergencyCardProps) {
  const { colors, radius, spacing } = useAppTheme();
  const number = getEmergencyNumber();

  return (
    <View
      style={{
        backgroundColor: colors.surface,
        borderColor: colors.critical,
        borderWidth: 2,
        borderRadius: radius.lg,
        padding: spacing.lg,
        gap: spacing.md,
      }}>
      <AppText variant="title" accessibilityRole="header">
        {title}
      </AppText>
      <CallEmergencyButton number={number} />
      <View style={{ gap: spacing.xs }}>
        <AppText variant="secondary" color="onSurfaceVariant">
          Emergency number for your region.
        </AppText>
        <Pressable
          onPress={onChangeRegion}
          accessibilityRole="button"
          accessibilityLabel="Change emergency number region"
          hitSlop={12}
          style={styles.link}>
          <AppText variant="secondary" weight="semibold" color="primary" style={styles.underline}>
            Change
          </AppText>
        </Pressable>
      </View>
      <Button
        label="Text my location to my contacts"
        variant="outlined"
        icon="map-pin"
        block
        onPress={onShareLocation}
      />
    </View>
  );
}

/** Figma "Emergency/Call 911 button": 64px tall, the largest target in the app. */
export function CallEmergencyButton({ number = getEmergencyNumber() }: { number?: string }) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <Pressable
      onPress={() => callEmergency(number)}
      accessibilityRole="button"
      accessibilityLabel={`Call ${number}`}
      accessibilityHint="Opens your phone to call emergency services"
      style={({ pressed }) => [
        styles.call,
        { backgroundColor: colors.critical, borderRadius: radius.full, gap: spacing.md, opacity: pressed ? 0.85 : 1 },
      ]}>
      <Icon name="phone" size={26} color="onCritical" />
      <AppText variant="section" weight="bold" color="onCritical">
        Call {number}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  call: { minHeight: 64, flexDirection: 'row', alignItems: 'center', justifyContent: 'center' },
  link: { alignSelf: 'flex-start', minHeight: 24, justifyContent: 'center' },
  underline: { textDecorationLine: 'underline' },
});
