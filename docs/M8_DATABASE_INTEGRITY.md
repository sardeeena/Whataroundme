# M8 Database Integrity & Persistence Architecture

## Overview

`WhatAroundMeDatabase` uses **Room `2.7.0`** (`version = 1`, `exportSchema = true`, exported JSON schema at `app/schemas/com.example.core.database.WhatAroundMeDatabase/1.json`) backed by SQLite file `what_around_me.db`.

- **Zero Destructive Migrations**: `WhatAroundMeDatabase.getInstance()` intentionally omits `fallbackToDestructiveMigration()` so user-authored trips, itineraries, expenses, notes, bookings, and favorites are never silently wiped.
- **No Unnecessary Schema Churn in M8**: Schema version remains `1` (`12` entities, `1.json` unchanged). No fake migration was introduced.

---

## Entities, Foreign Keys & Constraints (Schema v1)

| Table | Entity | Foreign Keys & Indexes | Notes |
|---|---|---|---|
| `trips` | `TripEntity` | PK `id` | Core trip metadata, dates, budget, currency, travelers, archive flag |
| `trip_destinations` | `TripDestinationEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Ordered via `sortOrder` |
| `trip_days` | `TripDayEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Chronological `dayNumber` + `dateIso` |
| `itinerary_items` | `ItineraryItemEntity` | FK `dayId -> trip_days.id` (`CASCADE`), Index(`dayId`) | Ordered via `sortOrder`, `DataOrigin` provenance |
| `trip_expenses` | `TripExpenseEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Separates `ESTIMATED`, `CONFIRMED`, `ACTUAL`; optional `linkedBookingId` |
| `bookings` | `BookingEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`), **Unique Index(`idempotencyKey`)** | Tracks `BookingKind` and `BookingStatus` |
| `travel_notes` | `TravelNoteEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Offline-accessible per-trip notes |
| `travel_companions` | `TravelCompanionEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Defined in schema v1; companion DAO/UI CRUD is `NOT STARTED` in MVP/M8 |
| `favorites` | `FavoriteEntity` | PK `id` (`targetType:targetId`) | Bookmarked places, stays, experiences |
| `search_history` | `SearchHistoryEntity` | PK `query` | Recent search strings, user-clearable |
| `recent_views` | `RecentViewEntity` | PK `targetId` | Recently inspected discovery targets |
| `cached_places` | `CachedPlaceEntity` | PK `id` | Offline fallback cache with `cachedAtEpochMs` (7-day TTL pruning) |

---

## Transaction Boundaries & Atomic Operations

1. **Trip Creation (`TripDao.createTripGraph`)**: `@Transaction` inserts `TripEntity`, `TripDestinationEntity` list, and `TripDayEntity` list atomically.
2. **Itinerary Reordering (`TripDao.replaceDayItemOrdering`)**: `@Transaction` updates items across source/target days consistently.
3. **Trip Duplication (`TripDao.duplicateTripGraph` + `TripRepository.duplicateTrip`)**:
   - Reads source `TripEntity`, `TripDestinationEntity` list, `TripDayEntity` list, all `ItineraryItemEntity` rows per day, `TravelNoteEntity` list, and `TripExpenseEntity` list synchronously.
   - Generates fresh UUIDs for the duplicated trip, every destination, every day, every item (remapping `dayId` to the new day ID while keeping `sortOrder`), every note, and every expense (clearing `linkedBookingId = null` and appending ` (Copy)` / ` (نسخة)` to the trip name).
   - **Never copies bookings**: Confirmed or external user-reported bookings belong strictly to the original trip and are never cloned into the duplicate.
   - Commits the entire copied graph inside `@Transaction suspend fun duplicateTripGraph(...)`; any child insert failure rolls back the entire transaction cleanly.

---

## Booking Integrity & Concurrency Hardening

1. **Input Validation (`BookingRepository.recordExternalBooking`)**:
   - Sanitizes and rejects blank titles or negative amounts (`IllegalArgumentException`).
   - Enforces `kind = BookingKind.EXTERNAL_USER_REPORTED` and `providerBookingId = null` so user-reported bookings can never impersonate integrated provider confirmations.
2. **Concurrency-Safe Idempotency**:
   - Fast-path checks `bookingDao.findByIdempotencyKey(normalizedKey)`.
   - Wraps `bookingDao.insertBooking(entity)` in `try { ... } catch (e: SQLiteConstraintException)` and re-queries `findByIdempotencyKey(normalizedKey)` so concurrent duplicate taps/submissions return the existing record instead of crashing or creating duplicates.
3. **Provider Verification Guard (`BookingRepository.markProviderVerified`)**:
   - Rejects (`IllegalStateException`) any attempt to promote `BookingKind.EXTERNAL_USER_REPORTED` to provider-verified status or attach a `providerBookingId`.
4. **Terminal Status Enforcement (`BookingStatus.canTransitionTo`)**:
   - `CANCELLED` and `COMPLETED` cannot transition back to active states.

---

## Storage Separation & Backup Nuance

User trips, favorites, notes, expenses, and bookings live alongside `cached_places`, `search_history`, and `recent_views` inside `what_around_me.db`. Because Android Auto Backup covers `database` (`what_around_me.db` + `-wal`/`-shm`) as a single SQLite domain, M8 keeps schema v1 unchanged, enforces 7-day TTL pruning on `cached_places`, and preserves all user data reliably. Separating `cached_places` into an excluded `places_cache.db` remains a clean post-M8 enhancement.
