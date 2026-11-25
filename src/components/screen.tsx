import type { ReactNode } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { TAB_BAR_SPACE } from './tab-bar';

type ScreenProps = {
  title: string;
  subtitle?: string;
  /** Row above the large title (profile chip, actions). */
  toolbar?: ReactNode;
  children: ReactNode;
  /** Set false for screens without the tab bar. */
  withTabBar?: boolean;
};

/** Scrollable page with the iOS-style large title used on every main tab. */
export function Screen({ title, subtitle, toolbar, children, withTabBar = true }: ScreenProps) {
  const { colors, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.fill, { backgroundColor: colors.background }]}>
    <ScrollView
      style={styles.fill}
      contentContainerStyle={{
        paddingTop: insets.top + spacing.sm,
        paddingHorizontal: 17,
        paddingBottom: (withTabBar ? TAB_BAR_SPACE : 0) + insets.bottom + spacing.xl,
      }}>
      {toolbar && <View style={styles.toolbar}>{toolbar}</View>}
      <AppText variant="largeTitle" accessibilityRole="header" style={{ marginTop: spacing.md }}>
        {title}
      </AppText>
      {subtitle && (
        <AppText variant="secondary" color="onSurfaceVariant">
          {subtitle}
        </AppText>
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
  statusBar: { position: 'absolute', top: 0, left: 0, right: 0 },
  toolbar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
