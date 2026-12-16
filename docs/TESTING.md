# Testing Report & Verification Matrix

## Execution Environment

- **Build & Shrinker Verification**: `:app:assembleDebug`, `:app:processReleaseGoogleServices`, `:app:minifyReleaseWithR8`, and `compile_applet` — **PASSED**.
- **Automated JVM/Robolectric Suite**: `:app:testDebugUnitTest` (JVM + Robolectric `4.16.1` at `@Config(sdk = [36])` with container env `GRADLE_USER_HOME=/root/.gradle JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser"` pointing Robolectric's local artifact resolver to `/home/appuser/.m2`) — **PASSED (`57` tests, `0` failures, `0` errors, `0` skipped)**.
- **Android Lint**: `./gradlew :app:lintDebug` — **PASSED (`0` errors)**.
- **Instrumentation Suite (`androidTest`)**: `./gradlew :app:compileDebugAndroidTestKotlin` — **PASSED (compiled cleanly)**; runtime execution **NOT EXECUTED** (no Android emulator or ADB runtime available in container).
- **GitHub Actions Remote Run**: **NOT EXECUTED FROM CONTAINER** (runs on GitHub after owner manually exports and pushes files).

## Executed Automated Tests (`57` Passing in `:app:testDebugUnitTest`)

### 1. Pure JVM Unit Tests (`UnitTests.kt` — 10 tests + `ExampleUnitTest.kt` — 1 test)
- `SearchNormalizer`: Arabic diacritics/hamza/taa-marbuta normalization, Arabic/English/transliteration category & destination mapping.
- `GeoUtils`, `CurrencyFormatter`, `DateUtils`: Haversine distance, bounding boxes, km/mi & EGP formatting, Egyptian phone normalization, ISO-8601 calculations.
- `BudgetCalculator`: Separation of Estimated, Confirmed, and Actual expenses, remaining budget, per-person estimate.
- `ItineraryConflictDetector`: Critical date errors, overlapping windows, tight transfers (including `Locale.US` decimal/time formatting assertions under `ar-EG` default locale), missing meeting points, opening-hours violations.
- `BookingStatus`: Lifecycle transition matrix (`DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED`).
- `OsrmRoutingProvider` fallback + `UnconfiguredPartnerBookingAdapter` honest error handling.

### 2. Room Database & Repository Integration Tests (`DatabaseAndRepositoryTest.kt` — 15 tests, Robolectric + in-memory & file-backed Room)
- Trip graph CRUD, day generation, item reordering, cross-day moves, expense/note/companion persistence.
- `TravelCompanion` CRUD (`addCompanion`, `updateCompanion`, `observeCompanions`, `deleteCompanion`) + atomic copy under fresh UUIDs in `duplicateTrip`.
- File-backed Room close-and-reopen persistence test verifying edited `TravelNote` and `TravelCompanion` records survive restart without changing IDs or `tripId` ownership.
- Atomic `updateTripDetails` metadata/destination/date updates (expanding and shrinking day counts) while preserving itinerary items without FK-cascade loss.
- **Rollback Verification**: Child FK insertion failure (`duplicateTripGraph`) AND cross-trip unmapped `dayId` (`IllegalStateException` in `duplicateTrip`) both roll back atomically without creating partial rows or silently dropping itinerary items.
- **Strict Input Validation (M8.2–M8.4)**: Verifies `IllegalArgumentException` on blank trip/item/companion/note fields (both add and update), invalid/reversed dates, reversed item hours, negative item costs, and non-finite (`NaN`/`Infinity`) trip budgets & expenses.
- **Booking Amount Validation (M8.1)**: Rejects `Double.NaN`, `Double.POSITIVE_INFINITY`, `Double.NEGATIVE_INFINITY`, `-0.01`, and `-500.0`; preserves `0.0` and positive finite amounts (`4250.50`).
- **Booking Concurrency & Provenance**: `6` concurrent `async` submissions with shared `idempotencyKey`, `markProviderVerified` rejection for user-reported records, and blank-title rejection.
- `PlaceRepository` favorites, search history, offline `cached_places` fallback, and 7-day stale cache pruning.
- `OsmDiscoveryProvider` Photon & Overpass JSON parsing (preserving OSM attribution and null ratings).
- `HonestAccommodationProvider` partner deep-link builder & `SecurityValidators` HTTPS normalization.
- `AiTravelAssistantRepository.executeConfirmedAction` persisting grounded trips and items only upon confirmation.

### 3. Network, Firebase Availability & AI Tool Dispatch Tests (`NetworkReliabilityTest.kt` — 11 tests)
- `NetworkClients.USER_AGENT` verification (`WhatAroundMe-Android/1.0` + GitHub repo identifier).
- Photon HTTP 429 & 5xx automatic failover to Nominatim, combined failure `ProviderHttpException`, malformed JSON, `NaN`/out-of-range coordinate filtering, empty payloads, and `CancellationException` propagation.
- `SocketTimeoutException` recovery via Room offline `cached_places` fallback & `OsrmRoutingProvider` GeoJSON parsing + HTTP 500 straight-line fallback.
- `AiTravelAssistantRepository`: fenced JSON parser, `dispatchGroundedTools` reporting explicit `"cached_offline_fallback (...)"` when place provider fails with cached data, explicit `"error: ..."` statuses when stay/experience/routing fail, safe fallback when `proposedBudget` is non-finite (`"NaN"`), `FirebaseRuntimeStatus(UNCONFIGURED)` fail-safe, and `configureAppCheck(isDebugBuild = false)` fail-closed check.

### 4. Compose UI & ViewModel CUJ Tests (`ExampleRobolectricTest.kt` — 14 tests, Robolectric Compose Rule)
- Bilingual string resources & ActivityResultRegistryOwner preservation in `WhatAroundMeApp`.
- `ExploreScreen`, `StayScreen`, `ExperiencesScreen`, `TripsScreen`, `BookingRecordCard` provenance, `ProfileScreen` Arabic RTL `LayoutDirection.Rtl`, and `TravelAssistantScreen` (`assistant_firebase_unavailable_banner`).
- `ProfileViewModel.providerStatuses` reactive `StateFlow` updating live when `FirebaseRuntimeRegistry` transitions.
- `ExploreViewModel` enforcing `allowForegroundLocation = false` from `PreferencesRepository` cleanly without querying GPS.
- `TripDetailScreen` 5-tab layout, Edit Trip dialog, full Note & Companion add/edit/cancel/blank-validation/delete CUJ (verifying ID & trip ownership preservation), Arabic RTL localization of edit controls, and destructive delete confirmation gating.

### 5. M8.5 Production Readiness, Privacy & Safety Tests (`M85ProductionReadinessTest.kt` — 6 tests)
- `TravelAssistantViewModel` skipping `ForegroundLocationProvider` permission/location calls completely when `allowForegroundLocation` is `false`, and enforcing runtime permission gating before passing coordinates when `true`.
- `AiTravelAssistantRepository` itinerary action safety: rejecting empty, unknown, ambiguous (multi-match), invalid-day, boundary-no-op, and cross-trip mutations without mutating Room; verifying bidirectional `EARLIER` / `LATER` reorders and day-scoped removal + post-mutation checks.
- Prompt controls: rejecting blank/whitespace and >`1,000`-character prompts in English & Arabic and throttling immediate duplicate submissions within `PROMPT_COOLDOWN_MS = 2,000L` with zero AI invocations, plus repository-level input rejection.
- `CreateTripProposal` field-level `TripProposalFieldAssumptions` tracking, Compose UI assumption notice rendering, **Edit Details** dialog editing/validation, and persistence of edited values upon **Confirm Action**.
- `ProfileScreen` bilingual English (LTR) and Arabic (RTL) in-app **Privacy Policy & Data Handling** dialog opening, display, and closing.

## Compiled On-Device Instrumentation Tests (`ExampleInstrumentedTest.kt` — Compiled Only)

- **Location**: `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` (`appPackage = "com.aistudio.whataroundme.kmtwqa"`).
- **Coverage**: `createAndroidComposeRule<MainActivity>()` tests for real Activity launch & 5-destination Navigation switching, full Trip create + Companions & Notes persistence in Room, and Profile Arabic RTL toggle & restore.
- **Status**: Compiled via `:app:compileDebugAndroidTestKotlin`; awaiting owner physical device/emulator execution (`./gradlew :app:connectedDebugAndroidTest`).

## Tests NOT Executed (Live / Device Only)

- Live network integration against public Photon, Overpass, Nominatim, OSRM, OpenFreeMap vector tiles, and live Firebase AI Logic endpoints.
- Live partner reservation APIs (blocked pending commercial partner credentials).
- Physical-device cold start timing, backup/restore flows, signed release `.aab`/`.apk` verification, and native OpenGL MapLibre rendering (see `docs/OWNER_DEVICE_VERIFICATION.md`).
