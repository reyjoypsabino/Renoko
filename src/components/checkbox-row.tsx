import { Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon } from './icon/icon';

type CheckboxRowProps = { checked: boolean; onChange: (checked: boolean) => void; label: string };

/** Figma "Checkbox" (24px) with its label; the whole row is the touch target. */
export function CheckboxRow({ checked, onChange, label }: CheckboxRowProps) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <Pressable
      onPress={() => onChange(!checked)}
      accessibilityRole="checkbox"
      accessibilityState={{ checked }}
      accessibilityLabel={label}
      style={[styles.row, { gap: spacing.md }]}>
      <View
        style={[
          styles.box,
          {
            borderRadius: radius.xs,
            borderColor: checked ? colors.primary : colors.outline,
            backgroundColor: checked ? colors.primary : colors.surface,
          },
        ]}>
        {checked && <Icon name="check" size={18} color="onPrimary" />}
      </View>
      <AppText variant="secondary" style={styles.label}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start', minHeight: 44, paddingVertical: 4 },
  box: { width: 24, height: 24, borderWidth: 2, alignItems: 'center', justifyContent: 'center', marginTop: 2 },
  label: { flex: 1 },
});
