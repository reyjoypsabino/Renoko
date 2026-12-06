# Production release checklist

The code for the live app is in place. These steps need accounts, signatures or people, so they cannot be done
from the repo. Do not ship to real users until every box is ticked.

## 1. Legal and compliance (blockers)
- [ ] **Google Cloud BAA** accepted for the production project.
- [ ] **Move the assistant from the Gemini API key to Vertex AI** (covered by the BAA). Update `functions/src/assistant.ts`
      to call Vertex with the function's service account, then remove `GEMINI_API_KEY`.
- [ ] Publish the **Terms** and **Privacy Policy**. Set `EXPO_PUBLIC_TERMS_URL` and `EXPO_PUBLIC_PRIVACY_URL` in the EAS
      `production` environment (the welcome screen links stay hidden until set). The stores also need the privacy URL.
- [ ] Clinical, legal and regional review of health content, support answers and emergency numbers.
- [ ] Written incident response plan, and a way to tell which users a breach touched (`auditLogs`).

## 2. Production Firebase project
1. Create a new project (not `demo-renoko`). Upgrade to **Blaze**, set a budget alert.
2. Firestore (Native mode), Authentication: enable **Google**, **Apple** and **Email link**.
   Authorized domains must include `<project-id>.firebaseapp.com`.
3. Android app `com.renoko.app`: add the SHA-1 and SHA-256 of the **production** keystore
   (`npx eas-cli@latest credentials`) and, after the first Play upload, the Play app-signing key.
4. iOS app `com.renoko.app`: enable Sign in with Apple (Apple Developer > Identifiers), and add the Apple provider in
   Firebase Auth with your Services ID, team ID and key.
5. Hosting: deploy any empty site so `<project-id>.firebaseapp.com` serves the email sign-in links.
6. Firestore **TTL policy** is in `firestore.indexes.json` (`auditLogs.expireAt`, six years). Deploy it with the indexes.
7. `npx firebase use --add` and pick the project with alias `prod`.

## 3. Deploy the backend
```bash
npm test && npm run test:rules
npm --prefix functions run eval        # must pass before the assistant ships
npx firebase deploy --only firestore:rules,firestore:indexes,storage,functions --project prod
```
- Audit entries go to `auditLogs`, rate-limit counters to `rateLimits`. Both are closed to the app by the rules.
- **App Check** (so only the real app can call the functions): add `@react-native-firebase/app-check` to the app with
  Play Integrity and App Attest, send the token with each function call, then deploy with `ENFORCE_APP_CHECK=true`.
  Not done in the app yet.

## 4. EAS environment `production`
```bash
npx eas-cli@latest env:create --environment production --name GOOGLE_SERVICES_JSON --type file --value ./firebase/config/prod/google-services.json --visibility secret
npx eas-cli@latest env:create --environment production --name EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID --value <web client id> --visibility plaintext
npx eas-cli@latest env:create --environment production --name EXPO_PUBLIC_TERMS_URL --value <url> --visibility plaintext
npx eas-cli@latest env:create --environment production --name EXPO_PUBLIC_PRIVACY_URL --value <url> --visibility plaintext
```
iOS also needs `GoogleService-Info.plist` for the production project. Replace `firebase/config/GoogleService-Info.plist`
or add a file variable and read it in `app.config.ts` the same way as `GOOGLE_SERVICES_JSON`.
Do **not** set `EXPO_PUBLIC_TEST_BUILD`.

## 5. Build and submit
```bash
npx eas-cli@latest build --profile production --platform all
npx eas-cli@latest submit --profile production --platform android   # then ios
```
Fill in the store listings: icons, screenshots, data-safety and privacy-label answers, age rating.

## 6. Test on real phones before release
Android and iOS, large font sizes, TalkBack and VoiceOver, light and dark; app lock, sign in with each method,
airplane mode (Today, medicines, Emergency), delete account, "Share a copy of my data".

## Still planned (not live features)
Watch and health-app sync, in-app purchase for Plus, family and caregiver access, doctor-summary PDF, 4-week summary,
check-up reminder notifications, dose snooze rescheduling, saved water count, prescription images in Storage
(rules deny all until then), MFA, forced session timeout, and App Check in the app. Keep these marked as planned in the UI.
