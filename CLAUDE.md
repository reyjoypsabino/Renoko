@AGENTS.md

# Renoko

Renoko is an AI health companion that helps people in the community manage their own health. It is meant for everyday users, including people who are older or not comfortable with technology, so clarity and accessibility come before cleverness.

## Key features
1. **AI health assistant**: chat that answers health questions in plain language and points people to real care when needed.
2. **Medicine and check-up reminders**: dose schedules, taken/missed/skipped tracking, appointment reminders, local and push notifications.
3. **Vitals tracking**: add readings manually, or sync them from connected smartwatches (HealthKit on iOS, Health Connect on Android).
4. **Prescription scan**: use the camera with computer vision and machine learning to read a prescription. The user always reviews and confirms before anything is saved.

Also designed: a doctor summary the user can share, profile and emergency info, and device management.

## Safety and product rules (these override convenience)
- Renoko **does not diagnose** and **never suggests or changes doses**. Reminders only repeat what the user or their clinician set.
- Red-flag symptoms in chat must escalate to the emergency card with a call button, not a normal reply.
- **Emergency help is always free, works offline and needs no account.** Never put it behind sign-in or a network call.
- Health data is private and must meet the HIPAA rules below. Do not log it, do not send it to analytics, and never put API keys or model keys in the app. AI calls go through a backend (Cloud Functions).
- Scan results are suggestions. Show them for review; never auto-save OCR output.
- Emergency numbers must depend on the user's region. The design shows 911, which is only the US.
- Health content needs clinical, legal and regional review before launch.

## HIPAA compliance
Renoko handles health information, so build to HIPAA standards even where the law may not strictly apply to a consumer app. Treat everything below as a hard requirement. This is engineering guidance, not legal advice; a compliance/legal review is required before launch.

