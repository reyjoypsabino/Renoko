import { useMemo } from 'react';
import { SvgXml } from 'react-native-svg';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

import { iconRegistry, type IconName } from './icon-registry';

export type { IconName };

type IconProps = {
  name: IconName;
  size?: number;
  /** Theme color token. Icons are single-color strokes from Figma, recolored per theme. */
  color?: ColorToken;
};

/** Replace the hard-coded Figma stroke/fill colors with currentColor so the theme can drive them. */
function toCurrentColor(xml: string) {
  return xml
    // Any color (hex or named like "white"), but keep fill="none".
    .replace(/(stroke|fill)="(?!none")[^"]+"/g, '$1="currentColor"')
    .replace(/ style="[^"]*"/, '')
    .replace(/ preserveAspectRatio="none"/, '');
}

export function Icon({ name, size = 24, color = 'onSurfaceVariant' }: IconProps) {
  const { colors } = useAppTheme();
  const xml = useMemo(() => toCurrentColor(iconRegistry[name]), [name]);
  return (
    <SvgXml
      xml={xml}
      width={size}
      height={size}
      color={colors[color]}
      accessible={false}
    />
  );
}
