import { useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon, type IconName } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { Tag } from '@/components/tag';
import { healthAppName } from '@/lib/health-platform';
import { useAppTheme } from '@/theme/theme-provider';

type Planned = { key: string; icon: IconName; title: string; text: string };

// What each row will do once device sync is built. Shown when the row is tapped.
const planned: Planned[] = [
  {
    key: 'health-app',
    icon: 'refresh',
    title: healthAppName,
    text: `Renoko will read readings your watch or phone saves to ${healthAppName}, such as heart rate, steps and blood oxygen. You will choose what Renoko can read, and can stop at any time.`,
  },
  {
    key: 'bp-cuff',
    icon: 'device',
    title: 'Blood pressure cuff',
    text: 'Renoko will connect to Bluetooth blood pressure cuffs, so each reading is saved without typing.',
  },
  {
    key: 'watches',
    icon: 'watch',
    title: 'Which watches work?',
    text: `Any watch that saves to ${healthAppName} will work, because Renoko reads from there. Renoko will not connect to a watch directly.`,
  },
];

/**
 * Figma iOS "devices / devices" (22:416). Device sync (HealthKit / Health Connect, Bluetooth cuffs) is
 * PLANNED: every row opens and says "Not yet available", and points to adding readings by hand.
 */
export function DevicesScreen() {
  const router = useRouter();
  const { spacing } = useAppTheme();
  const [open, setOpen] = useState<Planned>();

  const addByHand = () => {
    setOpen(undefined);
    router.push('/vitals');
  };

  return (
    <Screen title="Connected devices" back>
      <Card style={{ padding: spacing.lg, gap: spacing.md }} accessible accessibilityLabel="Not yet available. Connecting devices is coming later. For now, add your readings by hand in Vitals.">
        <View style={[styles.row, { gap: spacing.sm }]}>
          <Icon name="clock" size={22} color="primary" />
          <AppText variant="section" style={styles.flex}>
            Not yet available
          </AppText>
        </View>
        <AppText color="onSurfaceVariant">
          Connecting a watch, health app or blood pressure cuff is coming later. For now, add your readings by hand.
        </AppText>
      </Card>
      <Button label="Add a reading by hand" icon="plus" block style={{ marginTop: spacing.md }} onPress={addByHand} />

      <SectionTitle>Health apps</SectionTitle>
      <Card>
        <ListRow
          icon="refresh"
          title={healthAppName}
          subtitle="Not yet available"
          onPress={() => setOpen(planned[0])}
          divider={false}
        />
      </Card>

      <SectionTitle>Bluetooth devices</SectionTitle>
      <Card>
        <ListRow
          icon="device"
          title="Add a blood pressure cuff"
          subtitle="Not yet available"
          onPress={() => setOpen(planned[1])}
          divider={false}
        />
      </Card>

      <SectionTitle>Watches</SectionTitle>
      <Card>
        <ListRow
          icon="watch"
          title="Which watches work?"
          subtitle="Not yet available"
          onPress={() => setOpen(planned[2])}
          divider={false}
        />
      </Card>

      <BottomSheet visible={open !== undefined} title={open?.title ?? ''} onClose={() => setOpen(undefined)}>
        <View style={[styles.row, { justifyContent: 'flex-start' }]}>
          <Tag label="Not yet available" />
        </View>
        <AppText>{open?.text}</AppText>
        <AppText color="onSurfaceVariant">Until then, you can add readings by hand in Vitals.</AppText>
        <Button label="Add a reading by hand" icon="plus" block onPress={addByHand} />
        <Button label="Close" variant="text" onPress={() => setOpen(undefined)} style={{ alignSelf: 'center' }} />
      </BottomSheet>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
});
