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
    <ScrollView
      style={{ backgroundColor: colors.background }}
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
  toolbar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
