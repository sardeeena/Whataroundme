# Architecture Overview

`What around me?` follows a clean MVVM + Repository + Provider Abstraction architecture implemented in Kotlin and Jetpack Compose under `com.example` (`applicationId = com.aistudio.whataroundme.kmtwqa`).

## Package Structure

- `core/model/`: Provider-independent immutable domain models (`DomainModels.kt`, `DiscoveryModels.kt`, `TripModels.kt`).
- `core/providers/`: Interchangeable interfaces (`MapTileProvider`, `PlaceSearchProvider`, `RoutingProvider`, `AccommodationProvider`, `ExperienceProvider`, `BookingProvider`, `ProviderStatusCatalog`).
- `core/database/`: Room SQLite entities, DAOs, database singleton, KSP schema export, and domain mappers.
- `core/network/`: OkHttp client with HTTPS enforcement, OSM-compliant `User-Agent`, and `RequestThrottler`.
- `core/location/`: Foreground-only `LocationTracker` via FusedLocationProviderClient.
- `core/maps/`: `MapLibreEngine.kt` wrapping MapLibre Native OpenGL SDK (`WhatAroundMeMapView`) with GeoJSON clustering and JVM fallback canvas.
- `core/security/`: `AppCheckInitializer.kt` and `SecurityValidators.kt`.
- `core/design/`: Deep Obsidian (`#0E1116`), Charcoal (`#171C24`), and Warm Gold (`#D4AF37`) Material 3 theme + typography (`Playfair Display`, `Plus Jakarta Sans`, `Cairo`).
- `core/di/`: Lightweight manual container (`AppContainer.kt`) wired via `AppViewModelFactory` in `MainActivity.kt`.
- `data/provider/`: Concrete implementations (`OsmDiscoveryProvider`, `OsrmRoutingProvider`, `HonestAccommodationProvider`, `HonestExperienceProvider`, `UnconfiguredPartnerBookingAdapter`, `DefaultProviderStatusCatalog`).
- `data/repository/`: Repositories, `BudgetCalculator`, `ItineraryConflictDetector`, and `AiTravelAssistantRepository`.
- `feature/`: Screen composables + `StateFlow` ViewModels for `explore`, `stay`, `experiences`, `tripplanner`, `travelassistant`, and `profile`.

## Navigation & Adaptive Layout

- Type-safe Navigation Compose (`@Serializable` route keys: `ExploreRoute`, `StayRoute`, `ExperiencesRoute`, `TripsRoute`, `ProfileRoute`, `TripDetailRoute`, `TravelAssistantRoute`).
- `BoxWithConstraints` switches cleanly between bottom `NavigationBar` (`maxWidth < 600.dp`) and side `NavigationRail` (`maxWidth >= 600.dp`).
- `LocalLayoutDirection` updates dynamically between `LayoutDirection.Ltr` (English) and `LayoutDirection.Rtl` (Arabic).
