import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BackButton } from '@/components/back-button';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { sampleEmergencyInfo } from '@/data/mock';
import { getEmergencyNumber, getRegion } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

/**
 * Figma iOS "profile / emergency" (22:377). This info must stay on the device and work
 * offline with no sign-in (CLAUDE.md safety rules); it is PHI, so never log it.
 */
export function EmergencyInfoScreen() {
  const { spacing } = useAppTheme();
  const info = sampleEmergencyInfo;
  const region = getRegion();
  const regionName = region ? (new Intl.DisplayNames(undefined, { type: 'region' }).of(region) ?? region) : 'Unknown';

  return (
    <Screen title="Emergency" toolbar={<BackButton />} withTabBar={false}>
      <SectionTitle>Emergency number</SectionTitle>
      <Card>
        <ListRow
          title="Region"
          subtitle={`${regionName} · ${getEmergencyNumber()}. Saved on this phone, works offline`}
          onPress={() => {}}
          divider={false}
        />
      </Card>

      <SectionTitle>Emergency contacts</SectionTitle>
      <Card>
        {info.contacts.map((c) => (
          <ListRow key={c.name} initial={c.name[0]} title={c.name} subtitle={`${c.relation} · ${c.phone}`} onPress={() => {}} />
        ))}
        <ListRow icon="plus" title="Add a contact" onPress={() => {}} chevron={false} divider={false} />
      </Card>
      <Button label="Preview the emergency text" variant="outlined" block style={{ marginTop: spacing.md }} />

      <SectionTitle>Medical info (optional)</SectionTitle>
      <Card style={[styles.row, { padding: spacing.lg }]}>
        <View style={[styles.flex, { gap: spacing.sm }]}>
          {[
            ['Allergies', info.allergies],
            ['Conditions', info.conditions],
            ['Blood type', info.bloodType],
          ].map(([label, value]) => (
            <View key={label} accessible accessibilityLabel={`${label}: ${value}`}>
              <AppText variant="secondary" color="onSurfaceVariant">
                {label}
              </AppText>
              <AppText>{value}</AppText>
            </View>
          ))}
        </View>
        <Pressable accessibilityRole="button" accessibilityLabel="Edit medical info" hitSlop={10} style={styles.edit}>
          <Icon name="edit" size={20} color="onSurface" />
        </Pressable>
      </Card>
      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.lg }}>
        Shown in your Emergency sheet so you can read it out. Keep it short and only add what you are comfortable having on
        this phone.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  edit: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
});
