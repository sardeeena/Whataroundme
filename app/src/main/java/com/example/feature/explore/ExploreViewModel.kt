package com.example.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.GeoUtils
import com.example.core.common.EgyptianDestinations
import com.example.core.common.SearchNormalizer
import com.example.core.location.LocationTracker
import com.example.core.model.Destination
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.SearchHistory
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.data.repository.PlaceRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.TripRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExploreSortOrder {
    RELEVANCE,
    DISTANCE
}

data class ExploreUiState(
    val query: String = "",
    val selectedCategory: PlaceCategory? = null,
    val selectedDestination: Destination = EgyptianDestinations.defaultLaunchDestination(),
    val mapCenter: GeoPoint = EgyptianDestinations.defaultLaunchDestination().center,
    val mapZoom: Double = EgyptianDestinations.defaultLaunchDestination().defaultZoom,
    val visibleBounds: GeoBoundingBox? = null,
    val showSearchThisArea: Boolean = false,
    val userLocation: GeoPoint? = null,
    val hasLocationPermission: Boolean = false,
    val locationPermissionDeniedBanner: Boolean = false,
    val places: List<Place> = emptyList(),
    val selectedPlace: Place? = null,
    val sortOrder: ExploreSortOrder = ExploreSortOrder.RELEVANCE,
    val isLoading: Boolean = false,
    val isOfflineCachedFallback: Boolean = false,
    val errorMessage: String? = null
)

