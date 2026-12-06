import type { ReactNode } from 'react';
import { KeyboardAvoidingView, Modal, Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAppTheme } from '@/theme/theme-provider';

import { AppText } from './app-text';

type BottomSheetProps = {
  visible: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
};

/** Figma "Sheets/Bottom sheet" with scrim and grabber. Tapping the scrim closes it. */
export function BottomSheet({ visible, title, onClose, children }: BottomSheetProps) {
  const { colors, radius, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={onClose}>
      {/* "padding" on Android too: the app is edge-to-edge, so the window does not resize for the keyboard
          and without it the keyboard covers the sheet's fields and buttons. */}
      <KeyboardAvoidingView style={styles.fill} behavior="padding">
        <Pressable
          style={[styles.fill, styles.scrim]}
          onPress={onClose}
          accessibilityRole="button"
          accessibilityLabel="Close"
        />
        <View
          accessibilityViewIsModal
          style={{
            backgroundColor: colors.surface,
            borderTopLeftRadius: radius.xl,
            borderTopRightRadius: radius.xl,
            paddingHorizontal: spacing.lg,
            paddingBottom: insets.bottom + spacing.lg,
            gap: spacing.md,
          }}>
          <View style={[styles.grabber, { backgroundColor: colors.outline }]} />
          <AppText variant="title" accessibilityRole="header">
            {title}
          </AppText>
          {children}
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1, justifyContent: 'flex-end' },
  scrim: { backgroundColor: 'rgba(0,0,0,0.32)' },
  grabber: { width: 36, height: 4, borderRadius: 2, alignSelf: 'center', marginTop: 12 },
});
