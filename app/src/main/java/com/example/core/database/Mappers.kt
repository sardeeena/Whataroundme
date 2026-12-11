package com.example.core.database

import com.example.core.model.Booking
import com.example.core.model.BookingKind
import com.example.core.model.BookingProviderReference
import com.example.core.model.BookingStatus
import com.example.core.model.DataOrigin
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.Favorite
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.PlaceProviderReference
import com.example.core.model.RecentView
import com.example.core.model.SearchHistory
import com.example.core.model.TravelCompanion
import com.example.core.model.TravelNote
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.model.TripDestination
import com.example.core.model.TripExpense

fun TripEntity.toDomain(): Trip = Trip(
    id = id,
    name = name,
    startDateIso = startDateIso,
    endDateIso = endDateIso,
    adults = adults,
    children = children,
    totalBudget = totalBudget,
    currency = currency,
    preferences = preferences,
    notes = notes,
    coverImageUri = coverImageUri,
    isArchived = isArchived,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun Trip.toEntity(): TripEntity = TripEntity(
    id = id,
    name = name,
    startDateIso = startDateIso,
    endDateIso = endDateIso,
    adults = adults,
    children = children,
    totalBudget = totalBudget,
    currency = currency,
    preferences = preferences,
    notes = notes,
    coverImageUri = coverImageUri,
    isArchived = isArchived,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun TripDestinationEntity.toDomain(): TripDestination = TripDestination(
    id = id,
    tripId = tripId,
    name = name,
    latitude = latitude,
    longitude = longitude,
    sortOrder = sortOrder
)

fun TripDestination.toEntity(): TripDestinationEntity = TripDestinationEntity(
    id = id,
    tripId = tripId,
    name = name,
    latitude = latitude,
    longitude = longitude,
    sortOrder = sortOrder
)

fun TripDayEntity.toDomain(): TripDay = TripDay(
    id = id,
    tripId = tripId,
    dayNumber = dayNumber,
    dateIso = dateIso,
    title = title
)

fun TripDay.toEntity(): TripDayEntity = TripDayEntity(
    id = id,
    tripId = tripId,
    dayNumber = dayNumber,
    dateIso = dateIso,
    title = title
)

fun ItineraryItemEntity.toDomain(): ItineraryItem = ItineraryItem(
    id = id,
    tripId = tripId,
    dayId = dayId,
    title = title,
    type = runCatching { ItineraryItemType.valueOf(type) }.getOrDefault(ItineraryItemType.ACTIVITY),
    startTimeMinutes = startTimeMinutes,
    endTimeMinutes = endTimeMinutes,
    latitude = latitude,
    longitude = longitude,
    address = address,
    meetingPoint = meetingPoint,
    openingHours = openingHours,
    notes = notes,
    estimatedCost = estimatedCost,
    currency = currency,
    providerId = providerId,
    externalPlaceId = externalPlaceId,
    sortOrder = sortOrder,
    origin = runCatching { DataOrigin.valueOf(origin) }.getOrDefault(DataOrigin.USER_REPORTED)
)

fun ItineraryItem.toEntity(): ItineraryItemEntity = ItineraryItemEntity(
    id = id,
    tripId = tripId,
    dayId = dayId,
    title = title,
    type = type.name,
    startTimeMinutes = startTimeMinutes,
    endTimeMinutes = endTimeMinutes,
    latitude = latitude,
    longitude = longitude,
    address = address,
    meetingPoint = meetingPoint,
    openingHours = openingHours,
    notes = notes,
    estimatedCost = estimatedCost,
    currency = currency,
    providerId = providerId,
    externalPlaceId = externalPlaceId,
    sortOrder = sortOrder,
    origin = origin.name
)

fun TripExpenseEntity.toDomain(): TripExpense = TripExpense(
    id = id,
    tripId = tripId,
    title = title,
    category = runCatching { ExpenseCategory.valueOf(category) }.getOrDefault(ExpenseCategory.OTHER),
    kind = runCatching { ExpenseKind.valueOf(kind) }.getOrDefault(ExpenseKind.ESTIMATED),
    amount = amount,
    currency = currency,
    linkedBookingId = linkedBookingId,
    notes = notes,
    createdAtEpochMs = createdAtEpochMs
)

fun TripExpense.toEntity(): TripExpenseEntity = TripExpenseEntity(
    id = id,
    tripId = tripId,
    title = title,
    category = category.name,
    kind = kind.name,
    amount = amount,
    currency = currency,
    linkedBookingId = linkedBookingId,
    notes = notes,
    createdAtEpochMs = createdAtEpochMs
)

fun BookingEntity.toDomain(): Booking = Booking(
    id = id,
    tripId = tripId,
    title = title,
    itemType = runCatching { ItineraryItemType.valueOf(itemType) }.getOrDefault(ItineraryItemType.ACCOMMODATION),
    kind = runCatching { BookingKind.valueOf(kind) }.getOrDefault(BookingKind.EXTERNAL_USER_REPORTED),
    status = runCatching { BookingStatus.valueOf(status) }.getOrDefault(BookingStatus.DRAFT),
    providerName = providerName,
    confirmationReference = confirmationReference,
    idempotencyKey = idempotencyKey,
    amount = amount,
    taxesAndFees = taxesAndFees,
    currency = currency,
    checkInOrStartIso = checkInOrStartIso,
    checkOutOrEndIso = checkOutOrEndIso,
    guestOrParticipantSummary = guestOrParticipantSummary,
    cancellationDetails = cancellationDetails,
    notes = notes,
    providerRef = BookingProviderReference(
        providerId = providerId,
        providerBookingId = providerBookingId,
        externalUrl = externalUrl
    ),
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun Booking.toEntity(): BookingEntity = BookingEntity(
    id = id,
    tripId = tripId,
    title = title,
    itemType = itemType.name,
    kind = kind.name,
    status = status.name,
    providerName = providerName,
    confirmationReference = confirmationReference,
    idempotencyKey = idempotencyKey,
    amount = amount,
    taxesAndFees = taxesAndFees,
    currency = currency,
    checkInOrStartIso = checkInOrStartIso,
    checkOutOrEndIso = checkOutOrEndIso,
    guestOrParticipantSummary = guestOrParticipantSummary,
    cancellationDetails = cancellationDetails,
    notes = notes,
    providerId = providerRef.providerId,
    providerBookingId = providerRef.providerBookingId,
    externalUrl = providerRef.externalUrl,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun TravelNoteEntity.toDomain() = TravelNote(id, tripId, title, content, updatedAtEpochMs)
fun TravelNote.toEntity() = TravelNoteEntity(id, tripId, title, content, updatedAtEpochMs)

fun TravelCompanionEntity.toDomain() = TravelCompanion(id, tripId, name, isChild)
fun TravelCompanion.toEntity() = TravelCompanionEntity(id, tripId, name, isChild)

fun FavoriteEntity.toDomain() = Favorite(id, targetId, targetType, title, subtitle, latitude, longitude, providerId, savedAtEpochMs)
fun Favorite.toEntity() = FavoriteEntity(id, targetId, targetType, title, subtitle, latitude, longitude, providerId, savedAtEpochMs)

fun SearchHistoryEntity.toDomain() = SearchHistory(id, query, categoryId, destinationLabel, searchedAtEpochMs)
fun SearchHistory.toEntity() = SearchHistoryEntity(id, query, categoryId, destinationLabel, searchedAtEpochMs)

fun RecentViewEntity.toDomain() = RecentView(id, targetId, targetType, title, subtitle, latitude, longitude, viewedAtEpochMs)
fun RecentView.toEntity() = RecentViewEntity(id, targetId, targetType, title, subtitle, latitude, longitude, viewedAtEpochMs)

fun CachedPlaceEntity.toDomain() = Place(
    id = id,
    name = name,
    localizedNameAr = localizedNameAr,
    category = PlaceCategory.fromId(categoryId),
    coordinates = GeoPoint(latitude, longitude),
    address = address,
    city = city,
    countryCode = countryCode,
    phone = phone,
    website = website,
    openingHours = openingHours,
    distanceMeters = null,
    rating = null,
    reviewCount = null,
    origin = DataOrigin.OPEN_GEO_DATA,
    providerRef = PlaceProviderReference(providerId, externalId, sourceUrl, attribution, license)
)

fun Place.toCachedEntity(nowMs: Long = System.currentTimeMillis()) = CachedPlaceEntity(
    id = id,
    name = name,
    localizedNameAr = localizedNameAr,
    categoryId = category.id,
    latitude = coordinates.latitude,
    longitude = coordinates.longitude,
    address = address,
    city = city,
    countryCode = countryCode,
    phone = phone,
    website = website,
    openingHours = openingHours,
    providerId = providerRef.providerId,
    externalId = providerRef.externalId,
    sourceUrl = providerRef.sourceUrl,
    attribution = providerRef.attribution,
    license = providerRef.license,
    cachedAtEpochMs = nowMs
)
