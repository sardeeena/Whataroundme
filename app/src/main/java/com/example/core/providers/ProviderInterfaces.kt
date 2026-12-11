package com.example.core.providers

import com.example.core.model.Accommodation
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.ProviderConfiguration
import com.example.core.model.RouteSummary

interface MapTileProvider {
    val providerId: String
    val displayName: String
    val attributionText: String
    fun styleUrl(isDarkTheme: Boolean): String
}

interface PlaceSearchProvider {
    val providerId: String
    val displayName: String
    suspend fun searchByText(
        query: String,
        center: GeoPoint?,
        boundingBox: GeoBoundingBox?,
        limit: Int = 25
    ): Result<List<Place>>

    suspend fun searchNearbyCategory(
        category: PlaceCategory,
        center: GeoPoint,
        radiusMeters: Int = 5000,
        limit: Int = 30
    ): Result<List<Place>>

    suspend fun searchInBounds(
        query: String?,
        category: PlaceCategory?,
        bounds: GeoBoundingBox,
        limit: Int = 30
    ): Result<List<Place>>
}

interface RoutingProvider {
    val providerId: String
    val displayName: String
    suspend fun calculateRoute(waypoints: List<GeoPoint>): Result<RouteSummary>
}

interface AccommodationProvider {
    val providerId: String
    val displayName: String
    val hasLiveInventoryApi: Boolean
    suspend fun searchAccommodations(filter: AccommodationSearchFilter): Result<List<Accommodation>>
    fun buildAuthorizedPartnerSearchUrl(filter: AccommodationSearchFilter, propertyName: String? = null): String
}

interface ExperienceProvider {
    val providerId: String
    val displayName: String
    val hasLiveBookingApi: Boolean
    suspend fun searchExperiences(
        destinationQuery: String,
        category: ExperienceCategory?,
        center: GeoPoint?,
        limit: Int = 25
    ): Result<List<Experience>>
    fun buildExternalDiscoveryUrl(destinationQuery: String, activityQuery: String? = null): String
}

data class BookingQuote(
    val providerId: String,
    val basePrice: Double,
    val taxesAndFees: Double,
    val currency: String,
    val isRefundable: Boolean,
    val expiresAtEpochMs: Long
)

interface BookingProvider {
    val providerId: String
    val displayName: String
    val isIntegratedApiAvailable: Boolean

    suspend fun searchAvailability(itemId: String, startIso: String, endIso: String, guests: Int): Result<Boolean>
    suspend fun getBookingQuote(itemId: String, startIso: String, endIso: String, guests: Int): Result<BookingQuote>
    suspend fun createReservation(draft: Booking): Result<Booking>
    suspend fun getReservation(providerBookingId: String): Result<Booking>
    suspend fun cancelReservation(providerBookingId: String, reason: String): Result<BookingStatus>
    suspend fun modifyReservation(providerBookingId: String, startIso: String, endIso: String): Result<Booking>
}

interface ProviderStatusCatalog {
    fun getAllConfigurations(): List<ProviderConfiguration>
}