- **PHI** is any health data tied to a person: medicines, doses, vitals, prescriptions and scan images, chat messages about health, appointments, device data, emergency info. Treat all of it as PHI.
- **Business Associate Agreements (BAAs):** only send PHI to vendors we have a signed BAA with. That includes Google Cloud/Firebase (BAA must be accepted for the project) and the AI model provider. Before adding any new service or SDK that could see PHI, confirm a BAA exists.
- **Firebase scope:** use only BAA-covered services for PHI (Auth, Firestore, Cloud Functions, Cloud Storage; verify against Google's current covered-products list). Do **not** put PHI in Analytics, Crashlytics, Remote Config, Performance Monitoring or any other uncovered product.
- **Push notifications:** payloads must never contain PHI. Use generic text such as "You have a reminder" and fetch details after the app opens. The same goes for lock-screen notification content.
- **Minimum necessary:** collect and expose only the data a feature needs. Send the AI model only the context required for the question, and strip names and identifiers where possible.
- **Encryption:** TLS for all traffic. Encrypted at rest on the server (Firebase default). On device, store tokens and sensitive data in `expo-secure-store`, not AsyncStorage. Do not leave PHI in plain-text local files, caches or logs.
- **Access control:** each user can read and write only their own data. Enforce this in Firestore and Storage security rules (deny by default), and test the rules. Family or caregiver access and doctor sharing need explicit, revocable consent.
- **Authentication:** require sign-in for any PHI (emergency info stays available without it, see above). Support biometric/app lock, automatic session timeout, and re-authentication for sensitive actions. Multi-factor authentication should be offered.
- **Audit logging:** record who accessed or changed PHI and when (server-side, in Cloud Functions), without writing the PHI itself into the log. Retain logs according to policy.
- **No PHI in logs, crash reports, analytics events, URLs, error messages or screenshots.** Redact before logging. Disable screenshots and the app-switcher preview on screens that show PHI where the platform allows.
- **Prescription scans and images:** store in private Storage paths with owner-only rules, never public URLs. Delete the raw image once the user has confirmed the extracted data, unless they choose to keep it.
- **User rights:** the user can view, export and delete their data. Account deletion removes their PHI from Firestore, Storage and backups within the retention window.
- **Data sharing:** the doctor summary share must be user-initiated, show what is being shared, and use expiring links or a share sheet, never an open public link.
- **Breach readiness:** keep an incident response plan, and make sure we can tell which users' data was affected.
- **Test accounts and dev data:** never use real PHI in development, tests, screenshots or Figma. Use synthetic data.

## AI assistant guardrails
The assistant is the highest-risk feature. Build and change it with these rules.
Built: Cloud Function `askRenoko` (`functions/src/`) on Claude (`claude-opus-5-5`, key in Secret Manager `ANTHROPIC_API_KEY`). Order: sign-in -> rule-based red flags (`red-flags.ts`, shared with the app) -> `aiConsent` -> minimum-necessary records summary (`context.ts`: medicines, today's doses, readings and targets, check-up dates and reasons, allergies and conditions; no name, email, doctors, places, contacts or notes) -> model with structured output -> output check (`safety.ts`: doses, dose changes, diagnosis, reassurance, product suggestions) -> safe fallback. The app calls it with fetch (`src/services/ai.ts`). Evaluation set: `functions/eval/cases.v1.json` (rules part runs in Jest; `npm --prefix functions run eval` runs the model, costs money). Chat history is not stored yet (planned). An Anthropic BAA is required before real PHI.
- **Role:** general health information and support only. It never diagnoses, never recommends starting, stopping or changing a medicine or dose, and never tells the user they are "fine" or that a symptom is "nothing to worry about".
- **Always point to care:** for anything beyond general information, suggest the user contact a pharmacist, doctor or local health service.
- **Red flags:** detect urgent symptoms (for example chest pain, trouble breathing, stroke signs, severe bleeding, overdose, allergic reaction) and crisis language (self-harm, suicide). Stop the normal reply and show the emergency card with a call button. For self-harm, also show a regional crisis line. Detection must not depend only on the model; keep a rule-based check on the Cloud Function as a backstop.
- **Disclosure:** the assistant says it is an AI, not a clinician, and Renoko is not a medical device. Show this in onboarding and visibly in chat.
- **Grounding:** answers about the user's own medicines or vitals use their saved data, and say when data is missing instead of guessing. Do not invent dosages, interactions or sources.
- **Server side only:** the system prompt, safety checks and model key live in Cloud Functions, never in the app. Send the minimum context needed and strip identifiers (see HIPAA).
- **Fail safe:** if the model, network or safety check fails, show a clear message and the emergency/help options. Never return an unchecked reply.
- **Evaluation set:** keep a versioned list of risky and ordinary prompts (dose questions, red flags, self-harm, jailbreak attempts, non-English input) with expected behavior. It must pass before any prompt, model or safety change ships. Use synthetic data only.
- **Logging:** log safety events (red flag shown, reply blocked) without the message text or other PHI.

## Tech stack
- React Native + Expo (SDK 58) with Expo Router, TypeScript.
- Firebase via **React Native Firebase v27** (modular API only, e.g. `getFirestore()`, `doc()`, `onSnapshot()`; the namespaced `firestore().collection()` API is removed). Wired: Auth (passwordless email link + Google) and Firestore (offline persistence on by default). Planned: Storage (scan images), Cloud Functions, Cloud Messaging. Lock down Firestore and Storage with security rules, and review the rules with every schema change.
- React Native Firebase needs a **development build**; the app no longer runs in Expo Go (`npx expo run:android`, or `eas build --profile development`).
- All Firebase access goes through `src/services/firebase.ts` (init + emulator connection), `src/services/auth.ts` and `src/services/db/` (live sync, converters, writes). Screens never import `@react-native-firebase/*` directly.
- Google sign-in needs `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID` (the web OAuth client from the real Firebase project) plus the app's SHA-1 in that project; steps in `firebase/config/README.md`. Without the client ID, development builds sign in **test Google accounts on the Auth emulator** (`signInWithEmulatorGoogle`, synthetic emails only) and release builds say Google is not set up. Google errors map to plain messages (`GoogleSignInError.reason`). The first name from Google prefills the details step.
- AI assistant: Cloud Function `askRenoko` in `functions/` (TypeScript, its own package.json; build with `npm --prefix functions run build`). Pure guardrail modules there are tested from the app's Jest suite (`src/features/ask/guardrails.test.ts`). For local development, put `ANTHROPIC_API_KEY=...` in the root `.env`; `npm run emulators` copies it to `functions/.secret.local`. Without it the assistant answers "cannot answer right now".
- Prescription scan: on-device OCR (`@infinitered/react-native-mlkit-text-recognition`: Google ML Kit on Android and iOS with the model bundled in the app, so it works offline and on first use; the photo never leaves the phone) plus a tested rule-based parser (`src/features/scan/prescription-parser.ts`). The user edits and confirms every field; Renoko's copy of the photo is deleted after saving. Datasets and results: `docs/prescription-scan-datasets.md`; `npm run eval:scan` measures the parser on a synthetic Hugging Face set (downloaded to gitignored `scan-eval-data/`, no license to redistribute). No custom model is trained (planned only, see the doc).
- Install packages with `npx expo install <pkg>` so versions match the SDK.

## Project structure
```
src/app/            Expo Router routes (every file is a screen)
src/components/     shared UI components (template demo files here are to be removed)
src/theme/          tokens.ts and theme-provider.tsx (done)
src/hooks/          shared hooks
src/constants/      template theme file (to be replaced by src/theme)
src/services/       firebase.ts, auth.ts, db/ (Firestore sync, converters, writes, dev seed)
src/features/       one folder per feature: today, meds, checkups, vitals, profile, welcome, summary, ...
src/data/           records.ts (stored shapes), types.ts (screen shapes), mock.ts (planned screens only)
functions/          Cloud Functions (askRenoko AI assistant, guardrails, eval set)
firebase/           firestore.rules, storage.rules, indexes, rules tests, config/ (demo app config)
```
Keep non-route code outside `src/app/`.

## Design system
- Source of truth: Figma file `56CPtqmngRc4kcdfnuQoAp` (tokens, iOS/Android components, 22 screens, each in light and dark).
- Never hard-code colors, font sizes, spacing or radii. Use `useAppTheme()` from `src/theme/theme-provider.tsx`, which exposes `colors`, `typography`, `spacing`, `radius` from `src/theme/tokens.ts`.
- Design standards (required, not optional): **WCAG 2.2 AA** on both platforms, **Apple Human Interface Guidelines (HIG)** on iOS, and **Material Design 3** on Android. The shared tokens keep one visual system; platform behavior follows each guideline.
- When implementing from Figma, use the Figma MCP tools: `create_session` first, then `get_design_context` (load the figma-design-to-code skill before it), and adapt the output to existing components and tokens.

## Accessibility: WCAG 2.2 AA
Every screen and component must meet WCAG 2.2 Level AA. Check this when building, not afterward.
- **Contrast:** text at least 4.5:1 (3:1 for large text 24px+ or 19px+ bold); UI components, icons and focus indicators at least 3:1. Check light and dark themes separately.
- **Not color alone:** status always uses an icon plus words (taken, missed, skipped, in target, above target), never color only.
- **Text size:** body text at least 15. Support the user's system text size (Dynamic Type on iOS, font scale on Android) without clipping or overlap; test at large sizes. Do not disable font scaling.
- **Touch targets:** at least 44x44pt (iOS) and 48x48dp (Android); this is stricter than WCAG 2.2's 24x24 minimum (2.5.8). Keep spacing between targets.
- **Screen readers:** every interactive element has an `accessibilityLabel`, `accessibilityRole` and, where it changes, `accessibilityState`. Test with VoiceOver and TalkBack. Group related content logically, and announce loading, errors and toasts (`accessibilityLiveRegion` / announcements).
- **Focus and order:** logical reading and focus order, visible focus indicator (the `focus` token), and no focused element hidden behind sticky bars or keyboards (2.4.11).
- **Gestures:** every drag, swipe or long-press action has a simple single-tap alternative (2.5.7). No path-based or multi-finger-only gestures.
- **Forms:** visible labels (not placeholder-only), error text with an icon explaining how to fix it, and do not make users re-enter data they already gave (3.3.7). Use the right keyboard types and autofill hints. Authentication must not rely on a memory or cognitive test alone (3.3.8).
- **Motion and time:** respect reduce-motion; no flashing content; no hard time limits on forms or sign-in without a way to extend. Do not rely on sound or haptics alone.
- **Help placement:** emergency help is reachable from the same place on every main screen (3.2.6).
- **Plain language:** short sentences, no unexplained medical jargon, and labels that say what the control does.

## Platform guidelines
Use the shared tokens for color, type and spacing, but follow the platform's own patterns for structure and behavior. Branch with `Platform.select` or `.ios.tsx` / `.android.tsx` files where they differ.
- **iOS (Apple HIG):** large collapsing titles, a bottom tab bar with 5 or fewer tabs, swipe-back navigation, sheets with a grabber for secondary tasks, system alerts for confirmations, SF Pro text and SF Symbols-style icons, safe-area and Dynamic Island aware layouts, standard iOS controls (switch, segmented control, pickers), and haptics used sparingly.
- **Android (Material 3):** top app bar and a navigation bar with active-indicator pills, Material components and states (ripple, filled/tonal/outlined buttons, FAB where it fits), bottom sheets and snackbars, Roboto text, system back and predictive back gesture, edge-to-edge layouts with correct insets, and Material You dynamic color only if it keeps the brand and contrast requirements.
- **Both:** follow the Figma iOS and Android pages for each platform's version of a component, support light and dark mode, portrait and landscape where practical, and tablet/foldable layouts that do not stretch phone UI.
- If a design conflicts with a guideline or WCAG, flag it to the user before shipping it; accessibility wins over visual preference.

## Data model and security rules
Firestore layout, all data owned by a user. Enforced in `firebase/firestore.rules`; app-side shapes in `src/data/records.ts`. Change this section, the rules and the rule tests together.
```
users/{uid}                          firstName?, region?, aiConsent, dataConsentAt?, onboardedAt?,
                                     emergency? {contacts[], allergies?, conditions?, bloodType?},
                                     targets? {bloodPressure {sysMin, sysMax, diaMin, diaMax}}
users/{uid}/medicines/{id}           name, strength, form, amount, food: any | with | without, notes?,
                                     times ["HH:mm"], startDate, endDate?, remindersOn, pillsLeft?, fromScan, timeZone
users/{uid}/doses/{medId_date_HHmm}  medicineId, date, time, state: open | taken | skipped, takenAt?, snoozedUntil?
users/{uid}/vitals/{id}              type, value | systolic+diastolic(+pulse), unit, measuredAt, source: manual | device, sourceLabel?
users/{uid}/appointments/{id}        doctor, reason?, place?, startsAt (Timestamp), timeZone, reminder: none | 1h | 1d
(planned) users/{uid}/scans/{id}               status, extracted fields (image in Storage, owner-only)
(planned) users/{uid}/chats/{id}/messages/{id} chat history
(planned) users/{uid}/shares/{id}              doctor summary links, expiry, revoked
```
- Every document has `createdAt` / `updatedAt` from `serverTimestamp()` (the rules check this); doses have `updatedAt` only.
- **Derived, never stored:** today's dose list, `missed` (an open dose more than 60 min late), `next` / `upcoming`, the 7-day history, vitals trends and in-target status. Tested pure functions compute them (`schedule-logic.ts`, `vitals-logic.ts`).
- Dose ids are fixed (`{medicineId}_{YYYY-MM-DD}_{HHmm}`) so a dose is recorded once even when two phones are offline; the rules check the id matches the fields.
- UI code does not await writes: offline, a write's promise settles only when the server confirms, but the local snapshot updates at once.
- The region is also kept on the device (secure-store) so the emergency number works signed out.
- Sign-out stops listeners, terminates Firestore and clears its offline cache, so no PHI stays on the phone.
- Security rules deny by default. A user reads and writes only `users/{their uid}/**`. Validate field types and allowed values in the rules.
- Every schema change ships with updated `firestore.rules` / `storage.rules` and rule tests in the same change.
- Use timestamps in UTC plus the user's time zone for schedules.
- Develop and test against the **Firebase Emulator Suite** (Auth, Firestore, Functions, Storage), never against production. Development builds connect to the emulators automatically (`src/services/firebase.ts`; Android emulator host 10.0.2.2, override with `EXPO_PUBLIC_EMULATOR_HOST` for a physical phone).
- The bundled app config (`firebase/config/`) is the placeholder project **`demo-renoko`**; the `demo-` prefix stops the SDKs and CLI from reaching a real project. Real dev / staging / production configs come once those projects exist and the BAA is accepted.
- The Auth emulator does not send email: on "Check your email", development builds show "Open sign-in link (emulator)". Profile has a development-only "Load sample data (emulator)" button (synthetic data).

## Environments and secrets
- Three Firebase projects: **dev**, **staging**, **production**. Production data (real PHI) is never used for development or testing.
- Secrets and keys never go in git. Keep `.env*` files in `.gitignore`, use EAS secrets for builds, and Firebase/Google Secret Manager for Cloud Functions.
- Local values live in one root **`.env`** (gitignored; `.env.example` is the committed blank template, so add every new variable there too).
  - `EXPO_PUBLIC_*` values are built into the app and readable by anyone: public identifiers only.
  - Names without that prefix are server-only secrets (e.g. `ANTHROPIC_API_KEY`). Expo does not bundle them; `npm run secrets:sync` (run by `npm run emulators`) copies them to `functions/.secret.local` for the Functions emulator, and refuses to run if a secret-looking value has the `EXPO_PUBLIC_` prefix.
  - Never print, log or paste `.env` values. Production uses `firebase functions:secrets:set` and EAS environment variables, not this file.
- App config values (project IDs, public API identifiers) are not secrets, but anything that can read PHI or call the model is.
- If a secret is committed by mistake, treat it as leaked: rotate it first, then remove it from history.

## Testing and definition of done
- **Tools:** Jest with the jest-expo preset (tests live next to the code as `*.test.ts`). Security-rules tests in `firebase/tests/` run in Node against the Firestore emulator (`npm run test:rules`, separate Jest config). Planned: React Native Testing Library for components; Functions tests.
- **Must have tests:** dose-state logic (taken, missed, skipped, next, upcoming), reminder scheduling, vitals unit/status logic, red-flag detection, security rules, and anything else that touches medicines or vitals.
- **A task is done when:**
  1. `npx expo lint` and `npx tsc --noEmit` pass;
  2. relevant tests pass and new logic has tests;
  3. no PHI appears in logs, analytics or error messages;
  4. colors, type and spacing come from tokens;
  5. the screen works in light and dark mode, with large text, and with a screen reader;
  6. offline behavior is checked for Today, medicines and emergency;
  7. security rules are updated if data shape changed.
- Cleanup to do: fix the two template type errors and remove unused template demo files.

## Commands
```bash
npx expo start         # dev server
npx expo lint          # lint
npx tsc --noEmit       # typecheck
npm test               # Jest unit tests (jest-expo preset)
npx expo-doctor        # check dependencies and config
npx expo run:android   # build and install the development build (needed for Firebase)
npm run emulators      # builds functions, then Auth / Firestore / Storage / Functions emulators (needs Java 21)
npm --prefix functions run eval   # run the AI evaluation set against the model (needs key, costs money)
npm run eval:scan      # download synthetic prescription labels and measure the scan parser
npm run test:rules     # Firestore security-rules tests (starts the emulator; needs Java 21)
```
The Firebase CLI needs **Java 21+** (`JAVA_HOME`); the Android Gradle build uses Java 17.
`firebase` (JS SDK, a dev dependency for the rules tests) is pinned to the version React Native Firebase uses, so there is one copy of `@firebase/app-compat`. Keep them in step when upgrading.
Run lint and typecheck before calling a task done.

## Conventions
- TypeScript, function components, one folder per feature.
- Test the dose-state logic (taken, missed, skipped, next, upcoming) and anything that touches medicines or vitals.
- Offline first for Today, medicines and emergency screens.
- Mark unfinished work as planned; do not describe it as working.

## Status
- Done: Expo scaffold, design tokens, theme provider (light / dark / same as phone), component library, Today, meds, check-ups, emergency/help, vitals (blood pressure), welcome and sign-up flow, Renoko Plus screen.
- Done (Firebase foundation): Auth (email link; Google with real accounts in development: the dev Firebase project's Web client ID is in `.env` and the debug SHA-1 is registered; only the Google sign-in step uses the real project, the app's data stays on the emulators), Firestore for profile, medicines, doses, appointments and vitals, with owner-only rules and rule tests; offline cache cleared on sign-out.
- Weekly summary ("Your week", last 7 days) is built from saved doses, readings and check-ups (`summary-logic.ts`, tested); the 4-week view is planned.
- Empty states use the `EmptyState` component with the Renoko mascot (`assets/images/mascot/`); keep the mascots in the UI. Today and Check-ups open with a `MascotBanner` (mascot + greeting or next check-up). Mascot PNGs need a transparent background.
- Still sample data or not saved (planned): device sync, water (counts on screen only, labelled "Not saved yet"), Renoko Plus purchases. Medicines can be added by scanning (saved after review); there is no manual add or edit form outside the scan yet. Emergency contacts and medical info are read from Firestore but cannot be edited yet.
- Done (AI assistant): `askRenoko` Cloud Function with rule-based red flags (app and server), consent check, records summary, output check and fail-safe; Ask screen calls it, shows the emergency card or the regional crisis line (`getCrisisLine`), asks for AI consent inline; Profile > Privacy has an AI help switch. Tested on the emulator without a model key.
- Next: model key for dev and an eval run, Cloud Functions audit log store and account deletion, Storage for scans, add/edit medicine, real Firebase projects and BAA, Sign in with Apple.
