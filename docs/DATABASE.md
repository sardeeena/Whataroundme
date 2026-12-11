# Database & Local Persistence (`WhatAroundMeDatabase`)

Local persistence is backed by **Room `2.7.0`** (`exportSchema = true`, `ksp` exports schema JSON to `app/schemas/com.example.core.database.WhatAroundMeDatabase/1.json`).

## Entities (Version 1)

| Table | Entity | Purpose |
|---|---|---|
| `trips` | `TripEntity` | Core trip metadata, dates, travelers, budget, currency, archive flag |
| `trip_destinations` | `TripDestinationEntity` | Multi-destination list with cascade delete on trip |
| `trip_days` | `TripDayEntity` | Auto-generated chronological trip days (`dayNumber`, `dateIso`) |
| `itinerary_items` | `ItineraryItemEntity` | Day items with times, coordinates, meeting point, opening hours, sortOrder, `DataOrigin` |
| `trip_expenses` | `TripExpenseEntity` | Separated `ESTIMATED`, `CONFIRMED`, and `ACTUAL` expenses |
| `bookings` | `BookingEntity` | User-reported external & integrated bookings with unique `idempotencyKey` index |
| `travel_notes` | `TravelNoteEntity` | Offline-accessible per-trip notes |
| `travel_companions` | `TravelCompanionEntity` | Companions linked to trips |
| `favorites` | `FavoriteEntity` | Bookmarked places/stays/experiences (`targetType`, `targetId`) |
| `search_history` | `SearchHistoryEntity` | Recent universal queries (capped display, user-clearable) |
| `recent_views` | `RecentViewEntity` | Recently inspected POIs |
| `cached_places` | `CachedPlaceEntity` | Bounded offline fallback cache for Explore |

## Data Preservation & Integrity Policies

- **Zero Destructive Migrations**: `fallbackToDestructiveMigration` is explicitly omitted in `WhatAroundMeDatabase.getInstance()`. Future schema changes must provide explicit `Migration(from, to)` objects so user trips are never lost.
- **Transactional Graphs**: `TripDao.createTripGraph` and `replaceDayItemOrdering` run inside `@Transaction`.
- **Idempotency Constraint**: `bookings` defines a unique index on `idempotencyKey`.
- **Preferences**: App-level UI preferences (language, theme, currency, distance unit, location toggle) live in Jetpack DataStore Preferences (`what_around_me_prefs`).
