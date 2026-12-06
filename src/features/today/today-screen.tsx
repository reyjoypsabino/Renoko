import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppearancePicker, appearanceLabel } from '@/components/appearance-picker';
import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { EmptyState } from '@/components/empty-state';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { MascotBanner } from '@/components/mascot-banner';
import { PlusBadge } from '@/components/plus-badge';
import { ProfileChip } from '@/components/profile-chip';
import { QuickLogTile } from '@/components/quick-log-tile';
import { Screen, SectionTitle } from '@/components/screen';
import { checkupSubtitle, upcomingCheckups } from '@/features/checkups/checkup-logic';
import { useAppointments } from '@/features/checkups/checkup-store';
import { weekSubtitle } from '@/features/summary/summary-logic';
import { useWeekSummary } from '@/features/summary/summary-store';
import { bpTodayLabel } from '@/features/vitals/vitals-logic';
import { displayName } from '@/lib/display-name';
import { useSession } from '@/lib/session';
import { useMedicineRecords, useVitalRecords } from '@/services/db/user-data';
import type { Dose } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

import { nextDose, scheduleSummary } from './dose-logic';
import { DoseRow } from './dose-row';
import { doseActions, useDoses } from './dose-store';
import { NextDoseCard } from './next-dose-card';
import { greetingText, greetingTitle } from './today-greeting';

/** Water is planned: the count lives only on this screen and is not saved yet. */
const WATER_GOAL = 8;

function todayLabel(date = new Date()) {
  return date.toLocaleDateString(undefined, { weekday: 'long', month: 'long', day: 'numeric' });
}

