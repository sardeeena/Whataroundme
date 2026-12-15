package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.EgyptianDestinations
import com.example.core.database.WhatAroundMeDatabase
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.BookingStatus
import com.example.core.model.DataOrigin
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.PlaceProviderReference
import com.example.core.providers.PlaceSearchProvider
import com.example.core.security.SecurityValidators
import com.example.data.provider.HonestAccommodationProvider
import com.example.data.provider.OsmDiscoveryProvider
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.PendingAssistantAction
import com.example.data.repository.PlaceRepository
import com.example.data.repository.ProposedItineraryEntry
import com.example.data.repository.StayRepository
import com.example.data.repository.TripRepository
import com.example.data.repository.resolveUniqueItineraryTarget
import android.database.sqlite.SQLiteConstraintException
import com.example.core.database.ItineraryItemEntity
import com.example.core.database.TripDayEntity
import com.example.core.database.TripDestinationEntity
import com.example.core.database.TripEntity
import com.example.core.database.TripExpenseEntity
import com.example.core.database.TravelNoteEntity
import com.example.core.model.BookingKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseAndRepositoryTest {

    private lateinit var db: WhatAroundMeDatabase
    private lateinit var tripRepository: TripRepository
    private lateinit var bookingRepository: BookingRepository
    private lateinit var osmProvider: OsmDiscoveryProvider

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WhatAroundMeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tripRepository = TripRepository(db.tripDao())
        bookingRepository = BookingRepository(db.bookingDao())
        osmProvider = OsmDiscoveryProvider()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `room persists trip graph days itinerary items expenses notes and duplicates without loss`() = runTest {
        val trip = tripRepository.createTrip(
            name = "Red Sea Escape",
            destinationNames = listOf("Hurghada", "El Gouna"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-22",
            adults = 2,
            children = 1,
            totalBudget = 20_000.0,
            currency = "EGP",
            preferences = "Beach & snorkeling",
            notes = "Bring reef-safe sunscreen"
        )
        val days = tripRepository.getDaysSync(trip.id)
        assertEquals(3, days.size)
        assertEquals("2026-12-20", days[0].dateIso)
        assertEquals("2026-12-22", days[2].dateIso)

        val item1 = tripRepository.addItineraryItem(
            tripId = trip.id,
            dayId = days[0].id,
            title = "Hurghada Marina Walk",
            type = ItineraryItemType.ATTRACTION,
            startTimeMinutes = 10 * 60,
            coordinates = GeoPoint(27.2244, 33.8415)
        )
        val item2 = tripRepository.addItineraryItem(
            tripId = trip.id,
            dayId = days[0].id,
            title = "Seafood Dinner",
            type = ItineraryItemType.RESTAURANT,
            startTimeMinutes = 19 * 60
        )

        // Reorder within Day 1
        tripRepository.moveItemWithinDay(days[0].id, item2.id, moveUp = true)
        val reordered = tripRepository.getItemsSync(trip.id)
        assertEquals(item2.id, reordered.first().id)

        // Move item1 to Day 2
        tripRepository.moveItemToAnotherDay(item1, days[1].id)
        val updatedItem1 = tripRepository.getItemsSync(trip.id).first { it.id == item1.id }
        assertEquals(days[1].id, updatedItem1.dayId)

        // Expenses & Notes
        tripRepository.addExpense(trip.id, "Marina Boat Deposit", ExpenseCategory.ACTIVITIES, ExpenseKind.CONFIRMED, 3500.0, "EGP")
        tripRepository.addNote(trip.id, "Pickup", "Lobby at 08:30")
        assertEquals(1, tripRepository.observeExpenses(trip.id).first().size)
        assertEquals(1, tripRepository.observeNotes(trip.id).first().size)

        // Duplicate trip preserves metadata, destinations, days, items, notes, and expenses under fresh IDs
        // while leaving original untouched and NEVER duplicating bookings
        bookingRepository.recordExternalBooking(
            tripId = trip.id,
            title = "Sunrise Crystal Bay",
            itemType = ItineraryItemType.ACCOMMODATION,
            providerName = "Booking.com",
            confirmationReference = "BK-778899",
            amount = 9000.0,
            currency = "EGP",
            checkInOrStartIso = "2026-12-20",
            checkOutOrEndIso = "2026-12-22",
            externalUrl = "https://www.booking.com",
            idempotencyKey = "dup-test-booking-1"
        )
        assertEquals(1, bookingRepository.observeTripBookings(trip.id).first().size)

        val copy = tripRepository.duplicateTrip(trip.id)
        assertNotNull(copy)
        val copiedTrip = copy!!
        assertTrue(copiedTrip.id != trip.id)
        assertEquals("Red Sea Escape (Copy)", copiedTrip.name)
        assertEquals(trip.notes, copiedTrip.notes)
        assertEquals(trip.preferences, copiedTrip.preferences)

        val origDests = tripRepository.getDestinationsSync(trip.id)
        val copyDests = tripRepository.getDestinationsSync(copiedTrip.id)
        assertEquals(2, copyDests.size)
        assertEquals(listOf("Hurghada", "El Gouna"), copyDests.map { it.name })
        assertEquals(listOf(0, 1), copyDests.map { it.sortOrder })
        assertTrue(copyDests.none { cd -> origDests.any { it.id == cd.id } })

        val copyDays = tripRepository.getDaysSync(copiedTrip.id)
        assertEquals(3, copyDays.size)
        assertEquals(days.map { it.dayNumber }, copyDays.map { it.dayNumber })
        assertEquals(days.map { it.dateIso }, copyDays.map { it.dateIso })
        assertTrue(copyDays.none { cd -> days.any { it.id == cd.id } })

        val origItems = tripRepository.getItemsSync(trip.id)
        val copyItems = tripRepository.getItemsSync(copiedTrip.id)
        assertEquals(2, copyItems.size)
        assertTrue(copyItems.all { it.tripId == copiedTrip.id && copyDays.any { d -> d.id == it.dayId } })
        assertTrue(copyItems.none { ci -> origItems.any { it.id == ci.id || it.dayId == ci.dayId } })

        val copyNotes = tripRepository.getNotesSync(copiedTrip.id)
        assertEquals(1, copyNotes.size)
        assertEquals("Pickup", copyNotes.first().title)
        assertEquals("Lobby at 08:30", copyNotes.first().content)

        val copyExpenses = tripRepository.getExpensesSync(copiedTrip.id)
        assertEquals(1, copyExpenses.size)
        assertEquals("Marina Boat Deposit", copyExpenses.first().title)
        assertNull(copyExpenses.first().linkedBookingId)

        // Confirmed/external bookings MUST NOT be duplicated onto the copied trip
        assertEquals(0, bookingRepository.observeTripBookings(copiedTrip.id).first().size)
        assertEquals(1, bookingRepository.observeTripBookings(trip.id).first().size)
        // Original trip remains untouched
        assertEquals(2, tripRepository.getDestinationsSync(trip.id).size)
        assertEquals(3, tripRepository.getDaysSync(trip.id).size)
        assertEquals(2, tripRepository.getItemsSync(trip.id).size)
    }

    @Test
    fun `duplicateTripGraph rolls back entire copy atomically when child insert fails`() = runTest {
        val failedCopyId = "atomic-rollback-trip-id"
        var threw = false
        try {
            db.tripDao().duplicateTripGraph(
                trip = TripEntity(
                    id = failedCopyId,
                    name = "Rollback Trip",
                    startDateIso = "2026-12-20",
                    endDateIso = "2026-12-21",
                    adults = 2,
                    children = 0,
                    totalBudget = 5000.0,
                    currency = "EGP",
                    preferences = "",
                    notes = "",
                    coverImageUri = null,
                    isArchived = false,
                    createdAtEpochMs = 1L,
                    updatedAtEpochMs = 1L
                ),
                destinations = listOf(
                    TripDestinationEntity("dest-rb-1", failedCopyId, "Cairo", null, null, 0)
                ),
                days = listOf(
                    TripDayEntity("day-rb-1", failedCopyId, 1, "2026-12-20", "Day 1")
                ),
                items = listOf(
                    // Violates FOREIGN KEY(dayId) REFERENCES trip_days(id) inside the @Transaction
                    ItineraryItemEntity(
                        id = "item-rb-1",
                        tripId = failedCopyId,
                        dayId = "non-existent-day-id",
                        title = "Invalid FK Item",
                        type = "ACTIVITY",
                        startTimeMinutes = null,
                        endTimeMinutes = null,
                        latitude = null,
                        longitude = null,
                        address = null,
                        meetingPoint = null,
                        openingHours = null,
                        notes = "",
                        estimatedCost = null,
                        currency = "EGP",
                        providerId = null,
                        externalPlaceId = null,
                        sortOrder = 0,
                        origin = "USER_REPORTED"
                    )
                ),
                notes = listOf(TravelNoteEntity("note-rb-1", failedCopyId, "T", "C", 1L)),
                expenses = listOf(TripExpenseEntity("exp-rb-1", failedCopyId, "E", "OTHER", "ESTIMATED", 100.0, "EGP", null, "", 1L))
            )
        } catch (_: SQLiteConstraintException) {
            threw = true
        }
        assertTrue("Expected SQLiteConstraintException on FK failure", threw)
        // Verify full rollback: neither parent trip nor destinations/days/notes/expenses persisted
        assertNull(tripRepository.getTripByIdSync(failedCopyId))
        assertEquals(0, tripRepository.getDestinationsSync(failedCopyId).size)
        assertEquals(0, tripRepository.getDaysSync(failedCopyId).size)
        assertEquals(0, tripRepository.getNotesSync(failedCopyId).size)
        assertEquals(0, tripRepository.getExpensesSync(failedCopyId).size)
    }

    @Test
    fun `duplicateTrip fails and rolls back atomically when itinerary item references unmapped dayId`() = runTest {
        val tripA = tripRepository.createTrip(
            name = "Primary Luxor",
            destinationNames = listOf("Luxor"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-21",
            adults = 2,
            children = 0,
            totalBudget = 10_000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )
        val tripB = tripRepository.createTrip(
            name = "Other Aswan",
            destinationNames = listOf("Aswan"),
            startDateIso = "2026-12-22",
            endDateIso = "2026-12-22",
            adults = 2,
            children = 0,
            totalBudget = 5_000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )
        val dayB = tripRepository.getDaysSync(tripB.id).first()
        tripRepository.addNote(tripA.id, "Keep", "Safe note")
        tripRepository.addExpense(tripA.id, "Guide", ExpenseCategory.ACTIVITIES, ExpenseKind.ESTIMATED, 500.0, "EGP")

        // Insert an itinerary item in tripA whose dayId points to tripB's day (satisfies SQLite FK, unmappable in tripA's dayIdMap)
        db.tripDao().insertItineraryItem(
            ItineraryItemEntity(
                id = "cross-trip-corrupt-item",
                tripId = tripA.id,
                dayId = dayB.id,
                title = "Cross-Trip Day Item",
                type = "ATTRACTION",
                startTimeMinutes = null,
                endTimeMinutes = null,
                latitude = null,
                longitude = null,
                address = null,
                meetingPoint = null,
                openingHours = null,
                notes = "",
                estimatedCost = null,
                currency = "EGP",
                providerId = null,
                externalPlaceId = null,
                sortOrder = 0,
                origin = "USER_REPORTED"
            )
        )

        val tripsBefore = tripRepository.allTrips.first().size
        var failure: Throwable? = null
        try {
            tripRepository.duplicateTrip(tripA.id)
        } catch (t: Throwable) {
            failure = t
        }

        assertNotNull("Unmapped itinerary dayId must fail rather than silently dropping items", failure)
        assertTrue(failure is IllegalStateException)
        // Atomic rollback: no extra trip or partial child records created
        val tripsAfter = tripRepository.allTrips.first()
        assertEquals(tripsBefore, tripsAfter.size)
        assertTrue(tripsAfter.none { it.name.contains("(Copy)") })
        // Original trips intact
        assertEquals(1, tripRepository.getItemsSync(tripA.id).size)
        assertEquals(1, tripRepository.getNotesSync(tripA.id).size)
        assertEquals(1, tripRepository.getExpensesSync(tripA.id).size)
    }

    @Test
    fun `booking repository handles concurrent duplicate idempotencyKey and blocks user-reported verification`() = runBlocking {
        val trip = tripRepository.createTrip("Aswan Cruise", listOf("Aswan"), "2026-12-28", "2026-12-30", 2, 0, 15000.0, "EGP", "", "")
        val sharedKey = "concurrent-race-key-99"

        val results = (1..6).map {
            async(Dispatchers.Default) {
                bookingRepository.recordExternalBooking(
                    tripId = trip.id,
                    title = "Old Cataract Hotel",
                    itemType = ItineraryItemType.ACCOMMODATION,
                    providerName = "Booking.com",
                    confirmationReference = "USER-REF-42",
                    amount = 8500.0,
                    currency = "EGP",
                    checkInOrStartIso = "2026-12-28",
                    checkOutOrEndIso = "2026-12-30",
                    externalUrl = "https://www.booking.com",
                    idempotencyKey = sharedKey
                )
            }
        }.awaitAll()

        assertTrue(results.all { it.isSuccess })
        val distinctIds = results.map { it.getOrThrow().id }.toSet()
        assertEquals(1, distinctIds.size)
        val saved = results.first().getOrThrow()
        assertEquals(BookingKind.EXTERNAL_USER_REPORTED, saved.kind)
        assertTrue(!saved.isProviderVerified)
        assertTrue(saved.provenanceLabel(false).contains("User-reported"))
        assertEquals(1, bookingRepository.observeTripBookings(trip.id).first().size)

        // External user-reported records cannot be promoted to provider-verified
        val verifyAttempt = bookingRepository.markProviderVerified(saved.id, "FAKE-PROVIDER-ID")
        assertTrue(verifyAttempt.isFailure)

        // Blank title rejected
        assertTrue(
            bookingRepository.recordExternalBooking(
                tripId = trip.id,
                title = "   ",
                itemType = ItineraryItemType.ACCOMMODATION,
                providerName = "Booking.com",
                confirmationReference = "R1",
                amount = 100.0,
                currency = "EGP",
                checkInOrStartIso = null,
                checkOutOrEndIso = null,
                externalUrl = null
            ).isFailure
        )
    }

    @Test
    fun `booking repository rejects NaN infinities and negatives while preserving zero and positive amounts`() = runTest {
        val trip = tripRepository.createTrip("Sinai Booking Check", listOf("Dahab"), "2026-12-28", "2026-12-30", 2, 0, 10_000.0, "EGP", "", "")

        val invalidAmounts = listOf(
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            -0.01,
            -500.0
        )
        invalidAmounts.forEach { badAmount ->
            val res = bookingRepository.recordExternalBooking(
                tripId = trip.id,
                title = "Invalid Amount Stay",
                itemType = ItineraryItemType.ACCOMMODATION,
                providerName = "Booking.com",
                confirmationReference = "REF",
                amount = badAmount,
                currency = "EGP",
                checkInOrStartIso = null,
                checkOutOrEndIso = null,
                externalUrl = null
            )
            assertTrue("Expected failure for amount=$badAmount", res.isFailure)
            assertTrue(res.exceptionOrNull() is IllegalArgumentException)
        }

        val zeroRes = bookingRepository.recordExternalBooking(
            tripId = trip.id,
            title = "Free Walk Deposit",
            itemType = ItineraryItemType.ACTIVITY,
            providerName = "Local Operator",
            confirmationReference = "FREE-0",
            amount = 0.0,
            currency = "EGP",
            checkInOrStartIso = null,
            checkOutOrEndIso = null,
            externalUrl = null,
            idempotencyKey = "amount-zero-key"
        )
        assertTrue(zeroRes.isSuccess)
        assertEquals(0.0, zeroRes.getOrThrow().amount!!, 0.0)

        val positiveRes = bookingRepository.recordExternalBooking(
            tripId = trip.id,
            title = "Dahab Dive Pass",
            itemType = ItineraryItemType.EXCURSION,
            providerName = "GetYourGuide",
            confirmationReference = "POS-4250",
            amount = 4250.50,
            currency = "EGP",
            checkInOrStartIso = null,
            checkOutOrEndIso = null,
            externalUrl = null,
            idempotencyKey = "amount-positive-key"
        )
        assertTrue(positiveRes.isSuccess)
        assertEquals(4250.50, positiveRes.getOrThrow().amount!!, 0.001)
        assertEquals(2, bookingRepository.observeTripBookings(trip.id).first().size)
    }

    @Test
    fun `booking repository enforces idempotency and valid status updates`() = runTest {
        val trip = tripRepository.createTrip("Luxor Trip", listOf("Luxor"), "2026-12-25", "2026-12-27", 2, 0, 12000.0, "EGP", "", "")
        val retryKey = "fixed-idempotency-key-123"

        val firstSave = bookingRepository.recordExternalBooking(
            tripId = trip.id,
            title = "Winter Palace Hotel",
            itemType = ItineraryItemType.ACCOMMODATION,
            providerName = "Booking.com",
            confirmationReference = "",
            amount = 7500.0,
            currency = "EGP",
            checkInOrStartIso = "2026-12-25",
            checkOutOrEndIso = "2026-12-27",
            externalUrl = "https://www.booking.com",
            idempotencyKey = retryKey
        )
        assertTrue(firstSave.isSuccess)
        val created = firstSave.getOrThrow()
        assertEquals(BookingStatus.DRAFT, created.status)

        // Retry with same idempotencyKey returns same record without duplicating
        val secondSave = bookingRepository.recordExternalBooking(
            tripId = trip.id,
            title = "Winter Palace Hotel",
            itemType = ItineraryItemType.ACCOMMODATION,
            providerName = "Booking.com",
            confirmationReference = "",
            amount = 7500.0,
            currency = "EGP",
            checkInOrStartIso = "2026-12-25",
            checkOutOrEndIso = "2026-12-27",
            externalUrl = "https://www.booking.com",
            idempotencyKey = retryKey
        )
        assertEquals(created.id, secondSave.getOrThrow().id)
        assertEquals(1, bookingRepository.observeTripBookings(trip.id).first().size)

        // Valid transition DRAFT -> CONFIRMED -> COMPLETED; invalid COMPLETED -> CANCELLED
        val confirmed = bookingRepository.transitionStatus(created.id, BookingStatus.CONFIRMED)
        assertEquals(BookingStatus.CONFIRMED, confirmed.getOrThrow().status)
        val completed = bookingRepository.transitionStatus(created.id, BookingStatus.COMPLETED)
        assertEquals(BookingStatus.COMPLETED, completed.getOrThrow().status)
        val invalid = bookingRepository.transitionStatus(created.id, BookingStatus.CANCELLED)
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `favorites search history and cached place fallback persist in Room`() = runTest {
        val fakeProvider = object : PlaceSearchProvider {
            override val providerId = "fake_osm"
            override val displayName = "Fake OSM"
            var failNext = false
            override suspend fun searchByText(query: String, center: GeoPoint?, boundingBox: GeoBoundingBox?, limit: Int): Result<List<Place>> {
                if (failNext) return Result.failure(IllegalStateException("Offline"))
                return Result.success(
                    listOf(
                        Place(
                            id = "p_cairo_museum",
                            name = "Egyptian Museum",
                            localizedNameAr = "المتحف المصري",
                            category = PlaceCategory.MUSEUM,
                            coordinates = GeoPoint(30.0478, 31.2336),
                            address = "Tahrir Square, Cairo",
                            origin = DataOrigin.OPEN_GEO_DATA,
                            providerRef = PlaceProviderReference("osm_discovery", "node:123", null, "© OpenStreetMap contributors", "ODbL 1.0")
                        )
                    )
                )
            }
            override suspend fun searchNearbyCategory(category: PlaceCategory, center: GeoPoint, radiusMeters: Int, limit: Int) =
                Result.success(emptyList<Place>())
            override suspend fun searchInBounds(query: String?, category: PlaceCategory?, bounds: GeoBoundingBox, limit: Int) =
                Result.success(emptyList<Place>())
        }

        val repo = PlaceRepository(fakeProvider, db.discoveryLocalDao())
        val res = repo.searchText("Egyptian Museum", EgyptianDestinations.findById("cairo")!!.center, null)
        assertTrue(res.isSuccess)
        assertEquals(1, repo.searchHistory.first().size)

        // Offline fallback reads cached Room row
        fakeProvider.failNext = true
        val offlineRes = repo.searchText("Museum", null, null, recordHistory = false)
        assertTrue(offlineRes.isFailure)
        val cached = repo.getCachedPlacesFallback()
        assertEquals(1, cached.size)
        assertEquals("Egyptian Museum", cached.first().name)

        // Toggle favorite ON then OFF
        val p = res.getOrThrow().first()
        repo.toggleFavorite(p.id, "PLACE", p.name, p.address, p.coordinates, p.providerRef.providerId, currentlyFavorite = false)
        assertTrue(repo.observeIsFavorite(p.id, "PLACE").first())
        repo.toggleFavorite(p.id, "PLACE", p.name, p.address, p.coordinates, p.providerRef.providerId, currentlyFavorite = true)
        assertEquals(0, repo.favorites.first().size)
    }

    @Test
    fun `osm parsers extract bilingual places without inventing ratings`() {
        val photonJson = """
            {
              "features": [
                {
                  "geometry": {"coordinates": [33.8415, 27.2244]},
                  "properties": {
                    "osm_id": 9911,
                    "osm_type": "N",
                    "name": "Hurghada Marina",
                    "osm_key": "leisure",
                    "osm_value": "marina",
                    "city": "Hurghada",
                    "countrycode": "EG"
                  }
                }
              ]
            }
        """.trimIndent()
        val photonPlaces = osmProvider.parsePhotonGeoJson(photonJson)
        assertEquals(1, photonPlaces.size)
        assertEquals(PlaceCategory.MARINA, photonPlaces[0].category)
        assertNull(photonPlaces[0].rating) // Never invented!
        assertEquals(OsmDiscoveryProvider.OSM_ATTRIBUTION, photonPlaces[0].providerRef.attribution)

        val overpassJson = """
            {
              "elements": [
                {
                  "type": "way",
                  "id": 5544,
                  "center": {"lat": 29.9792, "lon": 31.1342},
                  "tags": {
                    "name": "Great Pyramid of Giza",
                    "name:ar": "الهرم الأكبر",
                    "historic": "monument",
                    "opening_hours": "08:00-17:00",
                    "phone": "01012345678"
                  }
                }
              ]
            }
        """.trimIndent()
        val overpassPlaces = osmProvider.parseOverpassJson(overpassJson, PlaceCategory.GENERAL)
        assertEquals(1, overpassPlaces.size)
        assertEquals(PlaceCategory.HISTORICAL, overpassPlaces[0].category)
        assertEquals("الهرم الأكبر", overpassPlaces[0].localizedNameAr)
        assertEquals("08:00-17:00", overpassPlaces[0].openingHours)
        assertNull(overpassPlaces[0].rating)
    }

    @Test
    fun `honest accommodation partner url and security validators enforce HTTPS`() {
        val provider = HonestAccommodationProvider(osmProvider)
        val url = provider.buildAuthorizedPartnerSearchUrl(
            AccommodationSearchFilter(
                destinationQuery = "Hurghada",
                checkInDateIso = "2026-12-20",
                checkOutDateIso = "2026-12-25",
                adults = 2,
                children = 1,
                rooms = 1
            ),
            propertyName = "Sunrise Resort"
        )
        assertTrue(url.startsWith("https://www.booking.com/searchresults.html"))
        assertTrue(url.contains("checkin=2026-12-20"))
        assertTrue(url.contains("group_adults=2"))
        assertTrue(url.contains("group_children=1"))

        assertEquals("https://example.com/tour", SecurityValidators.validateHttpsUrl("http://example.com/tour").toString())
        assertNull(SecurityValidators.validateHttpsUrl("   "))
    }

    @Test
    fun `ai assistant confirmed action persists trip and grounded itinerary items`() = runTest {
        val fakeProvider = object : PlaceSearchProvider {
            override val providerId = "fake"
            override val displayName = "Fake"
            override suspend fun searchByText(query: String, center: GeoPoint?, boundingBox: GeoBoundingBox?, limit: Int) = Result.success(emptyList<Place>())
            override suspend fun searchNearbyCategory(category: PlaceCategory, center: GeoPoint, radiusMeters: Int, limit: Int) = Result.success(emptyList<Place>())
            override suspend fun searchInBounds(query: String?, category: PlaceCategory?, bounds: GeoBoundingBox, limit: Int) = Result.success(emptyList<Place>())
        }
        val placeRepo = PlaceRepository(fakeProvider, db.discoveryLocalDao())
        val stayRepo = StayRepository(HonestAccommodationProvider(osmProvider))
        val expRepo = ExperienceRepository(com.example.data.provider.HonestExperienceProvider(osmProvider))
        val aiRepo = AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepository)

        val proposal = PendingAssistantAction.CreateTripProposal(
            summaryTitle = "Create Trip: Hurghada 5-Day Trip",
            summaryDetail = "5 days",
            tripName = "Hurghada 5-Day Trip",
            destinations = listOf("Hurghada"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-24",
            budget = 20_000.0,
            currency = "EGP",
            adults = 2,
            plannedItems = listOf(
                ProposedItineraryEntry(1, "Giftun Island Trip", ItineraryItemType.EXCURSION, 9 * 60, 27.22, 33.84, "OSM verified base", null)
            )
        )

        val result = aiRepo.executeConfirmedAction(proposal)
        assertTrue(result.isSuccess)
        val savedTrips = tripRepository.allTrips.first()
        assertEquals(1, savedTrips.size)
        assertEquals("Hurghada 5-Day Trip", savedTrips.first().name)
        val savedItems = tripRepository.getItemsSync(savedTrips.first().id)
        assertEquals(1, savedItems.size)
        assertEquals(DataOrigin.AI_SUGGESTION, savedItems.first().origin)
    }

    @Test
    fun `companions persist, delete, and duplicate atomically alongside trips`() = runTest {
        val trip = tripRepository.createTrip(
            name = "Alexandria Family Weekend",
            destinationNames = listOf("Alexandria"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-22",
            adults = 2,
            children = 1,
            totalBudget = 12_000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )

        val c1 = tripRepository.addCompanion(trip.id, "Sara", isChild = false)
        val c2 = tripRepository.addCompanion(trip.id, "Youssef", isChild = true)
        assertEquals(2, tripRepository.getCompanionsSync(trip.id).size)
        assertEquals(2, tripRepository.observeCompanions(trip.id).first().size)

        val copy = tripRepository.duplicateTrip(trip.id)!!
        val copiedCompanions = tripRepository.getCompanionsSync(copy.id)
        assertEquals(2, copiedCompanions.size)
        assertEquals(setOf("Sara", "Youssef"), copiedCompanions.map { it.name }.toSet())
        assertTrue(copiedCompanions.none { it.id == c1.id || it.id == c2.id })

        tripRepository.deleteCompanion(c2.id)
        assertEquals(1, tripRepository.getCompanionsSync(trip.id).size)
        // Duplicated trip companion list remains untouched
        assertEquals(2, tripRepository.getCompanionsSync(copy.id).size)
    }

    @Test
    fun `updateTripDetails updates metadata and shrinks date range without losing itinerary items`() = runTest {
        val trip = tripRepository.createTrip(
            name = "Initial Luxor Trip",
            destinationNames = listOf("Luxor"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-23", // 4 days
            adults = 2,
            children = 0,
            totalBudget = 15_000.0,
            currency = "EGP",
            preferences = "Temples",
            notes = "First draft"
        )
        val origDays = tripRepository.getDaysSync(trip.id)
        assertEquals(4, origDays.size)
        val day1Item = tripRepository.addItineraryItem(trip.id, origDays[0].id, "Karnak Temple", ItineraryItemType.ATTRACTION)
        val day4Item = tripRepository.addItineraryItem(trip.id, origDays[3].id, "West Bank Sunrise", ItineraryItemType.EXCURSION)

        // Edit details + shrink from 4 days to 2 days (2026-12-20..2026-12-21)
        val edited = tripRepository.updateTripDetails(
            trip = trip.copy(
                name = "Compact Luxor & Aswan",
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-21",
                totalBudget = 18_500.0
            ),
            destinationNames = listOf("Luxor", "Aswan")
        )
        assertEquals("Compact Luxor & Aswan", edited.name)
        assertEquals(listOf("Luxor", "Aswan"), tripRepository.getDestinationsSync(trip.id).map { it.name })

        val updatedDays = tripRepository.getDaysSync(trip.id)
        assertEquals(2, updatedDays.size)
        assertEquals(origDays[0].id, updatedDays[0].id)

        val survivingItems = tripRepository.getItemsSync(trip.id)
        assertEquals(2, survivingItems.size)
        assertEquals(updatedDays[0].id, survivingItems.first { it.id == day1Item.id }.dayId)
        assertEquals(updatedDays[1].id, survivingItems.first { it.id == day4Item.id }.dayId)
    }

    @Test
    fun `trip repository rejects invalid names dates budgets expenses items notes and companions`() = runTest {
        val validTrip = tripRepository.createTrip(
            name = "Valid Base Trip",
            destinationNames = listOf("Cairo"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-21",
            adults = 1,
            children = 0,
            totalBudget = 5000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )
        val day = tripRepository.getDaysSync(validTrip.id).first()

        suspend fun assertThrowsIAE(block: suspend () -> Unit) {
            var threw = false
            try {
                block()
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected IllegalArgumentException", threw)
        }

        assertThrowsIAE { tripRepository.createTrip("   ", listOf("Cairo"), "2026-12-20", "2026-12-21", 1, 0, 100.0, "EGP", "", "") }
        assertThrowsIAE { tripRepository.createTrip("Bad Dates", listOf("Cairo"), "2026-12-22", "2026-12-20", 1, 0, 100.0, "EGP", "", "") }
        assertThrowsIAE { tripRepository.createTrip("Bad Budget", listOf("Cairo"), "2026-12-20", "2026-12-21", 1, 0, Double.NaN, "EGP", "", "") }
        assertThrowsIAE { tripRepository.addItineraryItem(validTrip.id, day.id, "   ", ItineraryItemType.ACTIVITY) }
        assertThrowsIAE { tripRepository.addItineraryItem(validTrip.id, day.id, "Bad Hours", ItineraryItemType.ACTIVITY, startTimeMinutes = 15 * 60, endTimeMinutes = 10 * 60) }
        assertThrowsIAE { tripRepository.addItineraryItem(validTrip.id, day.id, "Bad Cost", ItineraryItemType.ACTIVITY, estimatedCost = -10.0) }
        assertThrowsIAE { tripRepository.addExpense(validTrip.id, "Bad Expense", ExpenseCategory.FOOD, ExpenseKind.ACTUAL, Double.POSITIVE_INFINITY, "EGP") }
        assertThrowsIAE { tripRepository.addCompanion(validTrip.id, "   ", false) }
        assertThrowsIAE { tripRepository.addNote(validTrip.id, "   ", "   ") }
    }

    @Test
    fun `travel notes and companions can be updated without changing their identity or trip ownership`() = runTest {
        val trip = tripRepository.createTrip(
            name = "Edit CRUD",
            destinationNames = listOf("Hurghada"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-21",
            adults = 2,
            children = 0,
            totalBudget = 1000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )
        val note = tripRepository.addNote(trip.id, "Before", "Original note")
        val updatedNote = tripRepository.updateNote(note.copy(title = "  After  ", content = "  Updated note  "))
        assertEquals(note.id, updatedNote.id)
        assertEquals(trip.id, updatedNote.tripId)
        assertEquals("After", updatedNote.title)
        assertEquals("Updated note", updatedNote.content)
        assertEquals(updatedNote, tripRepository.getNotesSync(trip.id).single())

        val companion = tripRepository.addCompanion(trip.id, "  Alex  ", false)
        val updatedCompanion = tripRepository.updateCompanion(companion.copy(name = "  Sam  ", isChild = true))
        assertEquals(companion.id, updatedCompanion.id)
        assertEquals(trip.id, updatedCompanion.tripId)
        assertEquals("Sam", updatedCompanion.name)
        assertTrue(updatedCompanion.isChild)
        assertEquals(updatedCompanion, tripRepository.getCompanionsSync(trip.id).single())

        try {
            tripRepository.updateNote(note.copy(title = " ", content = " "))
            throw AssertionError("Blank note update should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected validation.
        }
        try {
            tripRepository.updateCompanion(companion.copy(name = " "))
            throw AssertionError("Blank companion update should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected validation.
        }
    }

    @Test
    fun `edited travel notes and companions survive database close and reopen without changing trip ownership`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "restart-persistence-crud-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val firstDb = Room.databaseBuilder(context, WhatAroundMeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val noteId: String
        val companionId: String
        val tripAId: String
        val tripBId: String

        try {
            val repo1 = TripRepository(firstDb.tripDao())
            val tripA = repo1.createTrip(
                name = "Trip A",
                destinationNames = listOf("Hurghada"),
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-22",
                adults = 2,
                children = 0,
                totalBudget = 12_000.0,
                currency = "EGP",
                preferences = "",
                notes = ""
            )
            val tripB = repo1.createTrip(
                name = "Trip B",
                destinationNames = listOf("Cairo"),
                startDateIso = "2026-12-25",
                endDateIso = "2026-12-26",
                adults = 1,
                children = 0,
                totalBudget = 4_000.0,
                currency = "EGP",
                preferences = "",
                notes = ""
            )
            tripAId = tripA.id
            tripBId = tripB.id

            val note = repo1.addNote(tripAId, "Initial Title", "Initial Details")
            val companion = repo1.addCompanion(tripAId, "Omar", isChild = false)
            noteId = note.id
            companionId = companion.id

            repo1.updateNote(note.copy(title = "Edited Title", content = "Edited Details"))
            repo1.updateCompanion(companion.copy(name = "Omar Jr", isChild = true))
        } finally {
            firstDb.close()
        }

        val reopenedDb = Room.databaseBuilder(context, WhatAroundMeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val repo2 = TripRepository(reopenedDb.tripDao())
            val persistedNotesA = repo2.getNotesSync(tripAId)
            val persistedCompanionsA = repo2.getCompanionsSync(tripAId)
            val persistedNotesB = repo2.getNotesSync(tripBId)
            val persistedCompanionsB = repo2.getCompanionsSync(tripBId)

            assertEquals(1, persistedNotesA.size)
            assertEquals(noteId, persistedNotesA.single().id)
            assertEquals(tripAId, persistedNotesA.single().tripId)
            assertEquals("Edited Title", persistedNotesA.single().title)
            assertEquals("Edited Details", persistedNotesA.single().content)

            assertEquals(1, persistedCompanionsA.size)
            assertEquals(companionId, persistedCompanionsA.single().id)
            assertEquals(tripAId, persistedCompanionsA.single().tripId)
            assertEquals("Omar Jr", persistedCompanionsA.single().name)
            assertTrue(persistedCompanionsA.single().isChild)

            assertTrue(persistedNotesB.isEmpty())
            assertTrue(persistedCompanionsB.isEmpty())
        } finally {
            reopenedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun aiItineraryTargetResolutionRejectsBlankAndAmbiguousTitles() = runTest {
        val trip = tripRepository.createTrip(
            name = "Target resolution",
            destinationNames = listOf("Hurghada"),
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-20",
            adults = 2,
            children = 0,
            totalBudget = 1000.0,
            currency = "EGP",
            preferences = "",
            notes = ""
        )
        val day = tripRepository.getDaysSync(trip.id).single()
        val first = tripRepository.addItineraryItem(
            tripId = trip.id, dayId = day.id, title = "Marina Dinner",
            type = ItineraryItemType.RESTAURANT
        )
        tripRepository.addItineraryItem(
            tripId = trip.id, dayId = day.id, title = "Seafood Dinner",
            type = ItineraryItemType.RESTAURANT
        )

        assertNull(resolveUniqueItineraryTarget(tripRepository.getItemsSync(trip.id), ""))
        assertNull(resolveUniqueItineraryTarget(tripRepository.getItemsSync(trip.id), "Dinner"))
        assertEquals(first.id, resolveUniqueItineraryTarget(tripRepository.getItemsSync(trip.id), "Marina")?.id)
    }
}
