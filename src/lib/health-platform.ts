import { Platform } from 'react-native';

/** The phone's health store: Apple Health on iOS, Health Connect on Android. */
export const healthAppName = Platform.OS === 'android' ? 'Health Connect' : 'Apple Health';
