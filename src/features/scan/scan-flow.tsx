import { CameraView, useCameraPermissions } from 'expo-camera';
import { Image } from 'expo-image';
import * as ImagePicker from 'expo-image-picker';
import { useRouter } from 'expo-router';
import { useRef, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/app-text';
import { Banner } from '@/components/banner';
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { CheckboxRow } from '@/components/checkbox-row';
import { Icon } from '@/components/icon/icon';
import { TextField } from '@/components/text-field';
import { callEmergency } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

type Step = 'tips' | 'camera' | 'check' | 'details' | 'done';
const order: Step[] = ['tips', 'camera', 'check', 'details', 'done'];

const tips = ['Lay it flat', 'Use bright, even light', 'Fit the whole page in the frame', 'Avoid glare and shadows'];

/**
 * Prescription scan, from Figma "meds-scan / tips" (21:154), "review" (21:187) and "done" (21:206).
 * Figma numbers these steps 1, 3 and 7 of 7; steps between are not designed yet, so the camera and
 * the "confirm details" step use existing components and the counter shows the steps that exist.
 * Text recognition is not connected yet: the user types the details, and always confirms them.
 */
export function ScanFlow() {
  const router = useRouter();
  const [step, setStep] = useState<Step>('tips');
  const [photo, setPhoto] = useState<string>();
  const [consent, setConsent] = useState(false);
  const [keepPhoto, setKeepPhoto] = useState(true);
  const [details, setDetails] = useState({ name: '', amount: '', when: '' });
  const [submitted, setSubmitted] = useState(false);

  const close = () => router.back();
  const stepLabel = `Step ${order.indexOf(step) + 1} of ${order.length}`;

  const pickPhoto = async () => {
    const result = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], quality: 0.8 });
    if (!result.canceled && result.assets[0]) {
      setPhoto(result.assets[0].uri);
      setStep('check');
    }
  };

  if (step === 'camera') {
    return (
      <CameraStep
        onClose={() => setStep('tips')}
        onPhoto={(uri) => {
          setPhoto(uri);
          setStep('check');
        }}
      />
    );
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
          <CheckboxRow
            checked={consent}
            onChange={setConsent}
            label="I understand Renoko sends my photo to an AI service to read it. Only I can see my photos, and I can delete them any time."
          />
          <Button label="Continue" block disabled={!consent} onPress={() => setStep('camera')} />
          {!consent && (
            <AppText variant="secondary" color="onSurfaceVariant">
              Tick the box to continue.
            </AppText>
          )}
          <Button
            label="Choose a photo instead"
            variant="text"
            disabled={!consent}
            onPress={pickPhoto}
            style={{ alignSelf: 'center' }}
          />
        </>
      )}

      {step === 'check' && photo && (
        <>
          <Title>Check the photo</Title>
          <Image
            source={{ uri: photo }}
            style={styles.photo}
            contentFit="contain"
            accessibilityLabel="Your prescription photo"
          />
          <Button label="Use this photo" block onPress={() => setStep('details')} />
          <Button
            label="Retake"
            variant="outlined"
            block
            onPress={() => {
              setPhoto(undefined);
              setStep('camera');
            }}
          />
        </>
      )}

      {step === 'details' && (
        <>
          <Title>Check the details</Title>
          <Banner text="Automatic reading is not connected yet. Type what your prescription says. You check every detail before it is saved." />
          <TextField
            label="Medicine and strength"
            placeholder="Atorvastatin 20 mg"
            value={details.name}
            onChangeText={(name) => setDetails((d) => ({ ...d, name }))}
            error={submitted && !details.name.trim() ? 'Enter the medicine name' : undefined}
          />
          <TextField
            label="How much"
            placeholder="1 tablet"
            value={details.amount}
            onChangeText={(amount) => setDetails((d) => ({ ...d, amount }))}
            error={submitted && !details.amount.trim() ? 'Enter how much to take' : undefined}
          />
          <TextField
            label="When"
            placeholder="Every day · 9:00 pm"
            value={details.when}
            onChangeText={(when) => setDetails((d) => ({ ...d, when }))}
            error={submitted && !details.when.trim() ? 'Enter when to take it' : undefined}
          />
          <Button
            label="These details are right"
            block
            onPress={() => {
              setSubmitted(true);
              if (details.name.trim() && details.amount.trim() && details.when.trim()) setStep('done');
            }}
          />
        </>
      )}

      {step === 'done' && (
        <>
          <Title>All set</Title>
          <Mascot />
          <AppText variant="section" align="center">
            1 reminder added
          </AppText>
          <AppText color="onSurfaceVariant" align="center">
            You can change it any time in Meds.
          </AppText>
          <Card style={{ padding: 16, gap: 12 }}>
            <View style={styles.switchRow}>
              <AppText style={{ flex: 1 }}>Keep this photo in Renoko (private)</AppText>
              <ThemedSwitch value={keepPhoto && !!photo} onChange={setKeepPhoto} label="Keep this photo in Renoko" />
            </View>
            {photo && (
              <Button
                label="Delete photo now"
                variant="text"
                onPress={() => {
                  setPhoto(undefined);
                  setKeepPhoto(false);
                }}
              />
            )}
          </Card>
          <Button label="View my medicines" block onPress={() => router.replace('/meds')} />
        </>
      )}
    </Frame>
  );
}

function Frame({ stepLabel, onClose, children }: { stepLabel: string; onClose: () => void; children: ReactNode }) {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  return (
    <ScrollView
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

function ThemedSwitch({ value, onChange, label }: { value: boolean; onChange: (v: boolean) => void; label: string }) {
  const { colors } = useAppTheme();
  return (
    <Switch
      value={value}
      onValueChange={onChange}
      accessibilityLabel={label}
      trackColor={{ true: colors.primary, false: colors.divider }}
      thumbColor={colors.surface}
      ios_backgroundColor={colors.divider}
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
      const pic = await camera.current?.takePictureAsync({ quality: 0.8 });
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
  header: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  close: { minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 4 },
  emergency: { minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 14 },
  mascot: { width: 180, height: 189, alignSelf: 'center' },
  tip: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  photo: { width: '100%', height: 240, borderRadius: 12 },
  switchRow: { flexDirection: 'row', alignItems: 'center', gap: 12 },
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
