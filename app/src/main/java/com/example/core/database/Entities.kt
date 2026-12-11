package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val name: String,
    val startDateIso: String,
    val endDateIso: String,
    val adults: Int,
    val children: Int,
    val totalBudget: Double,
    val currency: String,
    val preferences: String,
    val notes: String,
    val coverImageUri: String?,
    val isArchived: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "trip_destinations",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TripDestinationEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val name: String,
    val latitude: Double?,
    val longitude: Double?,
    val sortOrder: Int
)

@Entity(
    tableName = "trip_days",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TripDayEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val dayNumber: Int,
    val dateIso: String,
    val title: String
)

@Entity(
    tableName = "itinerary_items",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TripDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["dayId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("dayId")]
)
data class ItineraryItemEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val dayId: String,
    val title: String,
    val type: String,
    val startTimeMinutes: Int?,
    val endTimeMinutes: Int?,
    val latitude: Double?,
    val longitude: Double?,
    val address: String?,
    val meetingPoint: String?,
    val openingHours: String?,
    val notes: String,
    val estimatedCost: Double?,
    val currency: String,
    val providerId: String?,
    val externalPlaceId: String?,
    val sortOrder: Int,
    val origin: String
)

@Entity(
    tableName = "trip_expenses",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TripExpenseEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val title: String,
    val category: String,
    val kind: String,
    val amount: Double,
    val currency: String,
    val linkedBookingId: String?,
    val notes: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "bookings",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("tripId"), Index(value = ["idempotencyKey"], unique = true)]
)
data class BookingEntity(
    @PrimaryKey val id: String,
    val tripId: String?,
    val title: String,
    val itemType: String,
    val kind: String,
    val status: String,
    val providerName: String,
    val confirmationReference: String?,
    val idempotencyKey: String,
    val amount: Double?,
    val taxesAndFees: Double?,
    val currency: String,
    val checkInOrStartIso: String?,
    val checkOutOrEndIso: String?,
    val guestOrParticipantSummary: String?,
    val cancellationDetails: String?,
    val notes: String,
    val providerId: String,
    val providerBookingId: String?,
    val externalUrl: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "travel_notes",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TravelNoteEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val title: String,
    val content: String,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "travel_companions",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TravelCompanionEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val name: String,
    val isChild: Boolean
)

@Entity(tableName = "favorites", indices = [Index(value = ["targetId", "targetType"], unique = true)])
data class FavoriteEntity(
    @PrimaryKey val id: String,
    val targetId: String,
    val targetType: String,
    val title: String,
    val subtitle: String?,
    val latitude: Double,
    val longitude: Double,
    val providerId: String,
    val savedAtEpochMs: Long
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val id: String,
    val query: String,
    val categoryId: String?,
    val destinationLabel: String?,
    val searchedAtEpochMs: Long
)

@Entity(tableName = "recent_views", indices = [Index(value = ["targetId", "targetType"], unique = true)])
data class RecentViewEntity(
    @PrimaryKey val id: String,
    val targetId: String,
    val targetType: String,
    val title: String,
    val subtitle: String?,
    val latitude: Double,
    val longitude: Double,
    val viewedAtEpochMs: Long
)

@Entity(tableName = "cached_places")
data class CachedPlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val localizedNameAr: String?,
    val categoryId: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val city: String?,
    val countryCode: String?,
    val phone: String?,
    val website: String?,
    val openingHours: String?,
    val providerId: String,
    val externalId: String,
    val sourceUrl: String?,
    val attribution: String,
    val license: String,
    val cachedAtEpochMs: Long
)
