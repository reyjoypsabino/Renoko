import { Image } from 'expo-image';
import { useRouter } from 'expo-router';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen } from '@/components/screen';
import { sampleDevices, sampleSyncedVitals, sampleVitals } from '@/data/mock';
import { healthAppName } from '@/lib/health-platform';
import { useAppTheme } from '@/theme/theme-provider';

import { VitalCard } from './vital-card';

/** Figma iOS "vitals / default" (22:2). */
export function VitalsScreen() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const allInTarget = sampleVitals.every((v) => v.inTarget !== false);
  const connected = sampleDevices.healthApp.connected;

  return (
    <Screen
      title="Vitals"
      toolbar={
        <>
          <View />
          <Button
            label="Add"
            icon="plus"
            onPress={() => router.push({ pathname: '/vitals/[type]', params: { type: 'blood-pressure' } })}
            accessibilityHint="Add a reading"
          />
        </>
      }>
      {connected ? (
        <>
          <ListRow
            icon="refresh"
            title={healthAppName}
            subtitle={`Synced ${sampleDevices.healthApp.lastSync}`}
            onPress={() => router.push('/vitals/devices')}
          />
          <View style={{ gap: spacing.md, marginTop: spacing.md }}>
            {sampleSyncedVitals.map((reading) => (
              <VitalCard
                key={reading.type}
                reading={reading}
                onPress={() => router.push({ pathname: '/vitals/[type]', params: { type: reading.type } })}
              />
            ))}
          </View>
        </>
      ) : (
        <>
      {allInTarget && (
        <Card style={{ padding: spacing.md, gap: spacing.sm }}>
          <Image
            source={require('@/assets/images/mascot/vitals-good.png')}
            style={styles.mascot}
            contentFit="contain"
            accessibilityIgnoresInvertColors
            accessible={false}
          />
          <View style={[styles.row, { gap: spacing.sm }]}>
            <Icon name="check-circle" size={20} color="success" />
            <AppText weight="bold" color="success">
              All in your target range
            </AppText>
          </View>
          <AppText variant="secondary" color="onSurfaceVariant">
            Your latest readings are all inside the ranges you and your doctor set. Renoko does not diagnose. Keep
            following your doctor’s advice.
          </AppText>
        </Card>
      )}

      <View style={{ marginTop: spacing.md }}>
        <ListRow
          icon="watch"
          title="Connect a watch or health app"
          subtitle="Add readings automatically"
          onPress={() => router.push('/vitals/devices')}
        />
      </View>

      <View style={{ gap: spacing.md, marginTop: spacing.xl }}>
        {sampleVitals.map((reading) => (
          <VitalCard
            key={reading.type}
            reading={reading}
            onPress={() => router.push({ pathname: '/vitals/[type]', params: { type: reading.type } })}
          />
        ))}
      </View>
        </>
      )}

      <Card style={{ marginTop: spacing.xl }}>
        <ListRow icon="chart-bars" title="See your week" subtitle="Doses taken and readings, last 7 days" onPress={() => router.navigate('/summary')} />
        <ListRow
          icon="share"
          title="Share readings with my doctor"
          subtitle="Make a PDF of the last 30 days"
          onPress={() => router.navigate({ pathname: '/summary', params: { share: '1' } })}
          divider={false}
        />
      </Card>

      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.xl }}>
        Renoko shows your readings. It does not diagnose. Your target ranges are set by you and your doctor.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  mascot: { width: 200, height: 208, alignSelf: 'center' },
  row: { flexDirection: 'row', alignItems: 'center' },
});
