import type { BottomTabBarProps } from 'expo-router/js-tabs';
import { Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Icon, type IconName } from './icon/icon';

export const tabIcons: Record<string, IconName> = {
  '(today)': 'calendar-check',
  meds: 'pill',
  ask: 'chat',
  vitals: 'heart-tab',
  help: 'lifebuoy',
};

/** Height the floating bar takes from the bottom of a screen, for scroll padding. */
export const TAB_BAR_SPACE = 64 + 16;

/** Figma "Navigation/Tab bar": floating pill, selected tab gets a primary-container indicator. */
export function TabBar({ state, descriptors, navigateToTab }: BottomTabBarProps) {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();

  return (
    <View
      pointerEvents="box-none"
      style={[styles.wrap, { bottom: Math.max(insets.bottom, spacing.lg), paddingHorizontal: 22 }]}>
      <View
        accessibilityRole="tablist"
        style={[
          styles.bar,
          {
            backgroundColor: colors.surface,
            borderColor: colors.divider,
            borderRadius: radius.full,
            shadowColor: '#000',
          },
        ]}>
        {state.routes.map((route, index) => {
          const focused = state.index === index;
          const { options } = descriptors[route.key];
          const label = options.title ?? route.name;
          const isHelp = route.name === 'help';

          return (
            <Pressable
              key={route.key}
              accessibilityRole="tab"
              accessibilityState={{ selected: focused }}
              accessibilityLabel={label}
              onPress={() => navigateToTab(route.key)}
              style={[
                styles.tab,
                { borderRadius: radius.full },
                focused && { backgroundColor: colors.primaryContainer },
              ]}>
              <Icon
                name={tabIcons[route.name] ?? 'chevron-right'}
                size={24}
                color={focused ? 'onPrimaryContainer' : isHelp ? 'critical' : 'onSurfaceVariant'}
              />
              <AppText
                variant="label"
                weight={focused ? 'semibold' : 'regular'}
                color={focused ? 'onPrimaryContainer' : 'onSurfaceVariant'}
                numberOfLines={1}
                maxFontSizeMultiplier={1.3}>
                {label}
              </AppText>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { position: 'absolute', left: 0, right: 0 },
  bar: {
    flexDirection: 'row',
    height: 64,
    borderWidth: 1,
    shadowOffset: { width: 0, height: 8 },
    shadowOpacity: 0.18,
    shadowRadius: 8,
    elevation: 8,
  },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: 2 },
});
