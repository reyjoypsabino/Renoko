import DateTimePicker, { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Platform, Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { Button } from '@/components/button';
import { Icon } from '@/components/icon/icon';
import { RegionPicker } from '@/components/region-picker';
import { Screen } from '@/components/screen';
import { SegmentedControl } from '@/components/segmented-control';
import { TextField } from '@/components/text-field';
import type { UserProfile } from '@/data/records';
import { getEmergencyNumber, getRegion, regionName } from '@/lib/emergency';
import { saveRegion } from '@/lib/preferences';
import { useSession } from '@/lib/session';
import { updateProfile } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { ageOn, birthDateError, earliestBirthDate, formatBirthDate, fromBirthDate, toBirthDate } from './profile-logic';

type Sex = NonNullable<UserProfile['sex']> | 'none';

/**
 * Edit profile: first name, birthday, sex (optional) and region. Only what the app uses: the name greets
 * the user, age and sex go on the doctor summary, the region picks the emergency number. PHI: never log.
 */
export function EditProfileScreen() {
  const router = useRouter();
  const { colors, radius, spacing } = useAppTheme();
  const { profile, user } = useSession();
  const [firstName, setFirstName] = useState(profile?.firstName ?? '');
  const [birthDate, setBirthDate] = useState(profile?.birthDate);
  const [sex, setSex] = useState<Sex>(profile?.sex ?? 'none');
  const [region, setRegion] = useState(profile?.region ?? getRegion());
  const [pickingRegion, setPickingRegion] = useState(false);
  const [iosDate, setIosDate] = useState(false);
  const [submitted, setSubmitted] = useState(false);

  const now = new Date();
  const dateError = birthDateError(birthDate, now);
  const age = ageOn(birthDate, now);
  // Start the picker at the saved birthday, else 60 years ago (most users are older adults).
  const pickerValue = fromBirthDate(birthDate) ?? new Date(now.getFullYear() - 60, 0, 1);

  const onDate = (value: Date) => setBirthDate(toBirthDate(value));
  const openDate = () => {
    if (Platform.OS === 'android') {
      DateTimePickerAndroid.open({
        value: pickerValue,
        mode: 'date',
        maximumDate: now,
        minimumDate: earliestBirthDate(now),
        onValueChange: (_e, value) => onDate(value),
      });
    } else {
      setIosDate((open) => !open);
    }
  };

  const save = async () => {
    setSubmitted(true);
    if (dateError) return;
    updateProfile({
      firstName: firstName.trim().slice(0, 50) || null,
      birthDate: birthDate ?? null,
      sex: sex === 'none' ? null : sex,
      region: region ?? null,
    });
    // The region is also kept on the phone, so the emergency number works signed out and offline.
    if (region) await saveRegion(region);
    router.back();
  };

  const selectStyle = [styles.select, { borderRadius: radius.md, borderColor: colors.outline, backgroundColor: colors.surface, gap: spacing.md }];

  return (
    <Screen title="Edit profile" back withTabBar={false}>
      <View style={{ gap: spacing.lg }}>
        <TextField
          label="First name (optional)"
          value={firstName}
          onChangeText={setFirstName}
          autoComplete="given-name"
          textContentType="givenName"
          autoCapitalize="words"
          maxLength={50}
        />

        <View style={{ gap: spacing.xs }}>
          <AppText variant="secondary">Birthday (optional)</AppText>
          <Pressable
            onPress={openDate}
            accessibilityRole="button"
            accessibilityLabel={`Birthday: ${formatBirthDate(birthDate) ?? 'not set'}`}
            accessibilityHint="Choose your birthday"
            style={selectStyle}>
            <Icon name="calendar" size={20} color="onSurfaceVariant" />
            <AppText style={styles.flex}>{formatBirthDate(birthDate) ?? 'Choose a date'}</AppText>
            {age !== undefined && !dateError && <AppText color="onSurfaceVariant">{age} years old</AppText>}
          </Pressable>
          {Platform.OS === 'ios' && iosDate && (
            <DateTimePicker
              value={pickerValue}
              mode="date"
              display="spinner"
              maximumDate={now}
              minimumDate={earliestBirthDate(now)}
              onValueChange={(_e, value) => onDate(value)}
            />
          )}
          {submitted && dateError && <ErrorText text={dateError} />}
          {birthDate && (
            <Button label="Remove birthday" variant="text" onPress={() => setBirthDate(undefined)} style={{ alignSelf: 'flex-start' }} />
          )}
        </View>

        <View style={{ gap: spacing.xs }}>
          <AppText variant="secondary">Sex (optional)</AppText>
          <SegmentedControl
            value={sex}
            onChange={setSex}
            options={[
              { value: 'female', label: 'Female' },
              { value: 'male', label: 'Male' },
              { value: 'other', label: 'Other' },
              { value: 'none', label: 'Skip' },
            ]}
          />
          <AppText variant="secondary" color="onSurfaceVariant">
            Shown on the summary you share with your doctor. Skip if you prefer not to say.
          </AppText>
        </View>

        <View style={{ gap: spacing.xs }}>
          <AppText variant="secondary">Region</AppText>
          <Pressable
            onPress={() => setPickingRegion(true)}
            accessibilityRole="button"
            accessibilityLabel={`Region: ${regionName(region)}. Emergency number ${getEmergencyNumber(region)}`}
            accessibilityHint="Change your region"
            style={selectStyle}>
            <Icon name="globe" size={20} color="onSurfaceVariant" />
            <View style={styles.flex}>
              <AppText>{regionName(region)}</AppText>
              <AppText variant="secondary" color="onSurfaceVariant">
                Emergency number {getEmergencyNumber(region)}
              </AppText>
            </View>
            <Icon name="chevron-right" size={20} color="onSurface" />
          </Pressable>
        </View>

        <View accessible accessibilityLabel={`Email: ${user?.email ?? 'not available'}. Comes from how you signed in.`}>
          <AppText variant="secondary">Email</AppText>
          <AppText>{user?.email ?? 'Not available'}</AppText>
          <AppText variant="secondary" color="onSurfaceVariant">
            Comes from how you signed in, so it cannot be changed here.
          </AppText>
        </View>

        <Button label="Save" block onPress={save} />
      </View>

      <RegionPicker
        visible={pickingRegion}
        selected={region}
        onPick={(r) => {
          setRegion(r);
          setPickingRegion(false);
        }}
        onClose={() => setPickingRegion(false)}
      />
    </Screen>
  );
}

function ErrorText({ text }: { text: string }) {
  const { spacing } = useAppTheme();
  return (
    <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
      <Icon name="alert" size={16} color="error" />
      <AppText variant="secondary" color="error">
        {text}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'center' },
  select: { minHeight: 56, borderWidth: 1, paddingHorizontal: 12, flexDirection: 'row', alignItems: 'center' },
});
