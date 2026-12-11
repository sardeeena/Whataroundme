package com.example

import com.example.core.common.CurrencyFormatter
import com.example.core.common.DateUtils
import com.example.core.common.EgyptianDestinations
import com.example.core.common.GeoUtils
import com.example.core.common.SearchNormalizer
import com.example.core.model.AppLanguage
import com.example.core.model.BookingStatus
import com.example.core.model.ConflictSeverity
import com.example.core.model.DataOrigin
import com.example.core.model.DistanceUnit
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.PlaceCategory
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.model.TripExpense
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.provider.UnconfiguredPartnerBookingAdapter
import com.example.data.repository.BudgetCalculator
import com.example.data.repository.ItineraryConflictDetector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests covering search normalization, bilingual queries, geospatial math,
 * currency/date formatting, budget calculations, conflict detection, and booking transitions.
 */
class UnitTests {

    @Test
    fun `search normalizer strips Arabic diacritics and normalizes alef and taa marbuta`() {
        assertEquals("اهرامات الجيزه", SearchNormalizer.normalizeText("أَهْرَامَاتُ الجِيزَة"))
        assertEquals("كافيه", SearchNormalizer.normalizeText("  كافيه  "))
        assertEquals("مستشفي", SearchNormalizer.normalizeText("مُسْتَشْفَى"))
    }

    @Test
    fun `search normalizer resolves Arabic and English categories and destinations`() {
        val cafeAr = SearchNormalizer.analyze("كافيهات الغردقة")
        assertEquals(PlaceCategory.CAFE, cafeAr.matchedCategory)
        assertEquals("hurghada", cafeAr.matchedDestination?.id)

        val supermarketAr = SearchNormalizer.analyze("سوبر ماركت")
        assertEquals(PlaceCategory.SUPERMARKET, supermarketAr.matchedCategory)

        val pharmacyEn = SearchNormalizer.analyze("pharmacy in zamalek cairo")
        assertEquals(PlaceCategory.PHARMACY, pharmacyEn.matchedCategory)
        assertEquals("cairo", pharmacyEn.matchedDestination?.id)

        val translit = SearchNormalizer.analyze("ahwa sharm el sheikh")
        assertEquals(PlaceCategory.CAFE, translit.matchedCategory)
        assertEquals("sharm", translit.matchedDestination?.id)

        val hotelsAr = SearchNormalizer.analyze("شقق فندقية الأقصر")
        assertEquals(PlaceCategory.HOTEL, hotelsAr.matchedCategory)
        assertEquals("luxor", hotelsAr.matchedDestination?.id)
    }

    @Test
    fun `haversine distance and bounding box math are geographically accurate`() {
        val cairo = EgyptianDestinations.findById("cairo")!!.center
        val giza = EgyptianDestinations.findById("giza")!!.center
        val distMeters = GeoUtils.distanceMeters(cairo, giza)
        assertTrue("Cairo-Giza distance should be ~11-14 km, got $distMeters", distMeters in 10_000.0..15_000.0)

        val box = GeoUtils.boundingBoxAround(cairo, radiusKm = 5.0)
        assertTrue(box.contains(cairo))
        assertFalse(box.contains(EgyptianDestinations.findById("aswan")!!.center))
    }

    @Test
    fun `distance currency and Egyptian phone formatting work cleanly`() {
        assertEquals("500 m", GeoUtils.formatDistance(500.0, DistanceUnit.KILOMETERS, AppLanguage.ENGLISH))
        assertEquals("2.5 km", GeoUtils.formatDistance(2500.0, DistanceUnit.KILOMETERS, AppLanguage.ENGLISH))
        assertTrue(GeoUtils.formatDistance(2500.0, DistanceUnit.KILOMETERS, AppLanguage.ARABIC).contains("كم"))

        val egpFormatted = CurrencyFormatter.format(20000.0, "EGP", AppLanguage.ENGLISH)
        assertTrue("Expected EGP formatting in '$egpFormatted'", egpFormatted.contains("20,000") || egpFormatted.contains("20000"))

        assertEquals("+201012345678", GeoUtils.normalizeEgyptianOrIntlPhone("01012345678"))
        assertEquals("+201012345678", GeoUtils.normalizeEgyptianOrIntlPhone("00201012345678"))
        assertEquals("+201234567890", GeoUtils.normalizeEgyptianOrIntlPhone("+20 123 456 7890"))
        assertNull(GeoUtils.normalizeEgyptianOrIntlPhone("123"))
    }

