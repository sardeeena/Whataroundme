package com.example.feature.tripplanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.EgyptianDestinations
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.BudgetSummary
import com.example.core.model.DataOrigin
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryConflict
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.RouteSummary
import com.example.core.model.TravelNote
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.model.TripDestination
import com.example.core.model.TripExpense
import com.example.core.model.TripStatus
import com.example.core.providers.RoutingProvider
import com.example.data.repository.BookingRepository
import com.example.data.repository.BudgetCalculator
import com.example.data.repository.ItineraryConflictDetector
import com.example.data.repository.TripRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.example.core.common.DateUtils
import kotlinx.coroutines.launch

data class CategorizedTrips(
    val upcoming: List<Trip> = emptyList(),
    val active: List<Trip> = emptyList(),
    val pastOrArchived: List<Trip> = emptyList()
)

data class TripDetailBundle(
    val trip: Trip? = null,
    val destinations: List<TripDestination> = emptyList(),
    val days: List<TripDay> = emptyList(),
    val items: List<ItineraryItem> = emptyList(),
    val expenses: List<TripExpense> = emptyList(),
    val notes: List<TravelNote> = emptyList(),
    val bookings: List<Booking> = emptyList(),
    val conflicts: List<ItineraryConflict> = emptyList(),
    val budgetSummary: BudgetSummary? = null
)

