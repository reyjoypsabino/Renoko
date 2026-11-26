# Firebase app config

These files point the app at the **local emulator project `demo-renoko`** only. They hold placeholder
values, no real keys. The `demo-` prefix makes the Firebase SDKs and CLI refuse to talk to any real project.

When the dev / staging / production Firebase projects exist (with the Google Cloud BAA accepted), download each
project's `google-services.json` and `GoogleService-Info.plist` and switch files per build profile
(EAS environment), and replace `demo-renoko.firebaseapp.com` in `app.json` with the project's auth domain.
These files are app config, not secrets, but never commit service-account keys.

## Turning on real Google sign-in

Until these steps are done, development builds use **test Google accounts on the Auth emulator**
("Continue with Google" opens a "Choose a Google account" sheet). Synthetic emails only.

1. Create the real Firebase project (dev first) and accept the Google Cloud BAA before any real PHI.
2. Firebase console > Authentication > Sign-in method: enable **Google** (and Email link).
3. Firebase console > Project settings > Android app `com.renoko.app`: add the **SHA-1** fingerprints:
   - development builds (the shared React Native debug keystore, `android/app/debug.keystore`):
     `5E:8F:16:06:2E:A3:CD:2C:4A:0D:54:78:76:BA:A6:F3:8C:AB:F6:25`
   - EAS builds: the SHA-1 from `npx eas-cli@latest credentials` (Android > keystore)
   - Play Store: the "App signing key" SHA-1 from Play Console.
   A missing SHA-1 shows "Google sign-in is not set up correctly for this app yet" (Android DEVELOPER_ERROR).
4. Download the new `google-services.json` and `GoogleService-Info.plist` into this folder (replacing the
   demo files), per build profile.
5. Copy the **Web client ID** (OAuth client type 3, "Web client (auto created by Google Service)") into the root
   `.env` as `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID=...` (public, not a secret), and set the same value in EAS
   environment variables for cloud builds.
6. Rebuild the development build (`npx expo run:android`), because the config files are native.
