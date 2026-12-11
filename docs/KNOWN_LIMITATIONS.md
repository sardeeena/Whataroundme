# Known Limitations & Scope Boundaries (Post-M8)

| Area | Classification | Details |
|---|---|---|
| **Direct Commercial Booking & Payments** | **BLOCKED** | Booking.com, Expedia Rapid, Viator, GetYourGuide partner APIs and payment gateways are intentionally not active without commercial agreements and PCI/regional compliance approval. External deep-links + manually tracked user-reported bookings work and are explicitly marked unverified. |
| **Live Device / Emulator Runtime Checks** | **PARTIAL** | Container environment has no ADB or emulator runtime. Live OpenGL MapLibre rendering, GPS `FusedLocationProviderClient` telemetry, real network Photon/Overpass/OSRM latency, and live Firebase AI Logic App Check token exchange must be checked on a physical device or local emulator (see `OWNER_DEVICE_VERIFICATION.md`). |
| **Cross-Device Cloud Sync & User Accounts** | **NOT STARTED (Out of M8 Scope)** | Trips, expenses, notes, bookings, and favorites live locally in Room SQLite (`what_around_me.db`) with Android Auto Backup support. Firebase Auth & Firestore remain intentionally disabled in `app/build.gradle.kts` until M9+ planning. |
| **`TravelCompanionEntity` Management UI** | **NOT STARTED** | The `travel_companions` Room table exists in schema v1, but dedicated companion management DAO/UI CRUD was not implemented in MVP/M8. |
| **Single SQLite File Backup Coupling** | **PARTIAL (Documented)** | `cached_places`, `search_history`, and `recent_views` reside inside `what_around_me.db` alongside user trips, so Android Auto Backup (`domain="database"`) includes them to keep WAL/SHM consistent. `cached_places` enforces a 7-day TTL purge; separating caches into `places_cache.db` can be done cleanly in a future schema version. |
| **Release Build Minification** | **PARTIAL** | `isMinifyEnabled = false` in `app/build.gradle.kts` (inherited template configuration). R8/ProGuard release shrinking & upload keystore verification remain part of pre-Play release hardening. |
