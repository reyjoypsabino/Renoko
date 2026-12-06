import type { ReactNode } from 'react';
import { Platform, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { BackButton } from './back-button';
import { tabBarBottomSpace } from './tab-bar';

type ScreenProps = {
  title: string;
  subtitle?: string;
  /** Show the platform back control (iOS "‹ Back", Android arrow icon). */
  back?: boolean;
  /** Trailing controls in the top bar (edit, add, profile chip). */
  actions?: ReactNode;
  /** Extra leading content, e.g. the profile chip on Today. iOS: above the title. Android: below the app bar. */
  toolbar?: ReactNode;
  children: ReactNode;
  /** Set false for screens without the tab bar. */
  withTabBar?: boolean;
};

/**
 * Scrollable page. iOS (HIG): toolbar row, then a large title.
 * Android (Material 3): small top app bar with nav icon, title and actions.
 */
export function Screen({ title, subtitle, back, actions, toolbar, children, withTabBar = true }: ScreenProps) {
  const { colors, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const android = Platform.OS === 'android';
  const bottom = withTabBar ? tabBarBottomSpace(insets) : insets.bottom;

  return (
    <View style={[styles.fill, { backgroundColor: colors.background }]}>
      {/* "handled": a tap on a button while the keyboard is open presses the button the first time, instead of
          only closing the keyboard. Touches in a sheet (Modal) pass through this ScrollView too. */}
      <ScrollView
        keyboardShouldPersistTaps="handled"
        style={styles.fill}
        contentContainerStyle={{
          paddingTop: insets.top + (android ? 0 : spacing.sm),
          paddingHorizontal: 17,
          paddingBottom: bottom + spacing.xl,
        }}>
        {android ? (
          <>
            <View style={[styles.appBar, { gap: spacing.xs }]}>
              {back && <BackButton />}
              <AppText variant="section" accessibilityRole="header" numberOfLines={2} style={styles.fill}>
                {title}
              </AppText>
              {actions}
            </View>
            {(toolbar || subtitle) && (
              <View style={[styles.toolbar, styles.wrap, { gap: spacing.md }]}>
                {toolbar ?? <View />}
                {subtitle && (
                  <AppText variant="secondary" color="onSurfaceVariant" style={styles.subtitle}>
                    {subtitle}
                  </AppText>
                )}
              </View>
            )}
          </>
        ) : (
          <>
            {(back || toolbar || actions) && (
              <View style={styles.toolbar}>
                {back ? <BackButton /> : (toolbar ?? <View />)}
                {actions}
              </View>
            )}
            <AppText variant="largeTitle" accessibilityRole="header" style={{ marginTop: spacing.md }}>
              {title}
            </AppText>
            {subtitle && (
              <AppText variant="secondary" color="onSurfaceVariant">
                {subtitle}
              </AppText>
            )}
          </>
        )}
        <View style={{ marginTop: spacing.lg }}>{children}</View>
      </ScrollView>
      {/* Edge-to-edge: keep scrolled content from showing under the status bar. */}
      <View
        pointerEvents="none"
        style={[styles.statusBar, { height: insets.top, backgroundColor: colors.background }]}
      />
    </View>
  );
}

export function SectionTitle({ children }: { children: string }) {
  const { spacing } = useAppTheme();
  return (
    <AppText
      variant="section"
      accessibilityRole="header"
      style={{ marginTop: spacing.xl, marginBottom: spacing.md }}>
      {children}
    </AppText>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  // With large text the date moves to its own line instead of wrapping word by word next to the chip.
  wrap: { flexWrap: 'wrap', rowGap: 8 },
  subtitle: { flexShrink: 0, maxWidth: '100%' },
  statusBar: { position: 'absolute', top: 0, left: 0, right: 0 },
  appBar: { minHeight: 64, flexDirection: 'row', alignItems: 'center' },
  toolbar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
