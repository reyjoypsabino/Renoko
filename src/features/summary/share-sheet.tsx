import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { CheckboxRow } from '@/components/checkbox-row';
import { useAppTheme } from '@/theme/theme-provider';

export type SummaryPeriod = '7d' | '4w';

const periods: { value: SummaryPeriod; label: string }[] = [
  { value: '7d', label: 'Last 7 days' },
  { value: '4w', label: 'Last 4 weeks' },
];

type ShareSheetProps = {
  visible: boolean;
  onClose: () => void;
  initialPeriod: SummaryPeriod;
};

/**
 * Figma "summary / share" (23:259). Sharing is always started by the user, shows what is
 * included, and goes through the system share sheet (CLAUDE.md HIPAA: data sharing).
 * PDF creation is planned (expo-print + expo-sharing); nothing is sent from here yet.
 */
export function ShareSheet({ visible, onClose, initialPeriod }: ShareSheetProps) {
  const { colors, radius, spacing } = useAppTheme();
  const [period, setPeriod] = useState<SummaryPeriod>(initialPeriod);
  const [meds, setMeds] = useState(true);
  const [readings, setReadings] = useState(true);
  const [notice, setNotice] = useState(false);
  const nothingChosen = !meds && !readings;

  const close = () => {
    setNotice(false);
    onClose();
  };

  return (
    <BottomSheet visible={visible} title="Share with my doctor" onClose={close}>
      <AppText variant="secondary" weight="semibold">
        Period
      </AppText>
      <View accessibilityRole="radiogroup" style={[styles.row, { gap: spacing.sm }]}>
        {periods.map((p) => {
          const selected = p.value === period;
          return (
            <Pressable
              key={p.value}
              accessibilityRole="radio"
              accessibilityState={{ selected }}
              onPress={() => setPeriod(p.value)}
              style={[
                styles.pill,
                {
                  borderRadius: radius.full,
                  paddingHorizontal: spacing.lg,
                  borderColor: selected ? colors.primary : colors.outline,
                  backgroundColor: selected ? colors.primaryContainer : colors.surface,
                },
              ]}>
              <AppText variant="button" color={selected ? 'onPrimaryContainer' : 'onSurface'}>
                {p.label}
              </AppText>
            </Pressable>
          );
        })}
      </View>

      <Card style={{ paddingHorizontal: spacing.lg, paddingVertical: spacing.sm }}>
        <CheckboxRow checked={meds} onChange={setMeds} label="Medicines taken" />
        <CheckboxRow checked={readings} onChange={setReadings} label="Readings" />
      </Card>

      <AppText variant="secondary" color="onSurfaceVariant">
        The PDF has your name, and the medicines and readings you choose. Nothing is sent until you share it, and you
        choose who gets it.
      </AppText>

      {notice && <Banner kind="info" text="Making a PDF is not built yet. Nothing was created or sent." />}
      {nothingChosen && <Banner kind="warning" text="Choose medicines, readings or both to make a PDF." />}

      <Button label="Create PDF" block disabled={nothingChosen} onPress={() => setNotice(true)} />
      <Button label="Cancel" variant="text" block onPress={close} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', flexWrap: 'wrap' },
  pill: { minHeight: 44, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
});
