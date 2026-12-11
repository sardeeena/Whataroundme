# Changelog

## [1.0.3-m8.2] - 2026-12-11

### Completed & Release-Hardened (M8.2 — Full Repository Completion, Release Readiness & Device-Test Hardening)
- **Release Optimization & ProGuard**: Enabled `isMinifyEnabled = true` and `isShrinkResources = true` for `release` builds (verified via `:app:minifyReleaseWithR8`), commented out unused Coil/Retrofit/Moshi dependencies in `app/build.gradle.kts`, and hardened `app/proguard-rules.pro` for Room, kotlinx.serialization, MapLibre, OkHttp/Conscrypt, Coroutines, and Firebase.
- **Companions, Notes, Edit Flows & Confirmations**: Completed `TravelCompanionEntity` Room DAO/repository CRUD and atomic duplication copy; added Edit Trip (`updateTripDetails` preserving surviving days and migrating shrunk trailing-day items without FK cascade deletion) and Edit Itinerary Item flows; added 5th **Notes** tab in `TripDetailScreen` with Companions + Travel Notes management; added destructive-action confirmations across items, expenses, companions, notes, and bookings; enforced finite/date/hour validation in repositories and inline dialog errors; surfaced `TripPlannerViewModel.operationError` via `SnackbarHost`.
- **Localization & Locale Invariance**: Localized all remaining hardcoded strings across Explore, Stay, Experiences, Trip Planner, Bookings, Assistant, and Profile (`values/` + `values-ar/`); enforced `Locale.US` numeric formatting on coordinates, transfer distances, and clock times.
- **AI, Location & Live Provider Hardening**: Replaced silent `.getOrDefault(emptyList())` swallowing in `AiTravelAssistantRepository` with explicit `placesStatus`/`staysStatus`/`experiencesStatus`/`route` offline-fallback and error statuses; wired `PreferencesRepository` (`allowForegroundLocation` + `defaultDestinationId`) into `ExploreViewModel`; upgraded `ProfileViewModel.providerStatuses` to a reactive `StateFlow`.
- **Verification & Documentation**: Expanded automated JVM/Robolectric suite to `47` passing tests, replaced placeholder `ExampleInstrumentedTest.kt` with Compose + Room `MainActivity` instrumentation tests (compiled via `:app:compileDebugAndroidTestKotlin`), added `:app:compileDebugAndroidTestKotlin` to CI, and synchronized `README.md` + `docs/`.

## [1.0.2-m8.1] - 2026-12-11

### Fixed & Hardened (M8.1 — CI Recovery, Firebase Configuration & Data Integrity)
- **GitHub Actions CI Fix**: Upgraded `.github/workflows/android-ci.yml` from `android-actions/setup-android@v3` (which failed with `Failed to find package 'tools'`) to `v4`, installing `platform-tools`, `platforms;android-36.1`, and `build-tools;36.0.0`.
- **Firebase Config & Runtime Resilience**: Confirmed `app/google-services.json` and `firebase_applet_config.xml` (`gen-lang-client-0012315062`, `com.aistudio.whataroundme.kmtwqa`), configured `MissingGoogleServicesStrategy.ERROR` on release/bundle tasks while keeping `WARN` for offline/debug builds, added `FirebaseRuntimeRegistry` (`CONFIGURED_AND_INITIALIZED` / `UNCONFIGURED` / `INITIALIZATION_FAILED`), wired dynamic status into `DefaultProviderStatusCatalog`, added non-blocking preflight checks in `AiTravelAssistantRepository` + unavailable disclosure banner in `TravelAssistantScreen`, and eliminated redundant `.toString()` warnings.
- **Fail-Closed Atomic Trip Duplication**: Added `@Transaction TripDao.duplicateTripAtomically()` and replaced `mapNotNull` with strict `dayId` mapping that throws `IllegalStateException` and rolls back atomically on unmapped foreign keys instead of silently dropping itinerary items; surfaced `operationError` snackbar in `TripPlannerViewModel` / `TripsScreen`.
- **Finite Booking Amount Validation**: Updated `BookingRepository.recordExternalBooking()` to reject `NaN`, `+Infinity`, `-Infinity`, and negative numbers via `!amount.isFinite() || amount < 0.0` while preserving `0.0` and positive finite amounts; surfaced validation failures in `StayViewModel` / `ExperiencesViewModel`.
- **Verification & Docs**: Expanded automated test suite to `37` passing JVM/Robolectric tests (`0` failures, `0` errors, `0` skipped) and added `docs/M8_1_IMPLEMENTATION_REPORT.md` + updated M8.1 docs.

