package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY updatedAtEpochMs DESC")
    fun observeAllTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    fun observeTripById(tripId: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    suspend fun getTripById(tripId: String): TripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripEntity)

    @Update
    suspend fun updateTrip(trip: TripEntity)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTripById(tripId: String)

    @Query("SELECT * FROM trip_destinations WHERE tripId = :tripId ORDER BY sortOrder ASC")
    fun observeDestinations(tripId: String): Flow<List<TripDestinationEntity>>

    @Query("SELECT * FROM trip_destinations WHERE tripId = :tripId ORDER BY sortOrder ASC")
    suspend fun getDestinationsSync(tripId: String): List<TripDestinationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDestinations(destinations: List<TripDestinationEntity>)

    @Query("DELETE FROM trip_destinations WHERE tripId = :tripId")
    suspend fun deleteDestinationsForTrip(tripId: String)

    @Query("SELECT * FROM trip_days WHERE tripId = :tripId ORDER BY dayNumber ASC")
    fun observeDays(tripId: String): Flow<List<TripDayEntity>>

    @Query("SELECT * FROM trip_days WHERE tripId = :tripId ORDER BY dayNumber ASC")
    suspend fun getDaysSync(tripId: String): List<TripDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<TripDayEntity>)

    @Update
    suspend fun updateDays(days: List<TripDayEntity>)

    @Query("DELETE FROM trip_days WHERE id = :dayId")
    suspend fun deleteDayById(dayId: String)

    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId ORDER BY sortOrder ASC, startTimeMinutes ASC")
    fun observeItineraryItems(tripId: String): Flow<List<ItineraryItemEntity>>

    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId ORDER BY sortOrder ASC")
    suspend fun getItineraryItemsSync(tripId: String): List<ItineraryItemEntity>

    @Query("SELECT * FROM itinerary_items WHERE dayId = :dayId ORDER BY sortOrder ASC")
    suspend fun getDayItemsSync(dayId: String): List<ItineraryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItineraryItem(item: ItineraryItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItineraryItems(items: List<ItineraryItemEntity>)

    @Update
    suspend fun updateItineraryItem(item: ItineraryItemEntity)

    @Query("DELETE FROM itinerary_items WHERE id = :itemId")
    suspend fun deleteItineraryItem(itemId: String)

    @Query("SELECT * FROM trip_expenses WHERE tripId = :tripId ORDER BY createdAtEpochMs DESC")
    fun observeExpenses(tripId: String): Flow<List<TripExpenseEntity>>

    @Query("SELECT * FROM trip_expenses WHERE tripId = :tripId ORDER BY createdAtEpochMs ASC")
    suspend fun getExpensesSync(tripId: String): List<TripExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: TripExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<TripExpenseEntity>)

    @Query("DELETE FROM trip_expenses WHERE id = :expenseId")
    suspend fun deleteExpense(expenseId: String)

    @Query("SELECT * FROM travel_notes WHERE tripId = :tripId ORDER BY updatedAtEpochMs DESC")
    fun observeNotes(tripId: String): Flow<List<TravelNoteEntity>>

    @Query("SELECT * FROM travel_notes WHERE tripId = :tripId ORDER BY updatedAtEpochMs ASC")
    suspend fun getNotesSync(tripId: String): List<TravelNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: TravelNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<TravelNoteEntity>)

    @Update
    suspend fun updateNote(note: TravelNoteEntity)

    @Query("DELETE FROM travel_notes WHERE id = :noteId")
    suspend fun deleteNote(noteId: String)

    @Query("SELECT * FROM travel_companions WHERE tripId = :tripId ORDER BY isChild ASC, name ASC")
    fun observeCompanions(tripId: String): Flow<List<TravelCompanionEntity>>

    @Query("SELECT * FROM travel_companions WHERE tripId = :tripId ORDER BY isChild ASC, name ASC")
    suspend fun getCompanionsSync(tripId: String): List<TravelCompanionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompanion(companion: TravelCompanionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompanions(companions: List<TravelCompanionEntity>)

    @Update
    suspend fun updateCompanion(companion: TravelCompanionEntity)

    @Query("DELETE FROM travel_companions WHERE id = :companionId")
    suspend fun deleteCompanion(companionId: String)

    @Transaction
    suspend fun createTripGraph(
        trip: TripEntity,
        destinations: List<TripDestinationEntity>,
        days: List<TripDayEntity>
    ) {
        insertTrip(trip)
        if (destinations.isNotEmpty()) insertDestinations(destinations)
        if (days.isNotEmpty()) insertDays(days)
    }

    @Transaction
    suspend fun duplicateTripAtomically(
        sourceTripId: String,
        newTripId: String = UUID.randomUUID().toString(),
        nowEpochMs: Long = System.currentTimeMillis(),
        copySuffix: String = " (Copy)"
    ): TripEntity? {
        val original = getTripById(sourceTripId) ?: return null
        val origDestinations = getDestinationsSync(sourceTripId)
        val origDays = getDaysSync(sourceTripId)
        val origItems = getItineraryItemsSync(sourceTripId)
        val origNotes = getNotesSync(sourceTripId)
        val origExpenses = getExpensesSync(sourceTripId)
        val origCompanions = getCompanionsSync(sourceTripId)

        val copyTrip = original.copy(
            id = newTripId,
            name = "${original.name}$copySuffix",
            isArchived = false,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs
        )

        val newDestinations = origDestinations.mapIndexed { index, dest ->
            dest.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                sortOrder = dest.sortOrder.takeIf { it >= 0 } ?: index
            )
        }

        val dayIdMap = HashMap<String, String>(origDays.size)
        val newDays = origDays.map { d ->
            val newDayId = UUID.randomUUID().toString()
            dayIdMap[d.id] = newDayId
            d.copy(id = newDayId, tripId = newTripId)
        }

        val copiedItems = origItems.map { item ->
            val mappedDayId = dayIdMap[item.dayId]
                ?: throw IllegalStateException(
                    "Cannot duplicate trip '$sourceTripId': itinerary item '${item.id}' ('${item.title}') references missing or unmapped day '${item.dayId}'."
                )
            item.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                dayId = mappedDayId
            )
        }

        val copiedNotes = origNotes.map { note ->
            note.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                updatedAtEpochMs = nowEpochMs
            )
        }

        val copiedExpenses = origExpenses.map { expense ->
            expense.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId,
                linkedBookingId = null,
                createdAtEpochMs = nowEpochMs
            )
        }

        val copiedCompanions = origCompanions.map { companion ->
            companion.copy(
                id = UUID.randomUUID().toString(),
                tripId = newTripId
            )
        }

        duplicateTripGraph(
            trip = copyTrip,
            destinations = newDestinations,
            days = newDays,
            items = copiedItems,
            notes = copiedNotes,
            expenses = copiedExpenses,
            companions = copiedCompanions
        )
        return copyTrip
    }

    @Transaction
    suspend fun duplicateTripGraph(
        trip: TripEntity,
        destinations: List<TripDestinationEntity>,
        days: List<TripDayEntity>,
        items: List<ItineraryItemEntity>,
        notes: List<TravelNoteEntity>,
        expenses: List<TripExpenseEntity>,
        companions: List<TravelCompanionEntity> = emptyList()
    ) {
        insertTrip(trip)
        if (destinations.isNotEmpty()) insertDestinations(destinations)
        if (days.isNotEmpty()) insertDays(days)
        if (items.isNotEmpty()) insertItineraryItems(items)
        if (notes.isNotEmpty()) insertNotes(notes)
        if (expenses.isNotEmpty()) insertExpenses(expenses)
        if (companions.isNotEmpty()) insertCompanions(companions)
    }

    @Transaction
    suspend fun updateTripGraph(
        trip: TripEntity,
        destinations: List<TripDestinationEntity>,
        desiredDays: List<TripDayEntity>
    ) {
        updateTrip(trip)
        deleteDestinationsForTrip(trip.id)
        if (destinations.isNotEmpty()) insertDestinations(destinations)

        val existingDays = getDaysSync(trip.id).sortedBy { it.dayNumber }
        if (desiredDays.isEmpty()) return

        val overlapCount = minOf(existingDays.size, desiredDays.size)
        if (overlapCount > 0) {
            val daysToUpdate = (0 until overlapCount).map { idx ->
                val existing = existingDays[idx]
                val desired = desiredDays[idx]
                existing.copy(
                    dayNumber = desired.dayNumber,
                    dateIso = desired.dateIso,
                    title = existing.title.ifBlank { desired.title }
                )
            }
            updateDays(daysToUpdate)
        }

        if (desiredDays.size > existingDays.size) {
            insertDays(desiredDays.drop(existingDays.size))
        } else if (existingDays.size > desiredDays.size) {
            val survivingLastDayId = existingDays[desiredDays.lastIndex].id
            var nextSortOrder = getDayItemsSync(survivingLastDayId).size
            existingDays.drop(desiredDays.size).forEach { removedDay ->
                val orphanedItems = getDayItemsSync(removedDay.id)
                orphanedItems.forEach { item ->
                    updateItineraryItem(item.copy(dayId = survivingLastDayId, sortOrder = nextSortOrder++))
                }
                deleteDayById(removedDay.id)
            }
        }
    }

    @Transaction
    suspend fun replaceDayItemOrdering(items: List<ItineraryItemEntity>) {
        if (items.isNotEmpty()) insertItineraryItems(items)
    }
}

