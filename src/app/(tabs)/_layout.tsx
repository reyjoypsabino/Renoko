import { Tabs } from 'expo-router/js-tabs';
import { useEffect } from 'react';

import { TabBar } from '@/components/tab-bar';
import { syncReminders } from '@/features/today/dose-store';
import { prepareReminders, useReminderTaps } from '@/lib/reminders';
import { useAppTheme } from '@/theme/theme-provider';

export default function TabsLayout() {
  const { colors } = useAppTheme();

  // Signed in: ask for notification permission once, schedule today's reminders, and open the
  // reminder screen when the user taps a notification.
  useEffect(() => {
    prepareReminders().then((ok) => {
      if (ok) void syncReminders();
    });
  }, []);
  useReminderTaps();

  return (
    <Tabs
      tabBar={(props) => <TabBar {...props} />}
      screenOptions={{ headerShown: false, sceneStyle: { backgroundColor: colors.background } }}>
      <Tabs.Screen name="(today)" options={{ title: 'Today' }} />
      <Tabs.Screen name="meds" options={{ title: 'Meds' }} />
      <Tabs.Screen name="ask" options={{ title: 'Ask' }} />
      <Tabs.Screen name="vitals" options={{ title: 'Vitals' }} />
      <Tabs.Screen name="help" options={{ title: 'Help' }} />
    </Tabs>
  );
}
