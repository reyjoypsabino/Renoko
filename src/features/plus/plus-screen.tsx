import { useState } from 'react';
import { Alert, Pressable, StyleSheet, useWindowDimensions, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Icon } from '@/components/icon/icon';
import { Screen } from '@/components/screen';
import { Tag } from '@/components/tag';
import { useAppTheme } from '@/theme/theme-provider';

import { comparison, plans, type Plan, type PlanId } from './plans';

// PLANNED: in-app purchase (StoreKit / Google Play Billing) needs a development build and a billing
// library. Until then the buttons say so instead of pretending to charge.
const notYet = (what: string) =>
  Alert.alert(`${what} is not available yet`, 'This test version cannot take payments. Nothing was charged.');

/** Figma "profile / plus (yearly)" 71:2 and "(monthly)" 71:76: one screen, the selected plan differs. */
export function PlusScreen() {
  const { spacing } = useAppTheme();
  const [selected, setSelected] = useState<PlanId>('yearly');
  const plan = plans.find((p) => p.id === selected) ?? plans[0];

  return (
    <Screen title="Renoko Plus" back withTabBar={false}>
      <View style={{ gap: spacing.lg }}>
        <View style={{ gap: spacing.sm }} accessibilityRole="radiogroup" accessibilityLabel="Billing">
          {plans.map((p) => (
            <PlanOption key={p.id} plan={p} selected={p.id === selected} onPress={() => setSelected(p.id)} />
          ))}
        </View>

        <Comparison />

        <Button label={plan.cta} block onPress={() => notYet('Subscribing')} />
        <AppText variant="secondary" color="onSurfaceVariant">
          Renews automatically until you cancel. You can cancel any time in your App Store or Google Play account.
          The store shows the final price before you pay.
        </AppText>
        <Button label="Restore purchases" variant="text" block onPress={() => notYet('Restoring purchases')} />
        <AppText variant="secondary" color="onSurfaceVariant">
          Emergency help is free and always will be. It never needs a subscription or an account.
        </AppText>
      </View>
    </Screen>
  );
}

function PlanOption({ plan, selected, onPress }: { plan: Plan; selected: boolean; onPress: () => void }) {
  const { colors, radius, spacing } = useAppTheme();
  const fg = selected ? 'onPrimaryContainer' : 'onSurface';
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="radio"
      accessibilityState={{ checked: selected }}
      accessibilityLabel={`${plan.title}${plan.tag ? `, ${plan.tag}` : ''}. ${plan.detail}`}
      style={({ pressed }) => [
        styles.row,
        styles.option,
        {
          gap: spacing.md,
          paddingHorizontal: spacing.lg,
          borderRadius: radius.lg,
          borderColor: selected ? colors.primary : colors.outline,
          backgroundColor: selected ? colors.primaryContainer : colors.surface,
          opacity: pressed ? 0.8 : 1,
        },
      ]}>
      <View style={[styles.fill, { gap: 2 }]}>
        <View style={[styles.row, styles.wrap, { gap: spacing.sm }]}>
          <AppText weight="bold" color={fg}>
            {plan.title}
          </AppText>
          {plan.tag && <Tag label={plan.tag} />}
        </View>
        <AppText variant="secondary" color={selected ? 'onPrimaryContainer' : 'onSurfaceVariant'}>
          {plan.detail}
        </AppText>
      </View>
      {selected && <Icon name="check" size={24} color="primary" />}
    </Pressable>
  );
}

function Comparison() {
  const { colors, radius, spacing } = useAppTheme();
  // Value columns are 92pt in Figma; grow them with the user's text size so "Unlimited" never breaks mid-word.
  const { fontScale } = useWindowDimensions();
  const col = { width: Math.round(92 * Math.min(Math.max(fontScale, 1), 1.6)) };
  const rowStyle = (last: boolean) => [
    styles.row,
    {
      paddingLeft: spacing.lg,
      paddingRight: spacing.sm,
      paddingVertical: spacing.md,
      borderBottomWidth: last ? 0 : 1,
      borderBottomColor: colors.divider,
    },
  ];

  return (
    <View
      style={{
        backgroundColor: colors.surface,
        borderWidth: 1,
        borderColor: colors.divider,
        borderRadius: radius.lg,
        overflow: 'hidden',
      }}>
      <View style={rowStyle(false)} accessibilityElementsHidden importantForAccessibility="no-hide-descendants">
        <View style={styles.fill} />
        <AppText variant="secondary" weight="bold" style={[col, styles.center]}>
          Free
        </AppText>
        <AppText variant="secondary" weight="bold" style={[col, styles.center]}>
          Plus
        </AppText>
      </View>
      {comparison.map((r, i) => (
        <View
          key={r.feature}
          style={rowStyle(i === comparison.length - 1)}
          accessible
          accessibilityLabel={`${r.feature}. Free: ${r.free}. Plus: ${r.plus}.`}>
          <AppText variant="secondary" weight="semibold" style={styles.fill}>
            {r.feature}
          </AppText>
          <AppText variant="secondary" style={[col, styles.center]}>
            {r.free}
          </AppText>
          <AppText variant="secondary" weight="bold" style={[col, styles.center]}>
            {r.plus}
          </AppText>
        </View>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  wrap: { flexWrap: 'wrap' },
  fill: { flex: 1 },
  option: { minHeight: 64, paddingVertical: 14, borderWidth: 2 },
  center: { textAlign: 'center' },
});
