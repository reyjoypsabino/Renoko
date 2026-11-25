import { Pressable, StyleSheet, View } from 'react-native';

import { getEmergencyNumber, pickableRegions, regionName } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { BottomSheet } from './bottom-sheet';
import { Icon } from './icon/icon';

type RegionPickerProps = {
  visible: boolean;
  selected?: string;
  onPick: (region: string) => void;
  onClose: () => void;
};

/** Sheet for choosing the region that decides the emergency number. Used in sign-up and on the Emergency card. */
export function RegionPicker({ visible, selected, onPick, onClose }: RegionPickerProps) {
  const { colors, spacing } = useAppTheme();
  return (
    <BottomSheet visible={visible} title="Your region" onClose={onClose}>
      {pickableRegions.map((r) => (
        <Pressable
          key={r}
          onPress={() => onPick(r)}
          accessibilityRole="radio"
          accessibilityState={{ selected: r === selected }}
          accessibilityLabel={`${regionName(r)}, emergency number ${getEmergencyNumber(r)}`}
          style={[styles.option, { gap: spacing.md, borderBottomColor: colors.divider }]}>
          <View style={styles.fill}>
            <AppText>{regionName(r)}</AppText>
            <AppText variant="secondary" color="onSurfaceVariant">
              Emergency number {getEmergencyNumber(r)}
            </AppText>
          </View>
          {r === selected && <Icon name="check" size={22} color="primary" />}
        </Pressable>
      ))}
      <AppText variant="secondary" color="onSurfaceVariant">
        Not listed? Renoko uses 112, which works in many countries. Check your local number.
      </AppText>
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  option: { flexDirection: 'row', alignItems: 'center', minHeight: 56, borderBottomWidth: StyleSheet.hairlineWidth },
});
