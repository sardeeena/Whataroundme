# Product Specification — What around me?

- **Product Name**: What around me?
- **Tagline**: Your world. Your trip. One app.
- **Launch Market**: Egypt (Cairo, Giza, Alexandria, Hurghada, El Gouna, Sharm El Sheikh, Luxor, Aswan, Marsa Alam)
- **Internationalization**: English (LTR) & Arabic (RTL), default currency `EGP`, international currencies (`USD`, `EUR`, `GBP`, `SAR`, `AED`), `km`/`mi` distance units.

## Functional Scope

1. **Explore**: Universal search, 20+ extensible `PlaceCategory` types, interactive MapLibre map, clustering, selected marker ring, "Search this area", expandable bottom sheet, Place Details, favorites, search history, and recent views.
2. **Stay**: Check-in/out dates, adults/children/rooms occupancy, 9 `AccommodationType` categories, amenity chips, Map/List toggle, property details, external Booking.com search deep-links, and external booking recording.
3. **Experiences**: 18 `ExperienceCategory` filters, operator contact actions (Phone, WhatsApp, Website), meeting points, Map/List toggle, external GetYourGuide search links, and external booking tracking.
4. **My Trips**: Trip lifecycle (Upcoming / Active / Past & Archived), duplicate, archive, delete confirmation, share summary, multi-day itinerary editor, OSRM/Haversine route visualization, `ItineraryConflictDetector`, `BudgetCalculator` (Estimated vs Confirmed vs Actual), Notes, and Bookings tab.
5. **Travel Assistant**: Grounded tool orchestration (`searchPlaces`, `searchAccommodation`, `searchExperiences`, `calculateRoute`, `getTripSummary`, `calculateBudget`) plus explicit confirmation cards (`CREATE_TRIP`, `ADD_ITEM`, `REMOVE_ITEM`, `REORDER_ITEM`).
6. **Profile**: Live language switch (`en` LTR / `ar` RTL), theme (`System` / `Dark` / `Light`), currency, distance units, foreground location toggle, favorites manager, search history clear, and transparent provider status catalog.

## Non-Negotiable Honesty Rules

- Never fabricate hotels, operators, addresses, nightly rates, star ratings, review counts, room inventory, or booking confirmation numbers.
- Every item carries a `DataOrigin` badge (`OPEN_GEO_DATA`, `VERIFIED_PROVIDER`, `USER_REPORTED`, `ESTIMATED`, `AI_SUGGESTION`).
