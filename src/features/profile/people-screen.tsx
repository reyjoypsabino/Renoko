import { StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { Screen, SectionTitle } from '@/components/screen';
import { Tag } from '@/components/tag';
import { displayName } from '@/lib/display-name';
import { useSession } from '@/lib/session';
import { useAppTheme } from '@/theme/theme-provider';

/**
 * People: whose health Renoko manages and who can see it. Today that is only the signed-in user.
 * PLANNED: family and caregiver access. It needs explicit, revocable consent per person (CLAUDE.md HIPAA),
 * so it is described here as coming, not offered.
 */
export function PeopleScreen() {
  const { colors, radius, spacing } = useAppTheme();
  const { profile, user } = useSession();
  const me = displayName(profile?.firstName, user?.email);

  return (
    <Screen title="People" back withTabBar={false}>
      <Card style={[styles.row, { padding: spacing.lg, gap: spacing.md }]}>
        <View style={[styles.avatar, { backgroundColor: colors.primaryContainer, borderRadius: radius.full }]}>
          <AppText weight="bold" color="onPrimaryContainer">
            {me.initial}
          </AppText>
        </View>
        <View style={styles.flex}>
          <AppText weight="semibold">{profile?.firstName ?? 'You'}</AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            Only you can see your medicines, readings and check-ups.
          </AppText>
        </View>
      </Card>

      <View style={[styles.row, { marginTop: spacing.xl, marginBottom: spacing.md, justifyContent: 'space-between' }]}>
        <AppText variant="section" accessibilityRole="header">
          Family and caregivers
        </AppText>
        <Tag label="Coming later" />
      </View>
      <Card style={{ padding: spacing.lg, gap: spacing.md }}>
        <AppText>
          Later you will be able to let someone you trust, like a son, daughter or carer, see your reminders and help
          you stay on track.
        </AppText>
        {[
          'You choose each person and what they can see.',
          'You can stop sharing at any time.',
          'Nothing is shared until you say yes.',
        ].map((line) => (
          <View key={line} style={[styles.row, { gap: spacing.sm }]}>
            <Icon name="shield" size={20} color="primary" />
            <AppText style={styles.flex}>{line}</AppText>
          </View>
        ))}
      </Card>

      <SectionTitle>For now</SectionTitle>
      <AppText color="onSurfaceVariant">
        To share your readings with a doctor, use Vitals, then Share readings with my doctor. For emergencies, add
        contacts in Profile, under Emergency.
      </AppText>
    </Screen>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  avatar: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
