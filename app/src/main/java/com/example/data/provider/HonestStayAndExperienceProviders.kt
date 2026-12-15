package com.example.data.provider

import com.example.core.common.EgyptianDestinations
import com.example.core.common.GeoUtils
import com.example.core.common.SearchNormalizer
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationProviderReference
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.AccommodationType
import com.example.core.model.Amenity
import com.example.core.model.AvailabilityStatus
import com.example.core.model.Booking
import com.example.core.model.BookingStatus
import com.example.core.model.DataOrigin
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.ExperienceProviderReference
import com.example.core.model.GeoPoint
import com.example.core.model.Operator
import com.example.core.model.PlaceCategory
import com.example.core.model.ProviderConfiguration
import com.example.core.providers.AccommodationProvider
import com.example.core.providers.BookingProvider
import com.example.core.providers.BookingQuote
import com.example.core.providers.ExperienceProvider
import com.example.core.providers.ProviderStatusCatalog
import com.example.core.security.AppCheckProviderMode
import com.example.core.security.FirebaseAvailabilityState
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException

/**
 * Discovers real accommodation properties from OpenStreetMap tags (hotels, resorts,
 * hostels, apartments, villas, guesthouses) and routes live rate/inventory checks
 * to authorized partner deep-links (Booking.com) without fabricating prices or room availability.
 */
