import { Image } from 'expo-image';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { ListRow } from '@/components/list-row';
import { Screen } from '@/components/screen';
import { useAppTheme } from '@/theme/theme-provider';

import { SNOOZE_MINUTES } from '../today/dose-logic';
import { doseActions, useDoses } from '../today/dose-store';

const doneLabel = { taken: 'You already marked this dose as taken.', skipped: 'You skipped this dose.' } as const;

/**
 * Figma iOS "meds / r-due" (21:385): the full-screen reminder for one dose.
 * Opened from Today now; PLANNED: a reminder notification opens renoko://reminder/{doseId}.
 * The notification itself only says "You have a reminder"; the medicine shows here, after the app opens.
 */
export function DoseReminderScreen() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const { doseId } = useLocalSearchParams<{ doseId: string }>();
  const dose = useDoses().find((d) => d.id === doseId);

  if (!dose) {
    return (
      <Screen title="Reminder" back>
        <AppText color="onSurfaceVariant">This reminder is no longer available.</AppText>
      </Screen>
    );
  }

  const open = dose.state === 'next' || dose.state === 'upcoming' || dose.state === 'missed';
  const act = (fn: (id: string) => void) => () => {
    fn(dose.id);
    router.back();
  };

  return (
    <Screen title="Reminder" back>
      <View style={{ gap: spacing.md }}>
        <View style={styles.hero}>
          <Image
            source={require('@/assets/images/mascot/reminder.png')}
            style={styles.mascot}
            contentFit="contain"
            accessibilityIgnoresInvertColors
            accessible={false}
          />
          <AppText variant="title" accessibilityRole="header" style={styles.center}>
            Time for your medicine
          </AppText>
          <AppText color="onSurfaceVariant" style={styles.center} accessibilityLiveRegion="polite">
            {dose.snoozedUntil ? `Due ${dose.timeLabel}. Snoozed until ${dose.snoozedUntil}.` : `Due ${dose.timeLabel}`}
          </AppText>
        </View>

        <Card style={{ marginTop: spacing.md }}>
          <ListRow
            icon="pill"
            title={dose.medicineName}
            subtitle={dose.instructions}
            chevron={false}
            divider={false}
          />
        </Card>

        {open ? (
          <>
            <Button label="I took it" block onPress={act(doseActions.take)} />
            {dose.state !== 'missed' && (
              <Button
                label={`Remind me in ${SNOOZE_MINUTES} minutes`}
                variant="outlined"
                block
                onPress={act(doseActions.snooze)}
              />
            )}
            {dose.state !== 'missed' && (
              <Button label="Skip this dose" variant="text" block onPress={act(doseActions.skip)} />
            )}
          </>
        ) : (
          <AppText color="onSurfaceVariant" style={styles.center} accessibilityLiveRegion="polite">
            {dose.state === 'taken' ? doneLabel.taken : doneLabel.skipped}
          </AppText>
        )}

        <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.sm }}>
          Renoko only reminds you. It does not check your medicine. Not sure about a dose, or running late? Ask your
          pharmacist or doctor.
        </AppText>
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  hero: { alignItems: 'center', gap: 4 },
  // Figma 200 x 224; the 800 x 940 artwork keeps its ratio.
  mascot: { width: 200, height: 235 },
  center: { textAlign: 'center' },
});
