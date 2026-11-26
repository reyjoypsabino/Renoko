import DateTimePicker, { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import { CameraView, useCameraPermissions } from 'expo-camera';
import { Image } from 'expo-image';
import * as ImagePicker from 'expo-image-picker';
import { useRouter } from 'expo-router';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import {
  AccessibilityInfo,
  ActivityIndicator,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
  type ScrollViewInstance,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { Icon } from '@/components/icon/icon';
import { TextField } from '@/components/text-field';
import type { FoodRule } from '@/data/records';
import { formatDay } from '@/features/checkups/checkup-logic';
import { formatTime } from '@/features/today/dose-logic';
import { addDays, atTime, foodLabel } from '@/features/today/schedule-logic';
import { callEmergency } from '@/lib/emergency';
import { addMedicineDoc } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { clearLeftoverPhotoCopies, deletePhotoCopy, readPrescription } from './read-prescription';
import {
  addTime,
  draftFromScan,
  emptyDraft,
  hasErrors,
  medicineFromDraft,
  timeKey,
  validateDraft,
  type Draft,
  type DraftErrors,
} from './scan-review-logic';

type Step = 'tips' | 'camera' | 'check' | 'reading' | 'review' | 'done';
/** Step numbers shown to the user ("reading" and "review" are one step). */
const stepNumber: Record<Step, number> = { tips: 1, camera: 2, check: 3, reading: 4, review: 4, done: 5 };
const STEPS = 5;

const tips = ['Lay it flat', 'Use bright, even light', 'Fit the whole page in the frame', 'Avoid glare and shadows'];

/**
 * Prescription scan, from Figma "meds-scan / tips" (21:154), "review" (21:187) and "done" (21:206).
 * The phone reads the photo on the device (ML Kit / Apple Vision) and a rule-based parser suggests the
 * medicines. Nothing is saved until the user has checked every detail (CLAUDE.md: never auto-save OCR).
 */
export function ScanFlow() {
  const router = useRouter();
  const [step, setStep] = useState<Step>('tips');
  const [photo, setPhoto] = useState<string>();
  const [drafts, setDrafts] = useState<Draft[]>([]);
  const [readNote, setReadNote] = useState<'none' | 'unsupported' | 'failed'>();
  const [errors, setErrors] = useState<Record<string, DraftErrors>>({});
  const [saved, setSaved] = useState({ count: 0, photoDeleted: false });

  const close = () => {
    deletePhotoCopy(photo);
    router.back();
  };
  const stepLabel = `Step ${stepNumber[step]} of ${STEPS}`;

  // A scan that was cut off (app closed mid-scan) may have left a photo copy behind.
  useEffect(() => clearLeftoverPhotoCopies(), []);

  const acceptPhoto = (uri: string) => {
    if (photo && photo !== uri) deletePhotoCopy(photo); // retake: drop the earlier photo
    setPhoto(uri);
    setStep('check');
  };

  const pickPhoto = async () => {
    const result = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], quality: 0.9 });
    if (!result.canceled && result.assets[0]) acceptPhoto(result.assets[0].uri);
  };

  const read = async () => {
    if (!photo) return;
    setStep('reading');
    const outcome = await readPrescription(photo);
    const found = outcome.ok ? outcome.result.medicines.map(draftFromScan) : [];
    setReadNote(outcome.ok ? (found.length === 0 ? 'none' : undefined) : outcome.reason);
    setDrafts(found.length > 0 ? found : [emptyDraft()]);
    setErrors({});
    setStep('review');
    AccessibilityInfo.announceForAccessibility(
      found.length > 0
        ? `Renoko found ${found.length} ${found.length === 1 ? 'medicine' : 'medicines'}. Check each detail.`
        : 'Renoko could not read any medicines. You can type them in.',
    );
  };

  const updateDraft = (key: string, patch: Partial<Draft>) => {
    setDrafts((list) => list.map((d) => (d.key === key ? { ...d, ...patch } : d)));
    setErrors((e) => {
      if (!e[key]) return e;
      const next = { ...e[key] };
      for (const field of Object.keys(patch)) delete next[field as keyof DraftErrors];
      return { ...e, [key]: next };
    });
  };

  const removeDraft = (key: string) => setDrafts((list) => list.filter((d) => d.key !== key));

  const save = () => {
    const found = Object.fromEntries(drafts.map((d) => [d.key, validateDraft(d)]));
    setErrors(found);
    const problems = Object.values(found).filter(hasErrors).length;
    if (problems > 0) {
      AccessibilityInfo.announceForAccessibility(
        `${problems} ${problems === 1 ? 'medicine needs' : 'medicines need'} more details. Check the messages in red.`,
      );
      return;
    }
    const today = new Date();
    const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    for (const d of drafts) addMedicineDoc(medicineFromDraft(d, today, timeZone));
    setSaved({ count: drafts.length, photoDeleted: deletePhotoCopy(photo) });
    setPhoto(undefined);
    setStep('done');
  };

  if (step === 'camera') {
    return <CameraStep onClose={() => setStep('tips')} onPhoto={acceptPhoto} />;
  }

  return (
    <Frame stepLabel={stepLabel} onClose={close}>
      {step === 'tips' && (
        <>
          <Title>Before you scan</Title>
          <Mascot />
          <Card style={{ padding: 16, gap: 9 }}>
            {tips.map((tip) => (
              <View key={tip} style={styles.tip}>
                <Icon name="check" size={20} color="primary" />
                <AppText>{tip}</AppText>
              </View>
            ))}
          </Card>
          <Banner
            icon="lock"
            text="Your photo is read on this phone. It is not uploaded, and Renoko deletes its copy when you finish."
          />
          <Button label="Take a photo" icon="scan" block onPress={() => setStep('camera')} />
          <Button label="Choose a photo instead" variant="text" onPress={pickPhoto} style={{ alignSelf: 'center' }} />
        </>
      )}

      {step === 'check' && photo && (
        <>
          <Title>Check the photo</Title>
          <Image source={{ uri: photo }} style={styles.photo} contentFit="contain" accessibilityLabel="Your prescription photo" />
          <AppText color="onSurfaceVariant">Can you read the medicine names clearly? If not, take it again.</AppText>
          <Button label="Use this photo" block onPress={read} />
          <Button
            label="Retake"
            variant="outlined"
            block
            onPress={() => {
              deletePhotoCopy(photo);
              setPhoto(undefined);
              setStep('camera');
            }}
          />
        </>
      )}

      {step === 'reading' && (
        <View style={styles.reading} accessible accessibilityLiveRegion="polite" accessibilityLabel="Reading your prescription">
          <Mascot />
          <ActivityIndicator size="large" />
          <AppText variant="section" align="center">
            Reading your prescription…
          </AppText>
          <AppText color="onSurfaceVariant" align="center">
            This happens on your phone and takes a few seconds.
          </AppText>
        </View>
      )}

      {step === 'review' && (
        <>
          <Title>Check the details</Title>
          {readNote ? (
            <Banner
              kind="warning"
              text={
                readNote === 'unsupported'
                  ? 'This phone cannot read photos. Type the medicine from your prescription below.'
                  : readNote === 'failed'
                    ? 'Renoko could not read this photo. Try again in brighter light, or type the medicine below.'
                    : 'Renoko could not find a medicine in this photo. Try again in brighter light, or type it below.'
              }
            />
          ) : (
            <Banner text="Renoko read these from your photo and may have made mistakes. Compare each detail with your prescription and fix anything that is wrong." />
          )}
          {(readNote === 'failed' || readNote === 'none') && (
            <Button label="Take the photo again" variant="outlined" block onPress={() => setStep('camera')} />
          )}

          {drafts.map((d, i) => (
            <DraftCard
              key={d.key}
              draft={d}
              index={i}
              total={drafts.length}
              errors={errors[d.key] ?? {}}
              onChange={(patch) => updateDraft(d.key, patch)}
              onRemove={drafts.length > 1 ? () => removeDraft(d.key) : undefined}
            />
          ))}

          <Button
            label="Add a medicine Renoko missed"
            icon="plus"
            variant="outlined"
            block
            onPress={() => setDrafts((list) => [...list, emptyDraft()].slice(0, 8))}
          />
          <AppText variant="secondary" color="onSurfaceVariant">
            Renoko only repeats what your prescription says. It does not suggest or change doses. If something is unclear,
            ask your pharmacist or doctor.
          </AppText>
          <Button
            label={drafts.length === 1 ? 'Save this medicine' : `Save ${drafts.length} medicines`}
            block
            onPress={save}
          />
        </>
      )}

      {step === 'done' && (
        <>
          <Title>All set</Title>
          <Mascot />
          <AppText variant="section" align="center">
            {saved.count === 1 ? '1 medicine added' : `${saved.count} medicines added`}
          </AppText>
          <AppText color="onSurfaceVariant" align="center">
            They are on your Today list. You can change them any time in Meds.
          </AppText>
          {saved.photoDeleted && <Banner icon="lock" text="Renoko deleted its copy of your photo." />}
          <Button label="View my medicines" block onPress={() => router.replace('/meds')} />
        </>
      )}
    </Frame>
  );
}

