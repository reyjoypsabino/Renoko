import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { getEmergencyNumber, getRegion, regionName } from '@/lib/emergency';
import { useProfile } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

/**
 * Figma iOS "profile / emergency" (22:377). Contacts and medical info live in the user's Firestore profile
 * (users/{uid}.emergency, cached on the phone so it works offline). The emergency number and call button never
 * depend on this: they work signed out and offline (CLAUDE.md safety rules). PHI: never log it.
 * PLANNED: editing contacts and medical info.
 */
export function EmergencyInfoScreen() {
  const { spacing } = useAppTheme();
  const info = useProfile()?.emergency;
  const contacts = info?.contacts ?? [];
  const region = getRegion();
  // Intl.DisplayNames is not available in Hermes on Android, so use the app's own region table.
  const regionLabel = region ? regionName(region) : 'Unknown';

  return (
    <Screen title="Emergency" back withTabBar={false}>
      <SectionTitle>Emergency number</SectionTitle>
      <Card>
        <ListRow
          title="Region"
          subtitle={`${regionLabel} · ${getEmergencyNumber()}. Saved on this phone, works offline`}
          onPress={() => {}}
          divider={false}
        />
      </Card>

      <SectionTitle>Emergency contacts</SectionTitle>
      <Card>
        {contacts.map((c) => (
          <ListRow key={c.name} initial={c.name[0]} title={c.name} subtitle={`${c.relation} · ${c.phone}`} onPress={() => {}} />
        ))}
        <ListRow icon="plus" title="Add a contact" onPress={() => {}} chevron={false} divider={false} />
      </Card>
      <Button label="Preview the emergency text" variant="outlined" block style={{ marginTop: spacing.md }} />

      <SectionTitle>Medical info (optional)</SectionTitle>
      <Card style={[styles.row, { padding: spacing.lg }]}>
        <View style={[styles.flex, { gap: spacing.sm }]}>
          {[
            ['Allergies', info?.allergies || 'Not added'],
            ['Conditions', info?.conditions || 'Not added'],
            ['Blood type', info?.bloodType || 'Not added'],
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
