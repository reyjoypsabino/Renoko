import { Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

type ProfileChipProps = { name: string; initial: string; onPress?: () => void };

/** Figma "Navigation/Profile chip": switches whose profile is shown (me or a family member). */
export function ProfileChip({ name, initial, onPress }: ProfileChipProps) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={`Profile: ${name}`}
      accessibilityHint="Switch profile"
      style={[
        styles.chip,
        {
          backgroundColor: colors.surface,
          borderColor: colors.divider,
          borderRadius: radius.full,
          paddingLeft: 6,
          paddingRight: spacing.md,
          gap: spacing.sm,
        },
      ]}>
      <View
        style={[
          styles.avatar,
          { backgroundColor: colors.primaryContainer, borderRadius: radius.full },
        ]}>
        <AppText variant="button" color="onPrimaryContainer">
          {initial}
        </AppText>
      </View>
      <AppText variant="secondary">{name}</AppText>
      <Icon name="chevron-down" size={18} color="onSurface" />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  chip: { height: 44, flexDirection: 'row', alignItems: 'center', borderWidth: 1, alignSelf: 'flex-start' },
  avatar: { width: 32, height: 32, alignItems: 'center', justifyContent: 'center' },
});
