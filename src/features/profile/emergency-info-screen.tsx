import { useState } from 'react';
import { Alert, Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/components/app-text';
import { BottomSheet } from '@/components/bottom-sheet';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { ListRow } from '@/components/list-row';
import { RegionPicker } from '@/components/region-picker';
import { Screen, SectionTitle } from '@/components/screen';
import { TextField } from '@/components/text-field';
import type { EmergencyContact } from '@/data/records';
import {
  cleanEmergencyNumber,
  customEmergencyNumber,
  emergencyNumberError,
  getEmergencyNumber,
  getRegion,
  regionName,
  standardEmergencyNumber,
} from '@/lib/emergency';
import { saveCustomNumber, saveRegion } from '@/lib/preferences';
import { updateProfile, useProfile } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import {
  BLOOD_TYPES,
  MAX_CONTACTS,
  contactErrors,
  emergencyText,
  withContact,
  withMedicalInfo,
  type ContactErrors,
} from './profile-logic';

/**
 * Figma iOS "profile / emergency" (22:377). Contacts and medical info live in the user's Firestore profile
 * (users/{uid}.emergency, cached on the phone so it works offline). The emergency number and call button never
 * depend on this: they work signed out and offline (CLAUDE.md safety rules). PHI: never log it.
 */
export function EmergencyInfoScreen() {
  const { spacing } = useAppTheme();
  const profile = useProfile();
  const info = profile?.emergency;
  const contacts = info?.contacts ?? [];
  const [region, setRegion] = useState(getRegion());
  const [pickingRegion, setPickingRegion] = useState(false);
  /** The contact sheet: undefined = closed, 'new' = adding, a number = editing that contact. */
  const [editing, setEditing] = useState<'new' | number>();
  const [medicalOpen, setMedicalOpen] = useState(false);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [numberOpen, setNumberOpen] = useState(false);
  // Bumped after the number changes; the number itself lives in src/lib/emergency (read at render).
  const [, setNumberVersion] = useState(0);
  const custom = customEmergencyNumber(region);

  // Intl.DisplayNames is not available in Hermes on Android, so use the app's own region table.
  const regionLabel = region ? regionName(region) : 'Unknown';

  const pickRegion = async (r: string) => {
    setRegion(r);
    setPickingRegion(false);
    // Saved on the phone first (works offline and signed out), then in the account.
    await saveRegion(r);
    updateProfile({ region: r });
  };

  const saveContact = (contact: EmergencyContact | null) => {
    updateProfile({ emergency: withContact(info, editing === 'new' ? undefined : editing, contact) });
    setEditing(undefined);
  };

  return (
    <Screen title="Emergency" back withTabBar={false}>
      <SectionTitle>Emergency number</SectionTitle>
      <Card>
        <ListRow
          icon="globe"
          title={`Region: ${regionLabel}`}
          subtitle="Saved on this phone, works offline"
          onPress={() => setPickingRegion(true)}
        />
        <ListRow
          icon="phone"
          title={`Number to call: ${getEmergencyNumber(region)}`}
          subtitle={custom ? `Your own number. Standard for ${regionLabel}: ${standardEmergencyNumber(region)}` : 'Standard number. Tap to change'}
          onPress={() => setNumberOpen(true)}
          divider={false}
        />
      </Card>

      <SectionTitle>Emergency contacts</SectionTitle>
      <Card>
        {contacts.map((c, i) => (
          <ListRow
            key={`${c.name}-${i}`}
            initial={c.name[0]}
            title={c.name}
            subtitle={[c.relation, c.phone].filter(Boolean).join(' · ')}
            onPress={() => setEditing(i)}
          />
        ))}
        {contacts.length < MAX_CONTACTS ? (
          <ListRow icon="plus" title="Add a contact" onPress={() => setEditing('new')} chevron={false} divider={false} />
        ) : (
          <View style={{ padding: spacing.lg }}>
            <AppText variant="secondary" color="onSurfaceVariant">
              You have {MAX_CONTACTS} contacts, the most Renoko keeps. Remove one to add another.
            </AppText>
          </View>
        )}
      </Card>
      <Button
        label="Preview the emergency text"
        variant="outlined"
        block
        style={{ marginTop: spacing.md }}
        onPress={() => setPreviewOpen(true)}
      />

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
        <Pressable
          onPress={() => setMedicalOpen(true)}
          accessibilityRole="button"
          accessibilityLabel="Edit medical info"
          hitSlop={10}
          style={styles.edit}>
          <Icon name="edit" size={20} color="onSurface" />
        </Pressable>
      </Card>
      <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.lg }}>
        Shown in your Emergency sheet so you can read it out. Keep it short and only add what you are comfortable having on
        this phone.
      </AppText>

      <RegionPicker visible={pickingRegion} selected={region} onPick={pickRegion} onClose={() => setPickingRegion(false)} />

      {/* Keyed so each open starts from the contact being edited (or empty for a new one). */}
      <ContactSheet
        key={`contact-${String(editing)}`}
        visible={editing !== undefined}
        contact={typeof editing === 'number' ? contacts[editing] : undefined}
        onSave={saveContact}
        onClose={() => setEditing(undefined)}
      />

      <MedicalSheet
        key={medicalOpen ? 'medical-open' : 'medical-closed'}
        visible={medicalOpen}
        initial={{ allergies: info?.allergies ?? '', conditions: info?.conditions ?? '', bloodType: info?.bloodType ?? '' }}
        onSave={(medical) => {
          updateProfile({ emergency: withMedicalInfo(info, medical) });
          setMedicalOpen(false);
        }}
        onClose={() => setMedicalOpen(false)}
      />

      <NumberSheet
        key={numberOpen ? `number-open-${region}` : 'number-closed'}
        visible={numberOpen}
        regionLabel={regionLabel}
        standard={standardEmergencyNumber(region)}
        custom={custom}
        onSave={async (number) => {
          await saveCustomNumber(region, number);
          setNumberVersion((v) => v + 1);
          setNumberOpen(false);
        }}
        onClose={() => setNumberOpen(false)}
      />

      <BottomSheet visible={previewOpen} title="Emergency text" onClose={() => setPreviewOpen(false)}>
        <AppText color="onSurfaceVariant">
          What you can read out or send in an emergency. Renoko never sends it by itself.
        </AppText>
        <Card style={{ padding: spacing.lg }}>
          <AppText>{emergencyText(profile?.firstName, info, getEmergencyNumber(region))}</AppText>
        </Card>
        <Button label="Close" variant="text" onPress={() => setPreviewOpen(false)} style={{ alignSelf: 'center' }} />
      </BottomSheet>
    </Screen>
  );
}