@Dao
interface BookingDao {
    @Query("SELECT * FROM bookings ORDER BY updatedAtEpochMs DESC")
    fun observeAllBookings(): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE tripId = :tripId ORDER BY updatedAtEpochMs DESC")
    fun observeBookingsForTrip(tripId: String): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE idempotencyKey = :key LIMIT 1")
    suspend fun findByIdempotencyKey(key: String): BookingEntity?

    @Query("SELECT * FROM bookings WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BookingEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBooking(booking: BookingEntity)

    @Update
    suspend fun updateBooking(booking: BookingEntity)

    @Query("DELETE FROM bookings WHERE id = :id")
    suspend fun deleteBooking(id: String)
}

@Dao
interface DiscoveryLocalDao {
    @Query("SELECT * FROM favorites ORDER BY savedAtEpochMs DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE targetId = :targetId AND targetType = :targetType)")
    fun observeIsFavorite(targetId: String, targetType: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE targetId = :targetId AND targetType = :targetType")
    suspend fun removeFavorite(targetId: String, targetType: String)

    @Query("SELECT * FROM search_history ORDER BY searchedAtEpochMs DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearchHistory(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("SELECT * FROM recent_views ORDER BY viewedAtEpochMs DESC LIMIT 20")
    fun observeRecentViews(): Flow<List<RecentViewEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentView(entry: RecentViewEntity)

    @Query("SELECT * FROM cached_places ORDER BY cachedAtEpochMs DESC LIMIT 120")
    suspend fun getCachedPlaces(): List<CachedPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cachePlaces(places: List<CachedPlaceEntity>)

    @Query("DELETE FROM cached_places WHERE cachedAtEpochMs < :olderThanEpochMs")
    suspend fun purgeStalePlaceCache(olderThanEpochMs: Long)
}
