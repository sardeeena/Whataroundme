package com.example.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TripStatus {
    UPCOMING,
    ACTIVE,
    COMPLETED,
    ARCHIVED
}

@Serializable
enum class ItineraryItemType(val labelEn: String, val labelAr: String) {
    ACCOMMODATION("Accommodation", "إقامة"),
    RESTAURANT("Restaurant", "مطعم"),
    ACTIVITY("Activity", "نشاط"),
    EXCURSION("Excursion", "رحلة سياحية"),
    ATTRACTION("Attraction", "معلم سياحي"),
    TRANSPORTATION("Transportation", "مواصلات"),
    REST("Rest Period", "وقت راحة"),
    NOTE("Personal Note", "ملاحظة شخصية"),
    SCHEDULED_EVENT("Scheduled Event", "حدث مجدول")
}

@Serializable
enum class ExpenseCategory(val labelEn: String, val labelAr: String) {
    ACCOMMODATION("Accommodation", "الإقامة"),
    ACTIVITIES("Activities", "الأنشطة"),
    FOOD("Food & Drink", "الطعام والشراب"),
    TRANSPORTATION("Transportation", "المواصلات"),
    SHOPPING("Shopping", "التسوق"),
    OTHER("Other", "أخرى")
}

@Serializable
enum class ExpenseKind(val labelEn: String, val labelAr: String) {
    ESTIMATED("Estimated", "تقديري"),
    CONFIRMED("Confirmed Price", "سعر مؤكد"),
    ACTUAL("Actual Expense", "مصروف فعلي")
}

@Serializable
enum class BookingStatus {
    DRAFT,
    PENDING,
    CONFIRMED,
    CANCELLED,
    FAILED,
    COMPLETED;

    fun canTransitionTo(next: BookingStatus): Boolean = when (this) {
        DRAFT -> next in setOf(PENDING, CONFIRMED, CANCELLED, FAILED)
        PENDING -> next in setOf(CONFIRMED, CANCELLED, FAILED)
        CONFIRMED -> next in setOf(COMPLETED, CANCELLED)
        CANCELLED -> false
        FAILED -> next in setOf(DRAFT, PENDING)
        COMPLETED -> false
    }

    fun label(isArabic: Boolean): String = when (this) {
        DRAFT -> if (isArabic) "مسودة" else "Draft"
        PENDING -> if (isArabic) "قيد الانتظار" else "Pending"
        CONFIRMED -> if (isArabic) "مؤكد" else "Confirmed"
        CANCELLED -> if (isArabic) "ملغى" else "Cancelled"
        FAILED -> if (isArabic) "فشل" else "Failed"
        COMPLETED -> if (isArabic) "مكتمل" else "Completed"
    }
}

@Serializable
enum class BookingKind {
    EXTERNAL_USER_REPORTED,
    INTEGRATED_PROVIDER
}

@Serializable
data class Trip(
    val id: String,
    val name: String,
    val startDateIso: String,
    val endDateIso: String,
    val adults: Int = 2,
    val children: Int = 0,
    val totalBudget: Double = 0.0,
    val currency: String = "EGP",
    val preferences: String = "",
    val notes: String = "",
    val coverImageUri: String? = null,
    val isArchived: Boolean = false,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
) {
    val totalTravelers: Int get() = (adults + children).coerceAtLeast(1)
}

@Serializable
data class TripDestination(
    val id: String,
    val tripId: String,
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sortOrder: Int = 0
)

@Serializable
data class TripDay(
    val id: String,
    val tripId: String,
    val dayNumber: Int,
    val dateIso: String,
    val title: String = ""
)

@Serializable
data class ItineraryItem(
    val id: String,
    val tripId: String,
    val dayId: String,
    val title: String,
    val type: ItineraryItemType,
    val startTimeMinutes: Int? = null, // Minutes from midnight (0..1439)
    val endTimeMinutes: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val meetingPoint: String? = null,
    val openingHours: String? = null,
    val notes: String = "",
    val estimatedCost: Double? = null,
    val currency: String = "EGP",
    val providerId: String? = null,
    val externalPlaceId: String? = null,
    val sortOrder: Int = 0,
    val origin: DataOrigin = DataOrigin.USER_REPORTED
)

