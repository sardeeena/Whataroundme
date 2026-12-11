package com.example.core.di

import android.content.Context
import com.example.core.database.WhatAroundMeDatabase
import com.example.core.location.LocationTracker
import com.example.core.maps.MapRepository
import com.example.core.maps.OpenFreeMapTileProvider
import com.example.data.provider.DefaultProviderStatusCatalog
import com.example.data.provider.HonestAccommodationProvider
import com.example.data.provider.HonestExperienceProvider
import com.example.data.provider.OsmDiscoveryProvider
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.PlaceRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.StayRepository
import com.example.data.repository.TripRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: WhatAroundMeDatabase by lazy { WhatAroundMeDatabase.getInstance(appContext) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(appContext) }
    val locationTracker: LocationTracker by lazy { LocationTracker(appContext) }

    val mapRepository: MapRepository by lazy { MapRepository(OpenFreeMapTileProvider()) }
    val osmDiscoveryProvider: OsmDiscoveryProvider by lazy { OsmDiscoveryProvider() }
    val routingProvider: OsrmRoutingProvider by lazy { OsrmRoutingProvider() }
    val accommodationProvider: HonestAccommodationProvider by lazy { HonestAccommodationProvider(osmDiscoveryProvider) }
    val experienceProvider: HonestExperienceProvider by lazy { HonestExperienceProvider(osmDiscoveryProvider) }
    val providerStatusCatalog: DefaultProviderStatusCatalog by lazy { DefaultProviderStatusCatalog() }

    val placeRepository: PlaceRepository by lazy {
        PlaceRepository(osmDiscoveryProvider, database.discoveryLocalDao())
    }
    val stayRepository: StayRepository by lazy { StayRepository(accommodationProvider) }
    val experienceRepository: ExperienceRepository by lazy { ExperienceRepository(experienceProvider) }
    val tripRepository: TripRepository by lazy { TripRepository(database.tripDao()) }
    val bookingRepository: BookingRepository by lazy { BookingRepository(database.bookingDao()) }
    val aiAssistantRepository: AiTravelAssistantRepository by lazy {
        AiTravelAssistantRepository(
            placeRepository = placeRepository,
            stayRepository = stayRepository,
            experienceRepository = experienceRepository,
            routingProvider = routingProvider,
            tripRepository = tripRepository
        )
    }
}
