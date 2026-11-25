import { BackButton } from '@/components/back-button';
import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { sampleDevices } from '@/data/mock';
import { healthAppName } from '@/lib/health-platform';
import { useAppTheme } from '@/theme/theme-provider';

/**
 * Figma iOS "devices / devices" (22:416). Watches are read through the phone's health app;
 * HealthKit / Health Connect and Bluetooth are not wired up yet, so this shows sample state.
 */
export function DevicesScreen() {
  const { spacing } = useAppTheme();
  const { healthApp, bluetooth } = sampleDevices;

  return (
    <Screen title="Connected devices" toolbar={<BackButton />}>
      <SectionTitle>Health apps</SectionTitle>
      <Card>
        <ListRow
          icon="refresh"
          title={healthAppName}
          subtitle={healthApp.connected ? `Connected · Synced ${healthApp.lastSync}` : 'Not connected'}
          onPress={() => {}}
          divider={false}
        />
      </Card>
      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.md }}>
        Your watch saves to {healthAppName}, and Renoko reads from there. Renoko cannot connect to a watch directly.
      </AppText>

      <SectionTitle>Bluetooth devices</SectionTitle>
      <Card>
        {bluetooth.map((d) => (
          <ListRow key={d.name} icon="device" title={d.name} subtitle={`${d.kind} · paired`} onPress={() => {}} />
        ))}
        <ListRow icon="plus" title="Add a blood pressure cuff" onPress={() => {}} chevron={false} divider={false} />
      </Card>
      <Button label="Which watches work?" variant="outlined" block style={{ marginTop: spacing.md }} />
    </Screen>
  );
}
