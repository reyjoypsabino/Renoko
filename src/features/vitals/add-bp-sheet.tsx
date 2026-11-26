import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { TextField } from '@/components/text-field';
import { useAppTheme } from '@/theme/theme-provider';

export type NewBpReading = { systolic: number; diastolic: number; pulse?: number };

type AddBpSheetProps = { visible: boolean; onClose: () => void; onSave: (r: NewBpReading) => void };

// Input checks only catch typos (e.g. 1200). They are not medical judgments.
function parse(value: string, min: number, max: number) {
  const n = Number(value);
  return value.trim() !== '' && Number.isFinite(n) && n >= min && n <= max ? n : undefined;
}

/** Figma "vitals / add" bottom sheet: "Add blood pressure". */
export function AddBpSheet({ visible, onClose, onSave }: AddBpSheetProps) {
  const { colors, radius, spacing } = useAppTheme();
  const [sys, setSys] = useState('');
  const [dia, setDia] = useState('');
  const [pulse, setPulse] = useState('');
  const [submitted, setSubmitted] = useState(false);

  const systolic = parse(sys, 50, 300);
  const diastolic = parse(dia, 30, 200);
  const pulseValue = pulse.trim() ? parse(pulse, 20, 250) : undefined;
  const pulseInvalid = pulse.trim() !== '' && pulseValue === undefined;

  const reset = () => {
    setSys('');
    setDia('');
    setPulse('');
    setSubmitted(false);
  };

  const save = () => {
    setSubmitted(true);
    if (systolic === undefined || diastolic === undefined || pulseInvalid) return;
    onSave({ systolic, diastolic, pulse: pulseValue });
    reset();
  };

  const close = () => {
    reset();
    onClose();
  };

  return (
    <BottomSheet visible={visible} title="Add blood pressure" onClose={close}>
      {/* No example numbers in the fields: grey placeholders look like values already filled in. */}
      <AppText color="onSurfaceVariant">Type the numbers from your monitor. The top number is the bigger one.</AppText>
      <View style={[styles.row, { gap: spacing.md }]}>
        <TextField
          label="Top number"
          keyboardType="number-pad"
          value={sys}
          onChangeText={setSys}
          error={submitted && systolic === undefined ? 'Enter a number from 50 to 300' : undefined}
          style={styles.flex}
        />
        <TextField
          label="Bottom number"
          keyboardType="number-pad"
          value={dia}
          onChangeText={setDia}
          error={submitted && diastolic === undefined ? 'Enter a number from 30 to 200' : undefined}
          style={styles.flex}
        />
      </View>
      <TextField
        label="Pulse (optional)"
        keyboardType="number-pad"
        value={pulse}
        onChangeText={setPulse}
        error={submitted && pulseInvalid ? 'Enter a number from 20 to 250, or leave it empty' : undefined}
      />
      <View style={{ gap: spacing.xs }}>
        <AppText variant="secondary">When</AppText>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="When: Now"
          accessibilityHint="Choose a different time"
          style={[
            styles.select,
            { borderRadius: radius.md, borderColor: colors.outline, backgroundColor: colors.surface },
          ]}>
          <AppText>Now</AppText>
        </Pressable>
      </View>
      <Button label="Save reading" block onPress={save} />
      <Button label="Cancel" variant="text" onPress={close} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row' },
  flex: { flex: 1 },
  select: { minHeight: 48, borderWidth: 1, paddingHorizontal: 12, justifyContent: 'center' },
});
