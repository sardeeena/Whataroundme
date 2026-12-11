# Firebase AI Logic & App Check Architecture

## Models & Grounding Flow (`AiTravelAssistantRepository.kt`)

| Role | Model Name | Thinking Level | Timeout |
|---|---|---|---|
| Primary Model | `gemini-4-hydrogen` | `ThinkingLevel.LOW` | `25,000 ms` |
| Failover Model | `gemini-3.5-flash-lite` | `ThinkingLevel.MINIMAL` | `35,000 ms` |

1. **Tool-Dispatch Planning Stage (`plannerSchema`)**:
   - Sends user prompt + active trip summary + preferred currency to Gemini with `responseMimeType = "application/json"` matching `plannerSchema`.
   - M8 `parsePlannerJson(raw)` strips optional markdown code fences (` ```json ... ``` `) and guards `JSONException`, emitting `AssistantStreamEvent.Failed` cleanly instead of crashing if the planner produces invalid JSON.
2. **Real Tool Execution Stage**:
   - Executes real local/provider tools based on the plan: `PlaceRepository.searchPlaces()`, `StayRepository.searchAccommodations()`, `ExperienceRepository.searchExperiences()`, `RoutingProvider.calculateRoute()`, and `TripRepository` trip/budget inspection.
3. **Grounded Streaming Synthesis Stage**:
   - Streams final bilingual English/Arabic response grounded strictly in discovered `TOOL_RESULTS` JSON (`[OpenStreetMap Data]`, `[Estimated]`, `[AI Suggestion]`, `[Partner Link Required]`).
   - Transient failures (`429`, `503`, `504`, `QuotaExceededException`, `RequestTimeoutException`, `ServerException`) automatically fail over to `gemini-3.5-flash-lite`.
   - `CancellationException` is always rethrown to respect coroutine structured concurrency.
   - Trip/itinerary write proposals (`PendingAssistantAction`) require explicit user tap on **Confirm Action** (`executeConfirmedAction`).

---

## Firebase App Check Initialization (`AppCheckInitializer.kt`)

`configureAppCheck(this, intent)` is invoked at the very start of `MainActivity.onCreate(savedInstanceState)` **before** `AppContainer`, Compose `setContent`, ViewModels, or any `Firebase.ai` call:

1. Initializes `FirebaseApp.initializeApp(context)` if not yet initialized.
2. **Debug Builds (`BuildConfig.DEBUG`)**:
   - Reads `FIREBASE_APPCHECK_DEBUG_TOKEN` from launch `Intent` extras (`adb shell am start ... --es FIREBASE_APPCHECK_DEBUG_TOKEN ...` or AI Studio test harness).
   - Writes `com.google.firebase.appcheck.debug.DEBUG_SECRET` into `com.google.firebase.appcheck.debug.store.<persistenceKey>` using **synchronous `.commit()`** (annotated `@SuppressLint("ApplySharedPref")`) so the secret is immediately readable before installing `DebugAppCheckProviderFactory.getInstance()`.
   - Also adds `ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")` in `app/build.gradle.kts` `secrets {}` so `.env` debug tokens never leak into `BuildConfig`.
3. **Release Builds (`!BuildConfig.DEBUG`)**:
   - Reads `@string/recaptcha_site_key` (`app/src/main/res/values/firebase_applet_config.xml`) and installs `RecaptchaAppCheckProviderFactory.getInstance(siteKey)`.

---

## Verification Boundary

- **Verified in Container**: Compilation, `parsePlannerJson` fenced/malformed JSON unit tests, `executeConfirmedAction` Room persistence tests, and `lintDebug` (0 `ApplySharedPref` warnings).
- **Requires Device / Emulator**: Live Firebase App Check token exchange and end-to-end Gemini response streaming (see `docs/OWNER_DEVICE_VERIFICATION.md`).
