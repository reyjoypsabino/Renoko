import { useState } from 'react';
import { View, type LayoutChangeEvent } from 'react-native';
import Svg, { Circle, Polyline } from 'react-native-svg';

import { useAppTheme } from '@/theme/theme-provider';

/**
 * One-line chart for one-number vitals (oldest first). Hidden from screen readers: the readings list
 * under it has every value as text. No target band or colors that judge a value.
 */
export function ValueChart({ values, height = 155 }: { values: number[]; height?: number }) {
  const { colors } = useAppTheme();
  const [width, setWidth] = useState(0);
  const onLayout = (e: LayoutChangeEvent) => setWidth(e.nativeEvent.layout.width);

  const spread = Math.max(...values) - Math.min(...values);
  const margin = Math.max(spread * 0.15, 1);
  const min = Math.min(...values) - margin;
  const max = Math.max(...values) + margin;
  const pad = 12;
  // A single reading sits in the middle rather than at the left edge.
  const x = (i: number) => (values.length === 1 ? width / 2 : pad + (i / (values.length - 1)) * (width - pad * 2));
  const y = (v: number) => pad + (1 - (v - min) / (max - min)) * (height - pad * 2);

  return (
    <View onLayout={onLayout} style={{ height }} accessible={false} importantForAccessibility="no-hide-descendants">
      {width > 0 && (
        <Svg width={width} height={height}>
          <Polyline
            points={values.map((v, i) => `${x(i)},${y(v)}`).join(' ')}
            fill="none"
            stroke={colors.primary}
            strokeWidth={2.5}
            strokeLinejoin="round"
          />
          {values.map((v, i) => (
            <Circle key={i} cx={x(i)} cy={y(v)} r={4} fill={colors.primary} />
          ))}
        </Svg>
      )}
    </View>
  );
}
