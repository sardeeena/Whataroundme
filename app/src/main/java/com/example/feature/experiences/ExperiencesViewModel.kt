package com.example.feature.experiences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.EgyptianDestinations
import com.example.core.common.SearchNormalizer
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.data.repository.BookingRepository
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.TripRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExperiencesUiState(
    val destinationQuery: String = "Hurghada",
    val selectedCategory: ExperienceCategory? = null,
    val mapCenter: GeoPoint = EgyptianDestinations.defaultLaunchDestination().center,
    val experiences: List<Experience> = emptyList(),
    val selectedExperience: Experience? = null,
    val showMapMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class ExperiencesViewModel(
    private val experienceRepository: ExperienceRepository,
    private val tripRepository: TripRepository,
    private val bookingRepository: BookingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExperiencesUiState())
    val uiState: StateFlow<ExperiencesUiState> = _uiState.asStateFlow()

    val trips: StateFlow<List<Trip>> = tripRepository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var searchJob: Job? = null

    init {
        searchExperiences()
    }

    fun updateDestination(query: String) {
        val dest = SearchNormalizer.analyze(query).matchedDestination
        _uiState.update {
            it.copy(
                destinationQuery = query,
                mapCenter = dest?.center ?: it.mapCenter
            )
        }
    }

    fun selectCategory(category: ExperienceCategory?) {
        _uiState.update {
            it.copy(selectedCategory = if (it.selectedCategory == category) null else category)
        }
        searchExperiences()
    }

    fun toggleMapMode(showMap: Boolean) {
        _uiState.update { it.copy(showMapMode = showMap) }
    }

    fun selectExperience(exp: Experience?) {
        _uiState.update {
            it.copy(
                selectedExperience = exp,
                mapCenter = exp?.coordinates ?: it.mapCenter
            )
        }
    }

    fun searchExperiences() {
        searchJob?.cancel()
        val state = _uiState.value
        val dest = SearchNormalizer.analyze(state.destinationQuery).matchedDestination
        val center = dest?.center ?: state.mapCenter
        _uiState.update { it.copy(isLoading = true, errorMessage = null, mapCenter = center) }

        searchJob = viewModelScope.launch {
            experienceRepository.searchExperiences(
                destinationQuery = state.destinationQuery,
                category = state.selectedCategory,
                center = center
            ).fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            experiences = list,
                            isLoading = false,
                            errorMessage = if (list.isEmpty()) "No operators/activities matched in this category. Try All categories or external partner search." else null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load experiences."
                        )
                    }
                }
            )
        }
    }

    fun buildExternalPartnerUrl(exp: Experience): String =
        experienceRepository.buildExternalUrl(_uiState.value.destinationQuery, exp.title)

    suspend fun getDaysForTrip(tripId: String): List<TripDay> = tripRepository.getDaysSync(tripId)

    fun addExperienceToTrip(exp: Experience, tripId: String, dayId: String) {
        viewModelScope.launch {
            tripRepository.addItineraryItem(
                tripId = tripId,
                dayId = dayId,
                title = exp.title,
                type = ItineraryItemType.EXCURSION,
                coordinates = exp.coordinates,
                address = exp.locationName,
                meetingPoint = exp.meetingPoint,
                notes = "Operator: ${exp.operator.name}",
                providerId = exp.providerRef.providerId,
                externalPlaceId = exp.providerRef.externalId,
                origin = exp.origin
            )
        }
    }

    fun recordExternalBooking(
        exp: Experience,
        tripId: String?,
        providerName: String,
        confirmationRef: String,
        amountText: String,
        currency: String
    ) {
        viewModelScope.launch {
            bookingRepository.recordExternalBooking(
                tripId = tripId,
                title = exp.title,
                itemType = ItineraryItemType.EXCURSION,
                providerName = providerName,
                confirmationReference = confirmationRef,
                amount = amountText.toDoubleOrNull(),
                currency = currency,
                checkInOrStartIso = null,
                checkOutOrEndIso = null,
                externalUrl = buildExternalPartnerUrl(exp)
            ).onSuccess {
                _uiState.update { it.copy(statusMessage = "External activity booking saved as user-reported (unverified).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Could not save external activity booking.") }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
