import Constants from 'expo-constants';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { Screen, SectionTitle } from '@/components/screen';
import { isTestBuild } from '@/lib/test-build';
import { useAppTheme } from '@/theme/theme-provider';

const points: { icon: IconName; title: string; text: string }[] = [
  {
    icon: 'heart',
    title: 'Not a medical device',
    text: 'Renoko helps you keep track of your medicines, readings and check-ups. It does not diagnose, treat or change doses.',
  },
  {
    icon: 'chat',
    title: 'The assistant is an AI',
    text: 'It gives general health information, not medical advice. Always check with a pharmacist or doctor.',
  },
  {
    icon: 'lock',
    title: 'Your data is private',
    text: 'Your health information is stored in your own account, sent securely, and never used for ads.',
  },
  {
    icon: 'phone',
    title: 'Emergency is always free',
    text: 'The emergency button works offline and without an account.',
  },
];

/** About Renoko: version and the plain-language promises shown in onboarding. */
export function AboutScreen() {
  const { colors, spacing } = useAppTheme();
  const version = Constants.expoConfig?.version ?? '1.0.0';

  return (
    <Screen title="About Renoko" back withTabBar={false}>
      <View accessible style={{ gap: spacing.xs }}>
        <AppText variant="section">Renoko</AppText>
        <AppText color="onSurfaceVariant">
          Version {version}
          {isTestBuild ? ' · Test build, use made-up details only' : ''}
        </AppText>
        <AppText style={{ marginTop: spacing.sm }}>
          Your health companion for medicine reminders, readings, check-ups and plain-language answers.
        </AppText>
      </View>

      <SectionTitle>Good to know</SectionTitle>
      <Card>
        {points.map((p, i) => (
          <View
            key={p.title}
            accessible
            accessibilityLabel={`${p.title}. ${p.text}`}
            style={[
              styles.row,
              {
                padding: spacing.lg,
                gap: spacing.md,
                borderBottomWidth: i < points.length - 1 ? StyleSheet.hairlineWidth : 0,
                borderBottomColor: colors.divider,
              },
            ]}>
            <Icon name={p.icon} size={22} color="primary" />
            <View style={[styles.flex, { gap: 2 }]}>
              <AppText weight="semibold">{p.title}</AppText>
              <AppText variant="secondary" color="onSurfaceVariant">
                {p.text}
              </AppText>
            </View>
          </View>
        ))}
      </Card>

      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.xl }}>
        Terms of use and the privacy policy will be added before Renoko is released.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'flex-start' },
  flex: { flex: 1 },
});