/** One suggested medicine, every field editable. */
function DraftCard({
  draft,
  index,
  total,
  errors,
  onChange,
  onRemove,
}: {
  draft: Draft;
  index: number;
  total: number;
  errors: DraftErrors;
  onChange: (patch: Partial<Draft>) => void;
  onRemove?: () => void;
}) {
  const { colors, spacing } = useAppTheme();
  const heading = total > 1 ? `Medicine ${index + 1} of ${total}` : 'Medicine';
  const endDay = draft.durationDays ? formatDay(addDays(new Date(), draft.durationDays - 1)) : undefined;

  return (
    <Card style={{ padding: 16, gap: spacing.md }}>
      <View style={styles.rowBetween}>
        <AppText variant="section" accessibilityRole="header">
          {heading}
        </AppText>
        {onRemove && (
          <Button
            label="Remove"
            variant="text"
            tone="error"
            onPress={onRemove}
            accessibilityHint={`Removes ${draft.name || heading.toLowerCase()} from this list`}
          />
        )}
      </View>

      {draft.source.length > 0 && (
        <View
          style={[styles.source, { borderLeftColor: colors.outline, paddingLeft: spacing.sm }]}
          accessible
          accessibilityLabel={`From your photo: ${draft.source.join('. ')}`}>
          <AppText variant="secondary" color="onSurfaceVariant">
            From your photo
          </AppText>
          {draft.source.map((line, i) => (
            <AppText key={i} variant="secondary">
              {line}
            </AppText>
          ))}
        </View>
      )}

      <TextField
        label="Medicine name"
        value={draft.name}
        onChangeText={(name) => onChange({ name })}
        placeholder="For example, Amlodipine"
        autoCapitalize="words"
        error={errors.name}
      />
      <TextField
        label="Strength (optional)"
        value={draft.strength}
        onChangeText={(strength) => onChange({ strength })}
        placeholder="For example, 5 mg"
      />
      <TextField
        label="How much each time"
        value={draft.amount}
        onChangeText={(amount) => onChange({ amount })}
        placeholder="As written, for example 1 tablet"
        error={errors.amount}
      />

      <TimesField draft={draft} error={errors.times} onChange={onChange} />

      <View style={{ gap: spacing.xs }} accessibilityRole="radiogroup" accessibilityLabel="Food">
        <AppText variant="secondary">Food</AppText>
        {(['any', 'with', 'without'] as FoodRule[]).map((f) => (
          <RadioRow key={f} label={foodLabel(f)} selected={draft.food === f} onPress={() => onChange({ food: f })} />
        ))}
      </View>

      {endDay && (
        <View style={[styles.rowBetween, { gap: spacing.sm }]}>
          <AppText style={styles.fill}>{`For ${draft.durationDays} days, until ${endDay}`}</AppText>
          <Button label="No end date" variant="text" onPress={() => onChange({ durationDays: undefined })} />
        </View>
      )}
    </Card>
  );
}

