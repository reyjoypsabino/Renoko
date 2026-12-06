import { Alert, Linking, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Card } from '@/components/card';
import { EmergencyCard } from '@/components/emergency-card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { Screen, SectionTitle } from '@/components/screen';
import { Tag } from '@/components/tag';
import { useAppTheme } from '@/theme/theme-provider';

// Content needs clinical, legal and regional review before launch.
const redFlags = [
  'Chest pain or pressure',
  'Trouble breathing',
  'Face drooping, arm weakness, or slurred speech',
  'Heavy bleeding that will not stop',
  'Seizure, fainting, or sudden confusion',
  'Thoughts of ending your life (also call a crisis line)',
];

/**
 * Opens Google Maps (the app if installed, else the browser) searching for clinics near the phone's location.
 * No API key, and Renoko sends nothing: Maps uses its own location permission. Needs internet; the emergency
 * call above does not.
 */
function openClinicsNearMe() {
  Linking.openURL('https://www.google.com/maps/search/?api=1&query=clinic%20near%20me').catch(() =>
    Alert.alert('Could not open maps', 'Check your internet connection. For an emergency, call the number above.'),
  );
}

const firstAidGuides = ['CPR for an adult', 'Choking', 'Heavy bleeding', 'Burns', 'Allergic reaction'];

/** Figma iOS "help / default" (20:120). Everything here works offline and without an account. */
export function HelpScreen() {
  const { spacing } = useAppTheme();

  return (
    <Screen title="Help">
      <EmergencyCard />

      <Card style={{ marginTop: spacing.md, padding: spacing.lg, gap: spacing.sm }}>
        <AppText variant="section" accessibilityRole="header">
          Call now if you have
        </AppText>
        {redFlags.map((item) => (
          <View key={item} style={[styles.flag, { gap: spacing.sm }]}>
            <View style={styles.flagIcon}>
              <Icon name="alert" size={20} color="critical" />
            </View>
            <AppText style={styles.flagText}>{item}</AppText>
          </View>
        ))}
        <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.sm }}>
          Not sure? Call anyway. Renoko gives general guidance, not a diagnosis.
        </AppText>
      </Card>

      <SectionTitle>Find care</SectionTitle>
      <ListRow
        icon="clinic"
        title="Clinics near me"
        subtitle="Opens Google Maps. Needs internet"
        onPress={openClinicsNearMe}
      />

      <View style={[styles.sectionRow, { marginTop: spacing.xl, marginBottom: spacing.md }]}>
        <AppText variant="section" accessibilityRole="header">
          First-aid guides
        </AppText>
        <Tag label="Works offline" />
      </View>
      <Card>
        {firstAidGuides.map((guide, i) => (
          <GuideRow key={guide} title={guide} last={i === firstAidGuides.length - 1} />
        ))}
      </Card>
    </Screen>
  );
}

function GuideRow({ title, last }: { title: string; last: boolean }) {
  const { spacing, colors } = useAppTheme();
  return (
    <View
      accessible
      accessibilityRole="button"
      accessibilityLabel={title}
      style={[
        styles.guide,
        {
          paddingHorizontal: spacing.lg,
          borderBottomWidth: last ? 0 : StyleSheet.hairlineWidth,
          borderBottomColor: colors.divider,
        },
      ]}>
      <AppText>{title}</AppText>
      <Icon name="chevron-right" size={20} color="onSurface" />
    </View>
  );
}

const styles = StyleSheet.create({
  flag: { flexDirection: 'row', alignItems: 'flex-start' },
  flagIcon: { paddingTop: 3 },
  flagText: { flex: 1 },
  sectionRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  guide: { minHeight: 64, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
});
