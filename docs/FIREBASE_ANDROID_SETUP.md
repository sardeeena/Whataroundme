# Firebase Android Setup (`What around me?`)

## Provisioned Firebase Identity (Verified in AI Studio Workspace)

| Property | Value | Source File |
|---|---|---|
| Firebase Project ID | `gen-lang-client-0012315062` | `app/google-services.json` |
| Firebase Project Number | `138743188778` | `app/google-services.json` |
| Storage Bucket | `gen-lang-client-0012315062.firebasestorage.app` | `app/google-services.json` |
| Android Mobile SDK App ID | `1:138743188778:android:3453c9641a96efc7c22253` | `app/google-services.json` |
| Android Package (`applicationId`) | `com.aistudio.whataroundme.kmtwqa` | `app/build.gradle.kts` & `app/google-services.json` |
| Android Code Namespace | `com.example` | `app/build.gradle.kts` |
| App Check reCAPTCHA Site Key | `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` | `app/src/main/res/values/firebase_applet_config.xml` |

---

## M8.1 Investigation: Repository vs. Workspace Discrepancy

- Public repository commit `cb4c9511fa0a5e74736af3641ee8a07e8d015601` lacked `app/google-services.json`.
- Inspection of the AI Studio Android workspace confirms **both `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` ARE present on disk**, provisioned for Firebase project `gen-lang-client-0012315062` and Android package `com.aistudio.whataroundme.kmtwqa` (matching `defaultConfig.applicationId` cleanly).
- Neither `app/google-services.json` nor `firebase_applet_config.xml` is listed in `/.gitignore` or `/app/.gitignore`. When exporting from AI Studio and committing manually to GitHub, **make sure both files are staged and pushed** so the remote repository stays synchronized with the AI Studio project.

---

## Gradle & Build Behavior (`app/build.gradle.kts`)

- **Google Services Plugin**: `com.google.gms.google-services` (`4.5.0`) + `Firebase BoM` (`35.1.0`: `firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`).
- **Release vs. Debug Missing-Config Strategy**:
  - **Release / Bundle tasks (`assembleRelease`, `bundleRelease`)**: `missingGoogleServicesStrategy = MissingGoogleServicesStrategy.ERROR` — prevents silently producing a broken release build without Firebase configuration.
  - **Debug / Test / Lint tasks**: `MissingGoogleServicesStrategy.WARN` — preserves offline/debug local development and testing of core non-Firebase pillars if a fork builds without `google-services.json`.
- **Disabled Products**: `firebase-firestore` and `firebase-auth` remain commented out (MVP/M8.1 is strictly local-first via Room).

---

## Runtime Initialization & Operating Modes (`AppCheckInitializer.kt`)

M8.1 separates three runtime situations cleanly via `FirebaseRuntimeRegistry` (`FirebaseRuntimeStatus`):

1. **Firebase Configured & Initialized (`CONFIGURED_AND_INITIALIZED`)**:
   - `google_app_id` and `project_id` string resources exist, default `FirebaseApp` initializes safely, and either `DebugAppCheckProviderFactory` (debug build) or `RecaptchaAppCheckProviderFactory` (release build with valid `recaptcha_site_key`) installs cleanly.
   - Note: Local SDK initialization does **not** prove live network attestation until executed on a device/emulator against Firebase.
2. **Firebase Unconfigured (`UNCONFIGURED`)**:
   - `google_app_id` / `project_id` resources are absent or `FirebaseApp.initializeApp(context)` returns `null`.
   - `configureAppCheck()` exits without crashing or dereferencing `FirebaseApp.getInstance()`, logs a clean warning, sets `isAiAvailable = false`, and reports `isEnabled = false` in `DefaultProviderStatusCatalog`.
3. **Initialization Failed (`INITIALIZATION_FAILED`)**:
   - e.g., release build missing `recaptcha_site_key` or an unexpected init exception. `isAiAvailable` stays `false`, errors are logged safely without leaking debug secrets, and `TravelAssistantScreen` renders a non-blocking unavailable disclosure banner while core **Explore, Stay, Experiences, Trip Planner, and Profile** features continue operating 100% locally/offline.