class TripPlannerViewModel(
    private val tripRepository: TripRepository,
    private val bookingRepository: BookingRepository,
    private val routingProvider: RoutingProvider
) : ViewModel() {

    val categorizedTrips: StateFlow<CategorizedTrips> = tripRepository.allTrips
        .combine(MutableStateFlow(DateUtils.todayIso())) { trips, today ->
            val upcoming = mutableListOf<Trip>()
            val active = mutableListOf<Trip>()
            val past = mutableListOf<Trip>()
            for (t in trips) {
                when {
                    t.isArchived -> past.add(t)
                    DateUtils.parseEpochDay(t.endDateIso) != null && DateUtils.isBefore(t.endDateIso, today) -> past.add(t)
                    DateUtils.parseEpochDay(t.startDateIso) != null &&
                        DateUtils.parseEpochDay(t.endDateIso) != null &&
                        !DateUtils.isBefore(today, t.startDateIso) &&
                        !DateUtils.isAfter(today, t.endDateIso) -> active.add(t)
                    else -> upcoming.add(t)
                }
            }
            CategorizedTrips(upcoming, active, past)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CategorizedTrips())

    private val _routeState = MutableStateFlow<RouteSummary?>(null)
    val routeState: StateFlow<RouteSummary?> = _routeState.asStateFlow()

    private val _isCalculatingRoute = MutableStateFlow(false)
    val isCalculatingRoute: StateFlow<Boolean> = _isCalculatingRoute.asStateFlow()

    private val _operationError = MutableStateFlow<String?>(null)
    val operationError: StateFlow<String?> = _operationError.asStateFlow()

    fun clearOperationError() {
        _operationError.value = null
    }

    fun observeTripBundle(tripId: String): Flow<TripDetailBundle> {
        val coreFlow = combine(
            tripRepository.observeTrip(tripId),
            tripRepository.observeDestinations(tripId),
            tripRepository.observeDays(tripId),
            tripRepository.observeItems(tripId),
            tripRepository.observeExpenses(tripId)
        ) { trip, dests, days, items, expenses ->
            val conflicts = if (trip != null) {
                ItineraryConflictDetector.detect(trip, days, items)
            } else emptyList()
            val budget = if (trip != null) {
                BudgetCalculator.summarize(trip, expenses, items)
            } else null
            TripDetailBundle(
                trip = trip,
                destinations = dests,
                days = days,
                items = items,
                expenses = expenses,
                conflicts = conflicts,
                budgetSummary = budget
            )
        }
        return combine(
            coreFlow,
            tripRepository.observeNotes(tripId),
            bookingRepository.observeTripBookings(tripId)
        ) { bundle, notes, bookings ->
            bundle.copy(notes = notes, bookings = bookings)
        }
    }

    fun createTrip(
        name: String,
        destinationsCsv: String,
        startDateIso: String,
        endDateIso: String,
        adults: Int,
        children: Int,
        budget: Double,
        currency: String,
        preferences: String,
        notes: String
    ) {
        viewModelScope.launch {
            val destNames = destinationsCsv.split(",", "،")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("Hurghada") }
            tripRepository.createTrip(
                name = name.ifBlank { "${destNames.first()} Trip" },
                destinationNames = destNames,
                startDateIso = startDateIso,
                endDateIso = endDateIso,
                adults = adults,
                children = children,
                totalBudget = budget,
                currency = currency,
                preferences = preferences,
                notes = notes
            )
        }
    }

    fun updateTrip(trip: Trip) {
        viewModelScope.launch { tripRepository.updateTrip(trip) }
    }

    fun duplicateTrip(tripId: String) {
        viewModelScope.launch {
            try {
                tripRepository.duplicateTrip(tripId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _operationError.update { e.localizedMessage ?: "Failed to duplicate trip safely." }
            }
        }
    }

    fun archiveTrip(trip: Trip, archived: Boolean) {
        viewModelScope.launch { tripRepository.archiveTrip(trip, archived) }
    }

    fun deleteTrip(tripId: String) {
        viewModelScope.launch { tripRepository.deleteTrip(tripId) }
    }

    fun addManualItem(
        tripId: String,
        dayId: String,
        title: String,
        type: ItineraryItemType,
        startTimeMinutes: Int?,
        endTimeMinutes: Int?,
        meetingPoint: String?,
        notes: String,
        estimatedCost: Double?,
        currency: String
    ) {
        viewModelScope.launch {
            val fallbackCoord = EgyptianDestinations.all.firstOrNull {
                title.contains(it.nameEn, ignoreCase = true)
            }?.center
            tripRepository.addItineraryItem(
                tripId = tripId,
                dayId = dayId,
                title = title,
                type = type,
                startTimeMinutes = startTimeMinutes,
                endTimeMinutes = endTimeMinutes,
                coordinates = fallbackCoord,
                meetingPoint = meetingPoint?.takeIf { it.isNotBlank() },
                notes = notes,
                estimatedCost = estimatedCost,
                currency = currency,
                origin = DataOrigin.USER_REPORTED
            )
        }
    }

    fun updateItem(item: ItineraryItem) {
        viewModelScope.launch { tripRepository.updateItineraryItem(item) }
    }

    fun removeItem(itemId: String) {
        viewModelScope.launch { tripRepository.removeItineraryItem(itemId) }
    }

    fun moveItemWithinDay(dayId: String, itemId: String, moveUp: Boolean) {
        viewModelScope.launch { tripRepository.moveItemWithinDay(dayId, itemId, moveUp) }
    }

    fun moveItemToDay(item: ItineraryItem, newDayId: String) {
        viewModelScope.launch { tripRepository.moveItemToAnotherDay(item, newDayId) }
    }

    fun calculateRouteForPoints(points: List<GeoPoint>) {
        if (points.size < 2) {
            _routeState.value = null
            return
        }
        viewModelScope.launch {
            _isCalculatingRoute.value = true
            routingProvider.calculateRoute(points).onSuccess { summary ->
                _routeState.value = summary
            }
            _isCalculatingRoute.value = false
        }
    }

    fun clearRoute() {
        _routeState.value = null
    }

    fun addExpense(
        tripId: String,
        title: String,
        category: ExpenseCategory,
        kind: ExpenseKind,
        amount: Double,
        currency: String
    ) {
        viewModelScope.launch {
            tripRepository.addExpense(tripId, title, category, kind, amount, currency)
        }
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch { tripRepository.deleteExpense(expenseId) }
    }

    fun addNote(tripId: String, title: String, content: String) {
        viewModelScope.launch { tripRepository.addNote(tripId, title, content) }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { tripRepository.deleteNote(noteId) }
    }

    fun recordBooking(
        tripId: String,
        title: String,
        type: ItineraryItemType,
        providerName: String,
        confirmationRef: String,
        amount: Double?,
        currency: String
    ) {
        viewModelScope.launch {
            bookingRepository.recordExternalBooking(
                tripId = tripId,
                title = title,
                itemType = type,
                providerName = providerName,
                confirmationReference = confirmationRef,
                amount = amount,
                currency = currency,
                checkInOrStartIso = null,
                checkOutOrEndIso = null,
                externalUrl = null
            )
        }
    }

    fun updateBookingStatus(bookingId: String, next: BookingStatus) {
        viewModelScope.launch { bookingRepository.transitionStatus(bookingId, next) }
    }

    fun deleteBooking(bookingId: String) {
        viewModelScope.launch { bookingRepository.deleteBooking(bookingId) }
    }

    fun buildShareText(trip: Trip, days: List<TripDay>, items: List<ItineraryItem>): String =
        tripRepository.buildShareSummary(trip, days, items)
}
