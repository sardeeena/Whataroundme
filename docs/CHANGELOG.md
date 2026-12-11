# Changelog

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
