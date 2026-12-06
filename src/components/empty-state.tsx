import { Image } from 'expo-image';
import type { ReactNode } from 'react';
import { StyleSheet } from 'react-native';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';
import { Card } from './card';

/** Mascot pictures for empty states. Decorative only: the title and text carry the meaning. */
const mascots = {
  default: require('@/assets/images/mascot/default.png'),
  reminder: require('@/assets/images/mascot/reminder.png'),
  noMedicine: require('@/assets/images/mascot/no-medicine.png'),
  checkup: require('@/assets/images/mascot/checkup-reminder.png'),
} as const;

type EmptyStateProps = {
  title: string;
  text: string;
  mascot?: keyof typeof mascots;
  /** Optional button(s) under the text. */
  children?: ReactNode;
};

/** Friendly "nothing here yet" card with the Renoko mascot, a short title, what to do next, and an optional action. */
export function EmptyState({ title, text, mascot = 'default', children }: EmptyStateProps) {
  const { spacing } = useAppTheme();
  return (
    <Card style={[styles.card, { padding: spacing.lg, gap: spacing.sm }]}>
      <Image
        source={mascots[mascot]}
        style={styles.mascot}
        contentFit="contain"
        accessibilityIgnoresInvertColors
        accessible={false}
      />
      <AppText variant="section" align="center" accessibilityRole="header">
        {title}
      </AppText>
      <AppText color="onSurfaceVariant" align="center">
        {text}
      </AppText>
      {children}
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { alignItems: 'stretch' },
  // Fits the mascot artwork (about 800 x 940; the check-up one is near square) without cropping.
  mascot: { width: 136, height: 160, alignSelf: 'center' },
});
