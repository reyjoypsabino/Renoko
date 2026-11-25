import { Image } from 'expo-image';
import { useRef, useState } from 'react';
import {
  Keyboard,
  KeyboardAvoidingView,
  Linking,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  TextInput,
  View,
  type ScrollViewInstance,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/components/app-text';
import { EmergencyCard } from '@/components/emergency-card';
import { Icon } from '@/components/icon/icon';
import { tabBarBottomSpace } from '@/components/tab-bar';
import { getEmergencyNumber } from '@/lib/emergency';
import { useAppTheme } from '@/theme/theme-provider';

import { checkRedFlags } from './red-flags';

type Message =
  | { id: string; from: 'user' | 'renoko'; text: string }
  | { id: string; from: 'emergency'; crisis: boolean };

const starters = ['Headache', 'Fever', 'Dizzy', 'Stomach ache', 'Cough'];

const greeting =
  'Hi, I am Renoko. I am an AI assistant, not a doctor. Tell me how you feel, and I will share general guidance.';

// The AI backend (Cloud Function) is not connected yet. Until it is, the app says so plainly
// instead of inventing an answer. Never show an unchecked model reply here.
const notConnectedReply =
  'Thanks for telling me. The Renoko assistant is not connected yet, so I cannot answer. If you feel unwell, contact your doctor or pharmacist. If it feels urgent, use the Emergency button.';

/** Figma iOS "chat / starters" (20:216) plus red-flag escalation from "chat / redflag". */
export function AskScreen() {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const scrollRef = useRef<ScrollViewInstance>(null);
  const nextId = useRef(0);
  const [draft, setDraft] = useState('');
  const [messages, setMessages] = useState<Message[]>([]);

  const send = (text: string) => {
    const trimmed = text.trim();
    if (!trimmed) return;
    const flags = checkRedFlags(trimmed);
    const id = String(nextId.current++);
    setMessages((m) => [
      ...m,
      { id: `${id}-u`, from: 'user', text: trimmed },
      flags.urgent
        ? { id: `${id}-e`, from: 'emergency', crisis: flags.crisis }
        : { id: `${id}-r`, from: 'renoko', text: notConnectedReply },
    ]);
    setDraft('');
    // Close the keyboard so the emergency card and its Call button are fully visible.
    if (flags.urgent) Keyboard.dismiss();
    requestAnimationFrame(() => scrollRef.current?.scrollToEnd({ animated: true }));
  };

  const showUrgent = () => {
    const id = nextId.current++;
    setMessages((m) => [...m, { id: `${id}-e`, from: 'emergency', crisis: false }]);
    Keyboard.dismiss();
    requestAnimationFrame(() => scrollRef.current?.scrollToEnd({ animated: true }));
  };

  return (
    <KeyboardAvoidingView
      style={{ flex: 1, backgroundColor: colors.background }}
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}>
      {/* Figma "Navigation/Chat header" */}
      <View style={{ paddingTop: insets.top + (Platform.OS === 'android' ? spacing.xs : spacing.sm), paddingHorizontal: 17 }}>
        <View style={[styles.headerRow, Platform.OS === 'android' && styles.appBar]}>
          {/* iOS large title; Android Material 3 small top app bar title. */}
          <AppText variant={Platform.OS === 'android' ? 'section' : 'largeTitle'} accessibilityRole="header">
            Renoko
          </AppText>
          <Pressable
            onPress={() => Linking.openURL(`tel:${getEmergencyNumber()}`)}
            accessibilityRole="button"
            accessibilityLabel={`Emergency, call ${getEmergencyNumber()}`}
            style={[styles.emergency, { backgroundColor: colors.critical, borderRadius: radius.full, gap: spacing.sm }]}>
            <Icon name="phone" size={18} color="onCritical" />
            <AppText variant="secondary" weight="bold" color="onCritical">
              Emergency
            </AppText>
          </Pressable>
        </View>
        <AppText variant="secondary" color="onSurfaceVariant" style={{ marginTop: spacing.sm }}>
          AI assistant, not a doctor. General guidance only.
        </AppText>
      </View>

      <ScrollView
        ref={scrollRef}
        style={{ flex: 1 }}
        contentContainerStyle={{ paddingHorizontal: 17, paddingVertical: spacing.md, gap: spacing.md }}>
        {messages.length === 0 && (
          <Image
            source={require('@/assets/images/mascot/ai-companion.png')}
            style={styles.mascot}
            contentFit="contain"
            accessible={false}
          />
        )}
        <RenokoBubble text={greeting} />
        {messages.length === 0 && (
          <View style={[styles.starters, { gap: spacing.sm }]}>
            {starters.map((s) => (
              <Pressable
                key={s}
                onPress={() => send(s)}
                accessibilityRole="button"
                accessibilityHint="Sends this to Renoko"
                style={[
                  styles.chip,
                  { backgroundColor: colors.surface, borderColor: colors.outline, borderRadius: radius.full },
                ]}>
                <AppText variant="button">{s}</AppText>
              </Pressable>
            ))}
          </View>
        )}
        {messages.map((m) =>
          m.from === 'emergency' ? (
            <View key={m.id} accessibilityLiveRegion="assertive">
              <EmergencyCard title={m.crisis ? 'You are not alone' : 'This may be urgent'} />
              {m.crisis && (
                <AppText style={{ marginTop: spacing.sm }}>
                  Please call emergency services or a crisis line now. If you can, stay with someone you trust.
                </AppText>
              )}
            </View>
          ) : m.from === 'user' ? (
            <UserBubble key={m.id} text={m.text} />
          ) : (
            <RenokoBubble key={m.id} text={m.text} />
          ),
        )}
      </ScrollView>

      {/* Figma "Chat/Composer" */}
      <View
        style={{
          borderTopWidth: 1,
          borderTopColor: colors.divider,
          paddingHorizontal: spacing.lg,
          paddingTop: spacing.sm,
          paddingBottom: tabBarBottomSpace(insets) + spacing.sm,
          gap: spacing.sm,
        }}>
        <Pressable
          onPress={showUrgent}
          accessibilityRole="button"
          accessibilityLabel="This feels urgent"
          accessibilityHint="Shows emergency options"
          style={[
            styles.urgent,
            { borderColor: colors.critical, backgroundColor: colors.surface, borderRadius: radius.full, gap: spacing.sm },
          ]}>
          <Icon name="alert" size={18} color="critical" />
          <AppText variant="button">This feels urgent</AppText>
        </Pressable>
        <View style={[styles.inputRow, { gap: spacing.sm }]}>
          <TextInput
            value={draft}
            onChangeText={setDraft}
            placeholder="Describe how you feel"
            placeholderTextColor={colors.onSurfaceVariant}
            accessibilityLabel="Describe how you feel"
            returnKeyType="send"
            onSubmitEditing={() => send(draft)}
            style={[
              styles.input,
              {
                color: colors.onSurface,
                backgroundColor: colors.surface,
                borderColor: colors.outline,
                borderRadius: radius.full,
              },
            ]}
          />
          <Pressable
            onPress={() => send(draft)}
            accessibilityRole="button"
            accessibilityLabel="Send"
            disabled={!draft.trim()}
            style={[styles.send, { backgroundColor: colors.primary, opacity: draft.trim() ? 1 : 0.5 }]}>
            <Icon name="send" size={22} color="onPrimary" />
          </Pressable>
        </View>
      </View>
    </KeyboardAvoidingView>
  );
}

