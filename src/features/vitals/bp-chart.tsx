import { useState } from 'react';
import { View, type LayoutChangeEvent } from 'react-native';
import Svg, { Circle, Polyline, Rect } from 'react-native-svg';

import { useAppTheme } from '@/theme/theme-provider';

export type BpPoint = { systolic: number; diastolic: number };
export type BpTarget = { sysMin: number; sysMax: number; diaMin: number; diaMax: number };

/** Without a target (none set by the user and their doctor) the band and ringed dots are left out. */
type BpChartProps = { points: BpPoint[]; target?: BpTarget; height?: number };

/**
 * Blood pressure chart from the Figma "vitals / add" card: solid line = top number,
 * dashed line = bottom number, shaded band = target, ringed dots = outside target.
 * The text legend under the chart repeats this for people who cannot see it.
 */
export function BpChart({ points, target, height = 155 }: BpChartProps) {
  const { colors } = useAppTheme();
  const [width, setWidth] = useState(0);
  const onLayout = (e: LayoutChangeEvent) => setWidth(e.nativeEvent.layout.width);

  const values = points.flatMap((p) => [p.systolic, p.diastolic]).concat(target ? [target.sysMax, target.diaMin] : []);
  const min = Math.min(...values) - 10;
  const max = Math.max(...values) + 10;
  const pad = 12;
  const x = (i: number) => pad + (i / Math.max(points.length - 1, 1)) * (width - pad * 2);
  const y = (v: number) => pad + (1 - (v - min) / (max - min)) * (height - pad * 2);
  const line = (key: keyof BpPoint) => points.map((p, i) => `${x(i)},${y(p[key])}`).join(' ');

  return (
    <View onLayout={onLayout} style={{ height }} accessible={false} importantForAccessibility="no-hide-descendants">
      {width > 0 && (
        <Svg width={width} height={height}>
          {target && (
            <Rect
              x={pad}
              y={y(target.sysMax)}
              width={width - pad * 2}
              height={y(target.sysMin) - y(target.sysMax)}
              fill={colors.primary}
              opacity={0.25}
            />
          )}
          <Polyline points={line('diastolic')} fill="none" stroke={colors.onSurfaceVariant} strokeWidth={2} strokeDasharray="6 5" />
          <Polyline points={line('systolic')} fill="none" stroke={colors.primary} strokeWidth={2.5} strokeLinejoin="round" />
          {points.map((p, i) => {
            const outside = target ? p.systolic > target.sysMax || p.systolic < target.sysMin : false;
            return outside ? (
              <Circle key={i} cx={x(i)} cy={y(p.systolic)} r={6} fill={colors.surface} stroke={colors.warning} strokeWidth={2.5} />
            ) : (
              <Circle key={i} cx={x(i)} cy={y(p.systolic)} r={4} fill={colors.primary} />
            );
          })}
        </Svg>
      )}
    </View>
  );
}
