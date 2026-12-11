# Booking Architecture (`BookingRepository` & `BookingProvider`)

## Dual-Track Model

1. **External Bookings (`BookingKind.EXTERNAL_USER_REPORTED`)**:
   - Users open authorized partner search pages (Booking.com, GetYourGuide) or contact local operators directly via phone/WhatsApp/HTTPS website.
   - Users can record external confirmation references, dates, providers, and amounts inside any trip; these are explicitly labeled as **user-reported** rather than provider-verified.
2. **Integrated Provider Boundary (`BookingProvider`)**:
   - Defines `searchAvailability()`, `getBookingQuote()`, `createReservation()`, `getReservation()`, `cancelReservation()`, and `modifyReservation()`.
   - `UnconfiguredPartnerBookingAdapter` returns explicit `UnsupportedOperationException` failures until commercial credentials are provisioned—never fabricating confirmations.

## State Machine & Idempotency

- **Valid States (`BookingStatus`)**: `DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED`.
- **Transition Guard**: `BookingStatus.canTransitionTo(next)` validates every transition (`CANCELLED` and `COMPLETED` are terminal).
- **Idempotency**: `bookings` enforces a unique index on `idempotencyKey`; `BookingRepository.recordExternalBooking()` checks `findByIdempotencyKey` before inserting so retries never duplicate reservations.
- **Payments Policy**: Payment card collection and payment gateways are intentionally excluded pending PCI/regional compliance review.
