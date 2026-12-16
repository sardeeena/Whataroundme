package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WhatAroundMeDatabase
import com.example.core.design.WhatAroundMeTheme
import com.example.core.location.ForegroundLocationProvider
import com.example.core.model.AppLanguage
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.Trip
import com.example.core.providers.PlaceSearchProvider
import com.example.core.security.AppCheckProviderMode
import com.example.core.security.FirebaseAvailabilityState
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.example.data.provider.DefaultProviderStatusCatalog
import com.example.data.provider.HonestAccommodationProvider
import com.example.data.provider.HonestExperienceProvider
import com.example.data.provider.OsmDiscoveryProvider
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.AssistantStreamEvent
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.PendingAssistantAction
import com.example.data.repository.PlaceRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.StayRepository
import com.example.data.repository.TripProposalFieldAssumptions
import com.example.data.repository.TripRepository
import com.example.feature.profile.ProfileScreen
import com.example.feature.profile.ProfileViewModel
import com.example.feature.travelassistant.TravelAssistantScreen
import com.example.feature.travelassistant.TravelAssistantViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M85ProductionReadinessTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: WhatAroundMeDatabase
    private lateinit var tripRepo: TripRepository
    private lateinit var placeRepo: PlaceRepository
    private lateinit var stayRepo: StayRepository
    private lateinit var expRepo: ExperienceRepository
    private lateinit var prefsRepo: PreferencesRepository

    private class SpyLocationProvider(
        private val permissionGranted: Boolean,
        private val point: GeoPoint? = GeoPoint(27.2244, 33.8415)
    ) : ForegroundLocationProvider {
        var permissionChecks = 0
        var locationCalls = 0

        override fun hasLocationPermission(): Boolean {
            permissionChecks++
            return permissionGranted
        }

        override suspend fun getCurrentLocation(): GeoPoint? {
            locationCalls++
            return if (permissionGranted) point else null
        }
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WhatAroundMeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tripRepo = TripRepository(db.tripDao())
        prefsRepo = PreferencesRepository(context)

        val osm = OsmDiscoveryProvider(OkHttpClient())
        val emptyPlaceProvider = object : PlaceSearchProvider {
            override val providerId = "test_empty"
            override val displayName = "Test Empty"
            override suspend fun searchByText(query: String, center: GeoPoint?, boundingBox: GeoBoundingBox?, limit: Int) =
                Result.success(emptyList<Place>())
            override suspend fun searchNearbyCategory(category: PlaceCategory, center: GeoPoint, radiusMeters: Int, limit: Int) =
                Result.success(emptyList<Place>())
            override suspend fun searchInBounds(query: String?, category: PlaceCategory?, bounds: GeoBoundingBox, limit: Int) =
                Result.success(emptyList<Place>())
        }
        placeRepo = PlaceRepository(emptyPlaceProvider, db.discoveryLocalDao())
        stayRepo = StayRepository(HonestAccommodationProvider(osm))
        expRepo = ExperienceRepository(HonestExperienceProvider(osm))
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
        runBlocking { prefsRepo.setAllowForegroundLocation(true) }
        FirebaseRuntimeRegistry.resetForTesting()
        db.close()
    }

    private fun buildAiRepo(
        status: FirebaseRuntimeStatus = FirebaseRuntimeStatus(
            state = FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED,
            isConfigResourcePresent = true,
            isDefaultAppInitialized = true,
            isAppCheckInstalled = true,
            appCheckMode = AppCheckProviderMode.DEBUG_FACTORY,
            diagnosticSummary = "Ready"
        )
    ): AiTravelAssistantRepository = AiTravelAssistantRepository(
        placeRepository = placeRepo,
        stayRepository = stayRepo,
        experienceRepository = expRepo,
        routingProvider = OsrmRoutingProvider(),
        tripRepository = tripRepo,
        firebaseStatusProvider = { status }
    )

    @Test
    fun `travelAssistantViewModel skips location completely when allowForegroundLocation is disabled`() = runBlocking {
        prefsRepo.setAllowForegroundLocation(false)
        val spyLocation = SpyLocationProvider(permissionGranted = true, point = GeoPoint(27.2244, 33.8415))
        val observedLocations = mutableListOf<GeoPoint?>()
        var promptCalls = 0

        val fakeAiRepo = object : AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo) {
            override fun processPrompt(
                userMessage: String,
                activeTrip: Trip?,
                currentLocation: GeoPoint?,
                preferredCurrency: String
            ): Flow<AssistantStreamEvent> = flow {
                promptCalls++
                observedLocations += currentLocation
                emit(AssistantStreamEvent.Completed("Done", emptyList(), emptyList(), emptyList(), emptyList(), null))
            }
        }

        val vm = TravelAssistantViewModel(fakeAiRepo, tripRepo, spyLocation, prefsRepo, clockMs = { 10_000L })
        vm.sendPrompt("Find cafes in Hurghada", currency = "EGP", language = AppLanguage.ENGLISH)

        val deadline = System.currentTimeMillis() + 3_000L
        while (vm.uiState.value.isBusy && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
        }

        assertEquals(1, promptCalls)
        assertEquals(0, spyLocation.permissionChecks)
        assertEquals(0, spyLocation.locationCalls)
        assertEquals(listOf<GeoPoint?>(null), observedLocations)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test
    fun `travelAssistantViewModel respects permission gating when location is enabled and passes coordinates only if permitted`() = runBlocking {
        prefsRepo.setAllowForegroundLocation(true)

        val deniedSpy = SpyLocationProvider(permissionGranted = false)
        val deniedLocations = mutableListOf<GeoPoint?>()
        val fakeAiRepoDenied = object : AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo) {
            override fun processPrompt(userMessage: String, activeTrip: Trip?, currentLocation: GeoPoint?, preferredCurrency: String) = flow {
                deniedLocations += currentLocation
                emit(AssistantStreamEvent.Completed("Done without GPS", emptyList(), emptyList(), emptyList(), emptyList(), null))
            }
        }
        val vmDenied = TravelAssistantViewModel(fakeAiRepoDenied, tripRepo, deniedSpy, prefsRepo, clockMs = { 20_000L })
        vmDenied.sendPrompt("Cafes near Alexandria")
        val deadline1 = System.currentTimeMillis() + 3_000L
        while (vmDenied.uiState.value.isBusy && System.currentTimeMillis() < deadline1) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
        }
        assertEquals(1, deniedSpy.permissionChecks)
        assertEquals(0, deniedSpy.locationCalls)
        assertEquals(listOf<GeoPoint?>(null), deniedLocations)

        val grantedSpy = SpyLocationProvider(permissionGranted = true, point = GeoPoint(30.0444, 31.2357))
        val grantedLocations = mutableListOf<GeoPoint?>()
        val fakeAiRepoGranted = object : AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo) {
            override fun processPrompt(userMessage: String, activeTrip: Trip?, currentLocation: GeoPoint?, preferredCurrency: String) = flow {
                grantedLocations += currentLocation
                emit(AssistantStreamEvent.Completed("Done with GPS", emptyList(), emptyList(), emptyList(), emptyList(), null))
            }
        }
        val vmGranted = TravelAssistantViewModel(fakeAiRepoGranted, tripRepo, grantedSpy, prefsRepo, clockMs = { 30_000L })
        vmGranted.sendPrompt("Cafes near me")
        val deadline2 = System.currentTimeMillis() + 3_000L
        while (vmGranted.uiState.value.isBusy && System.currentTimeMillis() < deadline2) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
        }
        assertEquals(1, grantedSpy.permissionChecks)
        assertEquals(1, grantedSpy.locationCalls)
        assertEquals(listOf<GeoPoint?>(GeoPoint(30.0444, 31.2357)), grantedLocations)
    }

    @Test
    fun `ai itinerary safety rejects empty unknown ambiguous and cross-trip mutations without modifying Room`() = runTest {
        val aiRepo = buildAiRepo()
        val tripA = tripRepo.createTrip("Luxor Week", listOf("Luxor"), "2026-12-20", "2026-12-21", 2, 0, 10_000.0, "EGP", "", "")
        val tripB = tripRepo.createTrip("Aswan Side Trip", listOf("Aswan"), "2026-12-22", "2026-12-22", 2, 0, 5_000.0, "EGP", "", "")
        val daysA = tripRepo.getDaysSync(tripA.id)
        val daysB = tripRepo.getDaysSync(tripB.id)

        val d1First = tripRepo.addItineraryItem(tripA.id, daysA[0].id, "Karnak Temple", ItineraryItemType.ATTRACTION)
        val d1Second = tripRepo.addItineraryItem(tripA.id, daysA[0].id, "Nile Felucca Ride", ItineraryItemType.EXCURSION)
        val d1Third = tripRepo.addItineraryItem(tripA.id, daysA[0].id, "Luxor Museum", ItineraryItemType.ATTRACTION)
        val d2Museum = tripRepo.addItineraryItem(tripA.id, daysA[1].id, "Mummification Museum", ItineraryItemType.ATTRACTION)
        val tripBItem = tripRepo.addItineraryItem(tripB.id, daysB[0].id, "Philae Temple", ItineraryItemType.ATTRACTION)

        // 1. Empty target title for REMOVE_ITEM must be rejected (never select last item)
        val emptyRemove = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REMOVE_ITEM","proposedTargetItemTitle":""}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        assertNull(emptyRemove.pendingAction)
        assertTrue(emptyRemove.validationError!!.startsWith("missing_target_item"))

        // 2. Unknown target item must be rejected cleanly
        val unknownRemove = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REMOVE_ITEM","proposedTargetItemTitle":"Nonexistent Harbor"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        assertNull(unknownRemove.pendingAction)
        assertTrue(unknownRemove.validationError!!.startsWith("target_item_not_found"))

        // 3. Ambiguous partial title matching multiple stops ("Museum" -> Luxor Museum & Mummification Museum) must be rejected
        val ambiguousRemove = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REMOVE_ITEM","proposedTargetItemTitle":"Museum"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        assertNull(ambiguousRemove.pendingAction)
        assertTrue(ambiguousRemove.validationError!!.startsWith("ambiguous_target_item"))

        // 4. Disambiguating by targetDayNumber = 2 uniquely selects Day 2 item
        val dayScopedRemove = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REMOVE_ITEM","proposedTargetItemTitle":"Museum","proposedTargetDayNumber":2}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        val removeProp = dayScopedRemove.pendingAction as PendingAssistantAction.RemoveItineraryItemProposal
        assertEquals(d2Museum.id, removeProp.itemId)

        // 5. Invalid day number (Day 99) rejected
        val invalidDay = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REORDER_ITEM","proposedTargetItemTitle":"Karnak Temple","proposedTargetDayNumber":99,"proposedMoveDirection":"LATER"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        assertNull(invalidDay.pendingAction)
        assertTrue(invalidDay.validationError!!.startsWith("invalid_target_day"))

        // 6. Boundary reorder rejected in both pre-check and direct executeConfirmedAction
        val topBoundaryPrecheck = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REORDER_ITEM","proposedTargetItemTitle":"Karnak Temple","proposedTargetDayNumber":1,"proposedMoveDirection":"EARLIER"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        assertNull(topBoundaryPrecheck.pendingAction)
        assertTrue(topBoundaryPrecheck.validationError!!.startsWith("already_at_start"))

        val directBoundaryExec = aiRepo.executeConfirmedAction(
            PendingAssistantAction.ReorderItineraryProposal("bad", "bad", tripA.id, 1, d1Third.id, moveEarlier = false)
        )
        assertTrue(directBoundaryExec.isFailure)

        // 7. Cross-trip removal attempt rejected cleanly; tripB item survives
        val crossTripRemove = aiRepo.executeConfirmedAction(
            PendingAssistantAction.RemoveItineraryItemProposal("x", "x", tripA.id, tripBItem.id)
        )
        assertTrue(crossTripRemove.isFailure)
        assertEquals(1, tripRepo.getItemsSync(tripB.id).size)

        // 8. Bidirectional reorder works cleanly: move d1First LATER, then move it EARLIER back to top
        val moveLaterRes = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REORDER_ITEM","proposedTargetItemTitle":"Karnak Temple","proposedTargetDayNumber":1,"proposedMoveDirection":"LATER"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        val laterProposal = moveLaterRes.pendingAction as PendingAssistantAction.ReorderItineraryProposal
        assertFalse(laterProposal.moveEarlier)
        assertTrue(aiRepo.executeConfirmedAction(laterProposal).isSuccess)
        val orderAfterLater = tripRepo.getItemsSync(tripA.id).filter { it.dayId == daysA[0].id }.sortedBy { it.sortOrder }.map { it.id }
        assertEquals(listOf(d1Second.id, d1First.id, d1Third.id), orderAfterLater)

        val moveEarlierRes = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"REORDER_ITEM","proposedTargetItemTitle":"Karnak Temple","proposedTargetDayNumber":1,"proposedMoveDirection":"EARLIER"}"""),
            activeTrip = tripA,
            destinationQuery = "Luxor",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        val earlierProposal = moveEarlierRes.pendingAction as PendingAssistantAction.ReorderItineraryProposal
        assertTrue(earlierProposal.moveEarlier)
        assertTrue(aiRepo.executeConfirmedAction(earlierProposal).isSuccess)
        val orderAfterEarlier = tripRepo.getItemsSync(tripA.id).filter { it.dayId == daysA[0].id }.sortedBy { it.sortOrder }.map { it.id }
        assertEquals(listOf(d1First.id, d1Second.id, d1Third.id), orderAfterEarlier)

        // 9. Valid confirmed removal removes exact item and verifies post-removal
        val removeExec = aiRepo.executeConfirmedAction(removeProp)
        assertTrue(removeExec.isSuccess)
        assertFalse(tripRepo.getItemsSync(tripA.id).any { it.id == d2Museum.id })
    }

    @Test
    fun `prompt validation rejects empty over-limit and rapid duplicate submissions without calling AI`() = runBlocking {
        var aiCalls = 0
        var fakeClock = 10_000L
        val fakeAiRepo = object : AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo) {
            override fun processPrompt(userMessage: String, activeTrip: Trip?, currentLocation: GeoPoint?, preferredCurrency: String) = flow {
                aiCalls++
                emit(AssistantStreamEvent.Completed("Grounded reply #$aiCalls", emptyList(), emptyList(), emptyList(), emptyList(), null))
            }
        }
        val spyLocation = SpyLocationProvider(permissionGranted = false)
        val vm = TravelAssistantViewModel(fakeAiRepo, tripRepo, spyLocation, prefsRepo, clockMs = { fakeClock })

        // Empty / whitespace prompt (EN & AR) -> validation error, 0 AI calls
        vm.sendPrompt("   ", language = AppLanguage.ENGLISH)
        assertTrue(vm.uiState.value.errorMessage!!.contains("enter a travel question", ignoreCase = true))
        assertEquals(0, aiCalls)

        vm.sendPrompt("", language = AppLanguage.ARABIC)
        assertTrue(vm.uiState.value.errorMessage!!.contains("يرجى إدخال"))
        assertEquals(0, aiCalls)

        // Over max length (1001 chars) -> validation error (EN & AR), 0 AI calls
        val tooLong = "a".repeat(TravelAssistantViewModel.MAX_PROMPT_LENGTH + 1)
        vm.sendPrompt(tooLong, language = AppLanguage.ENGLISH)
        assertTrue(vm.uiState.value.errorMessage!!.contains("limit", ignoreCase = true))
        assertEquals(0, aiCalls)

        vm.sendPrompt(tooLong, language = AppLanguage.ARABIC)
        assertTrue(vm.uiState.value.errorMessage!!.contains("الحد الأقصى"))
        assertEquals(0, aiCalls)

        // First valid prompt succeeds
        vm.sendPrompt("Find cafes in Cairo", language = AppLanguage.ENGLISH)
        val deadline = System.currentTimeMillis() + 3_000L
        while (vm.uiState.value.isBusy && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
        }
        assertEquals(1, aiCalls)

        // Immediate second prompt within cooldown (delta = 500ms < 2000ms) -> throttled cleanly
        fakeClock += 500L
        vm.sendPrompt("Second immediate request", language = AppLanguage.ENGLISH)
        assertTrue(vm.uiState.value.errorMessage!!.contains("wait", ignoreCase = true))
        assertEquals(1, aiCalls)

        // After cooldown elapses -> succeeds cleanly
        fakeClock += TravelAssistantViewModel.PROMPT_COOLDOWN_MS + 100L
        vm.sendPrompt("Second request after cooldown", language = AppLanguage.ENGLISH)
        val deadline2 = System.currentTimeMillis() + 3_000L
        while (vm.uiState.value.isBusy && System.currentTimeMillis() < deadline2) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
        }
        assertEquals(2, aiCalls)

        // Direct repository validation also blocks blank/over-limit prompts even if Firebase is configured
        val directEvents = buildAiRepo().processPrompt("a".repeat(AiTravelAssistantRepository.MAX_PROMPT_LENGTH + 5), null, null, "EGP").toList()
        assertEquals(1, directEvents.size)
        assertTrue(directEvents.first() is AssistantStreamEvent.Failed)
    }

    @Test
    fun `createTripProposal tracks assumed defaults clearly and lets user edit before saving in UI`() = runBlocking {
        val aiRepo = buildAiRepo()
        // Plan omits startDate, daysCount, budget, currency, adults, tripName -> all marked assumed
        val assumedResolution = aiRepo.buildPendingAction(
            plan = JSONObject("""{"proposedMutationType":"CREATE_TRIP"}"""),
            activeTrip = null,
            destinationQuery = "Hurghada",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        val proposal = assumedResolution.pendingAction as PendingAssistantAction.CreateTripProposal
        assertTrue(proposal.assumptions.isStartDateAssumed)
        assertTrue(proposal.assumptions.isDaysCountAssumed)
        assertTrue(proposal.assumptions.isBudgetAssumed)
        assertTrue(proposal.assumptions.isCurrencyAssumed)
        assertTrue(proposal.assumptions.isAdultsAssumed)
        assertTrue(proposal.assumptions.isTripNameAssumed)

        // Explicit user values clear those assumption flags
        val explicitResolution = aiRepo.buildPendingAction(
            plan = JSONObject(
                """
                {
                  "proposedMutationType":"CREATE_TRIP",
                  "proposedTripName":"Red Sea Holiday",
                  "proposedStartDateIso":"2027-01-10",
                  "proposedDaysCount":5,
                  "proposedBudget":15000.0,
                  "proposedCurrency":"USD",
                  "proposedAdults":4
                }
                """.trimIndent()
            ),
            activeTrip = null,
            destinationQuery = "Hurghada",
            preferredCurrency = "EGP",
            stays = emptyList(),
            experiences = emptyList(),
            places = emptyList()
        )
        val explicitProposal = explicitResolution.pendingAction as PendingAssistantAction.CreateTripProposal
        assertFalse(explicitProposal.assumptions.hasAnyAssumedField())
        assertEquals("2027-01-10", explicitProposal.startDateIso)
        assertEquals("2027-01-14", explicitProposal.endDateIso)
        assertEquals(4, explicitProposal.adults)

        // UI flow: render assistant proposal with assumed defaults -> open Edit Details -> edit & save -> Confirm Action persists edited trip
        FirebaseRuntimeRegistry.overrideForTesting(
            FirebaseRuntimeStatus(
                state = FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED,
                isConfigResourcePresent = true,
                isDefaultAppInitialized = true,
                isAppCheckInstalled = true,
                appCheckMode = AppCheckProviderMode.DEBUG_FACTORY,
                diagnosticSummary = "Ready"
            )
        )
        val uiAiRepo = object : AiTravelAssistantRepository(placeRepo, stayRepo, expRepo, OsrmRoutingProvider(), tripRepo) {
            override fun processPrompt(userMessage: String, activeTrip: Trip?, currentLocation: GeoPoint?, preferredCurrency: String) = flow {
                emit(
                    AssistantStreamEvent.Completed(
                        finalText = "Here is a suggested trip draft with editable defaults.",
                        executedTools = emptyList(),
                        places = emptyList(),
                        accommodations = emptyList(),
                        experiences = emptyList(),
                        pendingAction = PendingAssistantAction.CreateTripProposal(
                            summaryTitle = "Create Trip: Hurghada 3-Day Trip",
                            summaryDetail = "3 days",
                            tripName = "Hurghada 3-Day Trip",
                            destinations = listOf("Hurghada"),
                            startDateIso = "2027-02-01",
                            endDateIso = "2027-02-03",
                            budget = 20000.0,
                            currency = "EGP",
                            adults = 2,
                            plannedItems = emptyList(),
                            assumptions = TripProposalFieldAssumptions(
                                isTripNameAssumed = true,
                                isStartDateAssumed = true,
                                isDaysCountAssumed = true,
                                isBudgetAssumed = true,
                                isCurrencyAssumed = true,
                                isAdultsAssumed = true
                            )
                        )
                    )
                )
            }
        }
        val vm = testViewModel { TravelAssistantViewModel(uiAiRepo, tripRepo, SpyLocationProvider(false), prefsRepo, clockMs = { 50_000L }) }

        composeTestRule.setContent {
            WhatAroundMeTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                TravelAssistantScreen(
                    viewModel = vm,
                    initialTripId = null,
                    language = AppLanguage.ENGLISH,
                    currency = "EGP",
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("assistant_input").performTextReplacement("Plan Hurghada trip")
        composeTestRule.onNodeWithTag("assistant_send_button").performClick()

        composeTestRule.waitUntil(3_000L) {
            composeTestRule.onAllNodesWithText("Review", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("assistant_assumptions_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("assistant_edit_proposal_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("proposal_edit_name").performTextReplacement("Custom El Gouna Escape")
        composeTestRule.onNodeWithTag("proposal_edit_budget").performTextReplacement("35000")
        composeTestRule.onNodeWithTag("proposal_edit_adults").performTextReplacement("3")
        composeTestRule.onNodeWithTag("proposal_edit_save").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("assistant_confirm_action").performScrollTo().performClick()
        composeTestRule.waitUntil(3_000L) {
            runBlocking { tripRepo.allTrips.first().isNotEmpty() }
        }
        val saved = runBlocking { tripRepo.allTrips.first().single() }
        assertEquals("Custom El Gouna Escape", saved.name)
        assertEquals(35000.0, saved.totalBudget, 0.01)
        assertEquals(3, saved.adults)
    }

    @Test
    fun `profile screen displays bilingual in-app privacy policy dialog in English and Arabic RTL`() {
        val profileVm = testViewModel { ProfileViewModel(prefsRepo, placeRepo, DefaultProviderStatusCatalog()) }
        val arConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
            setLayoutDirection(Locale.forLanguageTag("ar"))
        }
        val arContext = context.createConfigurationContext(arConfig)
        val enConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("en"))
            setLayoutDirection(Locale.forLanguageTag("en"))
        }
        val enContext = context.createConfigurationContext(enConfig)

        // First verify English LTR rendering of in-app Privacy Policy dialog
        runBlocking { prefsRepo.setLanguage(AppLanguage.ENGLISH) }
        composeTestRule.setContent {
            val currentPrefs = profileVm.preferences.collectAsStateWithLifecycle()
            val isArabic = currentPrefs.value.language == AppLanguage.ARABIC
            val activeContext = if (isArabic) arContext else enContext
            val activeDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides activeContext,
                LocalConfiguration provides activeContext.resources.configuration,
                LocalLayoutDirection provides activeDir
            ) {
                WhatAroundMeTheme(darkTheme = true, language = currentPrefs.value.language) {
                    ProfileScreen(viewModel = profileVm)
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasTestTag("profile_privacy_policy_button"))
        composeTestRule.onNodeWithTag("profile_privacy_policy_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Privacy Policy & Data Handling").onLast().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_policy_close_button").performClick()
        composeTestRule.waitForIdle()

        // Switch to Arabic RTL and verify localized Privacy Policy dialog
        composeTestRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasTestTag("lang_chip_ar"))
        composeTestRule.onNodeWithTag("lang_chip_ar").performClick()
        composeTestRule.waitUntil(5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            profileVm.preferences.value.language == AppLanguage.ARABIC
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasTestTag("profile_privacy_policy_button"))
        composeTestRule.onNodeWithTag("profile_privacy_policy_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("سياسة الخصوصية والتعامل مع البيانات").onLast().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_policy_close_button").performClick()
        composeTestRule.waitForIdle()
    }
}
