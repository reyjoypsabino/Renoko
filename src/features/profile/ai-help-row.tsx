import { useState } from 'react';
import { Alert, Platform, StyleSheet, Switch, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { setAiConsent } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

/**
 * AI help on or off (users/{uid}.aiConsent). The assistant's Cloud Function checks it before every
 * question. Turning it off takes effect at once; nothing else in the app changes.
 */
export function AiHelpRow({ on, divider = true }: { on: boolean; divider?: boolean }) {
  const { colors, spacing } = useAppTheme();
  const [saving, setSaving] = useState(false);
  const change = (next: boolean) => {
    setSaving(true);
    setAiConsent(next)
      .catch(() => Alert.alert('Could not save', 'Check your internet connection and try again.'))
      .finally(() => setSaving(false));
  };
  return (
    <View
      style={[
        styles.row,
        { padding: spacing.lg, gap: spacing.md, minHeight: 72, borderBottomWidth: divider ? 1 : 0, borderBottomColor: colors.divider },
      ]}>
      <View style={[styles.flex, { gap: 2 }]}>
        <AppText>AI help</AppText>
        <AppText variant="secondary" color="onSurfaceVariant">
          {on
            ? 'On. Your questions and a summary of your records go to an AI service to answer you.'
            : 'Off. The assistant cannot answer until you turn this on.'}
        </AppText>
      </View>
      <Switch
        value={on}
        disabled={saving}
        onValueChange={change}
        accessibilityLabel="AI help"
        accessibilityHint="Lets the assistant use your questions and records to answer you"
        trackColor={{ false: colors.outline, true: colors.primary }}
        thumbColor={Platform.OS === 'android' ? colors.surface : undefined}
        ios_backgroundColor={colors.outline}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
});
