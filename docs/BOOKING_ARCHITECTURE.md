# Booking Architecture (`BookingRepository` & `BookingProvider`)

## Dual-Track Model

1. **External Bookings (`BookingKind.EXTERNAL_USER_REPORTED`)**:
   - Users open authorized partner search pages (Booking.com, GetYourGuide) or contact local operators directly via phone/WhatsApp/HTTPS website.
   - Users can record external confirmation references, dates, providers, and amounts inside any trip; `Booking.isProviderVerified` is `false`, `providerBookingId` is forced `null`, and `TripDetailScreen` (`BookingRecordCard`) + `StayViewModel` / `ExperiencesViewModel` snackbars explicitly display **User-reported · Unverified by provider** (`مُبلّغ عنه من المستخدم · غير موثق من المزود`).
2. **Integrated Provider Boundary (`BookingProvider`)**:
   - Defines `searchAvailability()`, `getBookingQuote()`, `createReservation()`, `getReservation()`, `cancelReservation()`, and `modifyReservation()`.
   - `UnconfiguredPartnerBookingAdapter` returns explicit `UnsupportedOperationException` failures until commercial credentials are provisioned—never fabricating confirmations.

## State Machine & Idempotency

- **Valid States (`BookingStatus`)**: `DRAFT`, `PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`, `COMPLETED` (with localized `BookingStatus.label(isArabic)`).
- **Transition Guard**: `BookingStatus.canTransitionTo(next)` validates every transition (`CANCELLED` and `COMPLETED` are terminal).
- **Verification Guard**: `BookingRepository.markProviderVerified()` rejects `BookingKind.EXTERNAL_USER_REPORTED` (`IllegalStateException`) so user-reported bookings can never be promoted to provider-verified records.
- **Idempotency & Concurrency**: `bookings` enforces a unique index on `idempotencyKey`; `BookingRepository.recordExternalBooking()` validates non-blank titles and non-negative amounts, checks `findByIdempotencyKey`, and recovers idempotently from `SQLiteConstraintException` on concurrent submissions.
- **Payments Policy**: Payment card collection and payment gateways are intentionally excluded pending PCI/regional compliance review.
