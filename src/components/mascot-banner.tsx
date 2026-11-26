import { Image } from 'expo-image';
import type { ReactNode } from 'react';
import { StyleSheet, View, type ViewStyle } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';

/** Mascot pictures for screen headers. Decorative only: the title and text carry the meaning. */
const mascots = {
  today: require('@/assets/images/mascot/today-dashboard.png'),
  checkup: require('@/assets/images/mascot/checkup-reminder.png'),
} as const;

type MascotBannerProps = {
  mascot: keyof typeof mascots;
  title: string;
  text?: string;
  /** Optional extra content beside the text, e.g. a button. */
  children?: ReactNode;
  style?: ViewStyle;
};

/** Friendly header card: the Renoko mascot beside a short title and one line about the screen. */
export function MascotBanner({ mascot, title, text, children, style }: MascotBannerProps) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View
      style={[
        styles.row,
        { backgroundColor: colors.primaryContainer, borderRadius: radius.lg, padding: spacing.md, gap: spacing.md },
        style,
      ]}>
      <Image
        source={mascots[mascot]}
        style={styles.mascot}
        contentFit="contain"
        accessibilityIgnoresInvertColors
        accessible={false}
      />
      {/* One stop for screen readers: title and text read together. */}
      <View style={[styles.text, { gap: spacing.xs }]} accessible accessibilityLabel={text ? `${title}. ${text}` : title}>
        <AppText variant="section" color="onPrimaryContainer">
          {title}
        </AppText>
        {text && <AppText color="onPrimaryContainer">{text}</AppText>}
      </View>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  // Square artwork; large enough to read as the mascot, small enough to leave room for big text.
  mascot: { width: 96, height: 96 },
  text: { flex: 1 },
});
