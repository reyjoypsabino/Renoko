import { View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

import { AppText } from './app-text';

type TagProps = { label: string; bg?: ColorToken; fg?: ColorToken };

/** Figma "Cards and banners/Tag" (e.g. "Works offline"). */
export function Tag({ label, bg = 'infoContainer', fg = 'onInfoContainer' }: TagProps) {
  const { colors, radius } = useAppTheme();
  return (
    <View
      style={{
        alignSelf: 'flex-start',
        backgroundColor: colors[bg],
        borderRadius: radius.full,
        paddingHorizontal: 10,
        paddingVertical: 2,
      }}>
      <AppText variant="label" weight="semibold" color={fg}>
        {label}
      </AppText>
    </View>
  );
}
