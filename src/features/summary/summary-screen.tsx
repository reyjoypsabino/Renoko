import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BackButton } from '@/components/back-button';
import { Banner } from '@/components/banner';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { ProfileChip } from '@/components/profile-chip';
import { ProgressBar } from '@/components/progress-bar';
import { Screen, SectionTitle } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import { sampleMedicines, sampleProfile, sampleUpcoming } from '@/data/mock';
import type { ColorToken } from '@/theme/tokens';
import { useAppTheme } from '@/theme/theme-provider';

import { ReadingSummaryCard } from './reading-summary-card';
import { ShareSheet, type SummaryPeriod } from './share-sheet';
import { sampleByMedicine, sampleNotTaken, sampleReadingSummaries, sampleWeek } from './summary-data';
import { dayCaption, dayStatus, weekTotals, type DayStatus } from './summary-logic';

const statusLook: Record<DayStatus, { icon: IconName; color: ColorToken; legend: string }> = {
  'all-taken': { icon: 'check', color: 'success', legend: 'All taken' },
  missed: { icon: 'alert', color: 'error', legend: 'Missed' },
  skipped: { icon: 'minus', color: 'onSurfaceVariant', legend: 'Skipped' },
  pending: { icon: 'clock', color: 'onSurfaceVariant', legend: 'Not all due yet' },
};

/** Figma iOS "summary / default" (23:2). Sample data until dose history is stored in Firestore. */
export function SummaryScreen() {
  const router = useRouter();
  const { share } = useLocalSearchParams<{ share?: string }>();
  const { colors, radius, spacing } = useAppTheme();
  const [period, setPeriod] = useState<SummaryPeriod>('7d');
  const [sharing, setSharing] = useState(share === '1');
  const totals = weekTotals(sampleWeek);
  const refill = sampleMedicines.find((m) => m.pillsLeft !== undefined);
  const appointment = sampleUpcoming.find((u) => u.kind === 'appointment');

  return (
    <Screen
      title="Your week"
      toolbar={
        <>
          <BackButton />
          <ProfileChip name={sampleProfile.name} initial={sampleProfile.initial} onPress={() => router.push('/profile')} />
        </>
      }>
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
          <Banner kind="info" text="The 4-week view will show once your history is saved to your account. Sample data covers 7 days." />
        </View>
      ) : (
        <>
          <View
            accessible
            accessibilityLabel={`Medicines, last 7 days: ${totals.taken} of ${totals.due} doses taken. ${totals.notTaken} not taken.`}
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
              {totals.taken} of {totals.due} doses taken
            </AppText>
            <ProgressBar value={totals.ratio} label="Doses taken" track="surface" />
            <AppText color="onPrimaryContainer">
              {totals.notTaken === 0 ? 'Every dose taken.' : `${totals.notTaken} not taken. They are listed below.`}
            </AppText>
          </View>

          <SectionTitle>Day by day</SectionTitle>
          <Card style={{ padding: spacing.md, gap: spacing.md }}>
            <View style={styles.days}>
              {sampleWeek.map((d) => {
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
            <View style={[styles.legend, { columnGap: spacing.lg, rowGap: spacing.xs }]} accessibilityElementsHidden importantForAccessibility="no-hide-descendants">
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

          <SectionTitle>Not taken</SectionTitle>
          <Card>
            {sampleNotTaken.map((n, i) => (
              <View
                key={n.id}
                accessible
                accessibilityLabel={`${n.medicineName}, ${n.whenLabel}, ${n.state === 'missed' ? 'missed' : 'you skipped it'}`}
                style={[
                  styles.row,
                  {
                    padding: spacing.lg,
                    gap: spacing.md,
                    borderBottomWidth: i < sampleNotTaken.length - 1 ? StyleSheet.hairlineWidth : 0,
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
                  <Icon name={n.state === 'missed' ? 'alert' : 'minus'} size={18} color={n.state === 'missed' ? 'error' : 'onSurfaceVariant'} />
                  <AppText variant="secondary" weight="semibold" color={n.state === 'missed' ? 'error' : 'onSurfaceVariant'}>
                    {n.state === 'missed' ? 'Missed' : 'You skipped it'}
                  </AppText>
                </View>
              </View>
            ))}
          </Card>
          <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.md }}>
            Missing a dose happens. If it keeps happening with one medicine, a pharmacist or doctor can help.
          </AppText>

          <SectionTitle>By medicine</SectionTitle>
          <Card style={{ padding: spacing.lg, gap: spacing.lg }}>
            {sampleByMedicine.map((m) => (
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

          <SectionTitle>Readings</SectionTitle>
          <View style={{ gap: spacing.md }}>
            {sampleReadingSummaries.map((s) => (
              <ReadingSummaryCard
                key={s.type}
                summary={s}
                onPress={() => router.navigate({ pathname: '/vitals/[type]', params: { type: s.type } })}
              />
            ))}
          </View>
          <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.md }}>
            Watch blood pressure estimates and heart rate during exercise are not counted.
          </AppText>
        </>
      )}

      <SectionTitle>Coming up</SectionTitle>
      <Card>
        {appointment && (
          <ListRow icon="calendar" title={appointment.title} subtitle="Thu, Oct 15 · 9:30 am" onPress={() => {}} />
        )}
        {refill && (
          <ListRow
            icon="pill"
            title={refill.name}
            subtitle={`${refill.pillsLeft} left · about ${refill.pillsLeft} days · refill reminder on`}
            onPress={() => router.navigate({ pathname: '/meds/[id]', params: { id: refill.id } })}
            divider={false}
          />
        )}
      </Card>

      <View style={{ marginTop: spacing.md }}>
        <ListRow
          icon="share"
          title="Share a summary with my doctor"
          subtitle="Make a PDF of this period"
          onPress={() => setSharing(true)}
        />
      </View>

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
