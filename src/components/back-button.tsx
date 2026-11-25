import { useRouter } from 'expo-router';
import { Pressable, StyleSheet } from 'react-native';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

/** iOS-style "‹ Back" from the Figma top bar. */
export function BackButton({ label = 'Back' }: { label?: string }) {
  const router = useRouter();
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
});
