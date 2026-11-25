import Svg, { Path } from 'react-native-svg';

import { useAppTheme } from '@/theme/theme-provider';

/** Figma "brand / heart": the Renoko heart with a pulse line. Drawn in theme colors so it works in dark mode. */
export function BrandHeart({ size = 44 }: { size?: number }) {
  const { colors } = useAppTheme();
  return (
    <Svg width={size} height={(size * 39.875) / 44} viewBox="0 0 44 39.875" accessible={false}>
      <Path
        d="M22 37.8125C20.625 36.7812 4.125 26.125 4.125 14.0938C4.125 7.975 8.8 3.4375 14.4375 3.4375C17.7375 3.4375 20.35 5.01875 22 7.5625C23.65 5.01875 26.2625 3.4375 29.5625 3.4375C35.2 3.4375 39.875 7.975 39.875 14.0938C39.875 26.125 23.375 36.7812 22 37.8125Z"
        fill={colors.primary}
      />
      <Path
        d="M8.25 20.625H15.8125L19.25 13.0625L24.75 28.1875L28.1875 20.625H35.75"
        stroke={colors.onPrimary}
        strokeWidth={2.75}
        strokeLinecap="round"
        strokeLinejoin="round"
        fill="none"
      />
    </Svg>
  );
}

/** The big soft heart behind the splash mascot (Figma "glow"). */
export function GlowHeart({ width = 330 }: { width?: number }) {
  const { colors } = useAppTheme();
  return (
    <Svg width={width} height={(width * 299.062) / 330} viewBox="0 0 330 299.062" accessible={false}>
      <Path
        d="M165 283.594C154.688 275.859 30.9375 195.938 30.9375 105.703C30.9375 59.8125 66 25.7812 108.281 25.7812C133.031 25.7812 152.625 37.6406 165 56.7188C177.375 37.6406 196.969 25.7812 221.719 25.7812C264 25.7812 299.062 59.8125 299.062 105.703C299.062 195.938 175.312 275.859 165 283.594Z"
        fill={colors.surface}
      />
    </Svg>
  );
}
