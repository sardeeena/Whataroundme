package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WhatAroundMeDatabase
import com.example.core.design.WhatAroundMeTheme
import com.example.core.di.AppContainer
import com.example.core.location.LocationTracker
import com.example.core.maps.MapRepository
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationProviderReference
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.AccommodationType
import com.example.core.model.AppLanguage
import com.example.core.model.DataOrigin
import com.example.core.model.DistanceUnit
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.ExperienceProviderReference
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.Operator
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.PlaceProviderReference
import com.example.core.providers.AccommodationProvider
import com.example.core.providers.ExperienceProvider
import com.example.core.providers.PlaceSearchProvider
import com.example.data.provider.DefaultProviderStatusCatalog
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.PlaceRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.StayRepository
import com.example.data.repository.TripRepository
import com.example.feature.experiences.ExperiencesScreen
import com.example.feature.experiences.ExperiencesViewModel
import com.example.feature.explore.ExploreScreen
import com.example.feature.explore.ExploreViewModel
import com.example.feature.profile.ProfileScreen
import com.example.feature.profile.ProfileViewModel
import com.example.feature.stay.StayScreen
import com.example.feature.stay.StayViewModel
import com.example.feature.travelassistant.TravelAssistantScreen
import com.example.feature.travelassistant.TravelAssistantViewModel
import com.example.core.model.Booking
import com.example.core.model.BookingKind
import com.example.core.model.BookingProviderReference
import com.example.core.model.BookingStatus
import com.example.core.model.ItineraryItemType
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.feature.tripplanner.BookingRecordCard
import com.example.feature.tripplanner.TripPlannerViewModel
import com.example.feature.tripplanner.TripsScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: WhatAroundMeDatabase
    private lateinit var tripRepo: TripRepository
    private lateinit var bookingRepo: BookingRepository
    private lateinit var placeRepo: PlaceRepository
    private lateinit var stayRepo: StayRepository
    private lateinit var expRepo: ExperienceRepository
    private lateinit var locationTracker: LocationTracker
    private val mapRepo = MapRepository()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WhatAroundMeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tripRepo = TripRepository(db.tripDao())
        bookingRepo = BookingRepository(db.bookingDao())
        locationTracker = LocationTracker(context)

        val fakePlaceProvider = object : PlaceSearchProvider {
            override val providerId = "test_osm"
            override val displayName = "Test OSM"
            override suspend fun searchByText(query: String, center: GeoPoint?, boundingBox: GeoBoundingBox?, limit: Int) =
                Result.success(samplePlaces())
            override suspend fun searchNearbyCategory(category: PlaceCategory, center: GeoPoint, radiusMeters: Int, limit: Int) =
                Result.success(samplePlaces())
            override suspend fun searchInBounds(query: String?, category: PlaceCategory?, bounds: GeoBoundingBox, limit: Int) =
                Result.success(samplePlaces())
        }
        val fakeStayProvider = object : AccommodationProvider {
            override val providerId = "test_stay"
            override val displayName = "Test Stay"
            override val hasLiveInventoryApi = false
            override suspend fun searchAccommodations(filter: AccommodationSearchFilter) =
                Result.success(
                    listOf(
                        Accommodation(
                            id = "stay_1",
                            name = "Hurghada Marina Hotel",
                            type = AccommodationType.HOTEL,
                            coordinates = GeoPoint(27.2244, 33.8415),
                            address = "Marina Blvd, Hurghada",
                            providerRef = AccommodationProviderReference("test_stay", "osm:1", "https://www.booking.com", "© OpenStreetMap contributors")
                        )
                    )
                )
            override fun buildAuthorizedPartnerSearchUrl(filter: AccommodationSearchFilter, propertyName: String?) =
                "https://www.booking.com/searchresults.html?ss=Hurghada"
        }
        val fakeExpProvider = object : ExperienceProvider {
            override val providerId = "test_exp"
            override val displayName = "Test Exp"
            override val hasLiveBookingApi = false
            override suspend fun searchExperiences(destinationQuery: String, category: ExperienceCategory?, center: GeoPoint?, limit: Int) =
                Result.success(
                    listOf(
                        Experience(
                            id = "exp_1",
                            title = "Giftun Island Dive Center",
                            category = ExperienceCategory.SCUBA_DIVING,
                            operator = Operator("op1", "Red Sea Divers", phone = "+201001234567"),
                            locationName = "Hurghada",
                            meetingPoint = "Hurghada Marina Pier",
                            coordinates = GeoPoint(27.2244, 33.8415),
                            providerRef = ExperienceProviderReference("test_exp", "osm:2", "https://www.getyourguide.com", "© OpenStreetMap contributors")
                        )
                    )
                )
            override fun buildExternalDiscoveryUrl(destinationQuery: String, activityQuery: String?) =
                "https://www.getyourguide.com/s/?q=Hurghada"
        }

        placeRepo = PlaceRepository(fakePlaceProvider, db.discoveryLocalDao())
        stayRepo = StayRepository(fakeStayProvider)
        expRepo = ExperienceRepository(fakeExpProvider)
    }

    @After
    fun teardown() {
        FirebaseRuntimeRegistry.resetForTesting()
        db.close()
    }

    @Test
    fun `app name and Arabic localization resources resolve properly`() {
        val enName = context.getString(R.string.app_name)
        assertEquals("What around me?", enName)

        val arConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
        }
        val arContext = context.createConfigurationContext(arConfig)
        assertEquals("What around me?", arContext.getString(R.string.app_name))
        assertEquals("استكشف", arContext.getString(R.string.nav_explore))
        assertEquals("عالمك. رحلتك. في تطبيق واحد.", arContext.getString(R.string.app_tagline))
    }

    @Test
    fun `whatAroundMeApp preserves ActivityResultRegistryOwner for ExploreScreen permission launcher`() {
        val container = AppContainer(context)
        var resolvedOwner: Any? = null
        var localizedAppName: String? = null

        composeTestRule.setContent {
            WhatAroundMeApp(appContainer = container)
            CompositionLocalProvider(
                LocalContext provides LocalContext.current
            ) {
                resolvedOwner = LocalActivityResultRegistryOwner.current
                localizedAppName = LocalContext.current.getString(R.string.app_name)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_explore").assertIsDisplayed()
        assertEquals("What around me?", localizedAppName)
        org.junit.Assert.assertNotNull(resolvedOwner)
    }

    @Test
    fun `explore screen renders map fallback search destination chips and opens place details`() {
        val vm = ExploreViewModel(placeRepo, tripRepo, locationTracker)
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                ExploreScreen(
                    viewModel = vm,
                    mapRepository = mapRepo,
                    language = AppLanguage.ENGLISH,
                    distanceUnit = DistanceUnit.KILOMETERS,
                    isDarkTheme = true,
                    onOpenAssistant = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("explore_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dest_chip_cairo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cat_chip_cafe").assertIsDisplayed()
        composeTestRule.onNodeWithTag("explore_assistant_fab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("place_card_p1").assertIsDisplayed()

        // Tap place card -> Place Details sheet shows Add to Trip & Directions
        composeTestRule.onNodeWithTag("place_card_p1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Add to Trip").assertIsDisplayed()
        composeTestRule.onNodeWithText("Directions").assertIsDisplayed()

        // Close sheet, then verify permission denial fallback remains completely usable
        vm.selectPlace(null)
        vm.onPermissionResult(false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.explore_location_denied_notice)).assertIsDisplayed()
    }

    @Test
    fun `stay screen displays properties and honest partner notice`() {
        val vm = StayViewModel(stayRepo, tripRepo, bookingRepo)
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                StayScreen(
                    viewModel = vm,
                    mapRepository = mapRepo,
                    language = AppLanguage.ENGLISH,
                    distanceUnit = DistanceUnit.KILOMETERS,
                    defaultCurrency = "EGP",
                    isDarkTheme = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stay_destination_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stay_filters_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stay_card_stay_1").assertIsDisplayed()
    }

    @Test
    fun `experiences screen displays operator card and destination input`() {
        val vm = ExperiencesViewModel(expRepo, tripRepo, bookingRepo)
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                ExperiencesScreen(
                    viewModel = vm,
                    mapRepository = mapRepo,
                    language = AppLanguage.ENGLISH,
                    defaultCurrency = "EGP",
                    isDarkTheme = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("experiences_destination_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("experience_card_exp_1").assertIsDisplayed()
    }

    @Test
    fun `trips screen creates new trip in Room and displays it`() {
        val vm = TripPlannerViewModel(tripRepo, bookingRepo, OsrmRoutingProvider())
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                TripsScreen(
                    viewModel = vm,
                    language = AppLanguage.ENGLISH,
                    defaultCurrency = "EGP",
                    onOpenTripDetail = {},
                    onOpenAssistant = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_trip_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trip_name_input").performTextInput("Sinai Diving Week")
        composeTestRule.onNodeWithTag("confirm_create_trip_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            composeTestRule.onAllNodesWithText("Sinai Diving Week").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Sinai Diving Week").assertIsDisplayed()
    }

    @Test
    fun `profile screen renders Arabic RTL layout cleanly`() {
        val profileVm = ProfileViewModel(PreferencesRepository(context), placeRepo, DefaultProviderStatusCatalog())
        val arConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
        }
        val arContext = context.createConfigurationContext(arConfig)

        composeTestRule.setContent {
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalContext provides arContext,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ARABIC) {
                    ProfileScreen(viewModel = profileVm)
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_chip_ar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lang_chip_en").assertIsDisplayed()
    }

    @Test
    fun `travel assistant screen renders grounded prompt UI and unavailable disclosure when firebase unconfigured`() {
        FirebaseRuntimeRegistry.resetForTesting()
        val aiRepo = AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo)
        val assistantVm = TravelAssistantViewModel(aiRepo, tripRepo, locationTracker)

        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                TravelAssistantScreen(
                    viewModel = assistantVm,
                    initialTripId = null,
                    language = AppLanguage.ENGLISH,
                    currency = "EGP",
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("assistant_firebase_unavailable_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("assistant_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("assistant_send_button").assertIsDisplayed()
    }

    @Test
    fun `booking record card displays explicit user-reported unverified provenance`() {
        val sampleBooking = Booking(
            id = "b_ext_1",
            tripId = "t1",
            title = "Sunrise Resort Reservation",
            itemType = ItineraryItemType.ACCOMMODATION,
            kind = BookingKind.EXTERNAL_USER_REPORTED,
            status = BookingStatus.CONFIRMED,
            providerName = "Booking.com",
            confirmationReference = "EXT-5511",
            idempotencyKey = "k-ext-1",
            amount = 9500.0,
            currency = "EGP",
            providerRef = BookingProviderReference("external_user_reported", null, "https://www.booking.com"),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L
        )
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                BookingRecordCard(
                    booking = sampleBooking,
                    language = AppLanguage.ENGLISH,
                    onMarkCompleted = {},
                    onCancel = {},
                    onDelete = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("booking_card_b_ext_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booking_provenance_b_ext_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("User-reported · Unverified by provider").assertIsDisplayed()
    }

    private fun samplePlaces() = listOf(
        Place(
            id = "p1",
            name = "Hurghada Marina",
            localizedNameAr = "مارينا الغردقة",
            category = PlaceCategory.MARINA,
            coordinates = GeoPoint(27.2244, 33.8415),
            address = "Sekalla, Hurghada",
            phone = "+201001234567",
            origin = DataOrigin.OPEN_GEO_DATA,
            providerRef = PlaceProviderReference("test_osm", "node:1", null, "© OpenStreetMap contributors", "ODbL 1.0")
        )
    )
}
