# Search Engine & Bilingual Normalization

## Design Goals

Basic place discovery must be **fast, deterministic, and zero-cost** without requiring AI inference on every keystroke.

## Deterministic Bilingual Normalizer (`SearchNormalizer`)

1. **Text Normalization (`normalizeText`)**:
   - Lowercases input and collapses whitespace.
   - Strips Arabic diacritics/tashkeel (`\u064B-\u065F`, `\u0670`, tatweel `\u0640`).
   - Unifies Arabic character variants: `أ / إ / آ -> ا`, `ى -> ي`, `ة -> ه`.
2. **Category Synonym Dictionary**:
   - Maps 22 `PlaceCategory` values across English, Arabic, and common Egyptian transliterations (e.g., `كافيهات` / `قهوة` / `ahwa` -> `CAFE`, `سوبر ماركت` -> `SUPERMARKET`, `صيدلية` -> `PHARMACY`, `فنادق` / `شقق فندقية` -> `HOTEL`, `رحلات بحرية` / `سفاري` -> `EXCURSION`).
3. **Egyptian Destination Matching**:
   - Recognizes Cairo, Giza, Alexandria, Hurghada (`غردقة` / `ghardaqa`), El Gouna, Sharm El Sheikh (`شرم` / `خليج نعمة`), Luxor, Aswan, and Marsa Alam to automatically center queries and bound results.

## Discovery & Throttling Pipeline (`OsmDiscoveryProvider`)

- **Debouncing & Cancellation**: `ExploreViewModel` debounces typing by `450ms` and cancels any in-flight `activeSearchJob` before dispatching a new search.
- **Query Routing**:
  - Category-matched queries with geographic context query **Overpass API** directly for high-density local POIs.
  - Free-text queries use **Photon (Komoot)** with geographic bias (`lat`/`lon`/`bbox`) and fall back to **Nominatim** when Photon returns empty.
- **Rate-Limit Protection**: Dedicated `RequestThrottler` gates Overpass (`>= 900ms`) and Nominatim (`>= 1150ms`) requests with explicit OSM `User-Agent` headers.
- **Ranking**: Scores exact/prefix/partial normalized Arabic/English name matches, contact metadata completeness, and Haversine distance (`GeoUtils.distanceMeters`).
- **Offline Resilience**: Successful searches cache up to 40 POIs into Room (`cached_places`), serving cached results with an offline disclosure banner if network calls fail.
