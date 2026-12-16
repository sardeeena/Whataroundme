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
import com.example.core.model.TravelCompanion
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
    fun observeCompanions(tripId: String): Flow<List<TravelCompanion>> =
        tripDao.observeCompanions(tripId).map { list -> list.map { it.toDomain() } }

    suspend fun getTripByIdSync(tripId: String): Trip? = tripDao.getTripById(tripId)?.toDomain()
    suspend fun getDestinationsSync(tripId: String): List<TripDestination> = tripDao.getDestinationsSync(tripId).map { it.toDomain() }
    suspend fun getDaysSync(tripId: String): List<TripDay> = tripDao.getDaysSync(tripId).map { it.toDomain() }
    suspend fun getItemsSync(tripId: String): List<ItineraryItem> = tripDao.getItineraryItemsSync(tripId).map { it.toDomain() }
    suspend fun getNotesSync(tripId: String): List<TravelNote> = tripDao.getNotesSync(tripId).map { it.toDomain() }
    suspend fun getExpensesSync(tripId: String): List<TripExpense> = tripDao.getExpensesSync(tripId).map { it.toDomain() }
    suspend fun getCompanionsSync(tripId: String): List<TravelCompanion> = tripDao.getCompanionsSync(tripId).map { it.toDomain() }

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
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Trip name must not be blank" }
        val cleanStart = startDateIso.trim()
        val cleanEnd = endDateIso.trim()
        require(DateUtils.parseEpochDay(cleanStart) != null) { "Invalid start date: $startDateIso" }
        require(DateUtils.parseEpochDay(cleanEnd) != null) { "Invalid end date: $endDateIso" }
        require(!DateUtils.isBefore(cleanEnd, cleanStart)) { "End date cannot precede start date" }
        require(totalBudget.isFinite() && totalBudget >= 0.0) { "Total budget must be a finite non-negative number" }

        val now = System.currentTimeMillis()
        val tripId = UUID.randomUUID().toString()
        val trip = Trip(
            id = tripId,
            name = cleanName,
            startDateIso = cleanStart,
            endDateIso = cleanEnd,
            adults = adults.coerceAtLeast(1),
            children = children.coerceAtLeast(0),
            totalBudget = totalBudget,
            currency = currency.trim().ifBlank { "EGP" },
            preferences = preferences.trim(),
            notes = notes.trim(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val destinations = destinationNames
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .mapIndexed { idx, dest ->
                TripDestination(
                    id = UUID.randomUUID().toString(),
                    tripId = tripId,
                    name = dest,
                    sortOrder = idx
                )
            }
        val days = generateDays(tripId, cleanStart, cleanEnd)
        tripDao.createTripGraph(
            trip = trip.toEntity(),
            destinations = destinations.map { it.toEntity() },
            days = days.map { it.toEntity() }
        )
        return trip
    }

    suspend fun updateTrip(trip: Trip) {
        require(trip.name.trim().isNotBlank()) { "Trip name must not be blank" }
        require(trip.totalBudget.isFinite() && trip.totalBudget >= 0.0) { "Total budget must be a finite non-negative number" }
        tripDao.updateTrip(
            trip.copy(
                name = trip.name.trim(),
                adults = trip.adults.coerceAtLeast(1),
                children = trip.children.coerceAtLeast(0),
                updatedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun updateTripDetails(
        trip: Trip,
        destinationNames: List<String>
    ): Trip {
        val cleanName = trip.name.trim()
        require(cleanName.isNotBlank()) { "Trip name must not be blank" }
        val cleanStart = trip.startDateIso.trim()
        val cleanEnd = trip.endDateIso.trim()
        require(DateUtils.parseEpochDay(cleanStart) != null) { "Invalid start date: ${trip.startDateIso}" }
        require(DateUtils.parseEpochDay(cleanEnd) != null) { "Invalid end date: ${trip.endDateIso}" }
        require(!DateUtils.isBefore(cleanEnd, cleanStart)) { "End date cannot precede start date" }
        require(trip.totalBudget.isFinite() && trip.totalBudget >= 0.0) { "Total budget must be a finite non-negative number" }

        val updated = trip.copy(
            name = cleanName,
            startDateIso = cleanStart,
            endDateIso = cleanEnd,
            adults = trip.adults.coerceAtLeast(1),
            children = trip.children.coerceAtLeast(0),
            currency = trip.currency.trim().ifBlank { "EGP" },
            preferences = trip.preferences.trim(),
            notes = trip.notes.trim(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        val destinations = destinationNames
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .mapIndexed { idx, dest ->
                TripDestination(
                    id = UUID.randomUUID().toString(),
                    tripId = updated.id,
                    name = dest,
                    sortOrder = idx
                )
            }
        val desiredDays = generateDays(updated.id, cleanStart, cleanEnd)
        tripDao.updateTripGraph(
            trip = updated.toEntity(),
            destinations = destinations.map { it.toEntity() },
            desiredDays = desiredDays.map { it.toEntity() }
        )
        return updated
    }

    suspend fun archiveTrip(trip: Trip, archived: Boolean) {
        updateTrip(trip.copy(isArchived = archived))
    }

    suspend fun deleteTrip(tripId: String) {
        tripDao.deleteTripById(tripId)
    }

    /**
     * Atomically duplicates a trip and its editable planning graph (metadata, destinations,
     * days, itinerary items, travel notes, and expenses) with fresh IDs and remapped foreign keys
     * inside a single Room @Transaction. Throws IllegalStateException and rolls back if any
     * expected day foreign key cannot be mapped rather than silently dropping itinerary items.
     * Bookings are intentionally NOT duplicated so external or confirmed reservations are never doubled.
     */
    suspend fun duplicateTrip(sourceTripId: String): Trip? {
        return tripDao.duplicateTripAtomically(
            sourceTripId = sourceTripId,
            newTripId = UUID.randomUUID().toString(),
            nowEpochMs = System.currentTimeMillis(),
            copySuffix = " (Copy)"
        )?.toDomain()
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
        val cleanTitle = title.trim()
        require(cleanTitle.isNotBlank()) { "Activity title must not be blank" }
        if (estimatedCost != null) {
            require(estimatedCost.isFinite() && estimatedCost >= 0.0) { "Estimated cost must be finite and non-negative" }
        }
        if (startTimeMinutes != null) {
            require(startTimeMinutes in 0..1439) { "Start time must be within 00:00..23:59" }
        }
        if (endTimeMinutes != null) {
            require(endTimeMinutes in 0..1439) { "End time must be within 00:00..23:59" }
        }
        if (startTimeMinutes != null && endTimeMinutes != null) {
            require(endTimeMinutes >= startTimeMinutes) { "End time cannot precede start time" }
        }
        val existing = tripDao.getDayItemsSync(dayId)
        val item = ItineraryItem(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            dayId = dayId,
            title = cleanTitle,
            type = type,
            startTimeMinutes = startTimeMinutes,
            endTimeMinutes = endTimeMinutes,
            latitude = coordinates?.latitude,
            longitude = coordinates?.longitude,
            address = address,
            meetingPoint = meetingPoint?.trim()?.takeIf { it.isNotBlank() },
            openingHours = openingHours,
            notes = notes.trim(),
            estimatedCost = estimatedCost,
            currency = currency.trim().ifBlank { "EGP" },
            providerId = providerId,
            externalPlaceId = externalPlaceId,
            sortOrder = existing.size,
            origin = origin
        )
        tripDao.insertItineraryItem(item.toEntity())
        return item
    }

    suspend fun updateItineraryItem(item: ItineraryItem) {
        val cleanTitle = item.title.trim()
        require(cleanTitle.isNotBlank()) { "Activity title must not be blank" }
        item.estimatedCost?.let {
            require(it.isFinite() && it >= 0.0) { "Estimated cost must be finite and non-negative" }
        }
        item.startTimeMinutes?.let { require(it in 0..1439) { "Start time must be within 00:00..23:59" } }
        item.endTimeMinutes?.let { require(it in 0..1439) { "End time must be within 00:00..23:59" } }
        if (item.startTimeMinutes != null && item.endTimeMinutes != null) {
            require(item.endTimeMinutes >= item.startTimeMinutes) { "End time cannot precede start time" }
        }
        tripDao.updateItineraryItem(
            item.copy(
                title = cleanTitle,
                meetingPoint = item.meetingPoint?.trim()?.takeIf { it.isNotBlank() },
                notes = item.notes.trim()
            ).toEntity()
        )
    }

    suspend fun removeItineraryItem(itemId: String) {
        tripDao.deleteItineraryItem(itemId)
    }

    suspend fun moveItemWithinDay(dayId: String, itemId: String, moveUp: Boolean): Boolean {
        val items = tripDao.getDayItemsSync(dayId).map { it.toDomain() }.toMutableList()
        val index = items.indexOfFirst { it.id == itemId }
        if (index == -1) return false
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in items.indices) return false
        val item = items.removeAt(index)
        items.add(targetIndex, item)
        val reordered = items.mapIndexed { i, it -> it.copy(sortOrder = i).toEntity() }
        tripDao.replaceDayItemOrdering(reordered)
        return true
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
        val cleanTitle = title.trim()
        require(cleanTitle.isNotBlank()) { "Expense title must not be blank" }
        require(amount.isFinite() && amount >= 0.0) { "Expense amount must be a finite non-negative number" }
        tripDao.insertExpense(
            TripExpense(
                id = UUID.randomUUID().toString(),
                tripId = tripId,
                title = cleanTitle,
                category = category,
                kind = kind,
                amount = amount,
                currency = currency.trim().ifBlank { "EGP" },
                notes = notes.trim(),
                createdAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteExpense(expenseId: String) = tripDao.deleteExpense(expenseId)

    suspend fun addNote(tripId: String, title: String, content: String): TravelNote {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        require(cleanTitle.isNotBlank() || cleanContent.isNotBlank()) { "Note title or content must not be blank" }
        val note = TravelNote(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            title = cleanTitle.ifBlank { cleanContent.take(36) },
            content = cleanContent,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        tripDao.insertNote(note.toEntity())
        return note
    }

    suspend fun updateNote(note: TravelNote): TravelNote {
        val cleanTitle = note.title.trim()
        val cleanContent = note.content.trim()
        require(cleanTitle.isNotBlank() || cleanContent.isNotBlank()) { "Note title or content must not be blank" }
        val updated = note.copy(
            title = cleanTitle.ifBlank { cleanContent.take(36) },
            content = cleanContent,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        tripDao.updateNote(updated.toEntity())
        return updated
    }

    suspend fun deleteNote(noteId: String) = tripDao.deleteNote(noteId)

    suspend fun addCompanion(tripId: String, name: String, isChild: Boolean): TravelCompanion {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Companion name must not be blank" }
        val companion = TravelCompanion(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            name = cleanName,
            isChild = isChild
        )
        tripDao.insertCompanion(companion.toEntity())
        return companion
    }

    suspend fun updateCompanion(companion: TravelCompanion): TravelCompanion {
        val cleanName = companion.name.trim()
        require(cleanName.isNotBlank()) { "Companion name must not be blank" }
        val updated = companion.copy(name = cleanName)
        tripDao.updateCompanion(updated.toEntity())
        return updated
    }

    suspend fun deleteCompanion(companionId: String) = tripDao.deleteCompanion(companionId)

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
        if (amount != null && (!amount.isFinite() || amount < 0.0)) {
            return Result.failure(IllegalArgumentException("Booking amount must be a finite non-negative number"))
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
