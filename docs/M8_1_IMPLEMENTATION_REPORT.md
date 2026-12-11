# M8.1 Implementation Report — CI Recovery, Firebase Configuration & Data Integrity

**Product**: What around me? (*Your world. Your trip. One app.*)  
**Repository**: `https://github.com/sardeeena/Whataroundme` (baseline commit audited: `cb4c9511fa0a5e74736af3641ee8a07e8d015601`)  
**Application ID**: `com.aistudio.whataroundme.kmtwqa` (`namespace = "com.example"`)  
**Milestone**: M8.1 — Corrective Reliability Release

---

## A. Executive Status

- **Code, CI Configuration, Room Integrity, Unit/Robolectric Tests & Local Build/Lint**: **COMPLETE** (`37` JVM/Robolectric tests passing, `0` failures/errors/skipped; `lintDebug` `0` errors / `96` warnings; `assembleDebug` passing; `processReleaseGoogleServices` passing).
- **Overall M8.1 Milestone**: **PARTIAL** — because GitHub Actions execution (`.github/workflows/android-ci.yml`) requires a manual owner push to GitHub, and live Firebase App Check attestation, Gemini AI streaming, MapLibre OpenGL rendering, GPS, and backup/restore require physical Android device verification.

---

## B. Baseline Inspected Before M8.1 Edits

| Component | Baseline Value Verified |
|---|---|
| Gradle Wrapper | `9.3.1` (`gradle/wrapper/gradle-wrapper.properties`) |
| Android Gradle Plugin (`agp`) | `9.1.1` |
| Kotlin / KSP | `2.4.21` / `2.3.14` |
| Compose BOM | `2024.09.00` |
| `compileSdk` / `targetSdk` / `minSdk` | `36` (`minorApiLevel = 1`) / `36` / `24` |
| Container JDK | OpenJDK `21.0.13.1` (`Temurin-21.0.13.1+2`) |
| Room | `2.7.0` (`version = 1`, `exportSchema = true`, `identityHash = "81d48ee921192940d2e242dacde00fbf"`) |
| Firebase BoM / Google Services Plugin | `35.1.0` / `4.5.0` |
| Firebase Project (`app/google-services.json`) | `gen-lang-client-0012315062` (App ID `1:138743188778:android:3453c9641a96efc7c22253`, package `com.aistudio.whataroundme.kmtwqa`) |
| Baseline Workflow (`.github/workflows/android-ci.yml`) | Used `android-actions/setup-android@v3` without explicit `packages` |

---

## C. Root Causes & Fixes Implemented in M8.1

| Defect / Finding | Root Cause | Fix & Files Changed | Status |
|---|---|---|---|
| **1. GitHub Actions CI Failed (`Failed to find package 'tools'`)** | `.github/workflows/android-ci.yml` used `android-actions/setup-android@v3`, which requests the removed legacy Android SDK `tools` package by default and did not specify `platforms;android-36.1`. | Upgraded to `android-actions/setup-android@v4` with `packages: platform-tools / platforms;android-36.1 / build-tools;36.0.0`, matching `compileSdk = 36 (minorApiLevel = 1)`. Preserved JDK 21, Gradle caching, unit tests, lint, debug APK assembly, and secret-free CI. | **COMPLETE (CI awaits manual push)** |
| **2. Firebase Config Discrepancy & Silent Release Risk** | Public repo commit `cb4c9511...` lacked `app/google-services.json`, whereas `app/google-services.json` and `firebase_applet_config.xml` are present in the AI Studio workspace (`package_name = "com.aistudio.whataroundme.kmtwqa"`). `app/build.gradle.kts` unconditionally set `MissingGoogleServicesStrategy.WARN`, risking silent release builds without Firebase resources, and `AppCheckInitializer` exposed no runtime state to `AiTravelAssistantRepository` or `DefaultProviderStatusCatalog` (which hardcoded `isConfigured = true`). | Set `MissingGoogleServicesStrategy.ERROR` when release/bundle Gradle tasks are requested (preserving `WARN` for offline/debug local dev). Added `FirebaseRuntimeRegistry` + `FirebaseRuntimeStatus` (`CONFIGURED_AND_INITIALIZED`, `UNCONFIGURED`, `INITIALIZATION_FAILED`), safe resource & `FirebaseApp` checks (no null dereference), release/debug separation, dynamic `DefaultProviderStatusCatalog`, non-blocking `TravelAssistantScreen` banner, and `AiTravelAssistantRepository` preflight short-circuit. | **COMPLETE (Live Firebase/App Check runtime is PARTIAL until device test)** |
| **3. Trip Duplication Silent `mapNotNull` Drop** | `TripRepository.duplicateTrip()` performed separate DAO reads before calling `duplicateTripGraph()`, and used `mapNotNull` on `origItems`, silently discarding any itinerary item whose `dayId` could not be mapped in `dayIdMap`. | Added `@Transaction TripDao.duplicateTripAtomically()` covering consistent read snapshot + strict `map` validation throwing `IllegalStateException` on any unmapped `dayId` + full graph insert/rollback; added `operationError` + snackbar handling in `TripPlannerViewModel` / `TripsScreen`. | **COMPLETE** |
| **4. Booking Non-Finite Amount Validation Gap** | `BookingRepository.recordExternalBooking()` checked `amount.isNaN() || amount < 0.0`, which rejected `NaN` and negatives but allowed `Double.POSITIVE_INFINITY` (e.g., `"Infinity".toDoubleOrNull()`). | Updated check to `!amount.isFinite() || amount < 0.0`, rejecting `NaN`, `+Infinity`, `-Infinity`, and negative numbers while preserving `0.0`, positive finite numbers, and `null`. Surfaced `onFailure` snackbar messages in `StayViewModel` and `ExperiencesViewModel`. | **COMPLETE** |

---

## D. Dependency Compatibility Review

Inspected `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`:
- Gradle `9.3.1`, AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Compose BOM `2024.09.00`, Room `2.7.0`, Firebase BoM `35.1.0`, Google Services `4.5.0`, Secrets Gradle Plugin `2.0.1`, MapLibre `13.8.0`.
- All dependencies resolve, compile, pass KSP Room schema generation (`1.json`), pass `37` JVM/Robolectric tests, and pass `lintDebug` (`0` errors) cleanly. No dependency upgrades were justified or introduced.

---

## E. Executed Verification Summary

- `./gradlew :app:testDebugUnitTest`: **PASSED** (`37` tests: `DatabaseAndRepositoryTest` 10, `NetworkReliabilityTest` 9, `UnitTests` 9, `ExampleRobolectricTest` 8, `ExampleUnitTest` 1 — `0` failures, `0` errors, `0` skipped).
- `./gradlew :app:lintDebug`: **PASSED** (`0` errors, `96` warnings).
- `./gradlew :app:assembleDebug`: **PASSED**.
- `./gradlew :app:processReleaseGoogleServices`: **PASSED**.
- `compile_applet`: **PASSED** (executed after final edits).
