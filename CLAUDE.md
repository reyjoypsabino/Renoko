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

## AI assistant guardrails (planned)
The assistant is the highest-risk feature. Build and change it with these rules.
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
- Firebase (planned, not wired up yet): Auth, Firestore (with offline persistence), Storage, Cloud Functions, Cloud Messaging. Lock down Firestore and Storage with security rules, and review the rules with every schema change.
- AI assistant (planned): called from a Cloud Function, never directly from the app.
- Prescription scan (planned): on-device text recognition where possible, otherwise a Function-based OCR.
- Install packages with `npx expo install <pkg>` so versions match the SDK.

## Project structure
```
src/app/            Expo Router routes (every file is a screen)
src/components/     shared UI components (template demo files here are to be removed)
src/theme/          tokens.ts and theme-provider.tsx (done)
src/hooks/          shared hooks
src/constants/      template theme file (to be replaced by src/theme)
src/services/       (planned) firebase and other service wrappers
src/features/       (planned) one folder per feature: today, meds, chat, vitals, profile, devices, summary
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

## Data model and security rules (planned)
Proposed Firestore layout, all data owned by a user. Confirm before building; update this section when it changes.
```
users/{uid}                          profile, emergency info, settings
users/{uid}/medicines/{id}           name, strength, schedule, notes
users/{uid}/doses/{id}               medicineId, scheduledAt, state: taken | missed | skipped
users/{uid}/vitals/{id}              type, value, unit, measuredAt, source: manual | device
users/{uid}/appointments/{id}        doctor, reason?, place?, startsAt (UTC), timeZone, reminder: none | 1h | 1d
users/{uid}/scans/{id}               status, extracted fields (image in Storage, owner-only)
users/{uid}/chats/{id}/messages/{id} chat history
users/{uid}/shares/{id}              doctor summary links, expiry, revoked
```
- Security rules deny by default. A user reads and writes only `users/{their uid}/**`. Validate field types and allowed values in the rules.
- Every schema change ships with updated `firestore.rules` / `storage.rules` and rule tests in the same change.
- Use timestamps in UTC plus the user's time zone for schedules.
- Develop and test against the **Firebase Emulator Suite** (Auth, Firestore, Functions, Storage), never against production.

## Environments and secrets
- Three Firebase projects: **dev**, **staging**, **production**. Production data (real PHI) is never used for development or testing.
- Secrets and keys never go in git. Keep `.env*` files in `.gitignore`, use EAS secrets for builds, and Firebase/Google Secret Manager for Cloud Functions.
- App config values (project IDs, public API identifiers) are not secrets, but anything that can read PHI or call the model is.
- If a secret is committed by mistake, treat it as leaked: rotate it first, then remove it from history.

## Testing and definition of done
- **Tools:** Jest with the jest-expo preset (set up; tests live next to the code as `*.test.ts`). Planned: React Native Testing Library for components; Firebase emulator for security-rules and Functions tests.
- **Must have tests:** dose-state logic (taken, missed, skipped, next, upcoming), reminder scheduling, vitals unit/status logic, red-flag detection, security rules, and anything else that touches medicines or vitals.
- **A task is done when:**
  1. `npx expo lint` and `npx tsc --noEmit` pass (aside from the known template errors until they are fixed);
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
```
Run lint and typecheck before calling a task done. Known issue: typecheck currently reports 2 errors in template files (`src/components/app-tabs.web.tsx` and `src/constants/theme.ts`, a missing `@/global.css` declaration).

## Conventions
- TypeScript, function components, one folder per feature.
- Test the dose-state logic (taken, missed, skipped, next, upcoming) and anything that touches medicines or vitals.
- Offline first for Today, medicines and emergency screens.
- Mark unfinished work as planned; do not describe it as working.

## Status
- Done: Expo scaffold, git repo, design tokens, theme provider.
- Next: shared component library from Figma, then the Today screen, then medicines, emergency/help, scan, vitals, chat, devices, summary.