/** Figma iOS "today / populated" (19:3). Doses and check-ups come from Firestore (cached, works offline). */
export function TodayScreen() {
  const router = useRouter();
  const { spacing, colors, appearance } = useAppTheme();
  const [appearanceOpen, setAppearanceOpen] = useState(false);
  const doses = useDoses();
  const { user, profile } = useSession();
  const chip = displayName(profile?.firstName, user?.email);
  const [water, setWater] = useState(0);
  const medicines = useMedicineRecords();
  const week = useWeekSummary();
  const appointments = useAppointments();
  const vitals = useVitalRecords();
  const [now] = useState(() => new Date());
  const nextCheckup = upcomingCheckups(appointments, now)[0];

  const next = nextDose(doses);
  const openReminder = (id: string) =>
    router.navigate({ pathname: '/reminder/[doseId]', params: { doseId: id } });

  return (
    <Screen
      title="Today"
      subtitle={todayLabel()}
      toolbar={
        <ProfileChip name={chip.name} initial={chip.initial} onPress={() => router.push('/profile')} />
      }
      actions={
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Appearance: ${appearanceLabel(appearance)}`}
            accessibilityHint="Choose light, dark or the same as your phone"
            onPress={() => setAppearanceOpen(true)}
            hitSlop={10}
            style={styles.iconButton}>
            <Icon name="sun" size={24} color="primary" />
          </Pressable>
      }>
      <MascotBanner
        mascot="today"
        title={greetingTitle(now, profile?.firstName)}
        text={greetingText(doses, medicines.length > 0)}
        style={{ marginBottom: spacing.md }}
      />
      {next && (
        <NextDoseCard
          dose={next}
          onTaken={() => doseActions.take(next.id)}
          onSnooze={() => doseActions.snooze(next.id)}
          onSkip={() => doseActions.skip(next.id)}
        />
      )}

      <SectionTitle>{"Today's schedule"}</SectionTitle>
      {doses.length > 0 ? (
        <Card>
          <ScheduleHeader doses={doses} />
          {doses.map((dose) => (
            <DoseRow
              key={dose.id}
              dose={dose}
              onTakeNow={(d) => doseActions.take(d.id)}
              onOpen={dose.state === 'next' ? () => openReminder(dose.id) : undefined}
            />
          ))}
        </Card>
      ) : medicines.length === 0 ? (
        <EmptyState
          mascot="noMedicine"
          title="No medicines yet"
          text="Add your first medicine and Renoko will remind you when it is time to take it.">
          <Button
            label="Add medicine"
            icon="plus"
            block
            onPress={() => router.push('/scan')}
            accessibilityHint="Scan a prescription or choose a photo"
            style={{ marginTop: spacing.sm }}
          />
        </EmptyState>
      ) : (
        <EmptyState title="Nothing due today" text="None of your medicines are scheduled for today." />
      )}

      <SectionTitle>Quick log</SectionTitle>
      <View style={[styles.tiles, { gap: spacing.md }]}>
        <QuickLogTile
          icon="drop"
          label="Water"
          value={`${water} of ${WATER_GOAL} glasses`}
          note="Not saved yet"
          emphasized={water > 0}
          actionLabel="+1 glass"
          onAction={() => setWater((w) => w + 1)}
        />
        <QuickLogTile
          icon="heart"
          label="Blood pressure"
          value={bpTodayLabel(vitals, new Date())}
          actionLabel="Log now"
          onAction={() => router.navigate({ pathname: '/vitals/[type]', params: { type: 'blood-pressure' } })}
        />
      </View>

      <SectionTitle>Coming up</SectionTitle>
      <View style={{ backgroundColor: colors.background }}>
        {nextCheckup ? (
          <ListRow
            icon="calendar"
            title={`Check-up with ${nextCheckup.doctor}`}
            subtitle={checkupSubtitle(nextCheckup)}
            onPress={() => router.navigate({ pathname: '/meds', params: { tab: 'checkups' } })}
          />
        ) : (
          <ListRow
            icon="calendar"
            title="No check-ups yet"
            subtitle="Add your next doctor visit"
            onPress={() => router.navigate({ pathname: '/meds', params: { tab: 'checkups' } })}
          />
        )}
        {/* Built from the doses the user saved; hidden until they have a medicine. */}
        {medicines.length > 0 && (
          <ListRow
            icon="chart-bars"
            title="Your week"
            subtitle={weekSubtitle(week.days)}
            onPress={() => router.push('/summary')}
          />
        )}
      </View>

      <Card style={{ marginTop: spacing.xl, padding: spacing.lg, gap: spacing.sm }}>
        <PlusBadge />
        <AppText variant="section">Ask Renoko how you feel</AppText>
        <AppText color="onSurfaceVariant">
          Renoko Plus checks symptoms and explains prescriptions. Emergency tools stay free in Help.
        </AppText>
        <Button
          label="See what Renoko can do"
          variant="outlined"
          onPress={() => router.navigate('/ask')}
          style={{ marginTop: spacing.sm }}
        />
      </Card>
      <AppearancePicker visible={appearanceOpen} onClose={() => setAppearanceOpen(false)} />
    </Screen>
  );
}

/** Reminder mascot at the top of Today's schedule, with how many doses are taken. Decorative image. */
function ScheduleHeader({ doses }: { doses: Dose[] }) {
  const { colors, spacing } = useAppTheme();
  const { title, text } = scheduleSummary(doses);
  return (
    <View
      accessible
      accessibilityLabel={`${title}. ${text}`}
      style={[
        styles.scheduleHeader,
        { padding: spacing.md, gap: spacing.md, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: colors.divider },
      ]}>
      <Image
        source={require('@/assets/images/mascot/reminder.png')}
        style={styles.scheduleMascot}
        contentFit="contain"
        accessibilityIgnoresInvertColors
        accessible={false}
      />
      <View style={styles.flexOne}>
        <AppText variant="section">{title}</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {text}
        </AppText>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  scheduleHeader: { flexDirection: 'row', alignItems: 'center' },
  scheduleMascot: { width: 72, height: 84 },
  flexOne: { flex: 1 },
  tiles: { flexDirection: 'row' },
  iconButton: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
});
