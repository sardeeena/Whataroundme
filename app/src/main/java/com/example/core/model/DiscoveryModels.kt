package com.example.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccommodationType(val labelEn: String, val labelAr: String) {
    HOTEL("Hotel", "فندق"),
    RESORT("Resort", "منتجع"),
    HOSTEL("Hostel", "نُزل شباب"),
    APARTMENT("Apartment", "شقة"),
    VACATION_RENTAL("Vacation Rental", "إيجار عطلات"),
    HOLIDAY_HOME("Holiday Home", "بيت عطلات"),
    VILLA("Villa", "فيلا"),
    GUESTHOUSE("Guesthouse", "دار ضيافة"),
    SERVICED_APARTMENT("Serviced Apartment", "شقة فندقية")
}

@Serializable
enum class Amenity(val labelEn: String, val labelAr: String) {
    SWIMMING_POOL("Swimming Pool", "مسبح"),
    BEACH_ACCESS("Beach Access", "وصول للشاطئ"),
    BREAKFAST("Breakfast", "إفطار"),
    WIFI("Wi-Fi", "واي فاي"),
    AIR_CONDITIONING("Air Conditioning", "تكييف"),
    PARKING("Parking", "موقف سيارات"),
    FAMILY_FRIENDLY("Family-friendly", "مناسب للعائلات"),
    ADULTS_ONLY("Adults-only", "للبالغين فقط"),
    ACCESSIBILITY("Wheelchair Accessible", "مجهز لذوي الهمم")
}

@Serializable
enum class AvailabilityStatus(val labelEn: String, val labelAr: String) {
    VERIFIED_AVAILABLE("Available", "متاح"),
    VERIFIED_UNAVAILABLE("Sold Out", "غير متاح"),
    REQUIRES_PARTNER_CHECK("Check live availability with partner", "تحقق من التوافر لدى الشريك")
}

@Serializable
data class AccommodationProviderReference(
    val providerId: String,
    val externalId: String,
    val partnerSearchUrl: String? = null,
    val attribution: String
)

@Serializable
data class Accommodation(
    val id: String,
    val name: String,
    val localizedNameAr: String? = null,
    val type: AccommodationType,
    val coordinates: GeoPoint,
    val address: String? = null,
    val city: String? = null,
    val countryCode: String? = null,
    val photoUrls: List<String> = emptyList(),
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val pricePerNight: Double? = null,
    val currency: String? = null,
    val pricePeriodLabel: String? = null,
    val amenities: Set<Amenity> = emptySet(),
    val availabilityStatus: AvailabilityStatus = AvailabilityStatus.REQUIRES_PARTNER_CHECK,
    val phone: String? = null,
    val website: String? = null,
    val distanceMeters: Double? = null,
    val origin: DataOrigin = DataOrigin.OPEN_GEO_DATA,
    val providerRef: AccommodationProviderReference
)

@Serializable
data class AccommodationSearchFilter(
    val destinationQuery: String = "Hurghada",
    val checkInDateIso: String? = null,
    val checkOutDateIso: String? = null,
    val adults: Int = 2,
    val children: Int = 0,
    val rooms: Int = 1,
    val minBedrooms: Int? = null,
    val maxPricePerNight: Double? = null,
    val selectedTypes: Set<AccommodationType> = emptySet(),
    val minRating: Double? = null,
    val requiredAmenities: Set<Amenity> = emptySet(),
    val boundingBox: GeoBoundingBox? = null
)

@Serializable
enum class ExperienceCategory(val id: String, val labelEn: String, val labelAr: String) {
    BOAT_TRIP("boat_trip", "Boat Trips", "رحلات بحرية"),
    ISLAND_EXCURSION("island", "Island Excursions", "رحلات الجزر"),
    SNORKELING("snorkeling", "Snorkeling", "سنوركلينج"),
    SCUBA_DIVING("diving", "Scuba Diving", "غوص"),
    DOLPHIN_WATCHING("dolphin", "Dolphin Watching", "مشاهدة الدلافين"),
    DESERT_SAFARI("safari", "Desert Safari", "سفاري صحراوي"),
    QUAD_BIKING("quad", "Quad Biking", "دراجات رباعية"),
    JEEP_SAFARI("jeep", "Jeep Safari", "سفاري جيب"),
    HORSE_RIDING("horse", "Horse Riding", "ركوب الخيل"),
    CAMEL_RIDING("camel", "Camel Riding", "ركوب الجمال"),
    HISTORICAL_TOUR("historical", "Historical Tours", "جولات تاريخية"),
    CITY_TOUR("city_tour", "City Tours", "جولات المدينة"),
    PRIVATE_TOUR("private_tour", "Private Tours", "جولات خاصة"),
    WATER_SPORTS("water_sports", "Water Sports", "رياضات مائية"),
    FISHING("fishing", "Fishing Trips", "رحلات صيد"),
    FAMILY_ACTIVITY("family", "Family Activities", "أنشطة عائلية"),
    AIRPORT_TRANSFER("airport_transfer", "Airport Transfers", "توصيل المطار"),
    PRIVATE_TRANSFER("private_transfer", "Private Transfers", "انتقالات خاصة")
}

@Serializable
data class Operator(
    val id: String,
    val name: String,
    val phone: String? = null,
    val whatsapp: String? = null,
    val website: String? = null,
    val email: String? = null,
    val verifiedPartner: Boolean = false
)

@Serializable
data class ExperienceProviderReference(
    val providerId: String,
    val externalId: String,
    val externalSearchUrl: String? = null,
    val attribution: String
)

@Serializable
data class Experience(
    val id: String,
    val title: String,
    val localizedTitleAr: String? = null,
    val description: String? = null,
    val category: ExperienceCategory,
    val operator: Operator,
    val photoUrls: List<String> = emptyList(),
    val locationName: String,
    val meetingPoint: String? = null,
    val coordinates: GeoPoint,
    val durationLabel: String? = null,
    val availableLanguages: List<String> = emptyList(),
    val priceAmount: Double? = null,
    val currency: String? = null,
    val inclusions: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val ageRestriction: String? = null,
    val availabilityStatus: AvailabilityStatus = AvailabilityStatus.REQUIRES_PARTNER_CHECK,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val origin: DataOrigin = DataOrigin.OPEN_GEO_DATA,
    val providerRef: ExperienceProviderReference
)
