import { Stack } from 'expo-router';

import { useAppTheme } from '@/theme/theme-provider';

export default function TodayStack() {
  const { colors } = useAppTheme();
  return <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.background } }} />;
}
