package com.example.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.Favorite
import com.example.core.model.ProviderConfiguration
import com.example.core.model.RecentView
import com.example.core.model.SearchHistory
import com.example.core.model.SupportedCurrency
import com.example.core.model.ThemeMode
import com.example.core.model.UserPreferences
import com.example.core.providers.ProviderStatusCatalog
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.data.repository.PlaceRepository
import com.example.data.repository.PreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val placeRepository: PlaceRepository,
    providerStatusCatalog: ProviderStatusCatalog
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val favorites: StateFlow<List<Favorite>> = placeRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentViews: StateFlow<List<RecentView>> = placeRepository.recentViews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<SearchHistory>> = placeRepository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providerStatuses: StateFlow<List<ProviderConfiguration>> = FirebaseRuntimeRegistry.status
        .map { providerStatusCatalog.getAllConfigurations() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = providerStatusCatalog.getAllConfigurations()
        )

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setCurrency(currency: SupportedCurrency) {
        viewModelScope.launch { preferencesRepository.setCurrency(currency) }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch { preferencesRepository.setDistanceUnit(unit) }
    }

    fun setAllowLocation(allowed: Boolean) {
        viewModelScope.launch { preferencesRepository.setAllowForegroundLocation(allowed) }
    }

    fun removeFavorite(fav: Favorite) {
        viewModelScope.launch {
            placeRepository.toggleFavorite(
                targetId = fav.targetId,
                targetType = fav.targetType,
                title = fav.title,
                subtitle = fav.subtitle,
                coordinates = com.example.core.model.GeoPoint(fav.latitude, fav.longitude),
                providerId = fav.providerId,
                currentlyFavorite = true
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch { placeRepository.clearSearchHistory() }
    }
}
