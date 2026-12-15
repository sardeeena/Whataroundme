package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WhatAroundMeDatabase
import com.example.core.model.GeoPoint
import com.example.core.model.GeoBoundingBox
import com.example.core.model.PlaceCategory
import com.example.core.network.MalformedProviderResponseException
import com.example.core.network.ProviderHttpException
import com.example.core.network.RequestThrottler
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import com.example.core.security.AppCheckProviderMode
import com.example.core.security.FirebaseAvailabilityState
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.example.core.security.configureAppCheck
import com.example.data.provider.DefaultProviderStatusCatalog
import com.example.data.provider.HonestAccommodationProvider
import com.example.data.provider.HonestExperienceProvider
import com.example.data.provider.OsmDiscoveryProvider
import com.example.data.provider.OsrmRoutingProvider
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.AssistantStreamEvent
import com.example.data.repository.ExperienceRepository
import com.example.data.repository.PlaceRepository
import com.example.data.repository.StayRepository
import com.example.data.repository.TripRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NetworkReliabilityTest {

    private lateinit var db: WhatAroundMeDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WhatAroundMeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        FirebaseRuntimeRegistry.resetForTesting()
        db.close()
    }

    private fun clientWithHandler(handler: (String) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                handler(chain.request().url.toString())
            })
            .build()
    }

    private fun jsonResponse(url: String, code: Int, body: String): Response {
        val req = okhttp3.Request.Builder().url(url).build()
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun zeroThrottleProvider(client: OkHttpClient): OsmDiscoveryProvider =
        OsmDiscoveryProvider(
            client = client,
            photonThrottler = RequestThrottler(0L),
            nominatimThrottler = RequestThrottler(0L),
            overpassThrottler = RequestThrottler(0L)
        )

    @Test
    fun `nearby discovery fails over to a secondary Overpass endpoint after HTTP 502`() = runTest {
        val attemptedHosts = mutableListOf<String>()
        val client = clientWithHandler { url ->
            attemptedHosts += url
            when {
                url.contains("overpass.primary.test") -> jsonResponse(url, 502, """{"error":"bad gateway"}""")
                url.contains("overpass.backup.test") -> jsonResponse(
                    url,
                    200,
                    """{"elements":[{"type":"node","id":901,"lat":27.2244,"lon":33.8415,"tags":{"name":"Backup Cafe","amenity":"cafe"}}]}"""
                )
                else -> jsonResponse(url, 404, "{}")
            }
        }
        val provider = OsmDiscoveryProvider(
            client = client,
            photonThrottler = RequestThrottler(0L),
            nominatimThrottler = RequestThrottler(0L),
            overpassThrottler = RequestThrottler(0L),
            overpassEndpoints = listOf(
                "https://overpass.primary.test/api/interpreter",
                "https://overpass.backup.test/api/interpreter"
            )
        )

        val result = provider.searchNearbyCategory(
            category = PlaceCategory.CAFE,
            center = GeoPoint(27.22, 33.84)
        )

        assertTrue(result.isSuccess)
        assertEquals("Backup Cafe", result.getOrThrow().single().name)
        assertEquals(2, attemptedHosts.size)
        assertTrue(attemptedHosts.first().contains("overpass.primary.test"))
        assertTrue(attemptedHosts.last().contains("overpass.backup.test"))
    }

    @Test
    fun `map viewport category search falls back to Photon when all Overpass endpoints return 502`() = runTest {
        val attemptedHosts = mutableListOf<String>()
        val client = clientWithHandler { url ->
            attemptedHosts += url
            when {
                url.contains("overpass.map.test") -> jsonResponse(url, 502, """{"error":"bad gateway"}""")
                url.contains("photon.komoot.io") -> jsonResponse(
                    url,
                    200,
                    """{"features":[{"geometry":{"coordinates":[33.8415,27.2244]},"properties":{"osm_id":902,"osm_type":"N","name":"Viewport Cafe","osm_key":"amenity","osm_value":"cafe"}}]}"""
                )
                else -> jsonResponse(url, 404, "{}")
            }
        }
        val provider = OsmDiscoveryProvider(
            client = client,
            photonThrottler = RequestThrottler(0L),
            nominatimThrottler = RequestThrottler(0L),
            overpassThrottler = RequestThrottler(0L),
            overpassEndpoints = listOf("https://overpass.map.test/api/interpreter")
        )

        val result = provider.searchInBounds(
            query = null,
            category = PlaceCategory.CAFE,
            bounds = GeoBoundingBox(27.20, 33.80, 27.25, 33.88),
            limit = 20
        )

        assertTrue(result.isSuccess)
        assertEquals("Viewport Cafe", result.getOrThrow().single().name)
        assertTrue(attemptedHosts.any { it.contains("overpass.map.test") })
        assertTrue(attemptedHosts.any { it.contains("photon.komoot.io") })
    }

    @Test
    fun `unfiltered map viewport highlights fall back to Photon when Overpass returns 502`() = runTest {
        val attemptedHosts = mutableListOf<String>()
        val client = clientWithHandler { url ->
            attemptedHosts += url
            when {
                url.contains("overpass.map.test") -> jsonResponse(url, 502, """{"error":"bad gateway"}""")
                url.contains("photon.komoot.io") -> jsonResponse(
                    url,
                    200,
                    """{"features":[{"geometry":{"coordinates":[31.2357,30.0444]},"properties":{"osm_id":903,"osm_type":"N","name":"Cairo Museum","osm_key":"tourism","osm_value":"museum"}}]}"""
                )
                else -> jsonResponse(url, 404, "{}")
            }
        }
        val provider = OsmDiscoveryProvider(
            client = client,
            photonThrottler = RequestThrottler(0L),
            nominatimThrottler = RequestThrottler(0L),
            overpassThrottler = RequestThrottler(0L),
            overpassEndpoints = listOf("https://overpass.map.test/api/interpreter")
        )

        val result = provider.searchInBounds(
            query = null,
            category = null,
            bounds = GeoBoundingBox(30.00, 31.20, 30.10, 31.30),
            limit = 20
        )

        assertTrue(result.isSuccess)
        assertEquals("Cairo Museum", result.getOrThrow().single().name)
        assertTrue(attemptedHosts.any { it.contains("overpass.map.test") })
        assertTrue(attemptedHosts.any { it.contains("photon.komoot.io") })
    }

    @Test
    fun `osm provider handles HTTP 429 rate limit and falls back to nominatim when photon fails`() = runTest {
        val client = clientWithHandler { url ->
            when {
                url.contains("photon.komoot.io") -> jsonResponse(url, 429, """{"error":"too many requests"}""")
                url.contains("nominatim.openstreetmap.org") -> jsonResponse(
                    url,
                    200,
                    """[{"osm_id":101,"osm_type":"node","lat":"27.2244","lon":"33.8415","display_name":"Hurghada Marina, Hurghada","name":"Hurghada Marina","category":"leisure","type":"marina"}]"""
                )
                else -> jsonResponse(url, 500, "{}")
            }
        }
        val provider = zeroThrottleProvider(client)
        val res = provider.searchByText("Hurghada Marina", GeoPoint(27.22, 33.84), null)
        assertTrue(res.isSuccess)
        assertEquals(1, res.getOrThrow().size)
        assertEquals("Hurghada Marina", res.getOrThrow().first().name)
    }

    @Test
    fun `osm provider surfaces ProviderHttpException when both photon and nominatim return 429 or 500`() = runTest {
        val client = clientWithHandler { url ->
            when {
                url.contains("photon.komoot.io") -> jsonResponse(url, 429, "{}")
                else -> jsonResponse(url, 503, "{}")
            }
        }
        val provider = zeroThrottleProvider(client)
        val res = provider.searchByText("Luxor Temple", null, null)
        assertTrue(res.isFailure)
        val ex = res.exceptionOrNull()
        assertTrue(ex is ProviderHttpException)
        assertEquals(429, (ex as ProviderHttpException).statusCode)
    }

    @Test
    fun `osm provider rejects malformed JSON cleanly and skips NaN or out-of-range coordinates`() = runTest {
        val provider = zeroThrottleProvider(OkHttpClient())

        var threwMalformed = false
        try {
            provider.parsePhotonGeoJson("{not-valid-json")
        } catch (_: MalformedProviderResponseException) {
            threwMalformed = true
        }
        assertTrue(threwMalformed)

        // Valid JSON with one corrupt coordinate entry and one valid entry
        val partialJson = """
            {
              "features": [
                {
                  "geometry": {"coordinates": ["bad", null]},
                  "properties": {"osm_id": 1, "name": "Corrupt Node"}
                },
                {
                  "geometry": {"coordinates": [33.8415, 27.2244]},
                  "properties": {"osm_id": 2, "osm_type": "N", "name": "Valid Marina", "osm_key": "leisure", "osm_value": "marina"}
                }
              ]
            }
        """.trimIndent()
        val parsed = provider.parsePhotonGeoJson(partialJson)
        assertEquals(1, parsed.size)
        assertEquals("Valid Marina", parsed.first().name)
    }

    @Test
    fun `osm provider handles empty results and propagates CancellationException`() = runTest {
        val emptyClient = clientWithHandler { url ->
            when {
                url.contains("photon.komoot.io") -> jsonResponse(url, 200, """{"features":[]}""")
                else -> jsonResponse(url, 200, "[]")
            }
        }
        val emptyRes = zeroThrottleProvider(emptyClient).searchByText("NonexistentXYZ", null, null)
        assertTrue(emptyRes.isSuccess)
        assertTrue(emptyRes.getOrThrow().isEmpty())

        val cancellingClient = clientWithHandler { _ ->
            throw CancellationException("caller cancelled")
        }
        var cancelled = false
        try {
            zeroThrottleProvider(cancellingClient).searchNearbyCategory(PlaceCategory.CAFE, GeoPoint(27.22, 33.84))
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue("CancellationException must not be swallowed into Result.failure", cancelled)
    }

    @Test
    fun `place repository serves cached offline results after timeout IOException`() = runTest {
        var shouldFailNetwork = false
        val client = clientWithHandler { url ->
            if (shouldFailNetwork) throw SocketTimeoutException("Simulated read timeout")
            when {
                url.contains("photon.komoot.io") -> jsonResponse(
                    url,
                    200,
                    """{"features":[{"geometry":{"coordinates":[31.2336,30.0478]},"properties":{"osm_id":77,"osm_type":"N","name":"Tahrir Cafe","osm_key":"amenity","osm_value":"cafe"}}]}"""
                )
                else -> jsonResponse(url, 200, "[]")
            }
        }
        val repo = PlaceRepository(zeroThrottleProvider(client), db.discoveryLocalDao())

        val online = repo.searchText("Tahrir Cafe", GeoPoint(30.04, 31.23), null)
        assertTrue(online.isSuccess)
        assertEquals(1, online.getOrThrow().size)

        shouldFailNetwork = true
        val offline = repo.searchText("Tahrir Cafe", GeoPoint(30.04, 31.23), null, recordHistory = false)
        assertTrue(offline.isFailure)
        assertTrue(offline.exceptionOrNull() is IOException)

        val cached = repo.getCachedPlacesFallback()
        assertEquals(1, cached.size)
        assertEquals("Tahrir Cafe", cached.first().name)
    }

    @Test
    fun `osrm routing parses real route and falls back honestly on 500 or malformed JSON`() = runTest {
        val p1 = GeoPoint(30.0444, 31.2357)
        val p2 = GeoPoint(29.9792, 31.1342)

        val okClient = clientWithHandler { url ->
            jsonResponse(
                url,
                200,
                """{"routes":[{"distance":15200.0,"duration":1320.0,"geometry":{"coordinates":[[31.2357,30.0444],[31.18,30.01],[31.1342,29.9792]]}}]}"""
            )
        }
        val okRes = OsrmRoutingProvider(okClient).calculateRoute(listOf(p1, p2)).getOrThrow()
        assertFalse(okRes.isEstimatedFallback)
        assertEquals(15200.0, okRes.totalDistanceMeters, 0.1)
        assertEquals(3, okRes.polylinePoints.size)

        val errorClient = clientWithHandler { url -> jsonResponse(url, 500, "{bad-json") }
        val fallbackRes = OsrmRoutingProvider(errorClient).calculateRoute(listOf(p1, p2)).getOrThrow()
        assertTrue(fallbackRes.isEstimatedFallback)
        assertEquals(2, fallbackRes.polylinePoints.size)
    }

    @Test
    fun `ai assistant planner json parser handles fenced json and rejects malformed text`() {
        val osm = zeroThrottleProvider(OkHttpClient())
        val placeRepo = PlaceRepository(osm, db.discoveryLocalDao())
        val aiRepo = AiTravelAssistantRepository(
            placeRepository = placeRepo,
            stayRepository = StayRepository(HonestAccommodationProvider(osm)),
            experienceRepository = ExperienceRepository(HonestExperienceProvider(osm)),
            routingProvider = OsrmRoutingProvider(),
            tripRepository = TripRepository(db.tripDao())
        )

        val fenced = """
            ```json
            {"destinationQuery":"Hurghada","searchAccommodations":true,"proposedMutationType":"NONE"}
            ```
        """.trimIndent()
        val parsed = aiRepo.parsePlannerJson(fenced)
        assertNotNull(parsed)
        assertEquals("Hurghada", parsed!!.getString("destinationQuery"))

        assertNull(aiRepo.parsePlannerJson("I cannot produce JSON right now"))
        assertNull(aiRepo.parsePlannerJson("   "))
    }

    @Test
    fun `firebase unavailable status disables cloud AI honestly while keeping offline repositories usable`() = runTest {
        val unconfiguredStatus = FirebaseRuntimeStatus(
            state = FirebaseAvailabilityState.UNCONFIGURED,
            isConfigResourcePresent = false,
            isDefaultAppInitialized = false,
            isAppCheckInstalled = false,
            appCheckMode = AppCheckProviderMode.NONE,
            diagnosticSummary = "Firebase configuration missing for this build."
        )
        FirebaseRuntimeRegistry.overrideForTesting(unconfiguredStatus)

        val catalog = DefaultProviderStatusCatalog { FirebaseRuntimeRegistry.status.value }
        val configs = catalog.getAllConfigurations()
        val aiCfg = configs.first { it.providerId == "firebase_ai_logic" }
        assertFalse(aiCfg.isEnabled)
        assertFalse(aiCfg.isConfigured)
        assertTrue(aiCfg.statusNote.contains("missing", ignoreCase = true))

        // Free discovery remains configured independently of paid/approved partner inventory.
        assertTrue(configs.first { it.providerId == "osm_discovery" }.isEnabled)
        assertTrue(configs.first { it.providerId == "osrm_public" }.isEnabled)
        assertTrue(configs.first { it.providerId == "osm_stay_discovery" }.isConfigured)
        assertTrue(configs.first { it.providerId == "osm_experience_discovery" }.isConfigured)
        assertFalse(configs.first { it.providerId == "booking_expedia" }.isConfigured)
        assertFalse(configs.first { it.providerId == "viator_getyourguide" }.isConfigured)
        assertTrue(configs.first { it.providerId == "booking_expedia" }.statusNote.contains("Stay discovery is active"))
        assertTrue(configs.first { it.providerId == "viator_getyourguide" }.statusNote.contains("Local operator/activity discovery is active"))

        val osm = zeroThrottleProvider(OkHttpClient())
        val placeRepo = PlaceRepository(osm, db.discoveryLocalDao())
        val tripRepo = TripRepository(db.tripDao())
        val aiRepo = AiTravelAssistantRepository(
            placeRepository = placeRepo,
            stayRepository = StayRepository(HonestAccommodationProvider(osm)),
            experienceRepository = ExperienceRepository(HonestExperienceProvider(osm)),
            routingProvider = OsrmRoutingProvider(),
            tripRepository = tripRepo,
            firebaseStatusProvider = { unconfiguredStatus }
        )

        val events = aiRepo.processPrompt("Plan Cairo trip", activeTrip = null, currentLocation = null, preferredCurrency = "EGP").toList()
        assertEquals(1, events.size)
        assertTrue(events.first() is AssistantStreamEvent.Failed)
        val failed = events.first() as AssistantStreamEvent.Failed
        assertTrue(failed.message.contains("offline", ignoreCase = true))

        // Offline Room Trip operations continue working normally
        val created = tripRepo.createTrip("Offline Trip", listOf("Cairo"), "2026-12-20", "2026-12-22", 2, 0, 5000.0, "EGP", "", "")
        assertEquals("Offline Trip", tripRepo.getTripByIdSync(created.id)?.name)
    }

    @Test
    fun `configureAppCheck fails closed when Firebase config or release recaptcha key is missing without crashing`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val emptyResources = object : Resources(baseContext.assets, baseContext.resources.displayMetrics, baseContext.resources.configuration) {
            @Deprecated("Deprecated in Java")
            override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = 0
        }
        val missingConfigContext = object : ContextWrapper(baseContext) {
            override fun getResources(): Resources = emptyResources
        }

        // Release mode with missing recaptcha_site_key must NOT treat debug intent token as release credentials
        val debugTokenIntent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "should-never-be-used-in-release")
        val releaseStatus = configureAppCheck(missingConfigContext, debugTokenIntent, isDebugBuild = false)
        assertFalse(releaseStatus.isAiAvailable)
        assertFalse(releaseStatus.isAppCheckInstalled)
        assertEquals(AppCheckProviderMode.NONE, releaseStatus.appCheckMode)
        assertFalse(releaseStatus.hasDebugTokenExtra)
    }

    @Test
    fun `network client declares dedicated OSM-compliant User-Agent header`() {
        val ua = com.example.core.network.NetworkClients.USER_AGENT
        assertTrue(ua.startsWith("WhatAroundMe-Android/"))
        assertTrue(ua.contains("https://github.com/sardeeena/Whataroundme"))
    }

    @Test
    fun `ai assistant dispatchGroundedTools surfaces explicit cached offline fallback and provider error statuses`() = runTest {
        val osmOk = zeroThrottleProvider(clientWithHandler { url ->
            when {
                url.contains("photon.komoot.io") -> jsonResponse(
                    url,
                    200,
                    """{"features":[{"geometry":{"coordinates":[31.2336,30.0478]},"properties":{"osm_id":88,"osm_type":"N","name":"Cairo Tower","osm_key":"tourism","osm_value":"attraction"}}]}"""
                )
                else -> jsonResponse(url, 200, "[]")
            }
        })
        val placeRepoWarm = PlaceRepository(osmOk, db.discoveryLocalDao())
        placeRepoWarm.searchText("Cairo Tower", GeoPoint(30.04, 31.23), null)

        val failingOsm = zeroThrottleProvider(clientWithHandler { url ->
            jsonResponse(url, 503, "{}")
        })
        val failingPlaceRepo = PlaceRepository(failingOsm, db.discoveryLocalDao())
        val failingStayProvider = object : com.example.core.providers.AccommodationProvider {
            override val providerId = "fail_stay"
            override val displayName = "Fail Stay"
            override val hasLiveInventoryApi = false
            override suspend fun searchAccommodations(filter: com.example.core.model.AccommodationSearchFilter) =
                Result.failure<List<com.example.core.model.Accommodation>>(IOException("Stay network down"))
            override fun buildAuthorizedPartnerSearchUrl(filter: com.example.core.model.AccommodationSearchFilter, propertyName: String?) =
                "https://www.booking.com"
        }
        val failingExpProvider = object : com.example.core.providers.ExperienceProvider {
            override val providerId = "fail_exp"
            override val displayName = "Fail Exp"
            override val hasLiveBookingApi = false
            override suspend fun searchExperiences(destinationQuery: String, category: com.example.core.model.ExperienceCategory?, center: GeoPoint?, limit: Int) =
                Result.failure<List<com.example.core.model.Experience>>(IOException("Experience timeout"))
            override fun buildExternalDiscoveryUrl(destinationQuery: String, activityQuery: String?) =
                "https://www.getyourguide.com"
        }

        val aiRepo = AiTravelAssistantRepository(
            placeRepository = failingPlaceRepo,
            stayRepository = StayRepository(failingStayProvider),
            experienceRepository = ExperienceRepository(failingExpProvider),
            routingProvider = OsrmRoutingProvider(clientWithHandler { url -> jsonResponse(url, 500, "{}") }),
            tripRepository = TripRepository(db.tripDao())
        )

        val plan = org.json.JSONObject(
            """
            {
              "destinationQuery":"Cairo",
              "searchPlacesQuery":"attraction",
              "searchAccommodations":true,
              "searchExperiencesQuery":"historical",
              "calculateRouteBetweenStops":true,
              "inspectActiveTrip":false,
              "proposedMutationType":"CREATE_TRIP",
              "proposedDaysCount":2,
              "proposedBudget":"NaN"
            }
            """.trimIndent()
        )
        val output = aiRepo.dispatchGroundedTools(
            plan = plan,
            activeTrip = null,
            currentLocation = null,
            destinationQuery = "Cairo",
            matchedDest = com.example.core.common.EgyptianDestinations.findById("cairo"),
            searchCenter = GeoPoint(30.04, 31.23),
            preferredCurrency = "EGP"
        )

        val results = output.toolResultsJson
        assertTrue(results.getString("placesStatus").startsWith("cached_offline_fallback"))
        assertEquals(1, output.places.size)
        assertTrue(results.getString("staysStatus").startsWith("error:"))
        assertTrue(results.getString("experiencesStatus").startsWith("error:"))
        // Non-finite proposedBudget falls back safely to 20000.0
        val action = output.pendingAction as com.example.data.repository.PendingAssistantAction.CreateTripProposal
        assertEquals(20000.0, action.budget, 0.01)
    }
}

