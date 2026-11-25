import { ActivityIndicator, Platform, Pressable, StyleSheet, View, type ViewStyle } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

import { AppText } from './app-text';
import { Icon, type IconName } from './icon/icon';

/** Figma component "Button": Style = Primary | Outlined | Emergency | Danger | Text. */
export type ButtonStyle = 'primary' | 'outlined' | 'emergency' | 'danger' | 'text';

type ButtonProps = {
  label: string;
  onPress?: () => void;
  variant?: ButtonStyle;
  icon?: IconName;
  /** Stretch to the container width. */
  block?: boolean;
  busy?: boolean;
  disabled?: boolean;
  /** Text color for outlined/text buttons placed on a colored container. */
  tone?: ColorToken;
  accessibilityHint?: string;
  style?: ViewStyle;
};

export function Button({
  label,
  onPress,
  variant = 'primary',
  icon,
  block,
  busy,
  disabled,
  tone,
  accessibilityHint,
  style,
}: ButtonProps) {
  const { colors, radius, spacing } = useAppTheme();

  const filled: Partial<Record<ButtonStyle, { bg: ColorToken; fg: ColorToken }>> = {
    primary: { bg: 'primary', fg: 'onPrimary' },
    emergency: { bg: 'critical', fg: 'onCritical' },
    danger: { bg: 'error', fg: 'onCritical' },
  };
  const fill = filled[variant];
  const fg: ColorToken = fill?.fg ?? tone ?? (variant === 'text' ? 'primary' : 'onSurface');

  return (
    <Pressable
      onPress={onPress}
      disabled={disabled || busy}
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: disabled || busy, busy }}
      hitSlop={4}
      style={({ pressed }) => [
        styles.base,
        {
          borderRadius: radius.full,
          paddingHorizontal: variant === 'text' ? spacing.sm : spacing.lg,
          backgroundColor: fill ? colors[fill.bg] : 'transparent',
          borderWidth: variant === 'outlined' ? 1 : 0,
          borderColor: colors.outline,
          opacity: disabled ? 0.5 : pressed ? 0.8 : 1,
          alignSelf: block ? 'stretch' : 'flex-start',
        },
        style,
      ]}>
      <View style={[styles.row, { gap: spacing.sm }]}>
        {busy ? (
          <ActivityIndicator color={colors[fg]} />
        ) : icon ? (
          <Icon name={icon} size={20} color={fg} />
        ) : null}
        <AppText
          variant="button"
          color={fg}
          align="center"
          style={variant === 'text' ? styles.underline : undefined}>
          {label}
        </AppText>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  // 44pt on iOS (HIG), 48dp on Android (Material 3).
  base: { minHeight: Platform.OS === 'android' ? 48 : 44, justifyContent: 'center', alignItems: 'center' },
  row: { flexDirection: 'row', alignItems: 'center' },
  underline: { textDecorationLine: 'underline' },
});
