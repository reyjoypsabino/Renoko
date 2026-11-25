import { View, type ViewProps } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

/** Figma "Cards and banners/Card": surface, 1px divider border, 12px radius. */
export function Card({ style, ...rest }: ViewProps) {
  const { colors, radius } = useAppTheme();
  return (
    <View
      {...rest}
      style={[
        {
          backgroundColor: colors.surface,
          borderColor: colors.divider,
          borderWidth: 1,
          borderRadius: radius.md,
          overflow: 'hidden',
        },
        style,
      ]}
    />
  );
}
