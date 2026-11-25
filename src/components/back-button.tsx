import { useRouter } from 'expo-router';
import { Platform, Pressable, StyleSheet } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

/** iOS: "‹ Back" text button (HIG). Android: 48dp navigation icon button (Material 3 top app bar). */
export function BackButton({ label = 'Back' }: { label?: string }) {
  const router = useRouter();
  const { colors } = useAppTheme();

  if (Platform.OS === 'android') {
    return (
      <Pressable
        onPress={() => router.back()}
        accessibilityRole="button"
        accessibilityLabel={label}
        android_ripple={{ color: colors.primaryContainer, borderless: true, radius: 24 }}
        style={styles.iconButton}>
        <Icon name="chevron-left" size={24} color="onSurface" />
      </Pressable>
    );
  }

  return (
    <Pressable
      onPress={() => router.back()}
      accessibilityRole="button"
      accessibilityLabel={label}
      hitSlop={8}
      style={styles.back}>
      <Icon name="chevron-left" size={24} color="primary" />
      <AppText color="primary">{label}</AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  back: { minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 2 },
  iconButton: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center', marginLeft: -12 },
});