## [1.0.1-m8] - 2026-12-11

### Fixed & Hardened (M8 — Reliability, Data Integrity & AI Studio Compatibility)
- **Atomic Trip Duplication**: Fixed `TripRepository.duplicateTrip` and added `TripDao.duplicateTripGraph` (`@Transaction`) to copy destinations, days, itinerary items, notes, and expenses (with `linkedBookingId = null`) while never cloning bookings and rolling back atomically on failure.
- **Booking Provenance & Concurrency**: Added explicit `User-reported · Unverified by provider` badges (`TripDetailScreen`), localized `BookingStatus.label`, concurrent `SQLiteConstraintException` idempotency recovery, `markProviderVerified` guards, and negative-amount/blank-title validation.
- **Backup, Privacy & App Check**: Configured explicit `backup_rules.xml` and `data_extraction_rules.xml` (backing up Room DB and DataStore while omitting App Check debug prefs and ephemeral caches); annotated `AppCheckInitializer` synchronous `.commit()` with `@SuppressLint("ApplySharedPref")`.
- **Network & AI Resilience**: Added 35s OkHttp `callTimeout`, `ProviderHttpException` / `MalformedProviderResponseException`, Photon→Nominatim failover, NaN/coordinate bounds filtering, OSRM validation + Haversine fallback, 7-day `cached_places` TTL purge, `CancellationException` propagation, and fenced/malformed Gemini planner JSON handling.
- **CI & Docs**: Added secret-free `.github/workflows/android-ci.yml`, 10 new unit/Robolectric/Compose regression tests (`33` total passing tests, `0` lint errors), and the M8 verification documentation suite (`docs/M8_*.md`, `FIREBASE_*.md`, `ANDROID_BACKUP_AND_PRIVACY.md`, `NETWORK_AND_PROVIDER_RELIABILITY.md`, `GITHUB_ACTIONS.md`, `OWNER_DEVICE_VERIFICATION.md`, `KNOWN_LIMITATIONS.md`).

## [1.0.0-mvp] - 2026-12-11

### Added
- **Identity & Branding**: Configured `What around me?` (`what-around-me`), adaptive obsidian/gold launcher icon, Playfair Display + Plus Jakarta Sans + Cairo typography, and bilingual `values/` + `values-ar/` localization.
- **Core Architecture**: Provider-independent domain models, Room `2.7.0` database (`12` entities, exported schema v1), DataStore preferences, HTTPS-only OkHttp + request throttling, and foreground-only `LocationTracker`.
- **MapLibre & Explore**: `WhatAroundMeMapView` (OpenFreeMap light/dark styles, GeoJSON clustering, selected marker ring, route polyline), Arabic/English `SearchNormalizer`, 22 categories, 9 Egyptian destination hubs, and Place Details sheet.
- **Stay & Experiences**: `HonestAccommodationProvider` and `HonestExperienceProvider` with filters, Map/List views, operator Call/WhatsApp/Website actions, and external partner search links.
- **Trip Planner & Booking**: Multi-day itinerary builder, OSRM/Haversine routing, `ItineraryConflictDetector`, `BudgetCalculator`, and idempotent `BookingRepository`.
- **Travel Assistant**: Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` failover) secured with Firebase App Check, real tool execution, and confirmation-gated trip actions.
- **Testing & Docs**: 23 passing automated tests (`UnitTests`, `DatabaseAndRepositoryTest`, `ExampleRobolectricTest`, `ExampleUnitTest`) and full `docs/` suite.
