# Accommodation Providers (`AccommodationProvider`)

## Why Geographic POIs Cannot Fake Room Inventory

OpenStreetMap provides accurate geographic locations, property names, and operator contact details for hotels, resorts, hostels, apartments, and villas, **not** date-specific room inventory, live nightly rates, cancellation policies, or verified star reviews.

## Commercial API Access Findings

| Ecosystem | Access & Commercial Reality | App Implementation |
|---|---|---|
| **Booking.com Connectivity / Demand API** | Requires approved affiliate/partner onboarding, NDA/commercial contract, and API credentials | Partner search deep-link builder (`booking.com/searchresults.html` with check-in, check-out, adults, children, rooms) |
| **Expedia Rapid** | Requires B2B Rapid Partner onboarding & IP/key provisioning | Ready via `AccommodationProvider` + `UnconfiguredPartnerBookingAdapter` |
| **Airbnb** | No open public inventory/booking API without authorized partner program | Not scraped; never bypassed |

## Implemented Solution (`HonestAccommodationProvider`)

- Queries real OSM lodging tags (`tourism=hotel|resort|hostel|guest_house|apartment|chalet`) via Overpass.
- Maps all 9 `AccommodationType` categories and filters by type and conservative amenities.
- Sets `pricePerNight = null`, `rating = null`, `reviewCount = null`, `photoUrls = emptyList()`, and `availabilityStatus = AvailabilityStatus.REQUIRES_PARTNER_CHECK`.
- Opens an external Booking.com search URL pre-populated with user dates & guest counts (`IntentActions.openHttpsUrl`), and lets the user log any external reservation into `BookingRepository` as `USER_REPORTED`.
