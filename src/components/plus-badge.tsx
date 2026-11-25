import { View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';

/** Figma "Feedback/Plus badge". */
export function PlusBadge({ label = 'Renoko Plus' }: { label?: string }) {
  const { colors, radius } = useAppTheme();
  return (
    <View
      style={{
        alignSelf: 'flex-start',
        backgroundColor: colors.secondaryContainer,
        borderRadius: radius.full,
        paddingHorizontal: 10,
        paddingVertical: 2,
      }}>
      <AppText variant="label" weight="semibold" color="onSecondaryContainer">
        {label}
      </AppText>
    </View>
  );
}
