import { Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon, type IconName } from './icon/icon';

type ListRowProps = {
  title: string;
  subtitle?: string;
  icon?: IconName;
  /** Letter avatar instead of an icon (people). */
  initial?: string;
  onPress?: () => void;
  chevron?: boolean;
  /** Draw the divider under the row (Figma "border" layer). */
  divider?: boolean;
};

/** Figma "List row": 40px icon avatar, title, secondary line, chevron. */
export function ListRow({ title, subtitle, icon, initial, onPress, divider = true, chevron = true }: ListRowProps) {
  const { colors, spacing, radius } = useAppTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      accessibilityLabel={subtitle ? `${title}, ${subtitle}` : title}
      style={({ pressed }) => [
        styles.row,
        {
          gap: spacing.md,
          paddingHorizontal: spacing.lg,
          paddingVertical: spacing.md,
          minHeight: 72,
          borderBottomWidth: divider ? 1 : 0,
          borderBottomColor: colors.divider,
          opacity: pressed ? 0.7 : 1,
        },
      ]}>
      {(icon || initial) && (
        <View
          style={[
            styles.avatar,
            { backgroundColor: colors.primaryContainer, borderRadius: radius.full },
          ]}>
          {icon ? (
            <Icon name={icon} size={20} color="onPrimaryContainer" />
          ) : (
            <AppText variant="button" color="onPrimaryContainer">
              {initial}
            </AppText>
          )}
        </View>
      )}
      <View style={styles.text}>
        <AppText>{title}</AppText>
        {subtitle && (
          <AppText variant="secondary" color="onSurfaceVariant">
            {subtitle}
          </AppText>
        )}
      </View>
      {onPress && chevron && <Icon name="chevron-right" size={20} color="onSurface" />}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  avatar: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  text: { flex: 1 },
});
