# Testing Report & Verification Matrix

## Execution Environment

- **Build Verification**: `compile_applet`, `./gradlew :app:assembleDebug`, and `./gradlew :app:processReleaseGoogleServices` — **PASSED**.
- **Automated Test Command**: `./gradlew :app:testDebugUnitTest` (JVM + Robolectric `4.16.1` at `@Config(sdk = [36])`) — **PASSED (37 tests, 0 failures, 0 errors, 0 skipped)**.
- **Android Lint Command**: `./gradlew :app:lintDebug` — **PASSED (0 errors, 96 warnings; 0 backup/extraction/ApplySharedPref warnings)**.
- **Emulator / Physical Device Tests (`androidTest`)**: **NOT EXECUTED** (no Android emulator or ADB runtime available in container).
- **GitHub Actions Remote Run**: **NOT EXECUTED FROM CONTAINER** (runs on GitHub after owner manually pushes files).

## Executed Automated Tests

### 1. Pure JVM Unit Tests (`UnitTests.kt` — 9 tests + `ExampleUnitTest.kt` — 1 test)
- `SearchNormalizer`: Arabic diacritics/hamza/taa-marbuta normalization, Arabic/English/transliteration category & destination mapping.
- `GeoUtils`, `CurrencyFormatter`, `DateUtils`: Haversine distance, bounding boxes, km/mi & EGP formatting, Egyptian phone normalization, ISO-8601 calculations.
- `BudgetCalculator`: Separation of Estimated, Confirmed, and Actual expenses, remaining budget, per-person estimate.
- `ItineraryConflictDetector`: Critical date errors, overlapping windows, tight transfers, missing meeting points, opening-hours violations.
- `BookingStatus`: Lifecycle transition matrix (`DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED`).
- `OsrmRoutingProvider` fallback + `UnconfiguredPartnerBookingAdapter` honest error handling.

### 2. Room Database & Repository Integration Tests (`DatabaseAndRepositoryTest.kt` — 10 tests, Robolectric + in-memory Room)
- Trip graph CRUD, day generation, item reordering, cross-day moves, expense/note persistence.
- Deep atomic trip duplication (`TripDao.duplicateTripAtomically` + `TripRepository.duplicateTrip`): copies destinations (preserving `sortOrder`), days, itinerary items (remapping `dayId`), notes, expenses (`linkedBookingId = null`), leaves source untouched, never duplicates bookings.
- **Rollback Verification**: Child FK insertion failure (`duplicateTripGraph`) AND cross-trip unmapped `dayId` (`IllegalStateException` in `duplicateTrip`) both roll back atomically without creating partial rows or silently dropping itinerary items.
- **Booking Amount Validation (M8.1)**: Rejects `Double.NaN`, `Double.POSITIVE_INFINITY`, `Double.NEGATIVE_INFINITY`, `-0.01`, and `-500.0`; preserves `0.0` and positive finite amounts (`4250.50`).
- **Booking Concurrency & Provenance**: `6` concurrent `async` submissions with shared `idempotencyKey`, `markProviderVerified` rejection for user-reported records, and blank-title rejection.
- `PlaceRepository` favorites, search history, offline `cached_places` fallback, and 7-day stale cache pruning.
- `OsmDiscoveryProvider` Photon & Overpass JSON parsing (preserving OSM attribution and null ratings).
- `HonestAccommodationProvider` partner deep-link builder & `SecurityValidators` HTTPS normalization.
- `AiTravelAssistantRepository.executeConfirmedAction` persisting grounded trips and items only upon confirmation.

### 3. Network, Firebase Availability & AI Parsing Tests (`NetworkReliabilityTest.kt` — 9 tests)
- Photon HTTP 429 & 5xx automatic failover to Nominatim.
- Combined Photon + Nominatim failure surfacing `ProviderHttpException`.
- Overpass malformed JSON (`MalformedProviderResponseException`) and `NaN` / out-of-range coordinate filtering.
- Empty provider payloads & `CancellationException` structured concurrency propagation.
- `SocketTimeoutException` recovery via Room offline `cached_places` fallback.
- `OsrmRoutingProvider` valid GeoJSON route parsing and HTTP 500 straight-line fallback.
- `AiTravelAssistantRepository.parsePlannerJson` fenced JSON extraction and malformed JSON error handling.
- **Firebase Unavailable Behavior (M8.1)**: Verifies `FirebaseRuntimeStatus(UNCONFIGURED)` sets `DefaultProviderStatusCatalog` `firebase_ai_logic` `isEnabled=false` / `isConfigured=false`, emits `AssistantStreamEvent.Failed` cleanly, and keeps offline Room trips & OSM discovery usable.
- **App Check Fail-Closed (M8.1)**: Verifies `configureAppCheck(isDebugBuild = false)` with missing resources does not crash and does not treat debug intent tokens as release credentials.

### 4. Compose UI CUJ Tests (`ExampleRobolectricTest.kt` — 8 tests, Robolectric Compose Rule)
- Bilingual string resource checks (`What around me?`, Arabic `nav_explore` / `app_tagline`).
- `ExploreScreen`, `StayScreen`, `ExperiencesScreen`, `TripsScreen`, `BookingRecordCard` provenance, `ProfileScreen` Arabic RTL `LayoutDirection.Rtl`, and `TravelAssistantScreen` (verifying `assistant_firebase_unavailable_banner` when Firebase is unconfigured alongside prompt input/send UI).

## Tests NOT Executed (Live / Device Only)

- Live network integration against public Photon, Overpass, Nominatim, OSRM, OpenFreeMap vector tiles, and live Firebase AI Logic endpoints (requires live network + runtime device/emulator App Check attestation).
- Live partner reservation APIs (Booking.com, Expedia Rapid, Viator, GetYourGuide — blocked pending commercial partner credentials).
- Physical-device cold start timing, backup/restore flows, and native OpenGL MapLibre gesture/clustering rendering (see `docs/OWNER_DEVICE_VERIFICATION.md`).
