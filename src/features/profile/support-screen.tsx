import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { Screen, SectionTitle } from '@/components/screen';
import { useAppTheme } from '@/theme/theme-provider';

// Answers describe what the app does today. Keep them in step with the features (CLAUDE.md: mark planned work
// as planned). Content needs review before launch.
const faqs: { q: string; a: string }[] = [
  {
    q: 'How do I add a medicine?',
    a: 'Go to Meds and scan your prescription or the medicine box. Check every detail, fix anything that is wrong, then save. Typing a medicine in by hand is coming later.',
  },
  {
    q: 'Why did I not get a reminder?',
    a: 'Check that reminders are on in Profile, under Notifications, and that the medicine has reminders turned on in Meds. Some phones stop apps in the background to save battery; allow Renoko to run in your battery settings.',
  },
  {
    q: 'Does Renoko change my doses?',
    a: 'No. Renoko only reminds you of the schedule you or your doctor set. Ask your doctor or pharmacist before changing any medicine.',
  },
  {
    q: 'Is the AI assistant a doctor?',
    a: 'No. It is an AI that gives general health information. It does not diagnose. For anything worrying, contact a pharmacist, doctor or local health service.',
  },
  {
    q: 'Does Emergency work without internet?',
    a: 'Yes. The emergency call button, the emergency number for your region and the first-aid guides work offline and without signing in.',
  },
  {
    q: 'Who can see my health information?',
    a: 'Only you. It is stored in your private account. Renoko does not sell it or use it for ads. You can turn AI help off in Profile, under Privacy.',
  },
  {
    q: 'How do I add my readings?',
    a: 'Go to Vitals and tap Add. Choose blood pressure, blood sugar, weight, heart rate or blood oxygen, then type the number from your device.',
  },
];

/** Help and support: common questions, and where to go for urgent help. */
export function SupportScreen() {
  const router = useRouter();
  const { colors, spacing } = useAppTheme();
  const [open, setOpen] = useState<number>();

  return (
    <Screen title="Help and support" back withTabBar={false}>
      <Card style={{ padding: spacing.lg, gap: spacing.md, borderColor: colors.critical }}>
        <View style={[styles.row, { gap: spacing.sm }]}>
          <Icon name="alert" size={22} color="critical" />
          <AppText variant="section" style={styles.flex}>
            Need help right now?
          </AppText>
        </View>
        <AppText>For a health emergency, call your local emergency number. Do not wait for an answer here.</AppText>
        <Button label="Go to Emergency help" variant="emergency" icon="phone" block onPress={() => router.push('/help')} />
      </Card>

      <SectionTitle>Common questions</SectionTitle>
      <Card>
        {faqs.map((f, i) => {
          const expanded = open === i;
          return (
            <View key={f.q} style={i < faqs.length - 1 ? { borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: colors.divider } : undefined}>
              <Pressable
                onPress={() => setOpen(expanded ? undefined : i)}
                accessibilityRole="button"
                accessibilityState={{ expanded }}
                accessibilityLabel={f.q}
                style={[styles.question, { paddingHorizontal: spacing.lg, gap: spacing.md }]}>
                <AppText weight="semibold" style={styles.flex}>
                  {f.q}
                </AppText>
                <Icon name={expanded ? 'minus' : 'plus'} size={20} color="onSurface" />
              </Pressable>
              {expanded && (
                <AppText color="onSurfaceVariant" style={{ paddingHorizontal: spacing.lg, paddingBottom: spacing.lg }}>
                  {f.a}
                </AppText>
              )}
            </View>
          );
        })}
      </Card>

      <SectionTitle>Contact us</SectionTitle>
      <AppText color="onSurfaceVariant">
        A way to message the Renoko team from the app is coming later. Please do not send health details by email or
        chat to anyone claiming to be Renoko support.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  question: { minHeight: 64, flexDirection: 'row', alignItems: 'center' },
});
