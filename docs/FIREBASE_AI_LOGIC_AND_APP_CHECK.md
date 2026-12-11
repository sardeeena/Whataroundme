# Firebase AI Logic & App Check Architecture

## Models & Grounding Flow (`AiTravelAssistantRepository.kt`)

| Role | Model Name | Thinking Level | Timeout |
|---|---|---|---|
| Primary Model | `gemini-4-hydrogen` | `ThinkingLevel.LOW` | `25,000 ms` |
| Failover Model | `gemini-3.5-flash-lite` | `ThinkingLevel.MINIMAL` | `35,000 ms` |

1. **Runtime Availability Preflight (M8.1)**:
   - Before instantiating `Firebase.ai` models, `AiTravelAssistantRepository.processPrompt()` inspects `FirebaseRuntimeRegistry.status.value` (`firebaseStatusProvider`).
   - If `!status.isAiAvailable` (`UNCONFIGURED` or `INITIALIZATION_FAILED`), it emits `AssistantStreamEvent.Failed` cleanly with diagnostic context confirming core offline discovery & trip planning remain available—never crashing on an uninitialized `FirebaseApp` or fabricating responses.
2. **Tool-Dispatch Planning Stage (`plannerSchema`)**:
   - Sends user prompt + active trip summary + preferred currency to Gemini with `responseMimeType = "application/json"` matching `plannerSchema`.
   - `parsePlannerJson(raw)` strips optional markdown code fences (` ```json ... ``` `) and guards `JSONException`, emitting `AssistantStreamEvent.Failed` cleanly if invalid.
3. **Real Tool Execution Stage**:
   - Executes real discovery/planning repositories: `PlaceRepository`, `StayRepository`, `ExperienceRepository`, `RoutingProvider`, and `TripRepository`.
4. **Grounded Streaming Synthesis Stage**:
   - Streams bilingual English/Arabic responses grounded strictly in `TOOL_RESULTS` JSON.
   - Fails over to `gemini-3.5-flash-lite` only on transient errors (`TimeoutCancellationException`, `RequestTimeoutException`, `QuotaExceededException`, `429`/`503`/`504`). Never falls back on HTTP `400`, `401`, `403`, App Check errors, or `CancellationException`.
   - Consequential trip writes (`CREATE_TRIP`, `ADD_ITEM`, `REMOVE_ITEM`, `REORDER_ITEM`) remain gated behind explicit user confirmation (`executeConfirmedAction`).

---

## Firebase App Check Initialization (`AppCheckInitializer.kt`)

`configureAppCheck(this, intent)` executes first in `MainActivity.onCreate(savedInstanceState)` **before** `AppContainer`, `setContent`, ViewModels, or `Firebase.ai`:

- **Debug Variants (`isDebugBuild == true`)**:
  - Reads `FIREBASE_APPCHECK_DEBUG_TOKEN` from launch `Intent` extras, writes `DEBUG_SECRET` synchronously via `.commit()` (`@SuppressLint("ApplySharedPref")`) without logging the token string, and installs `DebugAppCheckProviderFactory`.
  - No debug token is ever committed in source or packaged into `BuildConfig` (`ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")`).
- **Release Variants (`isDebugBuild == false`)**:
  - Ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extras completely and **never** installs `DebugAppCheckProviderFactory`.
  - Resolves `recaptcha_site_key` (`app/src/main/res/values/firebase_applet_config.xml`) via `resolveOptionalStringResource()` and installs `RecaptchaAppCheckProviderFactory`. If missing/blank, logs `Log.e`, sets `FirebaseAvailabilityState.INITIALIZATION_FAILED`, and keeps `isAiAvailable = false`.

---

## Verification Boundary

- **Verified in Container (JVM/Robolectric)**: Model configuration & schema compilation, `parsePlannerJson` fenced/malformed JSON handling, `executeConfirmedAction` persistence, `UNCONFIGURED` / missing release key fail-closed state transitions, `DefaultProviderStatusCatalog` accuracy, and `TravelAssistantScreen` unavailable banner rendering.
- **Requires Owner Device**: Live Firebase App Check token exchange and end-to-end streaming inference against Firebase Project `gen-lang-client-0012315062` (marked **PARTIAL** until completed per `docs/OWNER_DEVICE_VERIFICATION.md`).
