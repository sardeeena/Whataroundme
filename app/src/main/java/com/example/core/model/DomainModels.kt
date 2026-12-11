package com.example.core.model

import kotlinx.serialization.Serializable

/**
 * Distinguishes verified provider data, open geospatial data, estimates,
 * user-reported records, and AI suggestions so they are never conflated.
 */
@Serializable
enum class DataOrigin {
    OPEN_GEO_DATA,
    VERIFIED_PROVIDER,
    USER_REPORTED,
    ESTIMATED,
    AI_SUGGESTION
}

@Serializable
enum class AppLanguage(val code: String, val displayName: String, val isRtl: Boolean) {
    ENGLISH("en", "English (LTR)", false),
    ARABIC("ar", "العربية (RTL)", true)
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

@Serializable
enum class DistanceUnit(val symbol: String) {
    KILOMETERS("km"),
    MILES("mi")
}

@Serializable
enum class SupportedCurrency(val code: String, val symbol: String) {
    EGP("EGP", "EGP"),
    USD("USD", "$"),
    EUR("EUR", "€"),
    GBP("GBP", "£"),
    SAR("SAR", "SAR"),
    AED("AED", "AED")
}

@Serializable
data class User(
    val id: String,
    val displayName: String?,
    val email: String?,
    val homeCountryCode: String = "EG",
    val createdAtEpochMs: Long
)

@Serializable
data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val currency: SupportedCurrency = SupportedCurrency.EGP,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    val allowForegroundLocation: Boolean = true,
    val defaultDestinationId: String = "hurghada"
)

@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

@Serializable
data class GeoBoundingBox(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double
) {
    fun center(): GeoPoint = GeoPoint((south + north) / 2.0, (west + east) / 2.0)

    fun contains(point: GeoPoint): Boolean =
        point.latitude in south..north && point.longitude in west..east
}

@Serializable
data class Destination(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val countryCode: String,
    val regionEn: String,
    val regionAr: String,
    val center: GeoPoint,
    val boundingBox: GeoBoundingBox,
    val defaultZoom: Double = 12.0,
    val descriptionEn: String,
    val descriptionAr: String
)

@Serializable
enum class PlaceCategoryGroup {
    SHOPPING,
    FOOD_AND_DRINK,
    ATTRACTIONS,
    SERVICES,
    ACCOMMODATION,
    EXPERIENCES,
    OTHER
}

@Serializable
enum class PlaceCategory(
    val id: String,
    val group: PlaceCategoryGroup,
    val labelEn: String,
    val labelAr: String,
    val osmTags: List<String>
) {
    // Shopping
    SUPERMARKET("supermarket", PlaceCategoryGroup.SHOPPING, "Supermarkets", "سوبر ماركت", listOf("shop=supermarket")),
    GROCERY("grocery", PlaceCategoryGroup.SHOPPING, "Grocery", "بقالة", listOf("shop=convenience", "shop=greengrocer")),
    MALL("mall", PlaceCategoryGroup.SHOPPING, "Shopping Malls", "مولات تجارية", listOf("shop=mall", "shop=department_store")),
    PHARMACY("pharmacy", PlaceCategoryGroup.SHOPPING, "Pharmacies", "صيدليات", listOf("amenity=pharmacy")),
    SOUVENIR("souvenir", PlaceCategoryGroup.SHOPPING, "Souvenirs & Markets", "بازارات وهدايا", listOf("shop=gift", "amenity=marketplace")),

    // Food & drink
    RESTAURANT("restaurant", PlaceCategoryGroup.FOOD_AND_DRINK, "Restaurants", "مطاعم", listOf("amenity=restaurant")),
    CAFE("cafe", PlaceCategoryGroup.FOOD_AND_DRINK, "Cafes & Coffee", "كافيهات وقهوة", listOf("amenity=cafe")),
    BAKERY("bakery", PlaceCategoryGroup.FOOD_AND_DRINK, "Bakeries", "مخابز وحلويات", listOf("shop=bakery")),
    FAST_FOOD("fast_food", PlaceCategoryGroup.FOOD_AND_DRINK, "Fast Food", "وجبات سريعة", listOf("amenity=fast_food")),

    // Places & attractions
    BEACH("beach", PlaceCategoryGroup.ATTRACTIONS, "Beaches", "شواطئ", listOf("natural=beach", "leisure=beach_resort")),
    PARK("park", PlaceCategoryGroup.ATTRACTIONS, "Parks", "حدائق", listOf("leisure=park")),
    MUSEUM("museum", PlaceCategoryGroup.ATTRACTIONS, "Museums", "متاحف", listOf("tourism=museum")),
    HISTORICAL("historical", PlaceCategoryGroup.ATTRACTIONS, "Historical Sites", "مواقع أثرية", listOf("historic=*", "tourism=attraction")),
    ATTRACTION("attraction", PlaceCategoryGroup.ATTRACTIONS, "Attractions", "معالم سياحية", listOf("tourism=attraction", "tourism=viewpoint")),
    MARINA("marina", PlaceCategoryGroup.ATTRACTIONS, "Marinas", "مراسي يخوت", listOf("leisure=marina")),

    // Services
    HOSPITAL("hospital", PlaceCategoryGroup.SERVICES, "Hospitals & Clinics", "مستشفيات وعيادات", listOf("amenity=hospital", "amenity=clinic")),
    ATM_BANK("atm_bank", PlaceCategoryGroup.SERVICES, "ATMs & Banks", "صراف آلي وبنوك", listOf("amenity=atm", "amenity=bank")),
    FUEL("fuel", PlaceCategoryGroup.SERVICES, "Fuel Stations", "محطات وقود", listOf("amenity=fuel")),
    TRANSPORT("transport", PlaceCategoryGroup.SERVICES, "Transport & Car Rental", "مواصلات وتأجير سيارات", listOf("amenity=bus_station", "amenity=car_rental", "aeroway=aerodrome")),
    POLICE("police", PlaceCategoryGroup.SERVICES, "Police & Emergency", "شرطة وطوارئ", listOf("amenity=police")),

    // Accommodation & Experiences shortcuts
    HOTEL("hotel", PlaceCategoryGroup.ACCOMMODATION, "Hotels & Resorts", "فنادق ومنتجعات", listOf("tourism=hotel", "tourism=resort")),
    EXCURSION("excursion", PlaceCategoryGroup.EXPERIENCES, "Tours & Diving", "رحلات بحرية وغوص", listOf("tourism=information", "sport=scuba_diving", "leisure=water_park")),

    GENERAL("general", PlaceCategoryGroup.OTHER, "Places", "أماكن", emptyList());

    companion object {
        fun fromId(id: String): PlaceCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GENERAL
    }
}

@Serializable
data class PlaceProviderReference(
    val providerId: String,
    val externalId: String,
    val sourceUrl: String? = null,
    val attribution: String,
    val license: String
)

@Serializable
data class Place(
    val id: String,
    val name: String,
    val localizedNameAr: String? = null,
    val category: PlaceCategory,
    val coordinates: GeoPoint,
    val address: String? = null,
    val city: String? = null,
    val countryCode: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val openingHours: String? = null,
    val distanceMeters: Double? = null,
    val rating: Double? = null, // Nullable: never fabricated when provider lacks verified ratings
    val reviewCount: Int? = null,
    val origin: DataOrigin = DataOrigin.OPEN_GEO_DATA,
    val providerRef: PlaceProviderReference
)
