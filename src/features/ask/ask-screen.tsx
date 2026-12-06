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
import { Button } from '@/components/button';
import { Card } from '@/components/card';
import { EmergencyCard } from '@/components/emergency-card';
import { Icon } from '@/components/icon/icon';
import { tabBarBottomSpace } from '@/components/tab-bar';
import { getCrisisLine, getEmergencyNumber } from '@/lib/emergency';
import { askAssistant, basedOnLabel, type AssistantResult, type AssistantTurn } from '@/services/ai';
import { setAiConsent } from '@/services/db/user-data';
import { useAppTheme } from '@/theme/theme-provider';

import { checkRedFlags } from './red-flags';

type Message =
  | { id: string; from: 'user'; text: string }
  | { id: string; from: 'renoko'; text: string; basedOn?: string }
  | { id: string; from: 'emergency'; crisis: boolean }
  | { id: string; from: 'typing' }
  /** AI help is off; `question` is sent again once the user turns it on. */
  | { id: string; from: 'consent'; question: string };

const starters = ['Headache', 'Fever', 'Dizzy', 'Stomach ache', 'Cough'];

const greeting =
  'Hi, I am Renoko, an AI assistant, not a doctor. I can explain health topics in plain words, help you understand the medicines, readings and check-ups saved in Renoko, and suggest simple things to try at home. I do not diagnose or change doses.';

/** How many earlier messages go with each question, so follow-ups make sense. */
const HISTORY_TURNS = 12;

/**
 * Figma iOS "chat / starters" (20:216) plus red-flag escalation from "chat / redflag".
 * Replies come from the askRenoko Cloud Function, which runs its own red-flag rules, the model and an
 * output check. The same rules also run here first, so emergencies escalate offline, with no network.
 */
export function AskScreen() {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const scrollRef = useRef<ScrollViewInstance>(null);
  const nextId = useRef(0);
  const [draft, setDraft] = useState('');
  const [messages, setMessages] = useState<Message[]>([]);
  const [busy, setBusy] = useState(false);

  const scrollToEnd = () => requestAnimationFrame(() => scrollRef.current?.scrollToEnd({ animated: true }));
  const newId = () => String(nextId.current++);

  const toMessage = (r: AssistantResult, question: string): Message => {
    const id = newId();
    switch (r.kind) {
      case 'answer':
        return { id, from: 'renoko', text: r.reply, basedOn: basedOnLabel(r.used) };
      case 'urgent':
      case 'crisis':
        Keyboard.dismiss();
        return { id, from: 'emergency', crisis: r.kind === 'crisis' };
      case 'consent':
        return { id, from: 'consent', question };
      case 'unavailable':
        return { id, from: 'renoko', text: r.reply };
    }
  };

  /** Ask the function, showing "thinking" until the result replaces it. */
  const ask = async (question: string, history: AssistantTurn[]) => {
    const typingId = newId();
    setBusy(true);
    setMessages((m) => [...m, { id: typingId, from: 'typing' }]);
    scrollToEnd();
    const result = await askAssistant(question, history);
    setMessages((m) => m.map((x) => (x.id === typingId ? toMessage(result, question) : x)));
    setBusy(false);
    scrollToEnd();
  };

  const send = (text: string) => {
    const trimmed = text.trim();
    if (!trimmed || busy) return;
    setDraft('');
    const flags = checkRedFlags(trimmed);
    setMessages((m) => [...m, { id: newId(), from: 'user', text: trimmed }]);
    if (flags.urgent) {
      // Never wait for the network: show the emergency card at once.
      setMessages((m) => [...m, { id: newId(), from: 'emergency', crisis: flags.crisis }]);
      // Close the keyboard so the emergency card and its Call button are fully visible.
      Keyboard.dismiss();
      scrollToEnd();
      return;
    }
    const history: AssistantTurn[] = messages
      .filter((m): m is Extract<Message, { from: 'user' | 'renoko' }> => m.from === 'user' || m.from === 'renoko')
      .slice(-HISTORY_TURNS)
      .map((m) => ({ from: m.from, text: m.text }));
    void ask(trimmed, history);
  };

  const turnOnAi = async (consentId: string, question: string) => {
    setBusy(true);
    try {
      await setAiConsent(true);
    } catch {
      setBusy(false);
      setMessages((m) => [
        ...m,
        { id: newId(), from: 'renoko', text: 'I could not turn on AI help. Check your internet connection and try again.' },
      ]);
      return;
    }
    setMessages((m) => m.filter((x) => x.id !== consentId));
    void ask(question, []);
  };

  const keepAiOff = (consentId: string) =>
    setMessages((m) => [
      ...m.filter((x) => x.id !== consentId),
      {
        id: newId(),
        from: 'renoko',
        text: 'Okay, AI help stays off. You can turn it on any time in Profile, under Privacy. The Emergency button always works.',
      },
    ]);

  const showUrgent = () => {
    setMessages((m) => [...m, { id: newId(), from: 'emergency', crisis: false }]);
    Keyboard.dismiss();
    scrollToEnd();
  };

  return (
    // "padding" on both platforms (Expo keyboard guide): Android is edge-to-edge, so the window does not
    // resize for the keyboard. "height" changed this view's own size, which re-measured against the tab bar
    // hiding and showing and made the screen jump up and down in a loop.
    <KeyboardAvoidingView style={{ flex: 1, backgroundColor: colors.background }} behavior="padding">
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
        {messages.map((m) => {
          switch (m.from) {
            case 'emergency':
              return (
                <View key={m.id} accessibilityLiveRegion="assertive">
                  <EmergencyCard title={m.crisis ? 'You are not alone' : 'This may be urgent'} />
                  {m.crisis && <CrisisHelp />}
                </View>
              );
            case 'user':
              return <UserBubble key={m.id} text={m.text} />;
            case 'renoko':
              return <RenokoBubble key={m.id} text={m.text} note={m.basedOn} />;
            case 'typing':
              return <RenokoBubble key={m.id} text="Thinking…" live />;
            case 'consent':
              return (
                <Card key={m.id} style={{ padding: spacing.lg, gap: spacing.md }}>
                  <AppText variant="section" accessibilityRole="header">
                    Turn on AI help?
                  </AppText>
                  <AppText>
                    To answer, Renoko sends your question and a short summary of your medicines, today&apos;s doses,
                    readings, check-ups, allergies and conditions to an AI service. Your name, email and contacts are
                    not sent.
                  </AppText>
                  <AppText variant="secondary" color="onSurfaceVariant">
                    You can turn this off any time in Profile, under Privacy.
                  </AppText>
                  <Button label="Turn on AI help" block busy={busy} onPress={() => turnOnAi(m.id, m.question)} />
                  <Button label="Not now" variant="text" block disabled={busy} onPress={() => keepAiOff(m.id)} />
                </Card>
              );
          }
        })}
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
            disabled={!draft.trim() || busy}
            accessibilityState={{ disabled: !draft.trim() || busy, busy }}
            style={[styles.send, { backgroundColor: colors.primary, opacity: draft.trim() && !busy ? 1 : 0.5 }]}>
            <Icon name="send" size={22} color="onPrimary" />
          </Pressable>
        </View>
      </View>
    </KeyboardAvoidingView>
  );
}

