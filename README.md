# What around me?

**Your world. Your trip. One app.**  
Codename: `what-around-me` · Native Android (Kotlin + Jetpack Compose + Material 3)

`What around me?` is an integrated tourist assistant, geospatial discovery platform, and multi-day trip planner built for Egypt as its launch market (Cairo, Giza, Alexandria, Hurghada, El Gouna, Sharm El Sheikh, Luxor, Aswan, Marsa Alam) with bilingual English (LTR) and Arabic (RTL) localization and international currency/architecture extensibility.

---

## Core Pillars

1. **Explore**: Universal Arabic/English/transliteration place search backed by OpenStreetMap (Photon, Overpass, Nominatim), interactive MapLibre Native vector map with marker clustering and category pins, "Search this area", foreground-only GPS location with graceful manual fallback, and Place Details (Call, WhatsApp, HTTPS Website, External Directions, Favorites, Add to Trip).
2. **Stay**: Accommodation discovery with date/guest/room/type/amenity filters, Map/List switch, and an honest `AccommodationProvider` abstraction using OpenStreetMap lodging data plus authorized external Booking.com search links (no fabricated prices, ratings, photos, or room inventory).
3. **Experiences**: Tour, marine, diving, safari, historical, and transfer discovery across 18 categories using OpenStreetMap operators/attractions, direct operator contact (Call/WhatsApp/Website), meeting points, and external GetYourGuide links.
4. **My Trips (Trip Planner)**: Multi-destination, multi-day trips with Room SQLite offline persistence, create/edit/duplicate/archive/delete/share flows, itinerary reordering and cross-day moves, synchronized Trip Map + OSRM road routing (with Haversine offline fallback), conflict detector, separated Estimated/Confirmed/Actual budget tracker, and user-reported external booking management.
5. **Travel Assistant**: Gemini AI via Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` transient failover, secured by Firebase App Check) executing real app search, routing, and trip tools with user-confirmation cards before any trip or itinerary mutation.

---

## Tech Stack & Verified Versions

- **Language**: Kotlin `2.4.21`
- **Android Gradle Plugin**: `9.1.1` (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **UI**: Jetpack Compose BOM `2024.09.00`, Material 3, Navigation Compose `2.8.9` (`@Serializable` type-safe routes)
- **Database & Preferences**: Room `2.7.0` (KSP schema export), DataStore Preferences `1.1.7`
- **Maps & Location**: MapLibre Native Android SDK OpenGL `13.8.0` (`org.maplibre.gl:android-sdk-opengl`), Google Play Services Location `21.3.0`
- **Networking**: OkHttp `4.10.0`, Retrofit `2.12.0`, Moshi `1.15.2`
- **AI**: Firebase BoM `35.1.0` (`firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`)
- **Testing**: JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test, Kotlinx Coroutines Test `1.10.2`

> **Environment Identifier Note**: Per AI Studio Android build requirements, Gradle `namespace` stays `com.example` (preserving `R` and directory structure) while `applicationId` is uniquely set to `com.aistudio.whataroundme.kmtwqa`.

---

## Build & Test Instructions

```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run JVM unit, Room in-memory database, and Robolectric Compose UI tests
./gradlew :app:testDebugUnitTest
```

For full documentation, see [`docs/`](docs/ARCHITECTURE.md).
