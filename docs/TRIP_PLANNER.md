# Trip Planner (`TripPlannerViewModel` & `TripPlannerEngine`)

## Capabilities Implemented

1. **Trip Lifecycle**:
   - Multi-destination trips with start/end ISO dates, adults/children counts, budget & currency (`EGP` default), preferences, and notes.
   - Automatic categorization into **Upcoming**, **Active**, and **Past & Archived**.
   - Create, edit (`updateTripDetails` preserving surviving days and migrating shrunk trailing-day items), duplicate (deep-copies destinations, days, itinerary items, companions, notes, and expenses with fresh UUIDs), archive/unarchive, delete with confirmation dialog, and plain-text itinerary sharing (`Intent.ACTION_SEND`).
2. **Multi-Day Itinerary Editor & Travel Companions / Notes**:
   - Supports 9 `ItineraryItemType` values (`ACCOMMODATION`, `RESTAURANT`, `ACTIVITY`, `EXCURSION`, `ATTRACTION`, `TRANSPORTATION`, `REST`, `NOTE`, `SCHEDULED_EVENT`).
   - Add, edit (`ItineraryItemEditorDialog`), remove (with confirmation dialog), reorder within a day (`moveItemWithinDay`), and move across days (`moveItemToAnotherDay`).
   - Dedicated **Notes** tab in `TripDetailScreen` providing full `TravelCompanionEntity` CRUD (Adult/Child badges), `TravelNoteEntity` CRUD, and trip preferences/notes overview with confirmation dialogs before deletions.
3. **Synchronized Map & Routing (`OsrmRoutingProvider`)**:
   - Renders numbered day or full-trip stops on `WhatAroundMeMapView`.
   - Computes multi-stop road routes via OSRM (`router.project-osrm.org`), falling back gracefully to labeled Haversine straight-line distance/duration estimates when offline.
4. **Conflict Detector (`ItineraryConflictDetector`)**:
   - `CRITICAL`: End date before start date; overlapping activity time windows.
   - `WARNING`: Tight transfer times (>3 km with insufficient gap assuming 45 km/h + 10 min buffer); missing meeting points on excursions/activities; planned time outside parsed `opening_hours`.
5. **Budget Calculator (`BudgetCalculator`)**:
   - Separates `ESTIMATED`, `CONFIRMED`, and `ACTUAL` totals across 6 `ExpenseCategory` buckets.
   - Computes `remainingBudget` and `perPersonEstimated` without presenting estimates as confirmed prices, with inline validation and delete confirmations.
