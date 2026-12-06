import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useState } from 'react';
import { View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';

import { AnimatedSplash, type SplashState } from '@/features/splash/animated-splash';
import { AppLockProvider } from '@/lib/app-lock';
import { SessionProvider, useSession } from '@/lib/session';
import { ThemeProvider, useAppTheme } from '@/theme/theme-provider';

// Keep the native splash up until the animated splash has drawn, so there is no blank flash.
SplashScreen.preventAutoHideAsync().catch(() => {});
SplashScreen.setOptions({ fade: true, duration: 200 });

function RootStack() {
  const { scheme, colors } = useAppTheme();
  const session = useSession();
  const [splashDone, setSplashDone] = useState(false);
  const ready = session.status === 'ready';

  const splashState: SplashState =
    session.status === 'error' ? 'error' : session.offline ? 'offline' : session.slow ? 'slow' : 'loading';

  return (
    <AppLockProvider active={ready && session.onboarded}>
    <View style={{ flex: 1, backgroundColor: colors.background }}>
      <StatusBar style={scheme === 'dark' ? 'light' : 'dark'} />
      {ready && (
        <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.background } }}>
          {/* Signed in on this device: the app. */}
          <Stack.Protected guard={session.onboarded}>
            <Stack.Screen name="(tabs)" />
            <Stack.Screen name="scan" options={{ presentation: 'fullScreenModal' }} />
            <Stack.Screen name="profile" />
          </Stack.Protected>
          {/* Not signed in: welcome and sign-up. Emergency stays reachable on every step. */}
          <Stack.Protected guard={!session.onboarded}>
            <Stack.Screen name="welcome" />
          </Stack.Protected>
        </Stack>
      )}
      {!splashDone && (
        <AnimatedSplash
          state={splashState}
          visible={!ready}
          onHidden={() => setSplashDone(true)}
          onRetry={session.retry}
          onLayout={() => SplashScreen.hideAsync().catch(() => {})}
        />
      )}
    </View>
    </AppLockProvider>
  );
}

export default function RootLayout() {
  return (
    <SafeAreaProvider>
      <ThemeProvider>
        <SessionProvider>
          <RootStack />
        </SessionProvider>
      </ThemeProvider>
    </SafeAreaProvider>
  );
}
