# Testing Report & Verification Matrix

## Execution Environment

- **Build Verification**: `compile_applet` & `./gradlew :app:assembleDebug` — **PASSED**.
- **Automated Test Command**: `./gradlew :app:testDebugUnitTest` (JVM + Robolectric `4.16.1` at `@Config(sdk = [36])`) — **PASSED (33 tests, 0 failures, 0 errors, 0 skipped)**.
- **Android Lint Command**: `./gradlew :app:lintDebug` — **PASSED (0 errors, 93 warnings; 0 backup/extraction/ApplySharedPref warnings)**.
- **Emulator / Physical Device Tests (`androidTest`)**: **NOT EXECUTED** (no Android emulator or ADB runtime available in container).

## Executed Automated Tests

### 1. Pure JVM Unit Tests (`UnitTests.kt` — 9 tests + `ExampleUnitTest.kt` — 1 test)
- `SearchNormalizer`: Arabic diacritics/hamza/taa-marbuta normalization, Arabic/English/transliteration category & destination mapping.
- `GeoUtils`, `CurrencyFormatter`, `DateUtils`: Haversine distance, bounding boxes, km/mi & EGP formatting, Egyptian phone normalization, ISO-8601 calculations.
- `BudgetCalculator`: Separation of Estimated, Confirmed, and Actual expenses, remaining budget, per-person estimate.
- `ItineraryConflictDetector`: Critical date errors, overlapping windows, tight transfers, missing meeting points, opening-hours violations.
- `BookingStatus`: Lifecycle transition matrix (`DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED`).
- `OsrmRoutingProvider` fallback + `UnconfiguredPartnerBookingAdapter` honest error handling.

### 2. Room Database & Repository Integration Tests (`DatabaseAndRepositoryTest.kt` — 8 tests, Robolectric + in-memory Room)
- Trip graph CRUD, day generation, item reordering, cross-day moves, expense/note persistence.
- Deep atomic trip duplication (`duplicateTrip`): copies destinations (preserving `sortOrder`), days, itinerary items (remapping `dayId`), notes, expenses (`linkedBookingId = null`), leaves source untouched, never duplicates bookings, and rolls back atomically when a child insert fails (`duplicateTripGraph`).
- `BookingRepository` concurrent `idempotencyKey` deduplication (`6` concurrent `async` calls), `markProviderVerified` rejection for user-reported bookings, and invalid input guards.
- `PlaceRepository` favorites, search history, offline `cached_places` fallback, and 7-day stale cache pruning.
- `OsmDiscoveryProvider` Photon & Overpass JSON parsing (preserving OSM attribution and null ratings).
- `HonestAccommodationProvider` partner deep-link builder & `SecurityValidators` HTTPS normalization.
- `AiTravelAssistantRepository.executeConfirmedAction` persisting grounded trips and items only upon confirmation.

### 3. Network, Provider & AI Parsing Reliability Tests (`NetworkReliabilityTest.kt` — 7 tests)
- Photon HTTP 429 & 5xx automatic failover to Nominatim.
- Combined Photon + Nominatim failure surfacing `ProviderHttpException`.
- Overpass malformed JSON (`MalformedProviderResponseException`) and `NaN` / out-of-range coordinate filtering.
- Empty provider payloads & `CancellationException` structured concurrency propagation.
- `SocketTimeoutException` recovery via Room offline `cached_places` fallback.
- `OsrmRoutingProvider` valid GeoJSON route parsing and HTTP 500 straight-line fallback.
- `AiTravelAssistantRepository.parsePlannerJson` fenced JSON extraction and malformed JSON error handling.

### 4. Compose UI CUJ Tests (`ExampleRobolectricTest.kt` — 8 tests, Robolectric Compose Rule)
- Bilingual string resource checks (`What around me?`, Arabic `nav_explore` / `app_tagline`).
- `ExploreScreen`: map fallback canvas, search bar, destination/category chips, Place Details modal, location-denied fallback banner (fake provider).
- `StayScreen`: destination search, filters button, accommodation card rendering (fake provider).
- `ExperiencesScreen`: destination input and operator card rendering (fake provider).
- `TripsScreen`: FAB -> Create Trip dialog -> Room persistence -> card display.
- `BookingRecordCard`: explicit `"User-reported · Unverified by provider"` provenance badge & label check.
- `ProfileScreen`: Arabic RTL `LayoutDirection.Rtl` rendering & language chips.
- `TravelAssistantScreen`: prompt input and send button rendering.

## Tests NOT Executed (Live / Device Only)

- Live network integration against public Photon, Overpass, Nominatim, OSRM, OpenFreeMap vector tiles, and live Firebase AI Logic endpoints (requires live network + runtime device/emulator App Check attestation).
- Live partner reservation APIs (Booking.com, Expedia Rapid, Viator, GetYourGuide — blocked pending commercial partner credentials).
- Physical-device cold start timing (<3s target), backup/restore flows, and native OpenGL MapLibre gesture/clustering rendering (see `docs/OWNER_DEVICE_VERIFICATION.md`).
