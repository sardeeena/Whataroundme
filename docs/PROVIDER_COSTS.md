# Provider Terms, Licensing, Attribution & Costs

| Provider | Current Cost Tier | Terms / Attribution / SLA | Production Scaling Path |
|---|---|---|---|
| **OpenFreeMap** | Free (no key required) | Required attribution: `© OpenFreeMap · © OpenMapTiles · © OpenStreetMap`. No commercial SLA on public servers. | Self-host Planetiler/OpenMapTiles on VPS or switch `MapTileProvider` to MapTiler/Mapbox. |
| **OpenStreetMap (Overpass / Nominatim / Photon)** | Free community APIs | `© OpenStreetMap contributors (ODbL 1.0)`. Strict rate limits (Nominatim 1 req/sec + real `User-Agent`, no bulk scraping). | Run private Photon/Nominatim/Overpass or switch `PlaceSearchProvider` to commercial geocoder if QPS exceeds limits. |
| **OSRM Public Demo** | Free (no SLA) | Best-effort demo server (`router.project-osrm.org`); `© OpenStreetMap contributors`. | Self-host OSRM container or GraphHopper/Valhalla commercial tier for production SLAs. |
| **Firebase AI Logic (Gemini)** | Pay-as-you-go / Firebase quota | Protected by Firebase App Check; billed per token to linked Google Cloud/Firebase project. | Monitor Firebase Console quotas & App Check enforcement; adjust `ThinkingLevel` / caching. |
| **Booking.com / Expedia Rapid / Viator / GetYourGuide** | Partner / Affiliate agreements | Require commercial approval & credentials. Zero unauthorized scraping. | Configure partner adapter implementing `AccommodationProvider`, `ExperienceProvider`, and `BookingProvider`. |