/** Crisis line for the user's region (works offline: it only opens the dialer). */
function CrisisHelp() {
  const { spacing } = useAppTheme();
  const line = getCrisisLine();
  return (
    <View style={{ marginTop: spacing.sm, gap: spacing.sm }}>
      <AppText>
        {line
          ? `You can talk to someone now. ${line.name} is free and listens without judging.`
          : 'Please call emergency services now.'}{' '}
        If you can, stay with someone you trust.
      </AppText>
      {line && (
        <Button
          label={`Call ${line.number}`}
          icon="phone"
          variant="outlined"
          block
          onPress={() => Linking.openURL(`tel:${line.number.replace(/\s/g, '')}`)}
          accessibilityHint={`Calls ${line.name}`}
        />
      )}
    </View>
  );
}

/** Figma "Chat/Chat bubble A" (Renoko, with avatar). */
function RenokoBubble({ text, note, live }: { text: string; note?: string; live?: boolean }) {
  const { colors, radius, spacing } = useAppTheme();
  return (
    <View
      style={[styles.bubbleRow, { gap: spacing.sm }]}
      accessible
      accessibilityLabel={`Renoko says: ${text}${note ? ` ${note}` : ''}`}
      accessibilityLiveRegion={live ? 'polite' : undefined}>
      <Image source={require('@/assets/images/mascot/avatar-face.png')} style={styles.avatar} accessible={false} />
      <View
        style={[
          styles.bubble,
          { backgroundColor: colors.surface, borderColor: colors.divider, borderRadius: radius.lg, padding: 15, gap: spacing.sm },
        ]}>
        <AppText color={live ? 'onSurfaceVariant' : undefined}>{text}</AppText>
        {note && (
          <AppText variant="secondary" color="onSurfaceVariant">
            {note}
          </AppText>
        )}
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
