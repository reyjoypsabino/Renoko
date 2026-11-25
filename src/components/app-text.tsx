import { Text, type TextProps } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken, TypeToken } from '@/theme/tokens';

type AppTextProps = TextProps & {
  variant?: TypeToken;
  color?: ColorToken;
  weight?: 'regular' | 'semibold' | 'bold';
  align?: 'left' | 'center' | 'right';
};

const weights = { regular: '400', semibold: '600', bold: '700' } as const;

/** All text in the app goes through this so sizes and colors come from tokens. */
export function AppText({
  variant = 'body',
  color = 'onSurface',
  weight,
  align,
  style,
  ...rest
}: AppTextProps) {
  const { colors, typography } = useAppTheme();
  const type = typography[variant];
  return (
    <Text
      {...rest}
      maxFontSizeMultiplier={2}
      style={[
        {
          fontSize: type.fontSize,
          lineHeight: type.lineHeight,
          fontWeight: weight ? weights[weight] : type.fontWeight,
          color: colors[color],
          textAlign: align,
        },
        style,
      ]}
    />
  );
}
