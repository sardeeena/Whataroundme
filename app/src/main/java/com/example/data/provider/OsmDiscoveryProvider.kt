package com.example.data.provider

import com.example.core.common.GeoUtils
import com.example.core.common.SearchNormalizer
import com.example.core.model.DataOrigin
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.PlaceProviderReference
import com.example.core.network.MalformedProviderResponseException
import com.example.core.network.NetworkClients
import com.example.core.network.ProviderHttpException
import com.example.core.network.RequestThrottler
import com.example.core.providers.PlaceSearchProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real geographic place search backed by OpenStreetMap community APIs:
 * - Photon (Komoot) for fast multilingual text search
 * - Overpass API for tag-accurate category & bounding-box discovery
 * - Nominatim as secondary geocoder fallback
 *
 * Strictly preserves OSM attribution & license, and never fabricates ratings or prices.
 */
class OsmDiscoveryProvider(
    private val client: OkHttpClient = NetworkClients.okHttpClient,
    private val photonThrottler: RequestThrottler = RequestThrottler(750L),
    private val nominatimThrottler: RequestThrottler = RequestThrottler(1_150L),
    private val overpassThrottler: RequestThrottler = RequestThrottler(900L),
    private val overpassEndpoints: List<String> = DEFAULT_OVERPASS_ENDPOINTS
) : PlaceSearchProvider {

    override val providerId: String = "osm_discovery"
    override val displayName: String = "OpenStreetMap (Photon & Overpass)"

    companion object {
        const val OSM_ATTRIBUTION = "© OpenStreetMap contributors"
        const val OSM_LICENSE = "ODbL 1.0"
        private const val PHOTON_URL = "https://photon.komoot.io/api/"
        private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"
        /**
         * Independent public Overpass instances. The first is the canonical endpoint; mirrors
         * are attempted only after transient HTTP/network failures, never for malformed queries.
         */
        val DEFAULT_OVERPASS_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter"
        )
    }

    override suspend fun searchByText(
        query: String,
        center: GeoPoint?,
        boundingBox: GeoBoundingBox?,
        limit: Int
    ): Result<List<Place>> = withContext(Dispatchers.IO) {
        try {
            val intent = SearchNormalizer.analyze(query)
            val effectiveCenter = intent.matchedDestination?.center ?: center
            val effectiveBounds = intent.matchedDestination?.boundingBox ?: boundingBox

            // If user entered a pure category query (e.g. "كافيهات" or "pharmacies") with location context,
            // Overpass gives vastly more accurate local POI coverage than text geocoders.
            if (intent.matchedCategory != null && effectiveCenter != null) {
                val categoryResults = searchNearbyCategory(
                    category = intent.matchedCategory,
                    center = effectiveCenter,
                    radiusMeters = 6000,
                    limit = limit
                )
                val list = categoryResults.getOrNull().orEmpty()
                if (list.isNotEmpty()) {
                    return@withContext Result.success(rankPlaces(list, intent.normalizedQuery, effectiveCenter))
                }
            }

            var photonError: Exception? = null
            val photonPlaces = try {
                queryPhoton(
                    query = intent.expandedTerms.firstOrNull() ?: query,
                    center = effectiveCenter,
                    boundingBox = effectiveBounds,
                    limit = limit.coerceIn(1, 40)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                photonError = e
                emptyList()
            }
            if (photonPlaces.isNotEmpty()) {
                return@withContext Result.success(rankPlaces(photonPlaces, intent.normalizedQuery, effectiveCenter))
            }

            // Secondary fallback to Nominatim when Photon returns empty or fails
            val nominatimPlaces = try {
                queryNominatim(query, effectiveBounds, limit.coerceIn(1, 25))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (photonError != null) throw photonError else throw e
            }
            Result.success(rankPlaces(nominatimPlaces, intent.normalizedQuery, effectiveCenter))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchNearbyCategory(
        category: PlaceCategory,
        center: GeoPoint,
        radiusMeters: Int,
        limit: Int
    ): Result<List<Place>> = withContext(Dispatchers.IO) {
        try {
            val bounds = GeoUtils.boundingBoxAround(center, radiusMeters / 1000.0)
            val safeLimit = limit.coerceIn(1, 50)
            val places = queryCategoryWithFallback(category, center, bounds, safeLimit)
            Result.success(rankPlaces(places, "", center))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchInBounds(
        query: String?,
        category: PlaceCategory?,
        bounds: GeoBoundingBox,
        limit: Int
    ): Result<List<Place>> = withContext(Dispatchers.IO) {
        try {
            val center = bounds.center()
            if (category != null && category != PlaceCategory.GENERAL) {
                val list = queryCategoryWithFallback(category, center, bounds, limit.coerceIn(1, 50))
                return@withContext Result.success(rankPlaces(list, query.orEmpty(), center))
            }
            if (!query.isNullOrBlank()) {
                return@withContext searchByText(query, center, bounds, limit)
            }
            // Broad tourist & local highlights inside visible bounds. This path must
            // remain useful when Overpass is down, just like category-specific map searches.
            val list = queryHighlightsWithFallback(center, bounds, limit.coerceIn(1, 40))
            Result.success(rankPlaces(list, "", center))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uses tag-accurate Overpass discovery first, then falls back to Photon and Nominatim.
     * Shared by nearby searches and map-viewport category searches so both paths survive
     * transient Overpass outages without inventing place records.
     */
    private suspend fun queryCategoryWithFallback(
        category: PlaceCategory,
        center: GeoPoint,
        bounds: GeoBoundingBox,
        limit: Int
    ): List<Place> {
        return try {
            queryOverpass(category, bounds, limit)
        } catch (overpassError: CancellationException) {
            throw overpassError
        } catch (overpassError: Exception) {
            val fallbackQuery = category.osmTags
                .map { it.substringAfter("=", it).replace('_', ' ') }
                .distinct()
                .take(3)
                .joinToString(" ")
                .ifBlank { category.name.lowercase().replace('_', ' ') }

            val photonPlaces = try {
                queryPhoton(fallbackQuery, center, bounds, limit.coerceAtMost(25))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (photonPlaces.isNotEmpty()) return photonPlaces

            val nominatimPlaces = try {
                queryNominatim(fallbackQuery, bounds, limit.coerceAtMost(25))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (nominatimPlaces.isNotEmpty()) return nominatimPlaces
            throw overpassError
        }
    }

    /** Fallback for the unfiltered map viewport's broad tourist/local highlights. */
    private suspend fun queryHighlightsWithFallback(
        center: GeoPoint,
        bounds: GeoBoundingBox,
        limit: Int
    ): List<Place> {
        return try {
            val queryQl = buildOverpassHighlightsQuery(bounds, limit)
            executeOverpassQuery(queryQl, defaultCategory = PlaceCategory.ATTRACTION)
        } catch (overpassError: CancellationException) {
            throw overpassError
        } catch (overpassError: Exception) {
            val photonPlaces = try {
                queryPhoton("tourist attractions restaurants cafes", center, bounds, limit.coerceAtMost(25))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (photonPlaces.isNotEmpty()) return photonPlaces

            val nominatimPlaces = try {
                queryNominatim("tourist attractions restaurants cafes", bounds, limit.coerceAtMost(25))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (nominatimPlaces.isNotEmpty()) return nominatimPlaces
            throw overpassError
        }
    }

    internal suspend fun queryRawOverpass(overpassQl: String, defaultCategory: PlaceCategory): List<Place> {
        return executeOverpassQuery(overpassQl, defaultCategory)
    }

    private suspend fun queryPhoton(
        query: String,
        center: GeoPoint?,
        boundingBox: GeoBoundingBox?,
        limit: Int
    ): List<Place> = photonThrottler.throttle {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val urlBuilder = StringBuilder("$PHOTON_URL?q=$encoded&limit=$limit")
        if (center != null) {
            urlBuilder.append("&lat=${center.latitude}&lon=${center.longitude}")
        }
        if (boundingBox != null) {
            urlBuilder.append("&bbox=${boundingBox.west},${boundingBox.south},${boundingBox.east},${boundingBox.north}")
        }
        val request = Request.Builder().url(urlBuilder.toString()).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, "Photon")
            }
            val body = response.body?.string().orEmpty()
            parsePhotonGeoJson(body)
        }
    }

    private suspend fun queryNominatim(
        query: String,
        boundingBox: GeoBoundingBox?,
        limit: Int
    ): List<Place> = nominatimThrottler.throttle {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val urlBuilder = StringBuilder("$NOMINATIM_URL?q=$encoded&format=jsonv2&addressdetails=1&extratags=1&limit=$limit")
        if (boundingBox != null) {
            urlBuilder.append("&viewbox=${boundingBox.west},${boundingBox.north},${boundingBox.east},${boundingBox.south}&bounded=0")
        }
        val request = Request.Builder().url(urlBuilder.toString()).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, "Nominatim")
            }
            val body = response.body?.string().orEmpty()
            parseNominatimJson(body)
        }
    }

    private suspend fun queryOverpass(
        category: PlaceCategory,
        bounds: GeoBoundingBox,
        limit: Int
    ): List<Place> {
        val tagClauses = category.osmTags.ifEmpty { listOf("tourism=attraction", "amenity=restaurant") }
        val bboxStr = "${bounds.south},${bounds.west},${bounds.north},${bounds.east}"
        val unionBody = buildString {
            tagClauses.forEach { tag ->
                val parts = tag.split("=")
                if (parts.size == 2) {
                    val key = parts[0]
                    val value = parts[1]
                    val filter = if (value == "*") "[\"$key\"]" else "[\"$key\"=\"$value\"]"
                    append("  node$filter($bboxStr);\n")
                    append("  way$filter($bboxStr);\n")
                }
            }
        }
        val ql = """
            [out:json][timeout:15];
            (
            $unionBody);
            out center $limit;
        """.trimIndent()
        return executeOverpassQuery(ql, category)
    }

    private fun buildOverpassHighlightsQuery(bounds: GeoBoundingBox, limit: Int): String {
        val bboxStr = "${bounds.south},${bounds.west},${bounds.north},${bounds.east}"
        return """
            [out:json][timeout:15];
            (
              node["tourism"~"attraction|museum|viewpoint|hotel|resort"]($bboxStr);
              way["tourism"~"attraction|museum|viewpoint|hotel|resort"]($bboxStr);
              node["amenity"~"restaurant|cafe|pharmacy|hospital|atm"]($bboxStr);
              node["natural"="beach"]($bboxStr);
            );
            out center $limit;
        """.trimIndent()
    }

    private suspend fun executeOverpassQuery(
        overpassQl: String,
        defaultCategory: PlaceCategory
    ): List<Place> = overpassThrottler.throttle {
        val body = "data=${URLEncoder.encode(overpassQl, "UTF-8")}"
            .toRequestBody("application/x-www-form-urlencoded".toMediaType())
        var lastError: Exception? = null

        for ((index, endpoint) in overpassEndpoints.withIndex()) {
            try {
                val request = Request.Builder()
                    .url(endpoint)
                    .post(body)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw ProviderHttpException(response.code, "Overpass API")
                    }
                    val raw = response.body?.string().orEmpty()
                    return@throttle parseOverpassJson(raw, defaultCategory)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val retryable = e !is ProviderHttpException ||
                    e.statusCode == 429 || e.statusCode in 500..599
                if (!retryable || index == overpassEndpoints.lastIndex) {
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("No Overpass endpoints are configured.")
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean =
        !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0

    internal fun parsePhotonGeoJson(jsonText: String): List<Place> {
        if (jsonText.isBlank()) return emptyList()
        val root = try {
            JSONObject(jsonText)
        } catch (e: JSONException) {
            throw MalformedProviderResponseException("Photon", e)
        }
        val features = root.optJSONArray("features") ?: return emptyList()
        val results = mutableListOf<Place>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (!isValidCoordinate(lat, lon)) continue
            val props = feature.optJSONObject("properties") ?: continue
            val name = props.optString("name").takeIf { it.isNotBlank() }
                ?: props.optString("street").takeIf { it.isNotBlank() }
                ?: continue
            val osmId = props.optLong("osm_id", i.toLong()).toString()
            val osmType = props.optString("osm_type", "N")
            val osmKey = props.optString("osm_key")
            val osmValue = props.optString("osm_value")
            val category = mapOsmTagToCategory(osmKey, osmValue)
            val city = props.optString("city").takeIf { it.isNotBlank() }
                ?: props.optString("state").takeIf { it.isNotBlank() }
            val address = listOfNotNull(
                props.optString("street").takeIf { it.isNotBlank() },
                props.optString("district").takeIf { it.isNotBlank() },
                city
            ).joinToString(", ").takeIf { it.isNotBlank() }
            val countryCode = props.optString("countrycode").takeIf { it.isNotBlank() }

            results.add(
                Place(
                    id = "osm_photon_${osmType}_$osmId",
                    name = name,
                    localizedNameAr = null,
                    category = category,
                    coordinates = GeoPoint(lat, lon),
                    address = address,
                    city = city,
                    countryCode = countryCode,
                    origin = DataOrigin.OPEN_GEO_DATA,
                    providerRef = PlaceProviderReference(
                        providerId = providerId,
                        externalId = "$osmType:$osmId",
                        sourceUrl = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon",
                        attribution = OSM_ATTRIBUTION,
                        license = OSM_LICENSE
                    )
                )
            )
        }
        return results.distinctBy { "${it.name.lowercase()}_${it.coordinates.latitude}_${it.coordinates.longitude}" }
    }

    internal fun parseNominatimJson(jsonText: String): List<Place> {
        if (jsonText.isBlank()) return emptyList()
        val array = try {
            JSONArray(jsonText)
        } catch (e: JSONException) {
            throw MalformedProviderResponseException("Nominatim", e)
        }
        val results = mutableListOf<Place>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            if (!isValidCoordinate(lat, lon)) continue
            val displayName = obj.optString("display_name")
            val name = obj.optString("name").takeIf { it.isNotBlank() }
                ?: displayName.substringBefore(",").trim().takeIf { it.isNotBlank() }
                ?: continue
            val osmId = obj.optLong("osm_id", i.toLong()).toString()
            val osmType = obj.optString("osm_type", "node")
            val category = mapOsmTagToCategory(obj.optString("category"), obj.optString("type"))
            val extra = obj.optJSONObject("extratags")
            val addressObj = obj.optJSONObject("address")
            val city = addressObj?.optString("city")?.takeIf { it.isNotBlank() }
                ?: addressObj?.optString("town")?.takeIf { it.isNotBlank() }
                ?: addressObj?.optString("state")?.takeIf { it.isNotBlank() }

            results.add(
                Place(
                    id = "osm_nom_${osmType}_$osmId",
                    name = name,
                    localizedNameAr = extra?.optString("name:ar")?.takeIf { it.isNotBlank() },
                    category = category,
                    coordinates = GeoPoint(lat, lon),
                    address = displayName.takeIf { it.isNotBlank() },
                    city = city,
                    countryCode = addressObj?.optString("country_code")?.uppercase(),
                    phone = extra?.optString("phone")?.takeIf { it.isNotBlank() }
                        ?: extra?.optString("contact:phone")?.takeIf { it.isNotBlank() },
                    website = extra?.optString("website")?.takeIf { it.isNotBlank() }
                        ?: extra?.optString("contact:website")?.takeIf { it.isNotBlank() },
                    openingHours = extra?.optString("opening_hours")?.takeIf { it.isNotBlank() },
                    origin = DataOrigin.OPEN_GEO_DATA,
                    providerRef = PlaceProviderReference(
                        providerId = providerId,
                        externalId = "$osmType:$osmId",
                        sourceUrl = "https://www.openstreetmap.org/$osmType/$osmId",
                        attribution = OSM_ATTRIBUTION,
                        license = OSM_LICENSE
                    )
                )
            )
        }
        return results
    }

    internal fun parseOverpassJson(jsonText: String, defaultCategory: PlaceCategory): List<Place> {
        if (jsonText.isBlank()) return emptyList()
        val root = try {
            JSONObject(jsonText)
        } catch (e: JSONException) {
            throw MalformedProviderResponseException("Overpass API", e)
        }
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val results = mutableListOf<Place>()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val name = tags.optString("name").takeIf { it.isNotBlank() }
                ?: tags.optString("name:en").takeIf { it.isNotBlank() }
                ?: tags.optString("name:ar").takeIf { it.isNotBlank() }
                ?: continue
            val centerObj = el.optJSONObject("center")
            val lat = if (el.has("lat")) el.optDouble("lat", Double.NaN) else centerObj?.optDouble("lat", Double.NaN) ?: continue
            val lon = if (el.has("lon")) el.optDouble("lon", Double.NaN) else centerObj?.optDouble("lon", Double.NaN) ?: continue
            if (!isValidCoordinate(lat, lon)) continue
            val id = el.optLong("id", i.toLong()).toString()
            val elType = el.optString("type", "node")

            val inferredCategory = inferCategoryFromTags(tags, defaultCategory)
            val address = listOfNotNull(
                tags.optString("addr:street").takeIf { it.isNotBlank() },
                tags.optString("addr:suburb").takeIf { it.isNotBlank() },
                tags.optString("addr:city").takeIf { it.isNotBlank() }
            ).joinToString(", ").takeIf { it.isNotBlank() }

            val phone = tags.optString("phone").takeIf { it.isNotBlank() }
                ?: tags.optString("contact:phone").takeIf { it.isNotBlank() }
                ?: tags.optString("contact:whatsapp").takeIf { it.isNotBlank() }

            val website = tags.optString("website").takeIf { it.isNotBlank() }
                ?: tags.optString("contact:website").takeIf { it.isNotBlank() }

            results.add(
                Place(
                    id = "osm_${elType}_$id",
                    name = name,
                    localizedNameAr = tags.optString("name:ar").takeIf { it.isNotBlank() },
                    category = inferredCategory,
                    coordinates = GeoPoint(lat, lon),
                    address = address,
                    city = tags.optString("addr:city").takeIf { it.isNotBlank() },
                    countryCode = tags.optString("addr:country").takeIf { it.isNotBlank() },
                    phone = phone,
                    website = website,
                    openingHours = tags.optString("opening_hours").takeIf { it.isNotBlank() },
                    origin = DataOrigin.OPEN_GEO_DATA,
                    providerRef = PlaceProviderReference(
                        providerId = providerId,
                        externalId = "$elType:$id",
                        sourceUrl = "https://www.openstreetmap.org/$elType/$id",
                        attribution = OSM_ATTRIBUTION,
                        license = OSM_LICENSE
                    )
                )
            )
        }
        return results
    }

    internal fun inferCategoryFromTags(tags: JSONObject, fallback: PlaceCategory): PlaceCategory {
        val amenity = tags.optString("amenity")
        val shop = tags.optString("shop")
        val tourism = tags.optString("tourism")
        val natural = tags.optString("natural")
        val leisure = tags.optString("leisure")
        val historic = tags.optString("historic")
        val sport = tags.optString("sport")
        return when {
            tourism in listOf("hotel", "resort", "hostel", "guest_house", "apartment", "chalet") -> PlaceCategory.HOTEL
            tourism == "museum" -> PlaceCategory.MUSEUM
            historic.isNotBlank() -> PlaceCategory.HISTORICAL
            tourism in listOf("attraction", "viewpoint") -> PlaceCategory.ATTRACTION
            natural == "beach" || leisure == "beach_resort" -> PlaceCategory.BEACH
            leisure == "marina" -> PlaceCategory.MARINA
            leisure == "park" -> PlaceCategory.PARK
            sport == "scuba_diving" || tags.optString("office") == "travel_agent" -> PlaceCategory.EXCURSION
            amenity == "cafe" -> PlaceCategory.CAFE
            amenity == "restaurant" -> PlaceCategory.RESTAURANT
            amenity == "fast_food" -> PlaceCategory.FAST_FOOD
            amenity == "pharmacy" -> PlaceCategory.PHARMACY
            amenity in listOf("hospital", "clinic") -> PlaceCategory.HOSPITAL
            amenity in listOf("atm", "bank") -> PlaceCategory.ATM_BANK
            amenity == "fuel" -> PlaceCategory.FUEL
            amenity == "police" -> PlaceCategory.POLICE
            amenity in listOf("bus_station", "car_rental") -> PlaceCategory.TRANSPORT
            shop == "supermarket" -> PlaceCategory.SUPERMARKET
            shop in listOf("convenience", "greengrocer") -> PlaceCategory.GROCERY
            shop in listOf("mall", "department_store") -> PlaceCategory.MALL
            shop == "bakery" -> PlaceCategory.BAKERY
            shop == "gift" || amenity == "marketplace" -> PlaceCategory.SOUVENIR
            else -> fallback
        }
    }

    internal fun mapOsmTagToCategory(key: String?, value: String?): PlaceCategory {
        return when (key to value) {
            "amenity" to "cafe" -> PlaceCategory.CAFE
            "amenity" to "restaurant" -> PlaceCategory.RESTAURANT
            "amenity" to "fast_food" -> PlaceCategory.FAST_FOOD
            "amenity" to "pharmacy" -> PlaceCategory.PHARMACY
            "amenity" to "hospital", "amenity" to "clinic" -> PlaceCategory.HOSPITAL
            "amenity" to "atm", "amenity" to "bank" -> PlaceCategory.ATM_BANK
            "amenity" to "fuel" -> PlaceCategory.FUEL
            "amenity" to "police" -> PlaceCategory.POLICE
            "shop" to "supermarket" -> PlaceCategory.SUPERMARKET
            "shop" to "mall" -> PlaceCategory.MALL
            "shop" to "bakery" -> PlaceCategory.BAKERY
            "tourism" to "hotel", "tourism" to "resort", "tourism" to "hostel" -> PlaceCategory.HOTEL
            "tourism" to "museum" -> PlaceCategory.MUSEUM
            "tourism" to "attraction", "tourism" to "viewpoint" -> PlaceCategory.ATTRACTION
            "natural" to "beach" -> PlaceCategory.BEACH
            "leisure" to "marina" -> PlaceCategory.MARINA
            "leisure" to "park" -> PlaceCategory.PARK
            else -> if (key == "historic") PlaceCategory.HISTORICAL else PlaceCategory.GENERAL
        }
    }

    internal fun rankPlaces(
        places: List<Place>,
        normalizedQuery: String,
        referencePoint: GeoPoint?
    ): List<Place> {
        return places.map { place ->
            val dist = referencePoint?.let { GeoUtils.distanceMeters(it, place.coordinates) }
            place.copy(distanceMeters = dist)
        }.sortedWith(
            compareByDescending<Place> { place ->
                val normName = SearchNormalizer.normalizeText(place.name)
                val normAr = SearchNormalizer.normalizeText(place.localizedNameAr.orEmpty())
                var score = 0
                if (normalizedQuery.isNotBlank()) {
                    if (normName == normalizedQuery || normAr == normalizedQuery) score += 100
                    else if (normName.startsWith(normalizedQuery) || normAr.startsWith(normalizedQuery)) score += 60
                    else if (normName.contains(normalizedQuery) || normAr.contains(normalizedQuery)) score += 35
                }
                if (place.phone != null) score += 5
                if (place.website != null) score += 5
                if (place.openingHours != null) score += 5
                score
            }.thenBy { it.distanceMeters ?: Double.MAX_VALUE }
        )
    }
}
