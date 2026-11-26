import { Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme, type Appearance } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { BottomSheet } from './bottom-sheet';
import { Icon } from './icon/icon';

export const appearanceOptions: { value: Appearance; label: string; detail: string }[] = [
  { value: 'system', label: 'Same as phone', detail: 'Changes when your phone switches' },
  { value: 'light', label: 'Light', detail: 'Dark text on a light background' },
  { value: 'dark', label: 'Dark', detail: 'Light text on a dark background' },
];

export function appearanceLabel(value: Appearance) {
  return appearanceOptions.find((o) => o.value === value)?.label ?? 'Same as phone';
}

type AppearancePickerProps = {
  visible: boolean;
  onClose: () => void;
};

/** Sheet for choosing light, dark or the phone setting. The change shows straight away. */
export function AppearancePicker({ visible, onClose }: AppearancePickerProps) {
  const { colors, spacing, appearance, setAppearance } = useAppTheme();
  return (
    <BottomSheet visible={visible} title="Appearance" onClose={onClose}>
      <View accessibilityRole="radiogroup">
        {appearanceOptions.map((option) => {
          const selected = option.value === appearance;
          return (
            <Pressable
              key={option.value}
              onPress={() => {
                setAppearance(option.value);
                onClose();
              }}
              accessibilityRole="radio"
              accessibilityState={{ selected }}
              accessibilityLabel={option.label}
              accessibilityHint={option.detail}
              style={[styles.option, { gap: spacing.md, borderBottomColor: colors.divider }]}>
              <View style={styles.fill}>
                <AppText>{option.label}</AppText>
                <AppText variant="secondary" color="onSurfaceVariant">
                  {option.detail}
                </AppText>
              </View>
              {selected && <Icon name="check" size={22} color="primary" />}
            </Pressable>
          );
        })}
      </View>
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  option: { flexDirection: 'row', alignItems: 'center', minHeight: 56, borderBottomWidth: StyleSheet.hairlineWidth },
});
