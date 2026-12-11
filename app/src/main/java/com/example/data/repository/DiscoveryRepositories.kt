package com.example.data.repository

import com.example.core.database.DiscoveryLocalDao
import com.example.core.database.toCachedEntity
import com.example.core.database.toDomain
import com.example.core.database.toEntity
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.Favorite
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.RecentView
import com.example.core.model.SearchHistory
import com.example.core.providers.AccommodationProvider
import com.example.core.providers.ExperienceProvider
import com.example.core.providers.PlaceSearchProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class PlaceRepository(
    private val provider: PlaceSearchProvider,
    private val localDao: DiscoveryLocalDao
) {
    val favorites: Flow<List<Favorite>> = localDao.observeFavorites().map { list -> list.map { it.toDomain() } }
    val searchHistory: Flow<List<SearchHistory>> = localDao.observeSearchHistory().map { list -> list.map { it.toDomain() } }
    val recentViews: Flow<List<RecentView>> = localDao.observeRecentViews().map { list -> list.map { it.toDomain() } }

    fun observeIsFavorite(targetId: String, targetType: String = "PLACE"): Flow<Boolean> =
        localDao.observeIsFavorite(targetId, targetType)

    companion object {
        private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    }

    suspend fun searchText(
        query: String,
        center: GeoPoint?,
        boundingBox: GeoBoundingBox?,
        recordHistory: Boolean = true
    ): Result<List<Place>> {
        if (recordHistory && query.isNotBlank()) {
            localDao.insertSearchHistory(
                SearchHistory(
                    id = UUID.randomUUID().toString(),
                    query = query.trim(),
                    searchedAtEpochMs = System.currentTimeMillis()
                ).toEntity()
            )
        }
        val result = provider.searchByText(query, center, boundingBox)
        result.getOrNull()?.takeIf { it.isNotEmpty() }?.let { places ->
            val now = System.currentTimeMillis()
            localDao.cachePlaces(places.take(40).map { it.toCachedEntity(now) })
            localDao.purgeStalePlaceCache(now - CACHE_TTL_MS)
        }
        return result
    }

    suspend fun searchCategory(category: PlaceCategory, center: GeoPoint): Result<List<Place>> {
        val result = provider.searchNearbyCategory(category, center)
        result.getOrNull()?.takeIf { it.isNotEmpty() }?.let { places ->
            val now = System.currentTimeMillis()
            localDao.cachePlaces(places.take(40).map { it.toCachedEntity(now) })
            localDao.purgeStalePlaceCache(now - CACHE_TTL_MS)
        }
        return result
    }

    suspend fun searchInBounds(
        query: String?,
        category: PlaceCategory?,
        bounds: GeoBoundingBox
    ): Result<List<Place>> {
        val result = provider.searchInBounds(query, category, bounds)
        result.getOrNull()?.takeIf { it.isNotEmpty() }?.let { places ->
            val now = System.currentTimeMillis()
            localDao.cachePlaces(places.take(40).map { it.toCachedEntity(now) })
            localDao.purgeStalePlaceCache(now - CACHE_TTL_MS)
        }
        return result
    }

    suspend fun getCachedPlacesFallback(): List<Place> {
        localDao.purgeStalePlaceCache(System.currentTimeMillis() - CACHE_TTL_MS)
        return localDao.getCachedPlaces().map { it.toDomain() }
    }

    suspend fun toggleFavorite(
        targetId: String,
        targetType: String,
        title: String,
        subtitle: String?,
        coordinates: GeoPoint,
        providerId: String,
        currentlyFavorite: Boolean
    ) {
        if (currentlyFavorite) {
            localDao.removeFavorite(targetId, targetType)
        } else {
            localDao.upsertFavorite(
                Favorite(
                    id = "${targetType}_$targetId",
                    targetId = targetId,
                    targetType = targetType,
                    title = title,
                    subtitle = subtitle,
                    latitude = coordinates.latitude,
                    longitude = coordinates.longitude,
                    providerId = providerId,
                    savedAtEpochMs = System.currentTimeMillis()
                ).toEntity()
            )
        }
    }

    suspend fun recordRecentView(
        targetId: String,
        targetType: String,
        title: String,
        subtitle: String?,
        coordinates: GeoPoint
    ) {
        localDao.upsertRecentView(
            RecentView(
                id = "${targetType}_$targetId",
                targetId = targetId,
                targetType = targetType,
                title = title,
                subtitle = subtitle,
                latitude = coordinates.latitude,
                longitude = coordinates.longitude,
                viewedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun clearSearchHistory() = localDao.clearSearchHistory()
}

class StayRepository(
    private val provider: AccommodationProvider
) {
    val hasLiveInventoryApi: Boolean get() = provider.hasLiveInventoryApi

    suspend fun searchAccommodations(filter: AccommodationSearchFilter): Result<List<Accommodation>> =
        provider.searchAccommodations(filter)

    fun buildPartnerSearchUrl(filter: AccommodationSearchFilter, propertyName: String? = null): String =
        provider.buildAuthorizedPartnerSearchUrl(filter, propertyName)
}

class ExperienceRepository(
    private val provider: ExperienceProvider
) {
    val hasLiveBookingApi: Boolean get() = provider.hasLiveBookingApi

    suspend fun searchExperiences(
        destinationQuery: String,
        category: ExperienceCategory?,
        center: GeoPoint?
    ): Result<List<Experience>> = provider.searchExperiences(destinationQuery, category, center)

    fun buildExternalUrl(destinationQuery: String, activityQuery: String? = null): String =
        provider.buildExternalDiscoveryUrl(destinationQuery, activityQuery)
}