class ExploreViewModel(
    private val placeRepository: PlaceRepository,
    private val tripRepository: TripRepository,
    private val locationTracker: LocationTracker,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ExploreUiState(hasLocationPermission = locationTracker.hasLocationPermission())
    )
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistory>> = placeRepository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trips: StateFlow<List<Trip>> = tripRepository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites = placeRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeSearchJob: Job? = null
    private var debounceJob: Job? = null
    private var lastSearchedBounds: GeoBoundingBox? = null

    init {
        loadInitialDiscovery()
        observeLocationPreference()
    }

    private fun observeLocationPreference() {
        val repo = preferencesRepository ?: return
        viewModelScope.launch {
            repo.preferences
                .map { it.allowForegroundLocation }
                .distinctUntilChanged()
                .collect { allowed ->
                    if (!allowed) {
                        _uiState.update {
                            it.copy(
                                userLocation = null,
                                locationPermissionDeniedBanner = false
                            )
                        }
                    }
                }
        }
    }

    private fun loadInitialDiscovery() {
        viewModelScope.launch {
            val prefs = preferencesRepository?.preferences?.first()
            val prefDest = prefs?.defaultDestinationId?.let { EgyptianDestinations.findById(it) }
            if (prefDest != null) {
                _uiState.update {
                    it.copy(
                        selectedDestination = prefDest,
                        mapCenter = prefDest.center,
                        mapZoom = prefDest.defaultZoom
                    )
                }
            }
            val allowLocation = prefs?.allowForegroundLocation ?: true
            if (allowLocation) {
                if (locationTracker.hasLocationPermission()) {
                    val loc = locationTracker.getCurrentLocation()
                    if (loc != null) {
                        _uiState.update {
                            it.copy(
                                userLocation = loc,
                                hasLocationPermission = true,
                                locationPermissionDeniedBanner = false,
                                mapCenter = loc,
                                mapZoom = 13.0
                            )
                        }
                        searchCategory(PlaceCategory.ATTRACTION)
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            userLocation = null,
                            locationPermissionDeniedBanner = true,
                            errorMessage = "Your current location could not be verified. Choose a destination instead."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            userLocation = null,
                            locationPermissionDeniedBanner = true
                        )
                    }
                }
            }
            // Never label results from a guessed/default city as nearby to the user.
            _uiState.update {
                it.copy(
                    places = emptyList(),
                    isLoading = false,
                    isOfflineCachedFallback = false,
                    errorMessage = "Location unavailable. Select a destination or search for a city to load real nearby places."
                )
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasLocationPermission = granted,
                locationPermissionDeniedBanner = !granted
            )
        }
        if (granted) {
            centerOnUserLocation()
        }
    }

    fun centerOnUserLocation() {
        viewModelScope.launch {
            val allowLocation = preferencesRepository?.preferences?.first()?.allowForegroundLocation ?: true
            if (!allowLocation) {
                _uiState.update {
                    it.copy(
                        userLocation = null,
                        errorMessage = "Foreground location is disabled in Profile > Location & Privacy. Use manual search or re-enable it there."
                    )
                }
                return@launch
            }
            val loc = locationTracker.getCurrentLocation()
            if (loc != null) {
                _uiState.update {
                    it.copy(
                        userLocation = loc,
                        hasLocationPermission = true,
                        locationPermissionDeniedBanner = false,
                        mapCenter = loc,
                        mapZoom = 13.5
                    )
                }
                val cat = _uiState.value.selectedCategory ?: PlaceCategory.ATTRACTION
                searchCategory(cat)
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Unable to acquire GPS fix right now. You can search any destination manually.")
                }
            }
        }
    }

    fun selectDestination(destination: Destination) {
        _uiState.update {
            it.copy(
                selectedDestination = destination,
                mapCenter = destination.center,
                mapZoom = destination.defaultZoom,
                showSearchThisArea = false
            )
        }
        val q = _uiState.value.query
        val cat = _uiState.value.selectedCategory
        when {
            q.isNotBlank() -> executeTextSearch(q, destination.center, destination.boundingBox, recordHistory = false)
            cat != null -> searchCategory(cat)
            else -> searchCategory(PlaceCategory.ATTRACTION)
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, errorMessage = null) }
        debounceJob?.cancel()
        if (newQuery.isBlank()) {
            return
        }
        debounceJob = viewModelScope.launch {
            delay(450L)
            submitSearch(newQuery)
        }
    }

    fun submitSearch(rawQuery: String = _uiState.value.query) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return
        debounceJob?.cancel()
        val intent = SearchNormalizer.analyze(trimmed)
        val dest = intent.matchedDestination ?: _uiState.value.selectedDestination
        if (intent.matchedDestination != null) {
            _uiState.update {
                it.copy(
                    selectedDestination = dest,
                    mapCenter = dest.center,
                    mapZoom = dest.defaultZoom
                )
            }
        }
        executeTextSearch(trimmed, dest.center, dest.boundingBox, recordHistory = true)
    }

    fun searchCategory(category: PlaceCategory) {
        debounceJob?.cancel()
        activeSearchJob?.cancel()
        val currentCenter = _uiState.value.mapCenter
        _uiState.update {
            it.copy(
                selectedCategory = category,
                isLoading = true,
                errorMessage = null,
                showSearchThisArea = false,
                isOfflineCachedFallback = false
            )
        }
        activeSearchJob = viewModelScope.launch {
            val result = placeRepository.searchCategory(category, currentCenter)
            handleSearchResult(result)
        }
    }

    fun searchVisibleArea() {
        val bounds = _uiState.value.visibleBounds ?: return
        activeSearchJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                showSearchThisArea = false,
                isOfflineCachedFallback = false
            )
        }
        lastSearchedBounds = bounds
        activeSearchJob = viewModelScope.launch {
            val result = placeRepository.searchInBounds(
                query = _uiState.value.query.takeIf { it.isNotBlank() },
                category = _uiState.value.selectedCategory,
                bounds = bounds
            )
            handleSearchResult(result)
        }
    }

    fun onMapBoundsChanged(bounds: GeoBoundingBox, zoom: Double) {
        val movedSignificantly = lastSearchedBounds?.let { prev ->
            !prev.contains(bounds.center())
        } ?: true
        _uiState.update {
            it.copy(
                visibleBounds = bounds,
                mapZoom = zoom,
                showSearchThisArea = movedSignificantly && !it.isLoading
            )
        }
    }

    fun selectPlaceById(id: String) {
        val place = _uiState.value.places.firstOrNull { it.id == id } ?: return
        selectPlace(place)
    }

    fun selectPlace(place: Place?) {
        _uiState.update { state ->
            state.copy(
                selectedPlace = place,
                mapCenter = place?.coordinates ?: state.mapCenter,
                mapZoom = if (place != null) 14.5 else state.mapZoom
            )
        }
        if (place != null) {
            viewModelScope.launch {
                placeRepository.recordRecentView(
                    targetId = place.id,
                    targetType = "PLACE",
                    title = place.name,
                    subtitle = place.address ?: place.category.labelEn,
                    coordinates = place.coordinates
                )
            }
        }
    }

    fun setSortOrder(order: ExploreSortOrder) {
        _uiState.update { state ->
            val sorted = when (order) {
                ExploreSortOrder.RELEVANCE -> state.places
                ExploreSortOrder.DISTANCE -> state.places.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
            }
            state.copy(sortOrder = order, places = sorted)
        }
    }

    fun toggleFavorite(place: Place, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            placeRepository.toggleFavorite(
                targetId = place.id,
                targetType = "PLACE",
                title = place.name,
                subtitle = place.address ?: place.category.labelEn,
                coordinates = place.coordinates,
                providerId = place.providerRef.providerId,
                currentlyFavorite = currentlyFavorite
            )
        }
    }

    suspend fun getDaysForTrip(tripId: String): List<TripDay> = tripRepository.getDaysSync(tripId)

    fun addPlaceToTrip(place: Place, tripId: String, dayId: String) {
        viewModelScope.launch {
            val itemType = when (place.category) {
                PlaceCategory.HOTEL -> ItineraryItemType.ACCOMMODATION
                PlaceCategory.RESTAURANT, PlaceCategory.CAFE, PlaceCategory.BAKERY, PlaceCategory.FAST_FOOD -> ItineraryItemType.RESTAURANT
                PlaceCategory.EXCURSION -> ItineraryItemType.EXCURSION
                PlaceCategory.MUSEUM, PlaceCategory.HISTORICAL, PlaceCategory.ATTRACTION, PlaceCategory.BEACH, PlaceCategory.PARK -> ItineraryItemType.ATTRACTION
                PlaceCategory.TRANSPORT -> ItineraryItemType.TRANSPORTATION
                else -> ItineraryItemType.ACTIVITY
            }
            tripRepository.addItineraryItem(
                tripId = tripId,
                dayId = dayId,
                title = place.name,
                type = itemType,
                coordinates = place.coordinates,
                address = place.address,
                openingHours = place.openingHours,
                providerId = place.providerRef.providerId,
                externalPlaceId = place.providerRef.externalId,
                origin = place.origin
            )
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { placeRepository.clearSearchHistory() }
    }

    private fun executeTextSearch(
        query: String,
        center: GeoPoint?,
        bounds: GeoBoundingBox?,
        recordHistory: Boolean
    ) {
        activeSearchJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                showSearchThisArea = false,
                isOfflineCachedFallback = false
            )
        }
        lastSearchedBounds = bounds
        activeSearchJob = viewModelScope.launch {
            val result = placeRepository.searchText(query, center, bounds, recordHistory)
            handleSearchResult(result)
        }
    }

    private suspend fun handleSearchResult(result: Result<List<Place>>) {
        result.fold(
            onSuccess = { places ->
                val sorted = if (_uiState.value.sortOrder == ExploreSortOrder.DISTANCE) {
                    places.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
                } else places
                _uiState.update {
                    it.copy(
                        places = sorted,
                        isLoading = false,
                        isOfflineCachedFallback = false,
                        errorMessage = if (sorted.isEmpty()) "No places matched in this area. Try panning or searching a broader term." else null
                    )
                }
            },
            onFailure = { err ->
                // Cache may contain genuine results from a previous city. Never show
                // those as nearby to a different search center.
                val center = _uiState.value.mapCenter
                val cached = placeRepository.getCachedPlacesFallback()
                    .map { place ->
                        place.copy(distanceMeters = GeoUtils.distanceMeters(center, place.coordinates))
                    }
                    .filter { (it.distanceMeters ?: Double.MAX_VALUE) <= 25_000.0 }
                    .sortedBy { it.distanceMeters }
                _uiState.update {
                    it.copy(
                        places = cached,
                        isLoading = false,
                        isOfflineCachedFallback = cached.isNotEmpty(),
                        errorMessage = if (cached.isNotEmpty()) {
                            "Live search failed (${err.localizedMessage ?: "connection issue"}). Showing only previously fetched real places within 25 km."
                        } else {
                            "Live search failed (${err.localizedMessage ?: "connection issue"}). No nearby live or cached places are available."
                        }
                    )
                }
            }
        )
    }
}
