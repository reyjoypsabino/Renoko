import { StyleSheet, TextInput, View, type TextInputProps } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

type TextFieldProps = TextInputProps & { label: string; error?: string };

/** Figma "Inputs and controls/Text field" with a visible label and error text (WCAG 3.3.1/3.3.2). */
export function TextField({ label, error, style, ...rest }: TextFieldProps) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View style={[{ gap: spacing.xs }, style]}>
      <AppText variant="secondary">{label}</AppText>
      <TextInput
        {...rest}
        accessibilityLabel={label}
        placeholderTextColor={colors.onSurfaceVariant}
        style={[
          styles.input,
          {
            color: colors.onSurface,
            backgroundColor: colors.surface,
            borderColor: error ? colors.error : colors.outline,
            borderWidth: error ? 2 : 1,
            borderRadius: radius.md,
          },
        ]}
      />
      {error && (
        <View style={[styles.error, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
          <Icon name="alert" size={16} color="error" />
          <AppText variant="secondary" color="error">
            {error}
          </AppText>
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  input: { minHeight: 48, paddingHorizontal: 12, fontSize: 16 },
  error: { flexDirection: 'row', alignItems: 'center' },
});
