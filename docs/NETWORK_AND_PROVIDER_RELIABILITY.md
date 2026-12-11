# Network & Provider Reliability

## HTTP Client & Security Guardrails (`NetworkClients.kt`)

- **Strict Timeouts**:
  - `connectTimeout`: `15 seconds`
  - `readTimeout`: `25 seconds`
  - `writeTimeout`: `15 seconds`
  - `callTimeout`: `35 seconds`
- **HTTPS Enforcement**: `httpsOnlyInterceptor` throws `SecurityException` before sending any non-HTTPS URL.
- **Explicit User-Agent**: Sends `WhatAroundMe-Android/1.0 (https://github.com/what-around-me; travel-assistant)` and `Accept: application/json`.
- **Typed Error Propagation**:
  - `ProviderHttpException(statusCode, provider)` surfaces HTTP `429` rate limits, `5xx` outages, and unexpected HTTP errors clearly without crashing.
  - `MalformedProviderResponseException(provider, cause)` wraps `JSONException` payloads cleanly.

---

## Per-Provider Rate Throttling & Failover (`OsmDiscoveryProvider.kt`)

| Upstream Provider | Role | Throttler Interval | Failover / Recovery |
|---|---|---|---|
| **Photon (Komoot)** | Multilingual text geocoding | `750 ms` | HTTP errors (`429`/`5xx`) or empty results automatically fall back to Nominatim before returning failure. |
| **Nominatim (OSM)** | Secondary geocoder | `1,150 ms` | Returns `ProviderHttpException` or `MalformedProviderResponseException` if invalid/failing; if both Photon & Nominatim fail, original error is propagated as `Result.failure`. |
| **Overpass API** | Tag-accurate category & bounds discovery | `900 ms` | Guards HTTP status and JSON structure; invalid coordinates (`NaN` or outside `[-90..90] / [-180..180]`) are filtered out via `isValidCoordinate()`. |

- **Structured Concurrency Safety**: `CancellationException` is explicitly rethrown in all network paths and AI calls so coroutine cancellation (e.g., debounced search updates or screen navigation) is never swallowed as a network error.

---

## Routing & Offline Cache Resilience

- **OSRM (`OsrmRoutingProvider.kt`)**:
  - Validates `distance > 0`, `duration >= 0`, non-`NaN` numbers, and valid GeoJSON coordinates.
  - Any HTTP `5xx`/`429`, `SocketTimeoutException`, or malformed JSON cleanly falls back to `buildEstimatedFallback()` (straight-line Haversine distance + conservative ~35 km/h speed estimate, explicitly labeled `isEstimatedFallback = true`).
- **Offline Place Cache (`PlaceRepository` in `DiscoveryRepositories.kt`)**:
  - Successful searches persist up to `40` `CachedPlaceEntity` rows in Room (`cached_places`) and prune stale rows older than `7 days` (`CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000L`).
  - `getCachedPlacesFallback()` prunes expired entries before returning offline cached results.