    @Test
    fun `date utils calculates inclusive day counts and date comparisons`() {
        assertEquals(5, DateUtils.daysBetweenInclusive("2026-12-15", "2026-12-19"))
        assertEquals("2026-12-19", DateUtils.addDays("2026-12-15", 4))
        assertTrue(DateUtils.isBefore("2026-12-14", "2026-12-15"))
        assertTrue(DateUtils.isAfter("2026-12-20", "2026-12-15"))
    }

    @Test
    fun `budget calculator separates estimated confirmed and actual totals`() {
        val trip = Trip(
            id = "t1",
            name = "Hurghada Trip",
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-24",
            adults = 2,
            children = 2,
            totalBudget = 20_000.0,
            currency = "EGP",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L
        )
        val items = listOf(
            ItineraryItem(
                id = "i1",
                tripId = "t1",
                dayId = "d1",
                title = "Giftun Snorkeling",
                type = ItineraryItemType.EXCURSION,
                estimatedCost = 2_400.0
            )
        )
        val expenses = listOf(
            TripExpense("e1", "t1", "Flight estimate", ExpenseCategory.TRANSPORTATION, ExpenseKind.ESTIMATED, 4_000.0, "EGP", createdAtEpochMs = 1L),
            TripExpense("e2", "t1", "Resort confirmed", ExpenseCategory.ACCOMMODATION, ExpenseKind.CONFIRMED, 9_000.0, "EGP", createdAtEpochMs = 2L),
            TripExpense("e3", "t1", "Dinner actual", ExpenseCategory.FOOD, ExpenseKind.ACTUAL, 1_500.0, "EGP", createdAtEpochMs = 3L)
        )

        val summary = BudgetCalculator.summarize(trip, expenses, items)
        assertEquals(6_400.0, summary.estimatedTotal, 0.01)
        assertEquals(9_000.0, summary.confirmedTotal, 0.01)
        assertEquals(1_500.0, summary.actualTotal, 0.01)
        assertEquals(18_500.0, summary.remainingBudget, 0.01)
        assertEquals(3_850.0, summary.perPersonEstimated, 0.01)
    }

    @Test
    fun `conflict detector flags date errors overlaps tight transfers missing meeting points and opening hours`() {
        val badDateTrip = Trip(
            id = "t_bad",
            name = "Invalid Dates",
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-18",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L
        )
        val dateConflicts = ItineraryConflictDetector.detect(badDateTrip, emptyList(), emptyList())
        assertTrue(dateConflicts.any { it.id == "trip_date_order" && it.severity == ConflictSeverity.CRITICAL })

        val trip = badDateTrip.copy(id = "t_ok", endDateIso = "2026-12-22")
        val day = TripDay("d1", "t_ok", 1, "2026-12-20")
        val cairo = GeoPoint(30.0444, 31.2357)
        val alex = GeoPoint(31.2001, 29.9187) // >170 km away

        val items = listOf(
            ItineraryItem(
                id = "a1",
                tripId = "t_ok",
                dayId = "d1",
                title = "Egyptian Museum",
                type = ItineraryItemType.ATTRACTION,
                startTimeMinutes = 8 * 60, // Outside 09:00-17:00
                endTimeMinutes = 11 * 60,
                latitude = cairo.latitude,
                longitude = cairo.longitude,
                openingHours = "09:00-17:00"
            ),
            ItineraryItem(
                id = "a2",
                tripId = "t_ok",
                dayId = "d1",
                title = "Overlapping Boat Tour",
                type = ItineraryItemType.EXCURSION,
                startTimeMinutes = 10 * 60, // Overlaps a1 (ends 11:00)
                endTimeMinutes = 12 * 60,
                meetingPoint = null // Missing meeting point
            ),
            ItineraryItem(
                id = "a3",
                tripId = "t_ok",
                dayId = "d1",
                title = "Alexandria Citadel",
                type = ItineraryItemType.ATTRACTION,
                startTimeMinutes = 12 * 60 + 15, // Only 15 min after a2, and if prev has coords:
                endTimeMinutes = 14 * 60,
                latitude = alex.latitude,
                longitude = alex.longitude
            )
        )
        // Give a2 Cairo coords to trigger tight transfer check to Alexandria
        val itemsWithTransfer = items.map {
            if (it.id == "a2") it.copy(latitude = cairo.latitude, longitude = cairo.longitude) else it
        }

        val conflicts = ItineraryConflictDetector.detect(trip, listOf(day), itemsWithTransfer)
        assertTrue(conflicts.any { it.id.startsWith("hours_") })
        assertTrue(conflicts.any { it.id.startsWith("overlap_") && it.severity == ConflictSeverity.CRITICAL })
        assertTrue(conflicts.any { it.id.startsWith("missing_meeting_") })
        assertTrue(conflicts.any { it.id.startsWith("travel_time_") })
    }

