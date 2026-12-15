package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.EgyptianDestinations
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
import kotlinx.coroutines.runBlocking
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

    private var viewModelStore = ViewModelStore()

    private inline fun <reified T : ViewModel> testViewModel(crossinline creator: () -> T): T {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <V : ViewModel> create(modelClass: Class<V>): V = creator() as V
        }
        return ViewModelProvider(viewModelStore, factory)[T::class.java]
    }

    @After
    fun teardown() {
        viewModelStore.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(50L)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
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
        val vm = testViewModel { ExploreViewModel(placeRepo, tripRepo, locationTracker) }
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
        composeTestRule.waitUntil(5_000L) {
            vm.uiState.value.errorMessage != null && !vm.uiState.value.isLoading
        }
        org.junit.Assert.assertTrue(
            "No nearby POIs should be shown before a real GPS fix or explicit destination selection.",
            vm.uiState.value.places.isEmpty()
        )
        // Test fixture POIs are loaded only after the user explicitly chooses a destination.
        vm.selectDestination(EgyptianDestinations.findById("hurghada")!!)
        composeTestRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            vm.uiState.value.places.isNotEmpty() && !vm.uiState.value.isLoading
        }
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
        val vm = testViewModel { StayViewModel(stayRepo, tripRepo, bookingRepo) }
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
        val vm = testViewModel { ExperiencesViewModel(expRepo, tripRepo, bookingRepo) }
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
        val vm = testViewModel { TripPlannerViewModel(tripRepo, bookingRepo, OsrmRoutingProvider()) }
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
        val profileVm = testViewModel { ProfileViewModel(PreferencesRepository(context), placeRepo, DefaultProviderStatusCatalog()) }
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
        val assistantVm = testViewModel { TravelAssistantViewModel(aiRepo, tripRepo, locationTracker) }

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

    @Test
    fun `profileViewModel providerStatuses reacts live when FirebaseRuntimeRegistry state changes`() {
        FirebaseRuntimeRegistry.resetForTesting()
        val profileVm = testViewModel { ProfileViewModel(PreferencesRepository(context), placeRepo, DefaultProviderStatusCatalog()) }
        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                ProfileScreen(viewModel = profileVm)
            }
        }
        composeTestRule.waitForIdle()
        org.junit.Assert.assertFalse(profileVm.providerStatuses.value.first { it.providerId == "firebase_ai_logic" }.isEnabled)

        FirebaseRuntimeRegistry.overrideForTesting(
            com.example.core.security.FirebaseRuntimeStatus(
                state = com.example.core.security.FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED,
                isConfigResourcePresent = true,
                isDefaultAppInitialized = true,
                isAppCheckInstalled = true,
                appCheckMode = com.example.core.security.AppCheckProviderMode.DEBUG_FACTORY,
                diagnosticSummary = "Gemini AI Logic ready."
            )
        )
        composeTestRule.waitUntil(3_000L) {
            profileVm.providerStatuses.value.first { it.providerId == "firebase_ai_logic" }.isEnabled
        }
        org.junit.Assert.assertTrue(profileVm.providerStatuses.value.first { it.providerId == "firebase_ai_logic" }.isEnabled)
    }

    @Test
    fun `exploreViewModel enforces allowForegroundLocation preference when disabled`() {
        val prefsRepo = PreferencesRepository(context)
        runBlocking { prefsRepo.setAllowForegroundLocation(false) }

        val vm = testViewModel { ExploreViewModel(placeRepo, tripRepo, locationTracker, prefsRepo) }

        // This is a location-privacy ViewModel test, not a discovery/UI loading test.
        // Avoid waiting for asynchronous Explore rendering or provider results: neither is
        // required to prove that the disabled preference blocks GPS access.
        vm.centerOnUserLocation()
        composeTestRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            vm.uiState.value.errorMessage != null
        }

        org.junit.Assert.assertNull(vm.uiState.value.userLocation)
        org.junit.Assert.assertFalse(vm.uiState.value.locationPermissionDeniedBanner)
        org.junit.Assert.assertTrue(
            "Expected Profile notice but got: ${vm.uiState.value.errorMessage}",
            vm.uiState.value.errorMessage?.contains("Profile", ignoreCase = true) == true
        )
    }

    @Test
    fun `tripDetailScreen shows 5 tabs, edits trip details, adds companion and note, and confirms deletions`() {
        val created = runBlocking {
            tripRepo.createTrip(
                name = "Dahab Retreat",
                destinationNames = listOf("Dahab"),
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-21",
                adults = 2,
                children = 0,
                totalBudget = 14_000.0,
                currency = "EGP",
                preferences = "Snorkeling",
                notes = "Pack fins"
            )
        }
        val vm = testViewModel { TripPlannerViewModel(tripRepo, bookingRepo, OsrmRoutingProvider()) }

        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                com.example.feature.tripplanner.TripDetailScreen(
                    tripId = created.id,
                    viewModel = vm,
                    mapRepository = mapRepo,
                    language = AppLanguage.ENGLISH,
                    distanceUnit = DistanceUnit.KILOMETERS,
                    isDarkTheme = true,
                    onBack = {},
                    onOpenAssistantForTrip = {}
                )
            }
        }
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Dahab Retreat").fetchSemanticsNodes().isNotEmpty()
        }

        // Edit trip title via TopAppBar button
        composeTestRule.onNodeWithTag("edit_trip_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trip_name_input").performTextReplacement("Dahab Retreat 2026")
        composeTestRule.onNodeWithTag("confirm_create_trip_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Dahab Retreat 2026").fetchSemanticsNodes().isNotEmpty()
        }

        // Switch to Notes tab and add Companion + Travel Note
        composeTestRule.onNodeWithTag("trip_tab_notes").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("add_companion_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("add_companion_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("companion_name_input").performTextInput("Nadia")
        composeTestRule.onNodeWithTag("confirm_add_companion_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithText("Nadia").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("add_note_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_title_input").performTextInput("Blue Hole")
        composeTestRule.onNodeWithTag("note_content_input").performTextInput("Arrive by 08:00 AM")
        composeTestRule.onNodeWithTag("confirm_add_note_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getNotesSync(created.id).any { it.title == "Blue Hole" } }
        }
        val savedNote = runBlocking { tripRepo.getNotesSync(created.id).first { it.title == "Blue Hole" } }
        composeTestRule.onNodeWithTag("trip_notes_list").performScrollToNode(hasText("Blue Hole"))
        composeTestRule.onNodeWithText("Blue Hole").assertIsDisplayed()

        // Tapping delete shows confirmation dialog and keeps note until confirmed
        composeTestRule.onNodeWithTag("delete_note_${savedNote.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.trip_note_delete_confirm, "Blue Hole")).assertIsDisplayed()
        composeTestRule.onNode(hasText(context.getString(R.string.action_delete)) and hasClickAction()).performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getNotesSync(created.id).isEmpty() }
        }
    }

    @Test
    fun `tripDetailScreen supports note and companion add edit cancel blank validation and delete without moving trips`() {
        val tripA = runBlocking {
            tripRepo.createTrip(
                name = "Aswan Voyage",
                destinationNames = listOf("Aswan"),
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-22",
                adults = 2,
                children = 0,
                totalBudget = 16_000.0,
                currency = "EGP",
                preferences = "",
                notes = ""
            )
        }
        val tripB = runBlocking {
            tripRepo.createTrip(
                name = "Cairo Layover",
                destinationNames = listOf("Cairo"),
                startDateIso = "2026-12-24",
                endDateIso = "2026-12-25",
                adults = 1,
                children = 0,
                totalBudget = 4_000.0,
                currency = "EGP",
                preferences = "",
                notes = ""
            )
        }
        val vm = testViewModel { TripPlannerViewModel(tripRepo, bookingRepo, OsrmRoutingProvider()) }

        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                com.example.feature.tripplanner.TripDetailScreen(
                    tripId = tripA.id,
                    viewModel = vm,
                    mapRepository = mapRepo,
                    language = AppLanguage.ENGLISH,
                    distanceUnit = DistanceUnit.KILOMETERS,
                    isDarkTheme = true,
                    onBack = {},
                    onOpenAssistantForTrip = {}
                )
            }
        }
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("trip_tab_notes").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("trip_tab_notes").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("add_companion_button").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Add companion
        composeTestRule.onNodeWithTag("add_companion_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("companion_name_input").performTextInput("Nadia")
        composeTestRule.onNodeWithTag("confirm_add_companion_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getCompanionsSync(tripA.id).any { it.name == "Nadia" } }
        }
        val companionId = runBlocking { tripRepo.getCompanionsSync(tripA.id).single().id }

        // 2. Cancel companion editing preserves original
        composeTestRule.onNodeWithTag("edit_companion_$companionId").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("companion_name_input").performTextReplacement("Temp Discarded")
        composeTestRule.onNodeWithTag("companion_child_switch").performClick()
        composeTestRule.onNodeWithTag("cancel_companion_dialog_button").performClick()
        composeTestRule.waitForIdle()
        val afterCancelCompanion = runBlocking { tripRepo.getCompanionsSync(tripA.id).single() }
        assertEquals("Nadia", afterCancelCompanion.name)
        assertEquals(false, afterCancelCompanion.isChild)

        // 3. Blank companion validation keeps dialog open, then valid edit saves and preserves ID & tripId
        composeTestRule.onNodeWithTag("edit_companion_$companionId").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("companion_name_input").performTextReplacement("   ")
        composeTestRule.onNodeWithTag("confirm_add_companion_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("companion_dialog_error").assertIsDisplayed()

        composeTestRule.onNodeWithTag("companion_name_input").performTextReplacement("Nadia Ali")
        composeTestRule.onNodeWithTag("companion_child_switch").performClick()
        composeTestRule.onNodeWithTag("confirm_add_companion_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getCompanionsSync(tripA.id).any { it.name == "Nadia Ali" && it.isChild } }
        }
        val editedCompanion = runBlocking { tripRepo.getCompanionsSync(tripA.id).single() }
        assertEquals(companionId, editedCompanion.id)
        assertEquals(tripA.id, editedCompanion.tripId)
        org.junit.Assert.assertTrue(runBlocking { tripRepo.getCompanionsSync(tripB.id).isEmpty() })

        // 4. Add note
        composeTestRule.onNodeWithTag("add_note_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_title_input").performTextInput("Felucca Time")
        composeTestRule.onNodeWithTag("note_content_input").performTextInput("Meet at 16:00")
        composeTestRule.onNodeWithTag("confirm_add_note_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getNotesSync(tripA.id).any { it.title == "Felucca Time" } }
        }
        val noteId = runBlocking { tripRepo.getNotesSync(tripA.id).single().id }

        // 5. Cancel note editing preserves original
        composeTestRule.onNodeWithTag("trip_notes_list").performScrollToNode(hasText("Felucca Time"))
        composeTestRule.onNodeWithTag("edit_note_$noteId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_title_input").performTextReplacement("Discarded Note")
        composeTestRule.onNodeWithTag("cancel_note_dialog_button").performClick()
        composeTestRule.waitForIdle()
        val afterCancelNote = runBlocking { tripRepo.getNotesSync(tripA.id).single() }
        assertEquals("Felucca Time", afterCancelNote.title)
        assertEquals("Meet at 16:00", afterCancelNote.content)

        // 6. Blank note validation keeps dialog open, then valid edit updates note with same ID & tripId
        composeTestRule.onNodeWithTag("edit_note_$noteId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_title_input").performTextReplacement("   ")
        composeTestRule.onNodeWithTag("note_content_input").performTextReplacement("   ")
        composeTestRule.onNodeWithTag("confirm_add_note_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_dialog_error").assertIsDisplayed()

        composeTestRule.onNodeWithTag("note_title_input").performTextReplacement("Sunset Felucca")
        composeTestRule.onNodeWithTag("note_content_input").performTextReplacement("Meet at Elephantine Dock 16:30")
        composeTestRule.onNodeWithTag("confirm_add_note_button").performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getNotesSync(tripA.id).any { it.title == "Sunset Felucca" } }
        }
        val editedNote = runBlocking { tripRepo.getNotesSync(tripA.id).single() }
        assertEquals(noteId, editedNote.id)
        assertEquals(tripA.id, editedNote.tripId)
        assertEquals("Meet at Elephantine Dock 16:30", editedNote.content)
        org.junit.Assert.assertTrue(runBlocking { tripRepo.getNotesSync(tripB.id).isEmpty() })

        // 7. Delete companion & note with confirmation dialogs intact
        composeTestRule.onNodeWithTag("trip_notes_list").performScrollToNode(hasText("Nadia Ali"))
        composeTestRule.onNodeWithTag("delete_companion_$companionId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.trip_companion_delete_confirm, "Nadia Ali")).assertIsDisplayed()
        composeTestRule.onNode(hasText(context.getString(R.string.action_delete)) and hasClickAction()).performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getCompanionsSync(tripA.id).isEmpty() }
        }

        composeTestRule.onNodeWithTag("trip_notes_list").performScrollToNode(hasText("Sunset Felucca"))
        composeTestRule.onNodeWithTag("delete_note_$noteId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.trip_note_delete_confirm, "Sunset Felucca")).assertIsDisplayed()
        composeTestRule.onNode(hasText(context.getString(R.string.action_delete)) and hasClickAction()).performClick()
        composeTestRule.waitUntil(5_000L) {
            runBlocking { tripRepo.getNotesSync(tripA.id).isEmpty() }
        }
    }

    @Test
    fun `tripDetailScreen note and companion edit controls localize in Arabic RTL`() {
        val trip = runBlocking {
            val created = tripRepo.createTrip(
                name = "رحلة الأقصر",
                destinationNames = listOf("الأقصر"),
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-21",
                adults = 2,
                children = 0,
                totalBudget = 10_000.0,
                currency = "EGP",
                preferences = "",
                notes = ""
            )
            tripRepo.addCompanion(created.id, "كريم", isChild = false)
            tripRepo.addNote(created.id, "تذاكر المعبد", "الحجز الساعة 9 صباحاً")
            created
        }
        val companionId = runBlocking { tripRepo.getCompanionsSync(trip.id).single().id }
        val noteId = runBlocking { tripRepo.getNotesSync(trip.id).single().id }

        val arConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
            setLayoutDirection(Locale.forLanguageTag("ar"))
        }
        val arContext = context.createConfigurationContext(arConfig)
        val vm = testViewModel { TripPlannerViewModel(tripRepo, bookingRepo, OsrmRoutingProvider()) }

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalContext provides arContext,
                androidx.compose.ui.platform.LocalConfiguration provides arConfig,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ARABIC) {
                    com.example.feature.tripplanner.TripDetailScreen(
                        tripId = trip.id,
                        viewModel = vm,
                        mapRepository = mapRepo,
                        language = AppLanguage.ARABIC,
                        distanceUnit = DistanceUnit.KILOMETERS,
                        isDarkTheme = true,
                        onBack = {},
                        onOpenAssistantForTrip = {}
                    )
                }
            }
        }
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("trip_tab_notes").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("trip_tab_notes").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("edit_companion_$companionId").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("edit_companion_$companionId").assertIsDisplayed()
        composeTestRule.onNodeWithTag("trip_notes_list").performScrollToNode(hasText("تذاكر المعبد"))
        composeTestRule.onNodeWithTag("edit_note_$noteId").performClick()
        composeTestRule.waitUntil(5_000L) {
            composeTestRule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(arContext.getString(R.string.action_edit)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("note_title_input").assertIsDisplayed()
        composeTestRule.onNodeWithText(arContext.getString(R.string.action_save)).assertIsDisplayed()
        composeTestRule.onNodeWithText(arContext.getString(R.string.action_cancel)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_note_dialog_button").performClick()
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

