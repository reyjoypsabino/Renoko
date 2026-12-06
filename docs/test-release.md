# Team test release (Android, synthetic data)

A closed test build for the team, on the **dev** Firebase project. No BAA is signed yet, so testers
use **made-up details only**; the welcome screen says so (`EXPO_PUBLIC_TEST_BUILD=1`). Not for real
users or real health information. That needs the Google Cloud BAA (with Gemini moved to Vertex AI) and a staging project first.

## 1. Sign in to the tools (once)
```bash
npx firebase login
npx eas-cli@latest login        # free Expo account
npx eas-cli@latest init         # links the app to an EAS project (adds extra.eas.projectId)
```

## 2. Dev Firebase project (console)
1. Upgrade to the **Blaze** plan (Cloud Functions and Secret Manager need it). Set a budget alert.
2. Firestore: create the database (Native mode, a region near testers).
3. Authentication > Sign-in method: enable **Google** and **Email link**.
   Settings > Authorized domains: `<project-id>.firebaseapp.com` must be listed.
4. Project settings > Android app `com.renoko.app`: add the **SHA-1 and SHA-256** of the EAS keystore
   (`npx eas-cli@latest credentials` > Android > preview). SHA-256 lets the email sign-in link open the app.
5. Download that app's `google-services.json` to `firebase/config/dev/google-services.json`.
6. Hosting: run `npx firebase init hosting` once (any empty public folder) and deploy it, so
   `<project-id>.firebaseapp.com` serves the email sign-in links.

## 3. Deploy the backend
```bash
npx firebase use --add                       # pick the dev project, alias "dev"
npx firebase functions:secrets:set GEMINI_API_KEY --project dev
npm --prefix functions run eval              # must pass before the assistant ships (costs money)
npx firebase deploy --only firestore:rules,firestore:indexes,storage,functions --project dev
```

## 4. EAS environment ("preview")
```bash
npx eas-cli@latest env:create --environment preview --name GOOGLE_SERVICES_JSON --type file --value ./firebase/config/dev/google-services.json --visibility secret
npx eas-cli@latest env:create --environment preview --name EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID --value <web client id> --visibility plaintext
```
`app.config.ts` reads `GOOGLE_SERVICES_JSON`, and the email link domain follows that project. A test
build with the demo config stops with an error on purpose.

## 5. Build and share
```bash
npx eas-cli@latest build --profile preview --platform android
```
EAS prints an install link and QR code. Testers open it on their Android phone and allow installing
from the browser. Rebuild after changing native config; JS-only fixes can later go out with `eas update`.

## Before each test round
- `npx expo lint`, `npx tsc --noEmit`, `npm test`, `npm run test:rules` pass.
- Testers know: synthetic data only, the assistant is an AI and not a clinician, and the emergency
  number shown depends on the region picked.
