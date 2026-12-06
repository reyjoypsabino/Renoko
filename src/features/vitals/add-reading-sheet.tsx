import { useState } from 'react';
import { View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { SegmentedControl } from '@/components/segmented-control';
import { TextField } from '@/components/text-field';
import { useAppTheme } from '@/theme/theme-provider';

import {
  VITAL_FIELD,
  VITAL_HELP,
  VITAL_LABEL,
  VITAL_UNITS,
  parseReading,
  rangeHint,
  specFor,
  type SingleVitalType,
} from './vitals-logic';

export type NewReading = { type: SingleVitalType; value: number; unit: string };

type AddReadingSheetProps = {
  type: SingleVitalType;
  /** Starting unit: the user's last one, else their region's usual unit (defaultUnit). */
  initialUnit: string;
  visible: boolean;
  onClose: () => void;
  onSave: (r: NewReading) => void;
};

/** Add sheet for one-number vitals, following the "Add blood pressure" sheet. Time is "now". */
export function AddReadingSheet({ type, initialUnit, visible, onClose, onSave }: AddReadingSheetProps) {
  const { spacing } = useAppTheme();
  const [text, setText] = useState('');
  // Only the unit the user picked in this sheet; otherwise the starting unit, which can change as readings load.
  const [pickedUnit, setPickedUnit] = useState<string>();
  const [submitted, setSubmitted] = useState(false);
  const unit = pickedUnit ?? initialUnit;

  const units = VITAL_UNITS[type];
  const spec = specFor(type, unit);
  const value = parseReading(text, spec);
  const label = VITAL_LABEL[type].toLowerCase();

  const reset = () => {
    setText('');
    setPickedUnit(undefined);
    setSubmitted(false);
  };

  const save = () => {
    setSubmitted(true);
    if (value === undefined) return;
    onSave({ type, value, unit: spec.unit });
    reset();
  };

  const close = () => {
    reset();
    onClose();
  };

  return (
    <BottomSheet visible={visible} title={`Add ${label}`} onClose={close}>
      <AppText color="onSurfaceVariant">{VITAL_HELP[type]}</AppText>
      {units.length > 1 && (
        <View style={{ gap: spacing.xs }}>
          <AppText variant="secondary">Unit</AppText>
          <SegmentedControl
            value={spec.unit}
            onChange={setPickedUnit}
            options={units.map((u) => ({ value: u.unit, label: u.unit }))}
          />
        </View>
      )}
      {/* No example number in the field: a grey placeholder looks like a value already filled in. */}
      <TextField
        label={`${VITAL_FIELD[type]} (${spec.unit})`}
        keyboardType={spec.decimals === 0 ? 'number-pad' : 'decimal-pad'}
        value={text}
        onChangeText={setText}
        error={submitted && value === undefined ? rangeHint(spec) : undefined}
      />
      <AppText variant="secondary" color="onSurfaceVariant">
        Saved with the time now.
      </AppText>
      <Button label="Save reading" block onPress={save} />
      <Button label="Cancel" variant="text" onPress={close} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}
