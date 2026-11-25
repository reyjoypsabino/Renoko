import Svg, { Polyline } from 'react-native-svg';

import { useAppTheme } from '@/theme/theme-provider';

type SparklineProps = { values: number[]; width?: number; height?: number };

/** Small trend line on vital cards (72x30 in Figma). Drawn from data, not a static image. */
export function Sparkline({ values, width = 72, height = 30 }: SparklineProps) {
  const { colors } = useAppTheme();
  if (values.length < 2) return null;
  const min = Math.min(...values);
  const max = Math.max(...values);
  const pad = 2;
  const points = values
    .map((v, i) => {
      const x = (i / (values.length - 1)) * width;
      const y = max === min ? height / 2 : pad + (1 - (v - min) / (max - min)) * (height - pad * 2);
      return `${x},${y}`;
    })
    .join(' ');
  return (
    <Svg width={width} height={height} accessible={false}>
      <Polyline
        points={points}
        fill="none"
        stroke={colors.primary}
        strokeWidth={2.5}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </Svg>
  );
}