    @Test
    fun `booking status enforces valid lifecycle transitions`() {
        assertTrue(BookingStatus.DRAFT.canTransitionTo(BookingStatus.PENDING))
        assertTrue(BookingStatus.DRAFT.canTransitionTo(BookingStatus.CONFIRMED))
        assertTrue(BookingStatus.PENDING.canTransitionTo(BookingStatus.CONFIRMED))
        assertTrue(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.COMPLETED))
        assertTrue(BookingStatus.CONFIRMED.canTransitionTo(BookingStatus.CANCELLED))
        assertFalse(BookingStatus.CANCELLED.canTransitionTo(BookingStatus.CONFIRMED))
        assertFalse(BookingStatus.COMPLETED.canTransitionTo(BookingStatus.CANCELLED))
    }

    @Test
    fun `osrm fallback computes straight line route estimate and unconfigured booking adapter fails honestly`() = runTest {
        val osrm = OsrmRoutingProvider()
        val p1 = EgyptianDestinations.findById("cairo")!!.center
        val p2 = EgyptianDestinations.findById("giza")!!.center
        val fallback = osrm.buildEstimatedFallback(listOf(p1, p2))
        assertTrue(fallback.isEstimatedFallback)
        assertTrue(fallback.totalDistanceMeters > 10_000.0)
        assertEquals(2, fallback.polylinePoints.size)

        val adapter = UnconfiguredPartnerBookingAdapter("booking_test", "Booking.com Partner")
        assertFalse(adapter.isIntegratedApiAvailable)
        val res = adapter.createReservation(
            com.example.core.model.Booking(
                id = "b1",
                tripId = "t1",
                title = "Hotel",
                itemType = ItineraryItemType.ACCOMMODATION,
                kind = com.example.core.model.BookingKind.INTEGRATED_PROVIDER,
                status = BookingStatus.DRAFT,
                providerName = "Booking.com Partner",
                idempotencyKey = "k1",
                providerRef = com.example.core.model.BookingProviderReference("booking_test"),
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L
            )
        )
        assertTrue(res.isFailure)
        assertNotNull(res.exceptionOrNull()?.message)
    }

    @Test
    fun `trip planner engine formats times and tight transfer distances using Locale US digits regardless of device locale`() {
        val previousLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))

            assertEquals("09:05", com.example.data.repository.ItineraryConflictDetector.formatMinutes(9 * 60 + 5))

            val cairo = GeoPoint(30.0444, 31.2357)
            val alex = GeoPoint(31.2001, 29.9187)
            val trip = Trip(
                id = "t_locale",
                name = "Locale Test",
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-21",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L
            )
            val day = TripDay("d_loc", "t_locale", 1, "2026-12-20")
            val items = listOf(
                ItineraryItem(
                    id = "l1",
                    tripId = "t_locale",
                    dayId = "d_loc",
                    title = "Cairo Spot",
                    type = ItineraryItemType.ATTRACTION,
                    startTimeMinutes = 9 * 60,
                    endTimeMinutes = 10 * 60,
                    latitude = cairo.latitude,
                    longitude = cairo.longitude
                ),
                ItineraryItem(
                    id = "l2",
                    tripId = "t_locale",
                    dayId = "d_loc",
                    title = "Alexandria Spot",
                    type = ItineraryItemType.ATTRACTION,
                    startTimeMinutes = 10 * 60 + 10,
                    endTimeMinutes = 12 * 60,
                    latitude = alex.latitude,
                    longitude = alex.longitude
                )
            )
            val transferConflict = com.example.data.repository.ItineraryConflictDetector
                .detect(trip, listOf(day), items)
                .first { it.id.startsWith("travel_time_") }

            assertTrue(
                "Expected ASCII decimal point in EN detail '${transferConflict.detailEn}'",
                Regex("""\d+\.\d km""").containsMatchIn(transferConflict.detailEn)
            )
            assertTrue(
                "Expected ASCII decimal point in AR detail '${transferConflict.detailAr}'",
                Regex("""\d+\.\d كم""").containsMatchIn(transferConflict.detailAr)
            )
        } finally {
            java.util.Locale.setDefault(previousLocale)
        }
    }
}

