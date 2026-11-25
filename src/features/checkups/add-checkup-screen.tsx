import DateTimePicker, { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Platform, Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Icon, type IconName } from '@/components/icon/icon';
import { Screen } from '@/components/screen';
import { TextField } from '@/components/text-field';
import type { ReminderOffset } from '@/data/types';
import { useAppTheme } from '@/theme/theme-provider';

import { combineDayAndTime, formatDay, reminderOptions, validateCheckup, type CheckupErrors } from './checkup-logic';
import { addAppointment } from './checkup-store';
import { formatTime } from '../today/dose-logic';

/** Tomorrow at 9:00 am: a sensible start that is always in the future. */
function defaultStart() {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  d.setHours(9, 0, 0, 0);
  return d;
}

/**
 * Add a doctor's check-up by hand. No Figma frame exists for this yet; it follows "vitals / add":
 * visible labels, error text with an icon, native date and time pickers.
 */
export function AddCheckupScreen() {
  const { spacing } = useAppTheme();
  const router = useRouter();
  const [doctor, setDoctor] = useState('');
  const [reason, setReason] = useState('');
  const [place, setPlace] = useState('');
  const [startsAt, setStartsAt] = useState(defaultStart);
  const [reminder, setReminder] = useState<ReminderOffset>('1d');
  const [errors, setErrors] = useState<CheckupErrors>({});
  const [iosPicker, setIosPicker] = useState<'date' | 'time' | null>(null);

  // Clear an error as soon as the user changes that field.
  const setDay = (day: Date) => {
    setStartsAt((s) => combineDayAndTime(day, s));
    setErrors((e) => ({ ...e, when: undefined }));
  };
  const setTime = (time: Date) => {
    setStartsAt((s) => combineDayAndTime(s, time));
    setErrors((e) => ({ ...e, when: undefined }));
  };
  const changeDoctor = (text: string) => {
    setDoctor(text);
    if (text.trim()) setErrors((e) => ({ ...e, doctor: undefined }));
  };

  const openPicker = (mode: 'date' | 'time') => {
    if (Platform.OS === 'android') {
      DateTimePickerAndroid.open({
        value: startsAt,
        mode,
        minimumDate: mode === 'date' ? new Date() : undefined,
        onValueChange: (_e, value) => (mode === 'date' ? setDay(value) : setTime(value)),
      });
    } else {
      setIosPicker((open) => (open === mode ? null : mode));
    }
  };

  const save = () => {
    const found = validateCheckup({ doctor, startsAt }, new Date());
    setErrors(found);
    if (found.doctor || found.when) return;
    addAppointment({
      doctor: doctor.trim(),
      reason: reason.trim() || undefined,
      place: place.trim() || undefined,
      startsAt: startsAt.toISOString(),
      timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      reminder,
    });
    // PLANNED: schedule a local notification at reminderAt() with generic text only ("You have a reminder").
    router.back();
  };

  return (
    <Screen title="Add check-up" back withTabBar={false}>
      <View style={{ gap: spacing.lg }}>
        <TextField
          label="Doctor or clinic"
          value={doctor}
          onChangeText={changeDoctor}
          placeholder="For example, Dr. Reyes"
          autoCapitalize="words"
          error={errors.doctor}
          returnKeyType="next"
        />

        <View style={{ gap: spacing.sm }}>
          <View style={[styles.row, { gap: spacing.md }]}>
            <PickerField
              label="Date"
              value={formatDay(startsAt)}
              icon="calendar"
              open={iosPicker === 'date'}
              onPress={() => openPicker('date')}
            />
            <PickerField
              label="Time"
              value={formatTime(startsAt)}
              icon="clock"
              open={iosPicker === 'time'}
              onPress={() => openPicker('time')}
            />
          </View>
          {Platform.OS === 'ios' && iosPicker && (
            <DateTimePicker
              value={startsAt}
              mode={iosPicker}
              display={iosPicker === 'date' ? 'inline' : 'spinner'}
              minimumDate={iosPicker === 'date' ? new Date() : undefined}
              onValueChange={(_e, value) => (iosPicker === 'date' ? setDay(value) : setTime(value))}
            />
          )}
          {errors.when && <ErrorText text={errors.when} />}
        </View>

        <TextField
          label="Reason (optional)"
          value={reason}
          onChangeText={setReason}
          placeholder="For example, blood pressure follow-up"
        />
        <TextField
          label="Place (optional)"
          value={place}
          onChangeText={setPlace}
          placeholder="For example, City Health Center"
          textContentType="location"
        />

        <View style={{ gap: spacing.xs }} accessibilityRole="radiogroup" accessibilityLabel="Reminder">
          <AppText variant="secondary">Reminder</AppText>
          {reminderOptions.map((o) => (
            <RadioRow key={o.value} label={o.label} selected={reminder === o.value} onPress={() => setReminder(o.value)} />
          ))}
          <AppText variant="secondary" color="onSurfaceVariant">
            Reminders show only “You have a reminder” on the lock screen, never the doctor or reason.
          </AppText>
        </View>

        <Button label="Save check-up" block onPress={save} />
        <Button label="Cancel" variant="text" block onPress={() => router.back()} />
      </View>
    </Screen>
  );
}

function PickerField({
  label,
  value,
  icon,
  open,
  onPress,
}: {
  label: string;
  value: string;
  icon: IconName;
  open: boolean;
  onPress: () => void;
}) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View style={[styles.fill, { gap: spacing.xs }]}>
      <AppText variant="secondary">{label}</AppText>
      <Pressable
        onPress={onPress}
        accessibilityRole="button"
        accessibilityLabel={`${label}, ${value}`}
        accessibilityHint={`Opens a picker to change the ${label.toLowerCase()}`}
        accessibilityState={{ expanded: Platform.OS === 'ios' ? open : undefined }}
        style={({ pressed }) => [
          styles.field,
          {
            gap: spacing.sm,
            paddingHorizontal: spacing.md,
            borderRadius: radius.md,
            borderWidth: open ? 2 : 1,
            borderColor: open ? colors.primary : colors.outline,
            backgroundColor: colors.surface,
            opacity: pressed ? 0.7 : 1,
          },
        ]}>
        <Icon name={icon} size={20} color="onSurfaceVariant" />
        <AppText style={styles.fill}>{value}</AppText>
      </Pressable>
    </View>
  );
}

function RadioRow({ label, selected, onPress }: { label: string; selected: boolean; onPress: () => void }) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="radio"
      accessibilityState={{ checked: selected }}
      accessibilityLabel={label}
      style={[styles.row, styles.radioRow, { gap: spacing.md }]}>
      <View style={[styles.radio, { borderRadius: radius.full, borderColor: selected ? colors.primary : colors.outline }]}>
        {selected && <View style={[styles.dot, { borderRadius: radius.full, backgroundColor: colors.primary }]} />}
      </View>
      <AppText>{label}</AppText>
    </Pressable>
  );
}

function ErrorText({ text }: { text: string }) {
  const { spacing } = useAppTheme();
  return (
    <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
      <Icon name="alert" size={16} color="error" />
      <AppText variant="secondary" color="error" style={styles.fill}>
        {text}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  fill: { flex: 1 },
  field: { flexDirection: 'row', alignItems: 'center', minHeight: 52 },
  radioRow: { minHeight: 48 },
  radio: { width: 22, height: 22, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  dot: { width: 12, height: 12 },
});
