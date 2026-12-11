# M8 Implementation Report — Reliability, Data Integrity & AI Studio Compatibility

**Product**: What around me? (*Your world. Your trip. One app.*)  
**Platform**: Native Android (Kotlin + Jetpack Compose, single-module `:app`)  
**Milestone**: M8 — Reliability, Data Integrity & AI Studio Compatibility

---

## A. Project Configuration & Baseline Audit

| Configuration Field | Verified Value |
|---|---|
| Package / Namespace (`app/build.gradle.kts`) | `com.example` |
| Application ID (`defaultConfig.applicationId`) | `com.aistudio.whataroundme.kmtwqa` |
| `minSdk` / `targetSdk` / `compileSdk` | `24` / `36` / `36` (`minorApiLevel = 1`) |
| Root Project Name (`settings.gradle.kts`) | `what-around-me` |
| Gradle Wrapper (`gradle-wrapper.properties`) | `9.3.1` |
| Android Gradle Plugin (`agp`) | `9.1.1` |
| Kotlin / KSP | `2.4.21` / `2.3.14` |
| Jetpack Compose BOM | `2024.09.00` |
| Room (`room-runtime`, `room-ktx`, `room-compiler`) | `2.7.0` (`exportSchema = true`, Schema v1) |
| Firebase BoM | `35.1.0` (`firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`) |
| MapLibre Android SDK | `13.8.0` (`org.maplibre.gl:android-sdk-opengl`) |
| Google Services Plugin | `4.5.0` (`MissingGoogleServicesStrategy.WARN`) |
| Firebase Project (`app/google-services.json`) | `gen-lang-client-0012315062` (Project #`138743188778`) |
| Firebase Android App ID | `1:138743188778:android:3453c9641a96efc7c22253` |
| App Check reCAPTCHA Site Key | Configured in `app/src/main/res/values/firebase_applet_config.xml` |

### Baseline Execution (Before M8 Edits)
- `./gradlew :app:testDebugUnitTest`: **BUILD SUCCESSFUL** — 23 baseline tests passed.
- `./gradlew :app:lintDebug`: **BUILD SUCCESSFUL** — 0 errors, 95 warnings (including `ApplySharedPref` on `AppCheckInitializer.kt`, while `backup_rules.xml` and `data_extraction_rules.xml` were template placeholders).

---

## B. Verified Defects Found & Resolved in M8

| Area | Verified Defect in Baseline | M8 Resolution | Status |
|---|---|---|---|
| **Trip Duplication (`TripRepository.duplicateTrip`)** | Copied only `Trip`, `TripDay`, and `ItineraryItem` rows; omitted `TripDestinationEntity`, `TravelNoteEntity`, and `TripExpenseEntity`; also inserted each table outside a single atomic `@Transaction`, risking partial copies on failure. | Added `TripDao.getDestinationsSync`, `getNotesSync`, `getExpensesSync`, `insertExpenses`, `insertNotes`, and `@Transaction duplicateTripGraph(...)`. Duplication now copies trip metadata, destinations (preserving `sortOrder`), days, itinerary items (remapping `dayId`), notes, and expenses (clearing `linkedBookingId = null`) atomically with fresh UUIDs, never copying bookings and leaving the source trip untouched. | **COMPLETE** |
| **Booking Provenance & Concurrency (`BookingRepository`, `TripDetailScreen.kt`)** | `BookingRecordCard` displayed raw `booking.status.name` (e.g., `CONFIRMED` without clarifying user-reported status), snackbar copy did not stress unverified provenance, `recordExternalBooking()` lacked concurrent `SQLiteConstraintException` idempotency fallback and negative/blank validation, and no guard prevented marking user-reported bookings as provider-verified. | Added `Booking.isProviderVerified`, `Booking.provenanceLabel(isArabic)`, `BookingStatus.label(isArabic)`, `DataOriginBadge` + `testTag` provenance labels in `TripDetailScreen.kt`, updated Stay/Experiences snackbars, hardened `recordExternalBooking()` validation and `SQLiteConstraintException` idempotent recovery, and added `markProviderVerified()` rejecting `BookingKind.EXTERNAL_USER_REPORTED`. | **COMPLETE** |
| **Android Backup & Privacy Rules** | `backup_rules.xml` and `data_extraction_rules.xml` contained unmodified template comments (`android:allowBackup="true"` with no explicit scope). | Configured explicit API < 31 `<full-backup-content>` and API >= 31 `<cloud-backup>` / `<device-transfer>` rules including `database` (`.`) and `file` (`datastore`) while excluding `sharedpref` (App Check debug store) and `cache/` / MapLibre `files/mbgl-*`. | **COMPLETE** |
| **App Check Lint Hygiene (`AppCheckInitializer.kt`)** | `lintDebug` flagged `.commit()` with `ApplySharedPref` even though synchronous commit is mandatory for Firebase App Check debug token initialization before `DebugAppCheckProviderFactory` runs. | Preserved synchronous `.commit()` and initialization ordering in `MainActivity.onCreate()`, adding `@SuppressLint("ApplySharedPref")` with explanatory KDoc. | **COMPLETE** |
| **Network & Provider Resilience** | `OsmDiscoveryProvider` did not fall back from Photon to Nominatim on HTTP errors/429/5xx, lacked NaN/out-of-range coordinate filtering and explicit `ProviderHttpException` / `MalformedProviderResponseException` types, `NetworkClients` had no `callTimeout`, `OsrmRoutingProvider` did not guard NaN coordinates/negative duration, `PlaceRepository` did not purge stale cache entries, and `AiTravelAssistantRepository` did not strip markdown code fences around planner JSON. | Added 35s `callTimeout`, typed provider exceptions, Photon→Nominatim failover, NaN/coordinate bounds guards, OSRM metric validation, 7-day `cached_places` TTL pruning, `CancellationException` preservation, and fenced/malformed AI planner JSON parsing. | **COMPLETE** |
| **CI Workflow & M8 Documentation** | No `.github/workflows/android-ci.yml` existed; M8 verification, backup, App Check, and network reliability docs were missing. | Added secret-free `.github/workflows/android-ci.yml` and complete M8 documentation suite; synchronized existing `/docs/` files. | **COMPLETE** |

---

## C. Feature & Integration Status Matrix

| Capability | Status | Evidence / Notes |
|---|---|---|
| Local-First Room v1 Persistence & Atomic Duplication | **COMPLETE** | Room `2.7.0`, 12 entities, schema exported (`1.json`), tested via in-memory Robolectric Room + rollback tests. |
| Booking Provenance & Idempotency | **COMPLETE** | Unique `idempotencyKey` index + concurrent `SQLiteConstraintException` fallback + UI provenance badge verified by JVM/UI tests. |
| Bilingual English / Arabic & RTL Support | **COMPLETE** | `values/` + `values-ar/` strings, `SearchNormalizer`, `LayoutDirection.Rtl` Compose UI test verified. |
| Android Backup & Privacy Configuration | **COMPLETE** | `backup_rules.xml` & `data_extraction_rules.xml` configured; `lintDebug` reports 0 backup/extraction warnings. |
| Network Throttling, Failover & Cache TTL | **COMPLETE** | 7 new `NetworkReliabilityTest` cases verify 429/5xx failover, malformed JSON, NaN coordinates, OSRM fallback, offline cache, and cancellation. |
| GitHub Actions CI Workflow | **COMPLETE** | `.github/workflows/android-ci.yml` written; **will execute only after the owner manually pushes files to GitHub**. |
| Firebase AI Logic (`gemini-4-hydrogen` / `gemini-3.5-flash-lite`) + App Check | **PARTIAL** | Code, `google-services.json`, `firebase_applet_config.xml`, and `AppCheckInitializer` are complete and compile; live Gemini responses require device/emulator App Check token exchange outside container. |
| MapLibre Native OpenGL Map & Live OSM/OSRM Endpoints | **PARTIAL** | `WhatAroundMeMapView`, GeoJSON clustering, and Compose tests verified in JVM/Robolectric; native OpenGL rendering and live public OSM/OSRM HTTP calls require physical device or emulator. |
| Direct Partner Reservations (Booking.com / Expedia / Viator / GetYourGuide) | **BLOCKED** | External deep-link partner search + manual user-reported booking records work; integrated `BookingProvider` APIs remain honestly `BLOCKED` pending commercial partner credentials. |
| `TravelCompanionEntity` Management UI | **NOT STARTED** | Entity exists in Room schema v1 (`travel_companions`); no companion DAO/UI CRUD was built in MVP/M8 (documented in `M8_DATABASE_INTEGRITY.md`). |

---

## D. Build, Test & Lint Verification Summary

- `./gradlew :app:testDebugUnitTest`: **PASSED** — **33 tests, 0 failures, 0 errors, 0 skipped** (`UnitTests`: 9, `ExampleUnitTest`: 1, `DatabaseAndRepositoryTest`: 8, `NetworkReliabilityTest`: 7, `ExampleRobolectricTest`: 8).
- `./gradlew :app:lintDebug`: **PASSED** — **0 errors, 93 warnings** (all M8-touched files clean; `ApplySharedPref`, `AllowBackup`, `DataExtractionRules`, `FullBackupContent` warnings = 0).
- `compile_applet` & `./gradlew :app:assembleDebug`: **PASSED**.

---

## E. Companion M8 Documentation

- `docs/M8_DATABASE_INTEGRITY.md`
- `docs/FIREBASE_ANDROID_SETUP.md`
- `docs/FIREBASE_AI_LOGIC_AND_APP_CHECK.md`
- `docs/ANDROID_BACKUP_AND_PRIVACY.md`
- `docs/NETWORK_AND_PROVIDER_RELIABILITY.md`
- `docs/GITHUB_ACTIONS.md`
- `docs/OWNER_DEVICE_VERIFICATION.md`
- `docs/KNOWN_LIMITATIONS.md`
