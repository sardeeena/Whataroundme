package com.example.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.example.core.database.BookingDao
import com.example.core.database.TripDao
import com.example.core.database.toDomain
import com.example.core.database.toEntity
import com.example.core.model.Booking
import com.example.core.model.BookingKind
import com.example.core.model.BookingProviderReference
import com.example.core.model.BookingStatus
import com.example.core.model.DataOrigin
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.TravelNote
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.model.TripDestination
import com.example.core.model.TripExpense
import com.example.core.common.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class TripRepository(private val tripDao: TripDao) {

    val allTrips: Flow<List<Trip>> = tripDao.observeAllTrips().map { list -> list.map { it.toDomain() } }

    fun observeTrip(tripId: String): Flow<Trip?> = tripDao.observeTripById(tripId).map { it?.toDomain() }
    fun observeDestinations(tripId: String): Flow<List<TripDestination>> =
        tripDao.observeDestinations(tripId).map { list -> list.map { it.toDomain() } }
    fun observeDays(tripId: String): Flow<List<TripDay>> =
        tripDao.observeDays(tripId).map { list -> list.map { it.toDomain() } }
    fun observeItems(tripId: String): Flow<List<ItineraryItem>> =
        tripDao.observeItineraryItems(tripId).map { list -> list.map { it.toDomain() } }
    fun observeExpenses(tripId: String): Flow<List<TripExpense>> =
        tripDao.observeExpenses(tripId).map { list -> list.map { it.toDomain() } }
    fun observeNotes(tripId: String): Flow<List<TravelNote>> =
        tripDao.observeNotes(tripId).map { list -> list.map { it.toDomain() } }

    suspend fun getTripByIdSync(tripId: String): Trip? = tripDao.getTripById(tripId)?.toDomain()
    suspend fun getDestinationsSync(tripId: String): List<TripDestination> = tripDao.getDestinationsSync(tripId).map { it.toDomain() }
    suspend fun getDaysSync(tripId: String): List<TripDay> = tripDao.getDaysSync(tripId).map { it.toDomain() }
    suspend fun getItemsSync(tripId: String): List<ItineraryItem> = tripDao.getItineraryItemsSync(tripId).map { it.toDomain() }
    suspend fun getNotesSync(tripId: String): List<TravelNote> = tripDao.getNotesSync(tripId).map { it.toDomain() }
    suspend fun getExpensesSync(tripId: String): List<TripExpense> = tripDao.getExpensesSync(tripId).map { it.toDomain() }

    suspend fun createTrip(
        name: String,
        destinationNames: List<String>,
        startDateIso: String,
        endDateIso: String,
        adults: Int,
        children: Int,
        totalBudget: Double,
        currency: String,
        preferences: String,
        notes: String
    ): Trip {
        val now = System.currentTimeMillis()
        val tripId = UUID.randomUUID().toString()
        val trip = Trip(
            id = tripId,
            name = name.trim(),
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            adults = adults.coerceAtLeast(1),
            children = children.coerceAtLeast(0),
            totalBudget = totalBudget.coerceAtLeast(0.0),
            currency = currency,
            preferences = preferences.trim(),
            notes = notes.trim(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val destinations = destinationNames
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapIndexed { idx, dest ->
                TripDestination(
                    id = UUID.randomUUID().toString(),
                    tripId = tripId,
                    name = dest,
                    sortOrder = idx
                )
            }
        val days = generateDays(tripId, startDateIso, endDateIso)
        tripDao.createTripGraph(
            trip = trip.toEntity(),
            destinations = destinations.map { it.toEntity() },
            days = days.map { it.toEntity() }
        )
        return trip
    }

    suspend fun updateTrip(trip: Trip) {
        tripDao.updateTrip(trip.copy(updatedAtEpochMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun archiveTrip(trip: Trip, archived: Boolean) {
        updateTrip(trip.copy(isArchived = archived))
    }

    suspend fun deleteTrip(tripId: String) {
        tripDao.deleteTripById(tripId)
    }

    /**
     * Atomically duplicates a trip and its editable planning graph (metadata, destinations,
     * days, itinerary items, travel notes, and expenses) with fresh IDs and remapped foreign keys.
     * Bookings are intentionally NOT duplicated so external or confirmed reservations are never doubled.
     */
    suspend fun duplicateTrip(sourceTripId: String): Trip? {
        val original = tripDao.getTripById(sourceTripId)?.toDomain() ?: return null
        val origDestinations = tripDao.getDestinationsSync(sourceTripId).map { it.toDomain() }
        val origDays = tripDao.getDaysSync(sourceTripId).map { it.toDomain() }
        val origItems = tripDao.getItineraryItemsSync(sourceTripId).map { it.toDomain() }
        val origNotes = tripDao.getNotesSync(sourceTripId).map { it.toDomain() }
        val origExpenses = tripDao.getExpensesSync(sourceTripId).map { it.toDomain() }

        val now = System.currentTimeMillis()
        val newTripId = UUID.randomUUID().toString()
        val copyTrip = original.copy(
            id = newTripId,
            name = "${original.name} (Copy)",
            isArchived = false,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )

        val newDestinations = origDestinations.mapIndexed { index, dest ->
            dest.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                sortOrder = dest.sortOrder.takeIf { it >= 0 } ?: index
            )
        }

        val dayIdMap = mutableMapOf<String, String>()
        val newDays = origDays.map { d ->
            val newDayId = UUID.randomUUID().toString()
            dayIdMap[d.id] = newDayId
            d.copy(id = newDayId, tripId = newTripId)
        }

        val copiedItems = origItems.mapNotNull { item ->
            val mappedDayId = dayIdMap[item.dayId] ?: return@mapNotNull null
            item.copy(id = UUID.randomUUID().toString(), tripId = newTripId, dayId = mappedDayId)
        }

        val copiedNotes = origNotes.map { note ->
            note.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                updatedAtEpochMs = now
            )
        }

        val copiedExpenses = origExpenses.map { expense ->
            expense.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                linkedBookingId = null, // Never link copied budget items to the original trip's bookings
                createdAtEpochMs = now
            )
        }

        tripDao.duplicateTripGraph(
            trip = copyTrip.toEntity(),
            destinations = newDestinations.map { it.toEntity() },
            days = newDays.map { it.toEntity() },
            items = copiedItems.map { it.toEntity() },
            notes = copiedNotes.map { it.toEntity() },
            expenses = copiedExpenses.map { it.toEntity() }
        )
        return copyTrip
    }

    suspend fun addItineraryItem(
        tripId: String,
        dayId: String,
        title: String,
        type: ItineraryItemType,
        startTimeMinutes: Int? = null,
        endTimeMinutes: Int? = null,
        coordinates: GeoPoint? = null,
        address: String? = null,
        meetingPoint: String? = null,
        openingHours: String? = null,
        notes: String = "",
        estimatedCost: Double? = null,
        currency: String = "EGP",
        providerId: String? = null,
        externalPlaceId: String? = null,
        origin: DataOrigin = DataOrigin.USER_REPORTED
    ): ItineraryItem {
        val existing = tripDao.getDayItemsSync(dayId)
        val item = ItineraryItem(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            dayId = dayId,
            title = title.trim(),
            type = type,
            startTimeMinutes = startTimeMinutes,
            endTimeMinutes = endTimeMinutes,
            latitude = coordinates?.latitude,
            longitude = coordinates?.longitude,
            address = address,
            meetingPoint = meetingPoint,
            openingHours = openingHours,
            notes = notes,
            estimatedCost = estimatedCost,
            currency = currency,
            providerId = providerId,
            externalPlaceId = externalPlaceId,
            sortOrder = existing.size,
            origin = origin
        )
        tripDao.insertItineraryItem(item.toEntity())
        return item
    }

    suspend fun updateItineraryItem(item: ItineraryItem) {
        tripDao.updateItineraryItem(item.toEntity())
    }

    suspend fun removeItineraryItem(itemId: String) {
        tripDao.deleteItineraryItem(itemId)
    }

    suspend fun moveItemWithinDay(dayId: String, itemId: String, moveUp: Boolean) {
        val items = tripDao.getDayItemsSync(dayId).map { it.toDomain() }.toMutableList()
        val index = items.indexOfFirst { it.id == itemId }
        if (index == -1) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in items.indices) return
        val item = items.removeAt(index)
        items.add(targetIndex, item)
        val reordered = items.mapIndexed { i, it -> it.copy(sortOrder = i).toEntity() }
        tripDao.replaceDayItemOrdering(reordered)
    }

    suspend fun moveItemToAnotherDay(item: ItineraryItem, newDayId: String) {
        val targetItems = tripDao.getDayItemsSync(newDayId)
        tripDao.updateItineraryItem(
            item.copy(dayId = newDayId, sortOrder = targetItems.size).toEntity()
        )
    }

    suspend fun addExpense(
        tripId: String,
        title: String,
        category: ExpenseCategory,
        kind: ExpenseKind,
        amount: Double,
        currency: String,
        notes: String = ""
    ) {
        tripDao.insertExpense(
            TripExpense(
                id = UUID.randomUUID().toString(),
                tripId = tripId,
                title = title.trim(),
                category = category,
                kind = kind,
                amount = amount.coerceAtLeast(0.0),
                currency = currency,
                notes = notes.trim(),
                createdAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteExpense(expenseId: String) = tripDao.deleteExpense(expenseId)

    suspend fun addNote(tripId: String, title: String, content: String) {
        tripDao.insertNote(
            TravelNote(
                id = UUID.randomUUID().toString(),
                tripId = tripId,
                title = title.trim(),
                content = content.trim(),
                updatedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteNote(noteId: String) = tripDao.deleteNote(noteId)

    fun buildShareSummary(
        trip: Trip,
        days: List<TripDay>,
        items: List<ItineraryItem>
    ): String = buildString {
        appendLine("${trip.name} (${trip.startDateIso} → ${trip.endDateIso})")
        appendLine("Travelers: ${trip.adults} adults, ${trip.children} children · Budget: ${trip.totalBudget} ${trip.currency}")
        appendLine()
        val grouped = items.groupBy { it.dayId }
        days.sortedBy { it.dayNumber }.forEach { day ->
            appendLine("Day ${day.dayNumber} (${day.dateIso})")
            val dayItems = grouped[day.id].orEmpty()
            if (dayItems.isEmpty()) {
                appendLine("  • No items scheduled")
            } else {
                dayItems.forEach { item ->
                    val time = item.startTimeMinutes?.let { ItineraryConflictDetector.formatMinutes(it) + " " } ?: ""
                    appendLine("  • $time${item.title} [${item.type.labelEn}]")
                }
            }
        }
    }

    private fun generateDays(tripId: String, startIso: String, endIso: String): List<TripDay> {
        val start = if (DateUtils.parseEpochDay(startIso) != null) startIso else DateUtils.todayIso()
        val end = if (DateUtils.parseEpochDay(endIso) != null && !DateUtils.isBefore(endIso, start)) endIso else start
        val dayCount = DateUtils.daysBetweenInclusive(start, end)
        return (0 until dayCount).map { offset ->
            val dateIso = DateUtils.addDays(start, offset)
            TripDay(
                id = UUID.randomUUID().toString(),
                tripId = tripId,
                dayNumber = offset + 1,
                dateIso = dateIso,
                title = "Day ${offset + 1}"
            )
        }
    }
}

class BookingRepository(private val bookingDao: BookingDao) {
    val allBookings: Flow<List<Booking>> = bookingDao.observeAllBookings().map { list -> list.map { it.toDomain() } }

    fun observeTripBookings(tripId: String): Flow<List<Booking>> =
        bookingDao.observeBookingsForTrip(tripId).map { list -> list.map { it.toDomain() } }

    /**
     * Records a user-reported external booking with atomic idempotency protection so repeated
     * or concurrent submissions with the same idempotencyKey never duplicate rows.
     */
    suspend fun recordExternalBooking(
        tripId: String?,
        title: String,
        itemType: ItineraryItemType,
        providerName: String,
        confirmationReference: String?,
        amount: Double?,
        currency: String,
        checkInOrStartIso: String?,
        checkOutOrEndIso: String?,
        externalUrl: String?,
        notes: String = "",
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<Booking> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Booking title must not be blank"))
        }
        if (amount != null && (amount.isNaN() || amount < 0.0)) {
            return Result.failure(IllegalArgumentException("Booking amount cannot be negative"))
        }
        val normalizedKey = idempotencyKey.trim().ifBlank { UUID.randomUUID().toString() }
        val existing = bookingDao.findByIdempotencyKey(normalizedKey)
        if (existing != null) {
            return Result.success(existing.toDomain())
        }
        val now = System.currentTimeMillis()
        val trimmedRef = confirmationReference?.trim()?.takeIf { it.isNotBlank() }
        val booking = Booking(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            title = trimmedTitle,
            itemType = itemType,
            kind = BookingKind.EXTERNAL_USER_REPORTED,
            status = if (trimmedRef != null) BookingStatus.CONFIRMED else BookingStatus.DRAFT,
            providerName = providerName.trim().ifBlank { "External Provider" },
            confirmationReference = trimmedRef,
            idempotencyKey = normalizedKey,
            amount = amount,
            currency = currency,
            checkInOrStartIso = checkInOrStartIso,
            checkOutOrEndIso = checkOutOrEndIso,
            notes = notes.trim(),
            providerRef = BookingProviderReference(
                providerId = "external_user_reported",
                providerBookingId = null,
                externalUrl = externalUrl
            ),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        return try {
            bookingDao.insertBooking(booking.toEntity())
            Result.success(booking)
        } catch (e: SQLiteConstraintException) {
            val concurrent = bookingDao.findByIdempotencyKey(normalizedKey)
            if (concurrent != null) {
                Result.success(concurrent.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun transitionStatus(bookingId: String, nextStatus: BookingStatus, reason: String? = null): Result<Booking> {
        val current = bookingDao.getById(bookingId)?.toDomain()
            ?: return Result.failure(IllegalArgumentException("Booking not found"))
        if (!current.status.canTransitionTo(nextStatus)) {
            return Result.failure(IllegalStateException("Invalid transition ${current.status} -> $nextStatus"))
        }
        val updated = current.copy(
            status = nextStatus,
            cancellationDetails = if (nextStatus == BookingStatus.CANCELLED) reason else current.cancellationDetails,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        bookingDao.updateBooking(updated.toEntity())
        return Result.success(updated)
    }

    /**
     * Prevents user-reported external bookings from ever being promoted to provider-verified reservations.
     */
    suspend fun markProviderVerified(bookingId: String, providerBookingId: String): Result<Booking> {
        val current = bookingDao.getById(bookingId)?.toDomain()
            ?: return Result.failure(IllegalArgumentException("Booking not found"))
        if (current.kind == BookingKind.EXTERNAL_USER_REPORTED) {
            return Result.failure(
                IllegalStateException("User-reported external bookings cannot transition to provider-verified status")
            )
        }
        if (providerBookingId.isBlank()) {
            return Result.failure(IllegalArgumentException("Provider booking ID is required"))
        }
        if (!current.status.canTransitionTo(BookingStatus.CONFIRMED) && current.status != BookingStatus.CONFIRMED) {
            return Result.failure(IllegalStateException("Invalid transition ${current.status} -> CONFIRMED"))
        }
        val updated = current.copy(
            status = BookingStatus.CONFIRMED,
            providerRef = current.providerRef.copy(providerBookingId = providerBookingId.trim()),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        bookingDao.updateBooking(updated.toEntity())
        return Result.success(updated)
    }

    suspend fun deleteBooking(bookingId: String) = bookingDao.deleteBooking(bookingId)
}
