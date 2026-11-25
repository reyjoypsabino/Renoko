import { Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';

type SegmentedControlProps<T extends string> = {
  options: { value: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
};

/** Figma "Navigation/Segmented control". */
export function SegmentedControl<T extends string>({ options, value, onChange }: SegmentedControlProps<T>) {
  const { colors, radius } = useAppTheme();
  return (
    <View
      accessibilityRole="tablist"
      style={[styles.wrap, { borderColor: colors.outline, borderRadius: radius.full }]}>
      {options.map((option) => {
        const selected = option.value === value;
        return (
          <Pressable
            key={option.value}
            accessibilityRole="tab"
            accessibilityState={{ selected }}
            onPress={() => onChange(option.value)}
            style={[styles.segment, { backgroundColor: selected ? colors.primary : colors.surface }]}>
            <AppText variant="button" color={selected ? 'onPrimary' : 'onSurface'}>
              {option.label}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { flexDirection: 'row', borderWidth: 1, overflow: 'hidden' },
  segment: { flex: 1, minHeight: 44, alignItems: 'center', justifyContent: 'center' },
});