/** Figma "Chat/Chat bubble A" (Renoko, with avatar). */
function RenokoBubble({ text }: { text: string }) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View style={[styles.bubbleRow, { gap: spacing.sm }]} accessible accessibilityLabel={`Renoko says: ${text}`}>
      <Image source={require('@/assets/images/mascot/avatar-face.png')} style={styles.avatar} accessible={false} />
      <View
        style={[
          styles.bubble,
          { backgroundColor: colors.surface, borderColor: colors.divider, borderRadius: radius.lg, padding: 15 },
        ]}>
        <AppText>{text}</AppText>
      </View>
    </View>
  );
}

/** Figma "Chat/Chat bubble B" (user). */
function UserBubble({ text }: { text: string }) {
  const { colors, radius } = useAppTheme();
  return (
    <View
      accessible
      accessibilityLabel={`You said: ${text}`}
      style={[styles.userBubble, { backgroundColor: colors.primaryContainer, borderRadius: radius.lg, padding: 15 }]}>
      <AppText color="onPrimaryContainer">{text}</AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  appBar: { minHeight: 64 },
  headerRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  emergency: { minHeight: 44, flexDirection: 'row', alignItems: 'center', paddingHorizontal: 14 },
  mascot: { width: 152, height: 178, alignSelf: 'center' },
  starters: { flexDirection: 'row', flexWrap: 'wrap' },
  chip: { minHeight: 44, borderWidth: 1, paddingHorizontal: 16, justifyContent: 'center' },
  bubbleRow: { flexDirection: 'row', alignItems: 'flex-end', paddingRight: 17 },
  avatar: { width: 32, height: 32, borderRadius: 16 },
  bubble: { flex: 1, borderWidth: 1 },
  userBubble: { alignSelf: 'flex-end', maxWidth: '80%' },
  urgent: { alignSelf: 'flex-start', minHeight: 44, flexDirection: 'row', alignItems: 'center', borderWidth: 2, paddingHorizontal: 16 },
  inputRow: { flexDirection: 'row', alignItems: 'center' },
  input: { flex: 1, minHeight: 48, borderWidth: 1, paddingHorizontal: 16, fontSize: 16 },
  send: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
});
