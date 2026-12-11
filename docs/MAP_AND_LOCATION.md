# Map & Location Engine

## MapLibre Native Architecture

- **Dependency**: `org.maplibre.gl:android-sdk-opengl:13.8.0` (OpenGL variant selected for broad device and emulator compatibility on `minSdk = 24+`).
- **Provider Abstraction**: `MapTileProvider` + `MapRepository` decouple map styling and attribution from all feature screens.
- **Current Tile Provider**: `OpenFreeMapTileProvider`
  - Light style: `https://tiles.openfreemap.org/styles/liberty`
  - Dark style: `https://tiles.openfreemap.org/styles/dark`
  - Attribution displayed visibly on map overlays: `© OpenFreeMap · © OpenMapTiles · © OpenStreetMap`
  - **Production Limitation**: OpenFreeMap public endpoints have no commercial SLA; switching to MapTiler, Protomaps, or self-hosted Planetiler tiles requires only swapping the `MapTileProvider` implementation.

## Map Features Implemented (`WhatAroundMeMapView`)

- GeoJSON marker source with native clustering (`cluster = true`, `clusterMaxZoom = 13`, `clusterRadius = 46`)
- Cluster count badges and tap-to-zoom cluster expansion
- Category-colored circle pins (`PlaceCategoryGroup`)
- Selected marker highlight halo (`SELECTED_RING_LAYER_ID`)
- Itinerary road route polyline (`LineLayer` in Warm Gold `#D4AF37`)
- Current user location dot (`USER_LOC_LAYER_ID`)
- Camera animation & visible geographic bounds callbacks driving "Search this area"
- Safe lifecycle forwarding (`LifecycleEventObserver`) + JVM fallback canvas (`MapFallbackCanvas`) when running under Compose Preview or Robolectric without native `.so` binaries

## Location Architecture (`LocationTracker`)

- **Foreground Only**: Declares only `ACCESS_COARSE_LOCATION` and `ACCESS_FINE_LOCATION` (no `ACCESS_BACKGROUND_LOCATION`).
- **One-Shot Fix**: Uses `FusedLocationProviderClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY)` with an 8-second timeout and `lastLocation` fallback.
- **Permission-Denied Resilience**: Declining location displays an informative disclosure banner while defaulting cleanly to Hurghada and keeping city/area search 100% functional.