/** Reminder times as chips: tap to change, × to remove, plus "Add a time". */
function TimesField({ draft, error, onChange }: { draft: Draft; error?: string; onChange: (patch: Partial<Draft>) => void }) {
  const { colors, radius, spacing } = useAppTheme();
  /** iOS shows an inline picker: which time is being edited (index), or "new". */
  const [editing, setEditing] = useState<number | 'new' | null>(null);
  const label = (t: string) => formatTime(atTime(new Date(2000, 0, 1), t));

  const apply = (index: number | 'new', date: Date) => {
    const others = index === 'new' ? draft.times : draft.times.filter((_, i) => i !== index);
    onChange({ times: addTime(others, timeKey(date)), timesSuggested: false });
  };

  const open = (index: number | 'new') => {
    const value = atTime(new Date(), index === 'new' ? '09:00' : draft.times[index]);
    if (Platform.OS === 'android') {
      DateTimePickerAndroid.open({ value, mode: 'time', onValueChange: (_e, date) => apply(index, date) });
    } else {
      setEditing((e) => (e === index ? null : index));
    }
  };

  return (
    <View style={{ gap: spacing.sm }}>
      <AppText variant="secondary">Times to take it</AppText>
      {draft.timesSuggested && draft.times.length > 0 && (
        <Banner text="Renoko set these times from how often your prescription says. Change them to when you take it." />
      )}
      <View style={[styles.chips, { gap: spacing.sm }]}>
        {draft.times.map((t, i) => (
          <View
            key={t}
            style={[styles.chip, { borderColor: colors.outline, borderRadius: radius.full, backgroundColor: colors.surface }]}>
            <Pressable
              onPress={() => open(i)}
              accessibilityRole="button"
              accessibilityLabel={`${label(t)}. Change time`}
              style={[styles.chipMain, { paddingLeft: spacing.md, gap: spacing.xs }]}>
              <Icon name="clock" size={18} color="onSurfaceVariant" />
              <AppText>{label(t)}</AppText>
            </Pressable>
            <Pressable
              onPress={() => onChange({ times: draft.times.filter((_, j) => j !== i) })}
              accessibilityRole="button"
              accessibilityLabel={`Remove ${label(t)}`}
              style={styles.chipRemove}>
              <Icon name="close" size={18} color="onSurfaceVariant" />
            </Pressable>
          </View>
        ))}
      </View>
      {draft.times.length < 8 && <Button label="Add a time" icon="plus" variant="text" onPress={() => open('new')} style={{ alignSelf: 'flex-start' }} />}
      {Platform.OS === 'ios' && editing !== null && (
        <DateTimePicker
          value={atTime(new Date(), editing === 'new' ? '09:00' : (draft.times[editing] ?? '09:00'))}
          mode="time"
          display="spinner"
          onValueChange={(_e, date) => apply(editing, date)}
        />
      )}
      {error && (
        <View style={[styles.row, { gap: spacing.xs }]} accessibilityLiveRegion="polite">
          <Icon name="alert" size={16} color="error" />
          <AppText variant="secondary" color="error" style={styles.fill}>
            {error}
          </AppText>
        </View>
      )}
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

function Frame({ stepLabel, onClose, children }: { stepLabel: string; onClose: () => void; children: ReactNode }) {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const scroll = useRef<ScrollViewInstance>(null);
  // Each step starts at the top.
  useEffect(() => scroll.current?.scrollTo({ y: 0, animated: false }), [stepLabel]);
  return (
    <ScrollView
      ref={scroll}
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={{
        paddingTop: insets.top + spacing.sm,
        paddingBottom: insets.bottom + spacing.xl,
        paddingHorizontal: 17,
        gap: spacing.md,
      }}>
      <View style={styles.header}>
        <Pressable onPress={onClose} accessibilityRole="button" accessibilityLabel="Close" style={styles.close}>
          <Icon name="close" size={22} color="primary" />
          <AppText color="primary">Close</AppText>
        </Pressable>
        <Pressable
          onPress={() => callEmergency()}
          accessibilityRole="button"
          accessibilityLabel="Emergency call"
          style={[styles.emergency, { backgroundColor: colors.critical, borderRadius: radius.full }]}>
          <Icon name="phone" size={18} color="onCritical" />
          <AppText variant="secondary" weight="bold" color="onCritical">
            Emergency
          </AppText>
        </Pressable>
      </View>
      <AppText variant="secondary" color="onSurfaceVariant">
        {stepLabel}
      </AppText>
      {children}
    </ScrollView>
  );
}

function Title({ children }: { children: string }) {
  return (
    <AppText variant="title" accessibilityRole="header" style={{ marginTop: -8 }}>
      {children}
    </AppText>
  );
}

function Mascot() {
  return (
    <Image
      source={require('@/assets/images/mascot/scan-prescription.png')}
      style={styles.mascot}
      contentFit="contain"
      accessible={false}
    />
  );
}

/** Figma "Camera/Viewfinder" + "Camera/Shutter button". */
function CameraStep({ onClose, onPhoto }: { onClose: () => void; onPhoto: (uri: string) => void }) {
  const { colors, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const [permission, requestPermission] = useCameraPermissions();
  const camera = useRef<CameraView>(null);
  const [busy, setBusy] = useState(false);

  if (!permission?.granted) {
    return (
      <View style={[styles.fill, { backgroundColor: colors.background, padding: 17, paddingTop: insets.top + 40, gap: spacing.md }]}>
        <AppText variant="title">Camera access</AppText>
        <AppText color="onSurfaceVariant">
          Renoko needs the camera to take a photo of your prescription. You can also go back and choose a photo instead.
        </AppText>
        <Button label="Allow camera" block onPress={requestPermission} />
        <Button label="Go back" variant="outlined" block onPress={onClose} />
      </View>
    );
  }

  const shoot = async () => {
    setBusy(true);
    try {
      const pic = await camera.current?.takePictureAsync({ quality: 0.9 });
      if (pic?.uri) onPhoto(pic.uri);
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={[styles.fill, { backgroundColor: '#000' }]}>
      <CameraView ref={camera} style={styles.fill} facing="back" />
      <View style={[styles.cameraBar, { paddingBottom: insets.bottom + spacing.xl }]}>
        <Button label="Cancel" variant="text" tone="onCritical" onPress={onClose} />
        <Pressable
          onPress={shoot}
          disabled={busy}
          accessibilityRole="button"
          accessibilityLabel="Take photo"
          accessibilityState={{ busy }}
          style={[styles.shutter, { borderColor: colors.onCritical }]}>
          <View style={[styles.shutterInner, { backgroundColor: colors.onCritical, opacity: busy ? 0.5 : 1 }]} />
        </Pressable>
        <View style={{ width: 80 }} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'center' },
  rowBetween: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' },
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  close: { minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 4 },
  emergency: { minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 14 },
  mascot: { width: 180, height: 189, alignSelf: 'center' },
  tip: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  photo: { width: '100%', height: 320, borderRadius: 12 },
  reading: { alignItems: 'center', gap: 16, paddingVertical: 24 },
  source: { borderLeftWidth: 3, gap: 2 },
  chips: { flexDirection: 'row', flexWrap: 'wrap' },
  chip: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, minHeight: 48 },
  chipMain: { flexDirection: 'row', alignItems: 'center', minHeight: 48 },
  chipRemove: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  radioRow: { minHeight: 48 },
  radio: { width: 22, height: 22, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  dot: { width: 12, height: 12 },
  cameraBar: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 24,
  },
  shutter: { width: 80, height: 80, borderRadius: 40, borderWidth: 4, alignItems: 'center', justifyContent: 'center' },
  shutterInner: { width: 64, height: 64, borderRadius: 32 },
});
