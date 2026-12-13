# Firebase AI Logic & App Check Architecture

## Models & Grounding Flow (`AiTravelAssistantRepository.kt`)

| Role | Model Name | Thinking Level | Timeout |
|---|---|---|---|
| Primary Model | `gemini-4-hydrogen` | `ThinkingLevel.LOW` | `25,000 ms` |
| Failover Model | `gemini-3.5-flash-lite` | `ThinkingLevel.MINIMAL` | `35,000 ms` |

1. **Runtime Availability Preflight**:
   - Before instantiating `Firebase.ai` models lazily (`by lazy`), `AiTravelAssistantRepository.processPrompt()` inspects `FirebaseRuntimeRegistry.status.value` (`firebaseStatusProvider`).
   - If `!status.isAiAvailable` (`UNCONFIGURED` or `INITIALIZATION_FAILED`), it emits `AssistantStreamEvent.Failed` cleanly with diagnostic context confirming core offline discovery and trip planning remain available—never crashing on an uninitialized `FirebaseApp` or fabricating responses.
2. **Tool-Dispatch Planning Stage (`plannerSchema`)**:
   - Streams structured JSON via `generateContentStream()` matching `plannerSchema` (`Schema.obj(...)`, `responseMimeType = "application/json"`, `maxOutputTokens = 4096`).
   - `parsePlannerJson(raw)` handles optional markdown code fences and catches `JSONException`, emitting `AssistantStreamEvent.Failed` cleanly if unreadable.
3. **Real Tool Execution Stage**:
   - Executes real discovery/planning repositories: `PlaceRepository`, `StayRepository`, `ExperienceRepository`, `RoutingProvider`, and `TripRepository`.
4. **Grounded Streaming Synthesis Stage**:
   - Streams bilingual English/Arabic responses grounded strictly in `TOOL_RESULTS` JSON.
   - Fails over to `gemini-3.5-flash-lite` only on transient errors (`TimeoutCancellationException`, `RequestTimeoutException`, `QuotaExceededException`, `429`/`503`/`504`). Never falls back on HTTP `400`, `401`, `403`, App Check errors, or `CancellationException`.
   - Consequential trip writes (`CREATE_TRIP`, `ADD_ITEM`, `REMOVE_ITEM`, `REORDER_ITEM`) remain gated behind explicit user confirmation (`executeConfirmedAction`).

---

## Firebase App Check Initialization (`AppCheckInitializer.kt`)

`configureAppCheck(this, intent)` executes first in `MainActivity.onCreate(savedInstanceState)` **before** `AppContainer`, `setContent`, ViewModels, or `Firebase.ai` (never in an `Application` subclass):

- **Debug Variants (`isDebugBuild == true`)**:
  - Reads `FIREBASE_APPCHECK_DEBUG_TOKEN` from launch `Intent` extras, writes `DEBUG_SECRET` synchronously via `.commit()` (`@SuppressLint("ApplySharedPref")`) without logging the token string, and installs `DebugAppCheckProviderFactory`.
  - No debug token is ever committed in source or packaged into `BuildConfig` (`ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")`), and `sharedpref` is excluded from `backup_rules.xml` / `data_extraction_rules.xml`.
- **Release Variants (`isDebugBuild == false`)**:
  - Ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extras completely and **never** installs `DebugAppCheckProviderFactory`.
  - Resolves `recaptcha_site_key` (`app/src/main/res/values/firebase_applet_config.xml`, currently `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU`) via `resolveOptionalStringResource()` and installs `RecaptchaAppCheckProviderFactory`. If missing or blank, logs `Log.e`, sets `FirebaseAvailabilityState.INITIALIZATION_FAILED`, and keeps `isAiAvailable = false`.

---

## Verification Boundary

- **VERIFIED in Container (JVM/Robolectric)**: Model configuration & schema compilation (`gemini-4-hydrogen` / `gemini-3.5-flash-lite`), `parsePlannerJson` fenced/malformed JSON handling, `executeConfirmedAction` persistence, `UNCONFIGURED` / missing release key fail-closed state transitions, `DefaultProviderStatusCatalog` accuracy, and `TravelAssistantScreen` unavailable banner rendering.
- **BLOCKED (Requires Firebase/GCP Console & Owner Device)**:
  - Verifying in Google Cloud Console & Firebase Console (`gen-lang-client-0012315062`) that `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` is active, restricted to `com.aistudio.whataroundme.kmtwqa`, and bound in App Check.
  - Registering device debug tokens and executing live App Check token exchange + end-to-end Gemini streaming inference on a Play-enabled device/emulator (see `docs/OWNER_DEVICE_VERIFICATION.md`).
  - App Check must **not** be treated as production-ready or switched to enforcement until those console and device checks pass.