@Serializable
data class TripExpense(
    val id: String,
    val tripId: String,
    val title: String,
    val category: ExpenseCategory,
    val kind: ExpenseKind,
    val amount: Double,
    val currency: String = "EGP",
    val linkedBookingId: String? = null,
    val notes: String = "",
    val createdAtEpochMs: Long
)

@Serializable
data class BookingProviderReference(
    val providerId: String,
    val providerBookingId: String? = null,
    val externalUrl: String? = null
)

@Serializable
data class Booking(
    val id: String,
    val tripId: String?,
    val title: String,
    val itemType: ItineraryItemType,
    val kind: BookingKind,
    val status: BookingStatus,
    val providerName: String,
    val confirmationReference: String? = null,
    val idempotencyKey: String,
    val amount: Double? = null,
    val taxesAndFees: Double? = null,
    val currency: String = "EGP",
    val checkInOrStartIso: String? = null,
    val checkOutOrEndIso: String? = null,
    val guestOrParticipantSummary: String? = null,
    val cancellationDetails: String? = null,
    val notes: String = "",
    val providerRef: BookingProviderReference,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
) {
    val isProviderVerified: Boolean
        get() = kind == BookingKind.INTEGRATED_PROVIDER &&
            (status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED)

    fun provenanceLabel(isArabic: Boolean): String = when (kind) {
        BookingKind.EXTERNAL_USER_REPORTED ->
            if (isArabic) "مُبلّغ عنه من المستخدم · غير موثق من المزود"
            else "User-reported · Unverified by provider"
        BookingKind.INTEGRATED_PROVIDER ->
            if (isArabic) "سجل مزود مدمج"
            else "Integrated provider record"
    }
}

@Serializable
data class TravelNote(
    val id: String,
    val tripId: String,
    val title: String,
    val content: String,
    val updatedAtEpochMs: Long
)

@Serializable
data class TravelCompanion(
    val id: String,
    val tripId: String,
    val name: String,
    val isChild: Boolean = false
)

@Serializable
data class Favorite(
    val id: String,
    val targetId: String,
    val targetType: String, // PLACE, ACCOMMODATION, EXPERIENCE
    val title: String,
    val subtitle: String?,
    val latitude: Double,
    val longitude: Double,
    val providerId: String,
    val savedAtEpochMs: Long
)

@Serializable
data class SearchHistory(
    val id: String,
    val query: String,
    val categoryId: String? = null,
    val destinationLabel: String? = null,
    val searchedAtEpochMs: Long
)

@Serializable
data class RecentView(
    val id: String,
    val targetId: String,
    val targetType: String,
    val title: String,
    val subtitle: String?,
    val latitude: Double,
    val longitude: Double,
    val viewedAtEpochMs: Long
)

@Serializable
data class UserSubmission(
    val id: String,
    val title: String,
    val categoryId: String,
    val latitude: Double,
    val longitude: Double,
    val notes: String,
    val createdAtEpochMs: Long
)

@Serializable
data class ProviderConfiguration(
    val providerId: String,
    val displayName: String,
    val category: String,
    val isEnabled: Boolean,
    val isConfigured: Boolean,
    val requiresCommercialCredentials: Boolean,
    val attributionRequired: String,
    val statusNote: String
)

@Serializable
data class BudgetSummary(
    val currency: String,
    val totalBudget: Double,
    val estimatedTotal: Double,
    val confirmedTotal: Double,
    val actualTotal: Double,
    val remainingBudget: Double,
    val perPersonEstimated: Double
)

@Serializable
enum class ConflictSeverity {
    WARNING,
    CRITICAL
}

@Serializable
data class ItineraryConflict(
    val id: String,
    val dayNumber: Int,
    val severity: ConflictSeverity,
    val titleEn: String,
    val titleAr: String,
    val detailEn: String,
    val detailAr: String
)

@Serializable
data class RouteSummary(
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val polylinePoints: List<GeoPoint>,
    val providerName: String,
    val isEstimatedFallback: Boolean
)
