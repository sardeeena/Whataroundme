# M8 Database Integrity & Persistence Architecture

## Overview

`WhatAroundMeDatabase` uses **Room `2.7.0`** (**Schema Version `1`**, `exportSchema = true`, exported JSON schema at `app/schemas/com.example.core.database.WhatAroundMeDatabase/1.json`, `identityHash = "81d48ee921192940d2e242dacde00fbf"`) backed by SQLite file `what_around_me.db`.

- **Zero Destructive Migrations**: `WhatAroundMeDatabase.getInstance()` intentionally omits `fallbackToDestructiveMigration()` so existing user trips, destinations, days, items, expenses, notes, bookings, and favorites are never deleted.
- **Schema Stability in M8 & M8.1**: Schema remains strictly version `1` (`12` entities, `1.json` unchanged). No unnecessary version bumps or fake migrations were introduced.

---

## Entities, Foreign Keys & Constraints (Schema v1)

| Table | Entity | Foreign Keys & Indexes | Notes |
|---|---|---|---|
| `trips` | `TripEntity` | PK `id` | Core trip metadata, dates, budget, currency, travelers, archive flag |
| `trip_destinations` | `TripDestinationEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Ordered via `sortOrder` |
| `trip_days` | `TripDayEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Chronological `dayNumber` + `dateIso` |
| `itinerary_items` | `ItineraryItemEntity` | FK `tripId -> trips.id` (`CASCADE`), FK `dayId -> trip_days.id` (`CASCADE`), Index(`tripId`, `dayId`) | Ordered via `sortOrder`, `DataOrigin` provenance |
| `trip_expenses` | `TripExpenseEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Separates `ESTIMATED`, `CONFIRMED`, `ACTUAL`; optional `linkedBookingId` |
| `bookings` | `BookingEntity` | FK `tripId -> trips.id` (`SET_NULL`), Index(`tripId`), **Unique Index(`idempotencyKey`)** | Tracks `BookingKind` and `BookingStatus` |
| `travel_notes` | `TravelNoteEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Offline-accessible per-trip notes |
| `travel_companions` | `TravelCompanionEntity` | FK `tripId -> trips.id` (`CASCADE`), Index(`tripId`) | Active Room DAO + Notes-tab UI CRUD & atomic duplication copy (M8.2) |
| `favorites` | `FavoriteEntity` | PK `id`, Unique Index(`targetId`, `targetType`) | Bookmarked places, stays, experiences |
| `search_history` | `SearchHistoryEntity` | PK `id` | Recent search strings, user-clearable |
| `recent_views` | `RecentViewEntity` | PK `id`, Unique Index(`targetId`, `targetType`) | Recently inspected discovery targets |
| `cached_places` | `CachedPlaceEntity` | PK `id` | Offline fallback cache with `cachedAtEpochMs` (7-day TTL pruning) |

---

## Transaction Boundaries & Atomic Trip Duplication / Editing (M8.1–M8.2 Hardened)

1. **Trip Creation (`TripDao.createTripGraph`)**: `@Transaction` inserts trip, destinations, and days atomically.
2. **Trip Metadata & Date Editing (`TripDao.updateTripGraph` + `TripRepository.updateTripDetails`)**: `@Transaction` updates `TripEntity`, replaces `TripDestinationEntity` list, updates surviving `TripDayEntity` rows via SQLite `@Update` (never `OnConflictStrategy.REPLACE` which would fire FK `ON DELETE CASCADE` on `itinerary_items`), inserts appended days if extended, and migrates items on removed trailing days onto the final surviving day before deleting those empty trailing days.
3. **Itinerary Reordering (`TripDao.replaceDayItemOrdering`)**: `@Transaction` updates item sort orders atomically.
4. **Atomic Trip Duplication (`TripDao.duplicateTripAtomically` + `TripRepository.duplicateTrip`)**:
   - Executes **both source graph reads and copied graph inserts inside one `@Transaction`**.
   - Preserves trip metadata (` (Copy)` suffix, `isArchived = false`), `TripDestinationEntity` rows (`sortOrder`), `TripDayEntity` rows (`dayNumber`, `dateIso`, `title`), `ItineraryItemEntity` rows, `TravelCompanionEntity` rows, `TravelNoteEntity` rows, and `TripExpenseEntity` rows (`linkedBookingId = null`).
   - Generates fresh UUIDs for every copied row and remaps `tripId` / `dayId` foreign keys.
   - **Fail-Closed FK Mapping (M8.1 Fix)**: Replaced `mapNotNull` with strict `map` validation. If any itinerary item references a `dayId` missing from the source trip's `dayIdMap` (for example, cross-trip corrupted state), `duplicateTripAtomically` throws `IllegalStateException`, **rolls back the entire transaction cleanly**, leaves the original trip untouched, and never silently drops itinerary items. `TripPlannerViewModel` catches failures into `operationError` and surfaces a snackbar in `TripsScreen`.
   - **Zero Booking Duplication**: External or confirmed reservations are never cloned into copied trips.

---

## Booking Amount Validation, Provenance & Concurrency

1. **Finite Non-Negative Validation (`BookingRepository.recordExternalBooking`, M8.1 Hardened)**:
   - Rejects blank titles (`IllegalArgumentException`).
   - Rejects `Double.NaN`, `Double.POSITIVE_INFINITY`, `Double.NEGATIVE_INFINITY`, and any negative value (`amount != null && (!amount.isFinite() || amount < 0.0)`).
   - Preserves `0.0`, positive finite monetary amounts, and `null`.
   - Enforces `kind = BookingKind.EXTERNAL_USER_REPORTED` and `providerBookingId = null`.
2. **Provenance Labels**: `BookingRecordCard`, `StayViewModel`, and `ExperiencesViewModel` display **User-reported · Unverified by provider** (`مُبلّغ عنه من المستخدم · غير موثق من المزود`).
3. **Concurrency-Safe Idempotency**: `findByIdempotencyKey` pre-check + `SQLiteConstraintException` catch recovery guarantee concurrent identical submissions converge to a single row.
4. **Provider Verification Guard (`BookingRepository.markProviderVerified`)**: Rejects `BookingKind.EXTERNAL_USER_REPORTED` (`IllegalStateException`).
