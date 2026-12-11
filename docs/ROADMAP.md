# Product Roadmap

## Completed in Current MVP Build (M1–M7 Core)

- Native Android Jetpack Compose + Material 3 Obsidian & Gold UI with English (LTR) and Arabic (RTL).
- MapLibre Native OpenGL map engine (`MapTileProvider` / `MapRepository`) + OpenFreeMap tiles.
- OpenStreetMap Place Search (Photon, Overpass, Nominatim) with deterministic Arabic/English normalization and offline Room caching.
- Honest Stay & Experiences modules with OSM discovery, operator direct contact, and Booking.com/GetYourGuide external links.
- Multi-day Trip Planner (Room SQLite, OSRM routing + Haversine fallback, conflict detector, separated budget tracker, external booking ledger with idempotency).
- Grounded Gemini Travel Assistant via Firebase AI Logic + App Check + user-confirmation cards.

## Upcoming Milestones (M8–M10)

- **M8 — Cloud Sync & Auth (Optional)**: Optional Supabase or Firebase Auth + Firestore synchronization for cross-device trip sharing and community submissions.
- **M8 — Room Migrations**: Formal `Migration(1, 2)` suite + exported schema validation tests for all future schema changes.
- **M9 — Commercial Partner Onboarding**: Integrate live Booking.com/Expedia Rapid and Viator/GetYourGuide adapters once commercial partner APIs are approved.
- **M9/M10 — Egypt Field Verification & Play Release**: Physical device testing across Cairo, Hurghada, Luxor, Sharm El Sheikh; cold-start profiling; signed release AAB verification.