class HonestAccommodationProvider(
    private val osmDiscoveryProvider: OsmDiscoveryProvider
) : AccommodationProvider {

    override val providerId: String = "osm_stay_plus_partner_links"
    override val displayName: String = "OpenStreetMap Lodging + Authorized Partner Links"
    override val hasLiveInventoryApi: Boolean = false

    override suspend fun searchAccommodations(
        filter: AccommodationSearchFilter
    ): Result<List<Accommodation>> = withContext(Dispatchers.IO) {
        try {
            val intent = SearchNormalizer.analyze(filter.destinationQuery)
            val destination = intent.matchedDestination ?: EgyptianDestinations.defaultLaunchDestination()
            val bounds = filter.boundingBox ?: destination.boundingBox
            val bbox = "${bounds.south},${bounds.west},${bounds.north},${bounds.east}"
            val ql = """
                [out:json][timeout:18];
                (
                  node["tourism"~"hotel|resort|hostel|guest_house|apartment|chalet"]($bbox);
                  way["tourism"~"hotel|resort|hostel|guest_house|apartment|chalet"]($bbox);
                );
                out center 40;
            """.trimIndent()

            val places = try {
                osmDiscoveryProvider.queryRawOverpass(ql, PlaceCategory.HOTEL)
            } catch (overpassError: CancellationException) {
                throw overpassError
            } catch (overpassError: Exception) {
                // Use Photon/Nominatim as a secondary discovery path if all Overpass mirrors fail.
                val fallback = osmDiscoveryProvider.searchByText(
                    query = "lodging hotels resorts hostels apartments in ${destination.nameEn}",
                    center = destination.center,
                    boundingBox = bounds,
                    limit = 40
                )
                fallback.getOrNull()?.takeIf { it.isNotEmpty() } ?: throw overpassError
            }
            val mapped = places.map { place ->
                val type = inferType(place.name)
                val amenities = inferConservativeAmenities(place.name, type)
                val partnerUrl = buildAuthorizedPartnerSearchUrl(filter, place.name)
                Accommodation(
                    id = place.id,
                    name = place.name,
                    localizedNameAr = place.localizedNameAr,
                    type = type,
                    coordinates = place.coordinates,
                    address = place.address ?: destination.nameEn,
                    city = place.city ?: destination.nameEn,
                    countryCode = place.countryCode ?: destination.countryCode,
                    photoUrls = emptyList(), // Never invent or substitute fake hotel photos
                    rating = null, // Never fabricate business ratings
                    reviewCount = null,
                    pricePerNight = null, // Never invent nightly room prices
                    currency = null,
                    pricePeriodLabel = null,
                    amenities = amenities,
                    availabilityStatus = AvailabilityStatus.REQUIRES_PARTNER_CHECK,
                    phone = place.phone,
                    website = place.website,
                    distanceMeters = GeoUtils.distanceMeters(destination.center, place.coordinates),
                    origin = DataOrigin.OPEN_GEO_DATA,
                    providerRef = AccommodationProviderReference(
                        providerId = providerId,
                        externalId = place.providerRef.externalId,
                        partnerSearchUrl = partnerUrl,
                        attribution = OsmDiscoveryProvider.OSM_ATTRIBUTION
                    )
                )
            }.filter { acc ->
                val typeOk = filter.selectedTypes.isEmpty() || acc.type in filter.selectedTypes
                val amenitiesOk = filter.requiredAmenities.all { it in acc.amenities }
                typeOk && amenitiesOk
            }.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }

            Result.success(mapped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun buildAuthorizedPartnerSearchUrl(
        filter: AccommodationSearchFilter,
        propertyName: String?
    ): String {
        val searchTerm = listOfNotNull(propertyName, filter.destinationQuery.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { "Hurghada Egypt" }
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        val builder = StringBuilder("https://www.booking.com/searchresults.html?ss=$encoded")
        filter.checkInDateIso?.let { builder.append("&checkin=$it") }
        filter.checkOutDateIso?.let { builder.append("&checkout=$it") }
        builder.append("&group_adults=${filter.adults}")
        builder.append("&group_children=${filter.children}")
        builder.append("&no_rooms=${filter.rooms}")
        return builder.toString()
    }

    private fun inferType(name: String): AccommodationType {
        val lower = name.lowercase()
        return when {
            "resort" in lower || "منتجع" in lower -> AccommodationType.RESORT
            "hostel" in lower || "نزل" in lower -> AccommodationType.HOSTEL
            "villa" in lower || "فيلا" in lower -> AccommodationType.VILLA
            "serviced" in lower || "فندقية" in lower -> AccommodationType.SERVICED_APARTMENT
            "apartment" in lower || "suites" in lower || "شقة" in lower -> AccommodationType.APARTMENT
            "guest" in lower || "camp" in lower || "lodge" in lower -> AccommodationType.GUESTHOUSE
            "holiday" in lower -> AccommodationType.HOLIDAY_HOME
            else -> AccommodationType.HOTEL
        }
    }

    private fun inferConservativeAmenities(name: String, type: AccommodationType): Set<Amenity> {
        val lower = name.lowercase()
        return buildSet {
            if ("beach" in lower || "sharm" in lower || "bay" in lower) add(Amenity.BEACH_ACCESS)
            if (type == AccommodationType.RESORT) add(Amenity.SWIMMING_POOL)
            if ("adults" in lower || "adults only" in lower) add(Amenity.ADULTS_ONLY)
        }
    }
}

/**
 * Discovers real tour operators, dive centers, marinas, historical attractions,
 * and excursion bases from OpenStreetMap without fabricating operator pricing or availability.
 */
class HonestExperienceProvider(
    private val osmDiscoveryProvider: OsmDiscoveryProvider
) : ExperienceProvider {

    override val providerId: String = "osm_operators_plus_external"
    override val displayName: String = "OpenStreetMap Operators + Viator/GetYourGuide Links"
    override val hasLiveBookingApi: Boolean = false

    override suspend fun searchExperiences(
        destinationQuery: String,
        category: ExperienceCategory?,
        center: GeoPoint?,
        limit: Int
    ): Result<List<Experience>> = withContext(Dispatchers.IO) {
        try {
            val intent = SearchNormalizer.analyze(destinationQuery)
            val destination = intent.matchedDestination ?: EgyptianDestinations.defaultLaunchDestination()
            val targetCenter = center ?: destination.center
            val bounds = GeoUtils.boundingBoxAround(targetCenter, 18.0)
            val bbox = "${bounds.south},${bounds.west},${bounds.north},${bounds.east}"
            val ql = """
                [out:json][timeout:18];
                (
                  node["sport"~"scuba_diving|surfing|kitesurfing|sailing"]($bbox);
                  node["office"="travel_agent"]($bbox);
                  node["leisure"~"marina|horse_riding|water_park"]($bbox);
                  way["leisure"~"marina|horse_riding|water_park"]($bbox);
                  node["tourism"~"museum|attraction|viewpoint|theme_park"]($bbox);
                  way["tourism"~"museum|attraction|viewpoint|theme_park"]($bbox);
                  node["historic"]($bbox);
                );
                out center ${limit.coerceIn(1, 45)};
            """.trimIndent()

            val places = try {
                osmDiscoveryProvider.queryRawOverpass(ql, PlaceCategory.EXCURSION)
            } catch (overpassError: CancellationException) {
                throw overpassError
            } catch (overpassError: Exception) {
                // Keep activity discovery available through text geocoders during Overpass outages.
                val fallback = osmDiscoveryProvider.searchByText(
                    query = "tour operators diving centers marinas attractions in ${destination.nameEn}",
                    center = targetCenter,
                    boundingBox = bounds,
                    limit = limit.coerceIn(1, 40)
                )
                fallback.getOrNull()?.takeIf { it.isNotEmpty() } ?: throw overpassError
            }
            val experiences = places.map { place ->
                val expCategory = inferExperienceCategory(place.name, place.category)
                val operator = Operator(
                    id = "op_${place.id}",
                    name = place.name,
                    phone = place.phone,
                    whatsapp = place.phone,
                    website = place.website,
                    verifiedPartner = false
                )
                Experience(
                    id = "exp_${place.id}",
                    title = place.name,
                    localizedTitleAr = place.localizedNameAr,
                    description = place.address ?: "${expCategory.labelEn} in ${destination.nameEn}",
                    category = expCategory,
                    operator = operator,
                    photoUrls = emptyList(),
                    locationName = place.city ?: destination.nameEn,
                    meetingPoint = place.address ?: "Verify exact pickup/meeting point with operator",
                    coordinates = place.coordinates,
                    durationLabel = null,
                    availableLanguages = emptyList(),
                    priceAmount = null, // Never fabricate tour prices
                    currency = null,
                    inclusions = emptyList(),
                    exclusions = emptyList(),
                    ageRestriction = null,
                    availabilityStatus = AvailabilityStatus.REQUIRES_PARTNER_CHECK,
                    rating = null,
                    reviewCount = null,
                    origin = DataOrigin.OPEN_GEO_DATA,
                    providerRef = ExperienceProviderReference(
                        providerId = providerId,
                        externalId = place.providerRef.externalId,
                        externalSearchUrl = buildExternalDiscoveryUrl(destination.nameEn, place.name),
                        attribution = OsmDiscoveryProvider.OSM_ATTRIBUTION
                    )
                )
            }.filter { exp ->
                category == null || exp.category == category
            }.sortedBy {
                GeoUtils.distanceMeters(targetCenter, it.coordinates)
            }

            Result.success(experiences)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun buildExternalDiscoveryUrl(destinationQuery: String, activityQuery: String?): String {
        val term = listOfNotNull(activityQuery, destinationQuery.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { "Egypt tours" }
        return "https://www.getyourguide.com/s/?q=${URLEncoder.encode(term, "UTF-8")}"
    }

    private fun inferExperienceCategory(name: String, placeCategory: PlaceCategory): ExperienceCategory {
        val lower = name.lowercase()
        return when {
            "dive" in lower || "diving" in lower || "غوص" in lower -> ExperienceCategory.SCUBA_DIVING
            "snorkel" in lower || "سنوركل" in lower -> ExperienceCategory.SNORKELING
            "dolphin" in lower || "دولفين" in lower -> ExperienceCategory.DOLPHIN_WATCHING
            "island" in lower || "giftun" in lower || "جزيرة" in lower -> ExperienceCategory.ISLAND_EXCURSION
            "boat" in lower || "yacht" in lower || "marina" in lower || placeCategory == PlaceCategory.MARINA -> ExperienceCategory.BOAT_TRIP
            "quad" in lower || "atv" in lower -> ExperienceCategory.QUAD_BIKING
            "jeep" in lower -> ExperienceCategory.JEEP_SAFARI
            "safari" in lower || "desert" in lower || "سفاري" in lower -> ExperienceCategory.DESERT_SAFARI
            "horse" in lower || "خيل" in lower -> ExperienceCategory.HORSE_RIDING
            "camel" in lower || "جمال" in lower -> ExperienceCategory.CAMEL_RIDING
            "transfer" in lower || "airport" in lower -> ExperienceCategory.AIRPORT_TRANSFER
            "fish" in lower -> ExperienceCategory.FISHING
            "aqua" in lower || "kite" in lower || "surf" in lower -> ExperienceCategory.WATER_SPORTS
            placeCategory == PlaceCategory.MUSEUM || placeCategory == PlaceCategory.HISTORICAL -> ExperienceCategory.HISTORICAL_TOUR
            else -> ExperienceCategory.CITY_TOUR
        }
    }
}

/**
 * Integrated BookingProvider boundary. Returns clear error when commercial partner credentials
 * are absent rather than fabricating a reservation confirmation.
 */
class UnconfiguredPartnerBookingAdapter(
    override val providerId: String,
    override val displayName: String
) : BookingProvider {
    override val isIntegratedApiAvailable: Boolean = false

    override suspend fun searchAvailability(itemId: String, startIso: String, endIso: String, guests: Int): Result<Boolean> =
        Result.failure(UnsupportedOperationException("$displayName API credentials are not configured."))

    override suspend fun getBookingQuote(itemId: String, startIso: String, endIso: String, guests: Int): Result<BookingQuote> =
        Result.failure(UnsupportedOperationException("$displayName live quoting requires partner onboarding."))

    override suspend fun createReservation(draft: Booking): Result<Booking> =
        Result.failure(UnsupportedOperationException("Cannot confirm integrated reservation without $displayName credentials."))

    override suspend fun getReservation(providerBookingId: String): Result<Booking> =
        Result.failure(UnsupportedOperationException("$displayName reservation lookup is unavailable."))

    override suspend fun cancelReservation(providerBookingId: String, reason: String): Result<BookingStatus> =
        Result.failure(UnsupportedOperationException("$displayName cancellation API is unavailable."))

    override suspend fun modifyReservation(providerBookingId: String, startIso: String, endIso: String): Result<Booking> =
        Result.failure(UnsupportedOperationException("$displayName modification API is unavailable."))
}

class DefaultProviderStatusCatalog(
    private val firebaseStatusProvider: () -> FirebaseRuntimeStatus = { FirebaseRuntimeRegistry.status.value }
) : ProviderStatusCatalog {
    override fun getAllConfigurations(): List<ProviderConfiguration> {
        val fbStatus = firebaseStatusProvider()
        val firebaseStatusNote = when (fbStatus.state) {
            FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED -> {
                if (fbStatus.appCheckMode == AppCheckProviderMode.DEBUG_FACTORY) {
                    "SDK & Debug App Check initialized locally (live AI requires registered Firebase debug token)"
                } else {
                    "SDK & Release reCAPTCHA App Check initialized locally (no API key in APK)"
                }
            }
            FirebaseAvailabilityState.UNCONFIGURED ->
                "Firebase Android configuration missing; offline & core discovery/planner active"
            FirebaseAvailabilityState.INITIALIZATION_FAILED ->
                "Firebase initialization failed (${fbStatus.diagnosticSummary})"
        }
        return listOf(
            ProviderConfiguration(
                providerId = "openfreemap",
                displayName = "MapLibre Native + OpenFreeMap Vector Tiles",
                category = "Maps",
                isEnabled = true,
                isConfigured = true,
                requiresCommercialCredentials = false,
                attributionRequired = "© OpenFreeMap · © OpenMapTiles · Data © OpenStreetMap contributors",
                statusNote = "Active (no SLA on free public endpoints; self-host or MapTiler recommended for commercial scale)"
            ),
            ProviderConfiguration(
                providerId = "osm_discovery",
                displayName = "OpenStreetMap (Photon + Overpass + Nominatim)",
                category = "Place Search",
                isEnabled = true,
                isConfigured = true,
                requiresCommercialCredentials = false,
                attributionRequired = "© OpenStreetMap contributors (ODbL)",
                statusNote = "Active with rate-limit throttling and debounced queries"
            ),
            ProviderConfiguration(
                providerId = "osrm_public",
                displayName = "OSRM OpenStreetMap Routing",
                category = "Routing",
                isEnabled = true,
                isConfigured = true,
                requiresCommercialCredentials = false,
                attributionRequired = "© OpenStreetMap contributors",
                statusNote = "Active for itinerary road routing with Haversine offline fallback"
            ),
            ProviderConfiguration(
                providerId = "osm_stay_discovery",
                displayName = "OpenStreetMap Accommodation Discovery",
                category = "Stay Discovery",
                isEnabled = true,
                isConfigured = true,
                requiresCommercialCredentials = false,
                attributionRequired = "© OpenStreetMap contributors (ODbL)",
                statusNote = "Active: hotel and lodging discovery via Overpass with Photon/Nominatim fallback. Live rates and room inventory are separate partner services."
            ),
            ProviderConfiguration(
                providerId = "osm_experience_discovery",
                displayName = "OpenStreetMap Experiences Discovery",
                category = "Experiences Discovery",
                isEnabled = true,
                isConfigured = true,
                requiresCommercialCredentials = false,
                attributionRequired = "© OpenStreetMap contributors (ODbL)",
                statusNote = "Active: operators, attractions and activity locations via Overpass with Photon/Nominatim fallback. Live tickets and tour inventory require a partner API."
            ),
            ProviderConfiguration(
                providerId = "firebase_ai_logic",
                displayName = "Firebase AI Logic (Gemini 4 Hydrogen & 3.5 Flash-Lite)",
                category = "AI Travel Assistant",
                isEnabled = fbStatus.isAiAvailable,
                isConfigured = fbStatus.isConfigResourcePresent && fbStatus.isAiAvailable,
                requiresCommercialCredentials = false,
                attributionRequired = "Grounded in app search tools & saved Room data",
                statusNote = firebaseStatusNote
            ),
        ProviderConfiguration(
            providerId = "booking_expedia",
            displayName = "Commercial Hotel Inventory (Booking.com / Expedia)",
            category = "Stay – Live Rates & Availability",
            isEnabled = false,
            isConfigured = false,
            requiresCommercialCredentials = true,
            attributionRequired = "Partner agreement required",
            statusNote = "Partner API not connected. Stay discovery is active; external booking search links work. Live prices, room availability and reservation confirmation require approved partner access."
        ),
        ProviderConfiguration(
            providerId = "viator_getyourguide",
            displayName = "Commercial Tours & Tickets (Viator / GetYourGuide)",
            category = "Experiences – Live Tickets & Booking",
            isEnabled = false,
            isConfigured = false,
            requiresCommercialCredentials = true,
            attributionRequired = "Partner certification required",
            statusNote = "Partner API not connected. Local operator/activity discovery is active; external search links work. Live prices, ticket availability and reservation confirmation require approved partner access."
        )
    )
    }
}
