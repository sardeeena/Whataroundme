# Experience Providers (`ExperienceProvider`)

## Commercial Partner Status

- **Viator Partner API / GetYourGuide Partner API**: Require commercial affiliate/partner review and issued API credentials; neither provides unauthenticated public booking endpoints.
- **No Scraping Policy**: We do not scrape Viator, GetYourGuide, or local operator sites.

## Implemented Solution (`HonestExperienceProvider`)

- Covers all 18 `ExperienceCategory` types (`BOAT_TRIP`, `ISLAND_EXCURSION`, `SNORKELING`, `SCUBA_DIVING`, `DOLPHIN_WATCHING`, `DESERT_SAFARI`, `QUAD_BIKING`, `JEEP_SAFARI`, `HORSE_RIDING`, `CAMEL_RIDING`, `HISTORICAL_TOUR`, `CITY_TOUR`, `PRIVATE_TOUR`, `WATER_SPORTS`, `FISHING`, `FAMILY_ACTIVITY`, `AIRPORT_TRANSFER`, `PRIVATE_TRANSFER`).
- Discovers real OSM dive centers, travel agencies, marinas, water sports hubs, horse riding stables, museums, viewpoints, and historical landmarks.
- Surfaces direct `Operator` contact buttons (Call via `tel:`, WhatsApp via `wa.me` with Egyptian phone normalization, HTTPS website) and meeting point metadata.
- Provides authorized external GetYourGuide search URLs and lets travelers add activities to any Trip Day or record an external user-reported booking.
