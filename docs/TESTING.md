# Testing Report & Verification Matrix

## Execution Environment

- **Build Verification**: `compile_applet` (Gradle debug build) — **PASSED**.
- **Automated Test Command**: `./gradlew :app:testDebugUnitTest` (JVM + Robolectric `4.16.1` at `@Config(sdk = [36])`) — **PASSED (23 tests, 0 failures, 0 skipped)**.
- **Emulator / Physical Device Tests (`androidTest`)**: **NOT EXECUTED** (no Android emulator or ADB runtime available in container).

## Executed Automated Tests

### 1. Pure JVM Unit Tests (`UnitTests.kt` — 9 tests + `ExampleUnitTest.kt` — 1 test)
- `SearchNormalizer`: Arabic diacritics/hamza/taa-marbuta normalization, Arabic/English/transliteration category & destination mapping.
- `GeoUtils`, `CurrencyFormatter`, `DateUtils`: Haversine distance, bounding boxes, km/mi & EGP formatting, Egyptian phone normalization, ISO-8601 calculations.
- `BudgetCalculator`: Separation of Estimated, Confirmed, and Actual expenses, remaining budget, per-person estimate.
- `ItineraryConflictDetector`: Critical date errors, overlapping windows, tight transfers, missing meeting points, opening-hours violations.
- `BookingStatus`: Lifecycle transition matrix (`DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED`).
- `OsrmRoutingProvider` fallback + `UnconfiguredPartnerBookingAdapter` honest error handling.

### 2. Room Database & Repository Integration Tests (`DatabaseAndRepositoryTest.kt` — 6 tests, Robolectric + in-memory Room)
- Trip graph CRUD, day generation, item reordering, cross-day moves, expense/note persistence, deep trip duplication.
- `BookingRepository` idempotency key deduplication & status transition enforcement.
- `PlaceRepository` favorites, search history, and offline `cached_places` fallback (using fake `PlaceSearchProvider`).
- `OsmDiscoveryProvider` Photon & Overpass JSON parsing (preserving OSM attribution and null ratings).
- `HonestAccommodationProvider` partner deep-link builder & `SecurityValidators` HTTPS normalization.
- `AiTravelAssistantRepository.executeConfirmedAction` persisting grounded trips and items only upon confirmation.

### 3. Compose UI CUJ Tests (`ExampleRobolectricTest.kt` — 7 tests, Robolectric Compose Rule)
- Bilingual string resource checks (`What around me?`, Arabic `nav_explore` / `app_tagline`).
- `ExploreScreen`: map fallback canvas, search bar, destination/category chips, Place Details modal, location-denied fallback banner (fake provider).
- `StayScreen`: destination search, filters button, accommodation card rendering (fake provider).
- `ExperiencesScreen`: destination input and operator card rendering (fake provider).
- `TripsScreen`: FAB -> Create Trip dialog -> Room persistence -> card display.
- `ProfileScreen`: Arabic RTL `LayoutDirection.Rtl` rendering & language chips.
- `TravelAssistantScreen`: prompt input and send button rendering.

## Tests NOT Executed (Live / Device Only)

- Live network integration against public Photon, Overpass, Nominatim, OSRM, OpenFreeMap vector tiles, and live Firebase AI Logic endpoints (requires live network + runtime device/emulator App Check attestation).
- Live partner reservation APIs (Booking.com, Expedia Rapid, Viator, GetYourGuide — blocked pending commercial partner credentials).
- Physical-device cold start timing (<3s target) and native OpenGL MapLibre gesture/clustering rendering.
