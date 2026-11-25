import { View } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';
import type { ColorToken } from '@/theme/tokens';

import { Icon, type IconName } from './icon/icon';

export type DotState = 'taken' | 'missed' | 'skipped' | 'empty';

const looks: Record<DotState, { bg: ColorToken; border: ColorToken; icon?: IconName; fg: ColorToken }> = {
  taken: { bg: 'primaryContainer', border: 'primary', icon: 'check', fg: 'primary' },
  missed: { bg: 'secondaryContainer', border: 'secondary', icon: 'close', fg: 'secondary' },
  skipped: { bg: 'surface', border: 'outline', icon: 'minus', fg: 'outline' },
  empty: { bg: 'surface', border: 'divider', fg: 'outline' },
};

/** Figma "Dose dot": state shown by shape (check, X, dash), not color alone. */
export function DoseDot({ state }: { state: DotState }) {
  const { colors } = useAppTheme();
  const look = looks[state];
  return (
    <View
      style={{
        width: 32,
        height: 32,
        borderRadius: 16,
        borderWidth: 2,
        borderColor: colors[look.border],
        backgroundColor: colors[look.bg],
        alignItems: 'center',
        justifyContent: 'center',
      }}>
      {look.icon && <Icon name={look.icon} size={16} color={look.fg} />}
    </View>
  );
}
