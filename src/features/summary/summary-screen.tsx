import { useLocalSearchParams, useRouter } from 'expo-router';
import { useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { EmptyState } from '@/components/empty-state';
import { Icon, type IconName } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { ProfileChip } from '@/components/profile-chip';
import { ProgressBar } from '@/components/progress-bar';
import { Screen, SectionTitle } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import { checkupSubtitle, upcomingCheckups } from '@/features/checkups/checkup-logic';
import { useAppointments } from '@/features/checkups/checkup-store';
import { displayName } from '@/lib/display-name';
import { useSession } from '@/lib/session';
import { useMedicineRecords, useVitalRecords } from '@/services/db/user-data';
import type { ColorToken } from '@/theme/tokens';
import { useAppTheme } from '@/theme/theme-provider';

import { ReadingSummaryCard } from './reading-summary-card';
import { ShareSheet, type SummaryPeriod } from './share-sheet';
import { buildReadingSummaries, dayCaption, dayStatus, weekTotals, type DayStatus } from './summary-logic';
import { useWeekSummary } from './summary-store';

const statusLook: Record<DayStatus, { icon: IconName; color: ColorToken; legend: string }> = {
  'all-taken': { icon: 'check', color: 'success', legend: 'All taken' },
  missed: { icon: 'alert', color: 'error', legend: 'Missed' },
  skipped: { icon: 'minus', color: 'onSurfaceVariant', legend: 'Skipped' },
  pending: { icon: 'clock', color: 'onSurfaceVariant', legend: 'Not all due yet' },
  none: { icon: 'calendar', color: 'onSurfaceVariant', legend: 'None due' },
};

/** Figma iOS "summary / default" (23:2). Built from the doses, readings and check-ups the user saved. */
export function SummaryScreen() {
  const router = useRouter();
  const { share } = useLocalSearchParams<{ share?: string }>();
  const { colors, radius, spacing } = useAppTheme();
  const [period, setPeriod] = useState<SummaryPeriod>('7d');
  const [sharing, setSharing] = useState(share === '1');
  const { user, profile } = useSession();
  const chip = displayName(profile?.firstName, user?.email);
  const medicines = useMedicineRecords();
  const vitals = useVitalRecords();
  const appointments = useAppointments();
  const week = useWeekSummary();
  const [now] = useState(() => new Date());
  const targets = profile?.targets;
  const readings = useMemo(() => buildReadingSummaries(vitals, targets, now), [vitals, targets, now]);
  const totals = weekTotals(week.days);
  const appointment = upcomingCheckups(appointments, now)[0];
  const refill = medicines
    .filter((m) => m.pillsLeft !== undefined)
    .sort((a, b) => (a.pillsLeft ?? 0) - (b.pillsLeft ?? 0))[0];
  const hasMedicines = medicines.length > 0;
  const isEmpty = !hasMedicines && readings.length === 0;

  return (
    <Screen
      title="Your week"
      back
      actions={<ProfileChip name={chip.name} initial={chip.initial} onPress={() => router.push('/profile')} />}>
      <SegmentedControl
        options={[
          { value: '7d', label: 'Last 7 days' },
          { value: '4w', label: 'Last 4 weeks' },
        ]}
        value={period}
        onChange={setPeriod}
      />

      {period === '4w' ? (
        <View style={{ marginTop: spacing.md }}>
          <Banner kind="info" text="The 4-week view is planned. For now, this page shows the last 7 days." />
        </View>
      ) : isEmpty ? (
        <View style={{ marginTop: spacing.md }}>
          <EmptyState
            title="Nothing to show yet"
            text="Add a medicine or a reading. Your week will show here: which doses you took, and your readings.">
            <Button
              label="Add medicine"
              icon="plus"
              block
              onPress={() => router.push('/scan')}
              accessibilityHint="Scan a prescription or choose a photo"
              style={{ marginTop: spacing.sm }}
            />
          </EmptyState>
        </View>
      ) : (
        <>
          {hasMedicines && (
            <>
              <View
                accessible
                accessibilityLabel={
                  totals.due === 0
                    ? 'Medicines, last 7 days: no doses due yet.'
                    : `Medicines, last 7 days: ${totals.taken} of ${totals.due} doses taken. ${totals.notTaken} not taken.`
                }
                style={{
                  marginTop: spacing.md,
                  backgroundColor: colors.primaryContainer,
                  borderRadius: radius.lg,
                  padding: spacing.lg,
                  gap: spacing.sm,
                }}>
                <AppText variant="secondary" weight="semibold" color="onPrimaryContainer">
                  Medicines · last 7 days
                </AppText>
                <AppText variant="title" color="onPrimaryContainer">
                  {totals.due === 0 ? 'No doses due yet' : `${totals.taken} of ${totals.due} doses taken`}
                </AppText>
                {totals.due > 0 && <ProgressBar value={totals.ratio} label="Doses taken" track="surface" />}
                <AppText color="onPrimaryContainer">
                  {totals.due === 0
                    ? 'Your first doses will be counted here.'
                    : totals.notTaken === 0
                      ? 'Every dose taken.'
                      : `${totals.notTaken} not taken. They are listed below.`}
                </AppText>
              </View>

              <SectionTitle>Day by day</SectionTitle>
              <Card style={{ padding: spacing.md, gap: spacing.md }}>
                <View style={styles.days}>
                  {week.days.map((d) => {
                    const look = statusLook[dayStatus(d)];
                    const caption = dayCaption(d);
                    return (
                      <View
                        key={d.day}
                        accessible
                        accessibilityLabel={`${d.day}: ${look.legend}, ${caption}`}
                        style={[styles.day, { gap: spacing.xs }]}>
                        <AppText variant="label" align="center">
                          {d.day}
                        </AppText>
                        <Icon name={look.icon} size={24} color={look.color} />
                        <AppText variant="label" align="center">
                          {caption}
                        </AppText>
                      </View>
                    );
                  })}
                </View>
                <View
                  style={[styles.legend, { columnGap: spacing.lg, rowGap: spacing.xs }]}
                  accessibilityElementsHidden
                  importantForAccessibility="no-hide-descendants">
                  {(Object.keys(statusLook) as DayStatus[]).map((k) => (
                    <View key={k} style={[styles.row, { gap: spacing.sm }]}>
                      <Icon name={statusLook[k].icon} size={16} color={statusLook[k].color} />
                      <AppText variant="secondary" color="onSurfaceVariant">
                        {statusLook[k].legend}
                      </AppText>
                    </View>
                  ))}
                </View>
              </Card>

              {week.notTaken.length > 0 && (
                <>
                  <SectionTitle>Not taken</SectionTitle>
                  <Card>
                    {week.notTaken.map((n, i) => (
                      <View
                        key={n.id}
                        accessible
                        accessibilityLabel={`${n.medicineName}, ${n.whenLabel}, ${n.state === 'missed' ? 'missed' : 'you skipped it'}`}
                        style={[
                          styles.row,
                          {
                            padding: spacing.lg,
                            gap: spacing.md,
                            borderBottomWidth: i < week.notTaken.length - 1 ? StyleSheet.hairlineWidth : 0,
                            borderBottomColor: colors.divider,
                          },
                        ]}>
                        <View style={styles.flex}>
                          <AppText>{n.medicineName}</AppText>
                          <AppText variant="secondary" color="onSurfaceVariant">
                            {n.whenLabel}
                          </AppText>
                        </View>
                        <View style={[styles.row, { gap: spacing.xs }]}>
                          <Icon
                            name={n.state === 'missed' ? 'alert' : 'minus'}
                            size={18}
                            color={n.state === 'missed' ? 'error' : 'onSurfaceVariant'}
                          />
                          <AppText
                            variant="secondary"
                            weight="semibold"
                            color={n.state === 'missed' ? 'error' : 'onSurfaceVariant'}>
                            {n.state === 'missed' ? 'Missed' : 'You skipped it'}
                          </AppText>
                        </View>
                      </View>
                    ))}
                  </Card>
                  <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.md }}>
                    Missing a dose happens. If it keeps happening with one medicine, a pharmacist or doctor can help.
                  </AppText>
                </>
              )}

              {week.byMedicine.length > 0 && (
                <>
                  <SectionTitle>By medicine</SectionTitle>
                  <Card style={{ padding: spacing.lg, gap: spacing.lg }}>
                    {week.byMedicine.map((m) => (
                      <View key={m.name} style={{ gap: spacing.xs }}>
                        <AppText>{m.name}</AppText>
                        <View style={[styles.row, { gap: spacing.md }]}>
                          <View style={styles.flex}>
                            <ProgressBar value={m.taken / m.due} label={`${m.name}: ${m.taken} of ${m.due} taken`} />
                          </View>
                          <AppText weight="semibold">
                            {m.taken} of {m.due}
                          </AppText>
                        </View>
                      </View>
                    ))}
                  </Card>
                </>
              )}
            </>
          )}

          <SectionTitle>Readings</SectionTitle>
          {readings.length > 0 ? (
            <View style={{ gap: spacing.md }}>
              {readings.map((r) => (
                <ReadingSummaryCard
                  key={r.type}
                  summary={r}
                  onPress={() => router.navigate({ pathname: '/vitals/[type]', params: { type: r.type } })}
                />
              ))}
            </View>
          ) : (
            <AppText color="onSurfaceVariant">No readings in the last 7 days.</AppText>
          )}
        </>
      )}

      {(appointment || refill) && (
        <>
          <SectionTitle>Coming up</SectionTitle>
          <Card>
            {appointment && (
              <ListRow
                icon="calendar"
                title={`Check-up with ${appointment.doctor}`}
                subtitle={checkupSubtitle(appointment)}
                onPress={() => router.navigate({ pathname: '/meds', params: { tab: 'checkups' } })}
                divider={!!refill}
              />
            )}
            {refill && (
              <ListRow
                icon="pill"
                title={refill.name}
                subtitle={`${refill.pillsLeft} left`}
                onPress={() => router.navigate({ pathname: '/meds/[id]', params: { id: refill.id } })}
                divider={false}
              />
            )}
          </Card>
        </>
      )}

      {!isEmpty && (
        <View style={{ marginTop: spacing.md }}>
          <ListRow
            icon="share"
            title="Share a summary with my doctor"
            subtitle="Make a PDF of this period"
            onPress={() => setSharing(true)}
          />
        </View>
      )}

      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.lg }}>
        Renoko shows your records. It does not diagnose. Your target ranges are set by you and your doctor.
      </AppText>

      <ShareSheet key={period} visible={sharing} onClose={() => setSharing(false)} initialPeriod={period} />
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  days: { flexDirection: 'row', justifyContent: 'space-between' },
  day: { flex: 1, alignItems: 'center' },
  legend: { flexDirection: 'row', flexWrap: 'wrap' },
});
