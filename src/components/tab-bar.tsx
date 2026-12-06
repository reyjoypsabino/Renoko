import type { BottomTabBarProps } from 'expo-router/js-tabs';
import { useEffect, useState } from 'react';
import { Keyboard, Platform, Pressable, StyleSheet, View } from 'react-native';
import { type EdgeInsets, useSafeAreaInsets } from 'react-native-safe-area-context';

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

const FLOATING_BAR = 64 + 16;

/**
 * Space a tab screen must leave at the bottom. iOS: the bar floats over content.
 * Android: the navigation bar is docked and already takes its own space (and the inset).
 */
export function tabBarBottomSpace(insets: EdgeInsets) {
  return Platform.OS === 'android' ? 0 : FLOATING_BAR + insets.bottom;
}

export function TabBar(props: BottomTabBarProps) {
  return Platform.OS === 'android' ? <NavigationBar {...props} /> : <FloatingTabBar {...props} />;
}

/** Figma Android "tabs": Material 3 navigation bar, docked, with an active-indicator pill. */
function NavigationBar({ state, descriptors, navigateToTab }: BottomTabBarProps) {
  const { colors, radius } = useAppTheme();
  const insets = useSafeAreaInsets();
  const keyboardOpen = useKeyboardOpen();

  // Android apps hide the navigation bar while typing, so the keyboard does not push it up.
  if (keyboardOpen) return null;

  return (
    <View
      accessibilityRole="tablist"
      style={[
        styles.navBar,
        { backgroundColor: colors.surface, borderTopColor: colors.divider, paddingBottom: insets.bottom },
      ]}>
      {state.routes.map((route, index) => {
        const focused = state.index === index;
        const label = descriptors[route.key].options.title ?? route.name;
        return (
          <Pressable
            key={route.key}
            accessibilityRole="tab"
            accessibilityState={{ selected: focused }}
            accessibilityLabel={label}
            onPress={() => navigateToTab(route.key)}
            android_ripple={{ color: colors.primaryContainer, borderless: true, radius: 40 }}
            style={styles.navItem}>
            <View
              style={[
                styles.indicator,
                { borderRadius: radius.full, backgroundColor: focused ? colors.primaryContainer : 'transparent' },
              ]}>
              <Icon name={tabIcons[route.name] ?? 'chevron-right'} size={24} color={focused ? 'onPrimaryContainer' : 'onSurfaceVariant'} />
            </View>
            <AppText
              variant="label"
              weight={focused ? 'semibold' : 'regular'}
              color={focused ? 'onSurface' : 'onSurfaceVariant'}
              numberOfLines={1}
              maxFontSizeMultiplier={1.3}>
              {label}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

function useKeyboardOpen() {
  const [open, setOpen] = useState(false);
  useEffect(() => {
    // A hardware keyboard (or the emulator's) reports "shown" with zero height; keep the bar then.
    const show = Keyboard.addListener('keyboardDidShow', (e) => setOpen(e.endCoordinates.height > 0));
    const hide = Keyboard.addListener('keyboardDidHide', () => setOpen(false));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  return open;
}

/** Figma iOS "tabs": floating pill, selected tab gets a primary-container indicator. */
function FloatingTabBar({ state, descriptors, navigateToTab }: BottomTabBarProps) {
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
          const label = descriptors[route.key].options.title ?? route.name;
          const isHelp = route.name === 'help';

          return (
            <Pressable
              key={route.key}
              accessibilityRole="tab"
              accessibilityState={{ selected: focused }}
              accessibilityLabel={label}
              onPress={() => navigateToTab(route.key)}
              style={[styles.tab, { borderRadius: radius.full }, focused && { backgroundColor: colors.primaryContainer }]}>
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
  navBar: { flexDirection: 'row', borderTopWidth: 1, paddingTop: 12, minHeight: 80 },
  navItem: { flex: 1, alignItems: 'center', gap: 4, minHeight: 56 },
  indicator: { width: 64, height: 32, alignItems: 'center', justifyContent: 'center', overflow: 'hidden' },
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
