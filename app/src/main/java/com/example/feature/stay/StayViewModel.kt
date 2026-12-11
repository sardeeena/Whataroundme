package com.example.feature.stay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.EgyptianDestinations
import com.example.core.common.SearchNormalizer
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.AccommodationType
import com.example.core.model.Amenity
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.data.repository.BookingRepository
import com.example.data.repository.StayRepository
import com.example.data.repository.TripRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.example.core.common.DateUtils
import kotlinx.coroutines.launch

data class StayUiState(
    val filter: AccommodationSearchFilter = AccommodationSearchFilter(
        destinationQuery = "Hurghada",
        checkInDateIso = DateUtils.todayPlusDaysIso(7),
        checkOutDateIso = DateUtils.todayPlusDaysIso(11),
        adults = 2,
        children = 0,
        rooms = 1
    ),
    val mapCenter: GeoPoint = EgyptianDestinations.defaultLaunchDestination().center,
    val accommodations: List<Accommodation> = emptyList(),
    val selectedProperty: Accommodation? = null,
    val showMapMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val bookingSavedMessage: String? = null
)

class StayViewModel(
    private val stayRepository: StayRepository,
    private val tripRepository: TripRepository,
    private val bookingRepository: BookingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StayUiState())
    val uiState: StateFlow<StayUiState> = _uiState.asStateFlow()

    val trips: StateFlow<List<Trip>> = tripRepository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var searchJob: Job? = null

    init {
        searchStays()
    }

    fun updateDestination(query: String) {
        val dest = SearchNormalizer.analyze(query).matchedDestination
        _uiState.update { state ->
            state.copy(
                filter = state.filter.copy(destinationQuery = query, boundingBox = dest?.boundingBox),
                mapCenter = dest?.center ?: state.mapCenter
            )
        }
    }

    fun updateDates(checkInIso: String, checkOutIso: String) {
        _uiState.update { it.copy(filter = it.filter.copy(checkInDateIso = checkInIso, checkOutDateIso = checkOutIso)) }
    }

    fun updateOccupancy(adults: Int, children: Int, rooms: Int) {
        _uiState.update {
            it.copy(
                filter = it.filter.copy(
                    adults = adults.coerceIn(1, 12),
                    children = children.coerceIn(0, 8),
                    rooms = rooms.coerceIn(1, 6)
                )
            )
        }
    }

    fun toggleType(type: AccommodationType) {
        _uiState.update { state ->
            val next = state.filter.selectedTypes.toMutableSet()
            if (!next.add(type)) next.remove(type)
            state.copy(filter = state.filter.copy(selectedTypes = next))
        }
        searchStays()
    }

    fun toggleAmenity(amenity: Amenity) {
        _uiState.update { state ->
            val next = state.filter.requiredAmenities.toMutableSet()
            if (!next.add(amenity)) next.remove(amenity)
            state.copy(filter = state.filter.copy(requiredAmenities = next))
        }
        searchStays()
    }

    fun toggleMapMode(showMap: Boolean) {
        _uiState.update { it.copy(showMapMode = showMap) }
    }

    fun selectProperty(property: Accommodation?) {
        _uiState.update {
            it.copy(
                selectedProperty = property,
                mapCenter = property?.coordinates ?: it.mapCenter
            )
        }
    }

    fun searchStays() {
        searchJob?.cancel()
        val currentFilter = _uiState.value.filter
        val matchedDest = SearchNormalizer.analyze(currentFilter.destinationQuery).matchedDestination
        val effectiveCenter = matchedDest?.center ?: _uiState.value.mapCenter

        _uiState.update { it.copy(isLoading = true, errorMessage = null, mapCenter = effectiveCenter) }
        searchJob = viewModelScope.launch {
            stayRepository.searchAccommodations(currentFilter).fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            accommodations = list,
                            isLoading = false,
                            errorMessage = if (list.isEmpty()) "No properties matched those filters in ${currentFilter.destinationQuery}." else null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to query accommodation properties."
                        )
                    }
                }
            )
        }
    }

    fun getPartnerUrl(property: Accommodation?): String =
        stayRepository.buildPartnerSearchUrl(_uiState.value.filter, property?.name)

    suspend fun getDaysForTrip(tripId: String): List<TripDay> = tripRepository.getDaysSync(tripId)

    fun addStayToTrip(property: Accommodation, tripId: String, dayId: String) {
        viewModelScope.launch {
            tripRepository.addItineraryItem(
                tripId = tripId,
                dayId = dayId,
                title = property.name,
                type = ItineraryItemType.ACCOMMODATION,
                coordinates = property.coordinates,
                address = property.address,
                notes = "External partner availability check required.",
                providerId = property.providerRef.providerId,
                externalPlaceId = property.providerRef.externalId,
                origin = property.origin
            )
        }
    }

    fun recordExternalBooking(
        property: Accommodation,
        tripId: String?,
        providerName: String,
        confirmationRef: String,
        amountText: String,
        currency: String
    ) {
        viewModelScope.launch {
            val amount = amountText.toDoubleOrNull()
            val filter = _uiState.value.filter
            bookingRepository.recordExternalBooking(
                tripId = tripId,
                title = property.name,
                itemType = ItineraryItemType.ACCOMMODATION,
                providerName = providerName,
                confirmationReference = confirmationRef,
                amount = amount,
                currency = currency,
                checkInOrStartIso = filter.checkInDateIso,
                checkOutOrEndIso = filter.checkOutDateIso,
                externalUrl = getPartnerUrl(property),
                notes = "Recorded manually by user after external partner booking."
            ).onSuccess {
                _uiState.update { it.copy(bookingSavedMessage = "External booking saved as user-reported (unverified).") }
            }.onFailure { err ->
                _uiState.update { it.copy(bookingSavedMessage = err.localizedMessage ?: "Could not save external booking.") }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(bookingSavedMessage = null) }
    }
}
