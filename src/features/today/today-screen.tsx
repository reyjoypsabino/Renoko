import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { PlusBadge } from '@/components/plus-badge';
import { ProfileChip } from '@/components/profile-chip';
import { QuickLogTile } from '@/components/quick-log-tile';
import { Screen, SectionTitle } from '@/components/screen';
import { checkupSubtitle, upcomingCheckups } from '@/features/checkups/checkup-logic';
import { useAppointments } from '@/features/checkups/checkup-store';
import { sampleDoses, sampleProfile, sampleUpcoming, sampleWater } from '@/data/mock';
import type { Dose } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

import { markTaken, nextDose, skipDose, snoozeDose } from './dose-logic';
import { DoseRow } from './dose-row';
import { NextDoseCard } from './next-dose-card';

function todayLabel(date = new Date()) {
  return date.toLocaleDateString(undefined, { weekday: 'long', month: 'long', day: 'numeric' });
}

/** Figma iOS "today / populated" (19:3). Uses sample data until Firestore is wired up. */
export function TodayScreen() {
  const router = useRouter();
  const { spacing, colors } = useAppTheme();
  const [doses, setDoses] = useState<Dose[]>(sampleDoses);
  const [water, setWater] = useState(sampleWater.glasses);
  const appointments = useAppointments();
  const [now] = useState(() => new Date());
  const nextCheckup = upcomingCheckups(appointments, now)[0];

  // In memory until Firestore is wired up; the rules live in dose-logic.ts (tested).
  const take = (id: string) => setDoses((list) => markTaken(list, id, new Date()));
  const next = nextDose(doses);

  return (
    <Screen
      title="Today"
      subtitle={todayLabel()}
      toolbar={
        <ProfileChip name={sampleProfile.name} initial={sampleProfile.initial} onPress={() => router.push('/profile')} />
      }
      actions={
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Display settings"
            hitSlop={10}
            style={styles.iconButton}>
            <Icon name="sun" size={24} color="primary" />
          </Pressable>
      }>
      {next && (
        <NextDoseCard
          dose={next}
          onTaken={() => take(next.id)}
          onSnooze={() => setDoses((list) => snoozeDose(list, next.id, new Date()))}
          onSkip={() => setDoses((list) => skipDose(list, next.id))}
        />
      )}

      <SectionTitle>{"Today's schedule"}</SectionTitle>
      <Card>
        {doses.map((dose) => (
          <DoseRow key={dose.id} dose={dose} onTakeNow={(d) => take(d.id)} />
        ))}
      </Card>

      <SectionTitle>Quick log</SectionTitle>
      <View style={[styles.tiles, { gap: spacing.md }]}>
        <QuickLogTile
          icon="drop"
          label="Water"
          value={`${water} of ${sampleWater.goal} glasses`}
          emphasized
          actionLabel="+1 glass"
          onAction={() => setWater((w) => w + 1)}
        />
        <QuickLogTile
          icon="heart"
          label="Blood pressure"
          value="Not logged today"
          actionLabel="Log now"
          onAction={() => router.navigate({ pathname: '/vitals/[type]', params: { type: 'blood-pressure' } })}
        />
      </View>

      <SectionTitle>Coming up</SectionTitle>
      <View style={{ backgroundColor: colors.background }}>
        {nextCheckup && (
          <ListRow
            icon="calendar"
            title={`Check-up with ${nextCheckup.doctor}`}
            subtitle={checkupSubtitle(nextCheckup)}
            onPress={() => router.navigate({ pathname: '/meds', params: { tab: 'checkups' } })}
          />
        )}
        {sampleUpcoming.map((item) => (
          <ListRow
            key={item.id}
            icon={item.kind === 'appointment' ? 'calendar' : 'chart-bars'}
            title={item.title}
            subtitle={item.subtitle}
            onPress={item.kind === 'weekly-summary' ? () => router.push('/summary') : () => {}}
          />
        ))}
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
    </Screen>
  );
}

const styles = StyleSheet.create({
  tiles: { flexDirection: 'row' },
  iconButton: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
});