/**
 * The user's own emergency number for this region, for example a local rescue or barangay hotline. Saved on
 * the phone only, so the emergency button uses it offline and signed out. "Use the standard number" removes it.
 */
function NumberSheet({
  visible,
  regionLabel,
  standard,
  custom,
  onSave,
  onClose,
}: {
  visible: boolean;
  regionLabel: string;
  standard: string;
  custom?: string;
  onSave: (number: string | undefined) => void;
  onClose: () => void;
}) {
  const [text, setText] = useState(custom ?? '');
  const [error, setError] = useState<string>();

  const save = () => {
    const found = emergencyNumberError(text);
    setError(found);
    if (found) return;
    const number = cleanEmergencyNumber(text);
    onSave(number === standard ? undefined : number);
  };

  return (
    <BottomSheet visible={visible} title="Emergency number" onClose={onClose}>
      <AppText color="onSurfaceVariant">
        The emergency button calls this number. The standard number for {regionLabel} is {standard}. Change it only if
        you have a different local emergency number.
      </AppText>
      <TextField
        label="Number to call"
        value={text}
        onChangeText={setText}
        placeholder={standard}
        keyboardType="phone-pad"
        maxLength={20}
        error={error}
      />
      <AppText variant="secondary" color="onSurfaceVariant">
        Check the number is right before you save. Saved on this phone only.
      </AppText>
      <Button label="Save number" block onPress={save} />
      {custom && <Button label={`Use the standard number (${standard})`} variant="outlined" block onPress={() => onSave(undefined)} />}
      <Button label="Cancel" variant="text" onPress={onClose} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}

/** Add or edit one contact. Relation is optional; name and a dialable number are required. */
function ContactSheet({
  visible,
  contact,
  onSave,
  onClose,
}: {
  visible: boolean;
  contact?: EmergencyContact;
  onSave: (c: EmergencyContact | null) => void;
  onClose: () => void;
}) {
  const [name, setName] = useState(contact?.name ?? '');
  const [relation, setRelation] = useState(contact?.relation ?? '');
  const [phone, setPhone] = useState(contact?.phone ?? '');
  const [errors, setErrors] = useState<ContactErrors>({});

  const save = () => {
    const found = contactErrors({ name, phone });
    setErrors(found);
    if (found.name || found.phone) return;
    onSave({ name, relation, phone });
  };

  // System alert for a destructive confirmation (HIG / Material dialog).
  const remove = () =>
    Alert.alert('Remove this contact?', `${contact?.name} will no longer be in your emergency contacts.`, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Remove', style: 'destructive', onPress: () => onSave(null) },
    ]);

  return (
    <BottomSheet visible={visible} title={contact ? 'Edit contact' : 'Add a contact'} onClose={onClose}>
      <TextField
        label="Name"
        value={name}
        onChangeText={setName}
        autoComplete="name"
        textContentType="name"
        autoCapitalize="words"
        maxLength={60}
        error={errors.name}
      />
      <TextField
        label="Relation (optional)"
        value={relation}
        onChangeText={setRelation}
        autoCapitalize="sentences"
        maxLength={40}
      />
      <TextField
        label="Phone number"
        value={phone}
        onChangeText={setPhone}
        keyboardType="phone-pad"
        autoComplete="tel"
        textContentType="telephoneNumber"
        maxLength={30}
        error={errors.phone}
      />
      <Button label="Save contact" block onPress={save} />
      {contact && <Button label="Remove contact" variant="danger" block onPress={remove} />}
      <Button label="Cancel" variant="text" onPress={onClose} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}

type Medical = { allergies: string; conditions: string; bloodType: string };

/** Allergies, conditions and blood type, all optional. Blank removes the field. */
function MedicalSheet({
  visible,
  initial,
  onSave,
  onClose,
}: {
  visible: boolean;
  initial: Medical;
  onSave: (m: Medical) => void;
  onClose: () => void;
}) {
  const { colors, radius, spacing } = useAppTheme();
  const [allergies, setAllergies] = useState(initial.allergies);
  const [conditions, setConditions] = useState(initial.conditions);
  const [bloodType, setBloodType] = useState(initial.bloodType);

  return (
    <BottomSheet visible={visible} title="Medical info" onClose={onClose}>
      <TextField label="Allergies (optional)" value={allergies} onChangeText={setAllergies} maxLength={500} multiline />
      <TextField label="Conditions (optional)" value={conditions} onChangeText={setConditions} maxLength={500} multiline />
      <View style={{ gap: spacing.xs }}>
        <AppText variant="secondary">Blood type (optional)</AppText>
        <View accessibilityRole="radiogroup" style={[styles.chips, { gap: spacing.sm }]}>
          {BLOOD_TYPES.map((b) => {
            const selected = b === bloodType;
            return (
              <Pressable
                key={b}
                onPress={() => setBloodType(b)}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                accessibilityLabel={`Blood type ${b}`}
                style={[
                  styles.chip,
                  {
                    borderRadius: radius.full,
                    borderColor: selected ? colors.primary : colors.outline,
                    backgroundColor: selected ? colors.primary : colors.surface,
                  },
                ]}>
                <AppText variant="button" color={selected ? 'onPrimary' : 'onSurface'}>
                  {b}
                </AppText>
              </Pressable>
            );
          })}
        </View>
        {bloodType !== '' && (
          <Button label="I do not know my blood type" variant="text" onPress={() => setBloodType('')} style={{ alignSelf: 'flex-start' }} />
        )}
      </View>
      <Button label="Save" block onPress={() => onSave({ allergies, conditions, bloodType })} />
      <Button label="Cancel" variant="text" onPress={onClose} style={{ alignSelf: 'center' }} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
  flex: { flex: 1 },
  edit: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
  chips: { flexDirection: 'row', flexWrap: 'wrap' },
  chip: { minWidth: 64, minHeight: 48, borderWidth: 1, paddingHorizontal: 16, alignItems: 'center', justifyContent: 'center' },
});
