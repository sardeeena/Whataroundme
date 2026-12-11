# Changelog

## [1.0.0-mvp] - 2026-12-11

### Added
- **Identity & Branding**: Configured `What around me?` (`what-around-me`), adaptive obsidian/gold launcher icon, Playfair Display + Plus Jakarta Sans + Cairo typography, and bilingual `values/` + `values-ar/` localization.
- **Core Architecture**: Provider-independent domain models, Room `2.7.0` database (`12` entities, exported schema v1), DataStore preferences, HTTPS-only OkHttp + request throttling, and foreground-only `LocationTracker`.
- **MapLibre & Explore**: `WhatAroundMeMapView` (OpenFreeMap light/dark styles, GeoJSON clustering, selected marker ring, route polyline), Arabic/English `SearchNormalizer`, 22 categories, 9 Egyptian destination hubs, and Place Details sheet.
- **Stay & Experiences**: `HonestAccommodationProvider` and `HonestExperienceProvider` with filters, Map/List views, operator Call/WhatsApp/Website actions, and external partner search links.
- **Trip Planner & Booking**: Multi-day itinerary builder, OSRM/Haversine routing, `ItineraryConflictDetector`, `BudgetCalculator`, and idempotent `BookingRepository`.
- **Travel Assistant**: Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` failover) secured with Firebase App Check, real tool execution, and confirmation-gated trip actions.
- **Testing & Docs**: 23 passing automated tests (`UnitTests`, `DatabaseAndRepositoryTest`, `ExampleRobolectricTest`, `ExampleUnitTest`) and full `docs/` suite.
