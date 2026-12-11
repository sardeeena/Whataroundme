package com.example.data.repository

import android.util.Log
import com.example.core.common.EgyptianDestinations
import com.example.core.common.GeoUtils
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationSearchFilter
import com.example.core.model.DataOrigin
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.Trip
import com.example.core.providers.RoutingProvider
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import com.example.core.common.DateUtils
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

sealed interface AssistantStreamEvent {
    data class ToolStatus(val label: String) : AssistantStreamEvent
    data class StreamingDelta(val fullText: String) : AssistantStreamEvent
    data class Completed(
        val finalText: String,
        val executedTools: List<String>,
        val places: List<Place>,
        val accommodations: List<Accommodation>,
        val experiences: List<Experience>,
        val pendingAction: PendingAssistantAction?
    ) : AssistantStreamEvent
    data class Failed(val message: String) : AssistantStreamEvent
}

sealed interface PendingAssistantAction {
    val summaryTitle: String
    val summaryDetail: String

    data class CreateTripProposal(
        override val summaryTitle: String,
        override val summaryDetail: String,
        val tripName: String,
        val destinations: List<String>,
        val startDateIso: String,
        val endDateIso: String,
        val budget: Double,
        val currency: String,
        val adults: Int,
        val plannedItems: List<ProposedItineraryEntry>
    ) : PendingAssistantAction

    data class AddItineraryItemProposal(
        override val summaryTitle: String,
        override val summaryDetail: String,
        val tripId: String,
        val dayNumber: Int,
        val entry: ProposedItineraryEntry
    ) : PendingAssistantAction

    data class RemoveItineraryItemProposal(
        override val summaryTitle: String,
        override val summaryDetail: String,
        val tripId: String,
        val itemId: String
    ) : PendingAssistantAction

    data class ReorderItineraryProposal(
        override val summaryTitle: String,
        override val summaryDetail: String,
        val tripId: String,
        val dayNumber: Int,
        val itemId: String,
        val moveEarlier: Boolean
    ) : PendingAssistantAction
}

data class ProposedItineraryEntry(
    val dayNumber: Int,
    val title: String,
    val type: ItineraryItemType,
    val startTimeMinutes: Int?,
    val latitude: Double?,
    val longitude: Double?,
    val notes: String,
    val estimatedCost: Double?
)

/**
 * Grounds Gemini responses in real discovery tools (OSM, OSRM, Room Trips).
 * Uses Firebase AI Logic (gemini-4-hydrogen + gemini-3.5-flash-lite failover).
 */
class AiTravelAssistantRepository(
    private val placeRepository: PlaceRepository,
    private val stayRepository: StayRepository,
    private val experienceRepository: ExperienceRepository,
    private val routingProvider: RoutingProvider,
    private val tripRepository: TripRepository,
    private val firebaseStatusProvider: () -> FirebaseRuntimeStatus = { FirebaseRuntimeRegistry.status.value }
) {
    companion object {
        private const val TAG = "AiTravelAssistant"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val plannerSchema = Schema.obj(
        properties = mapOf(
            "destinationQuery" to Schema.string(description = "Destination city/region name if mentioned, e.g. Hurghada or Cairo", nullable = true),
            "searchPlacesQuery" to Schema.string(description = "Query for searchPlaces() if restaurants/cafes/attractions/services are requested", nullable = true),
            "searchAccommodations" to Schema.boolean(description = "Whether to call searchAccommodation()"),
            "searchExperiencesQuery" to Schema.string(description = "Category or keyword for searchExperiences() such as boat, diving, safari, historical", nullable = true),
            "calculateRouteBetweenStops" to Schema.boolean(description = "Whether to call calculateRoute() on the active trip or found results"),
            "inspectActiveTrip" to Schema.boolean(description = "Whether to call getTripSummary() and calculateBudget()"),
            "proposedMutationType" to Schema.enumeration(
                values = listOf("NONE", "CREATE_TRIP", "ADD_ITEM", "REMOVE_ITEM", "REORDER_ITEM"),
                description = "Use CREATE_TRIP, ADD_ITEM, REMOVE_ITEM, or REORDER_ITEM only when user explicitly asks to create or modify a trip."
            ),
            "proposedTripName" to Schema.string(nullable = true),
            "proposedDaysCount" to Schema.integer(nullable = true),
            "proposedBudget" to Schema.double(nullable = true),
            "proposedCurrency" to Schema.string(nullable = true),
            "proposedTargetDayNumber" to Schema.integer(nullable = true),
            "proposedTargetItemTitle" to Schema.string(nullable = true)
        ),
        optionalProperties = listOf(
            "destinationQuery",
            "searchPlacesQuery",
            "searchExperiencesQuery",
            "proposedTripName",
            "proposedDaysCount",
            "proposedBudget",
            "proposedCurrency",
            "proposedTargetDayNumber",
            "proposedTargetItemTitle"
        )
    )

    private val plannerSystemInstruction = content {
        text(
            """
            You are the tool-dispatch planner for 'What around me?', an Egypt-first travel assistant.
            Analyze the user's request and active trip context and choose which real tools to run.
            Never invent hotels, prices, ratings, or confirmation numbers.
            Respond strictly matching the JSON schema.
            """.trimIndent()
        )
    }

    private val synthesisSystemInstruction = content {
        text(
            """
            You are the AI Travel Assistant inside 'What around me?' (tagline: Your world. Your trip. One app.).
            STRICT GROUNDING RULES:
            1. Recommend ONLY places, accommodations, and experiences returned in the TOOL_RESULTS JSON below.
            2. NEVER invent hotel names, operators, addresses, prices, ratings, availability, or booking confirmation numbers.
            3. Clearly label:
               - [OpenStreetMap Data] for places/lodging/operators discovered from OSM
               - [Estimated] for any rough travel budget guidance or straight-line fallback
               - [AI Suggestion] for day-by-day sequencing advice
               - [Partner Link Required] whenever live room rates/availability require opening Booking.com/Expedia/Viator/GetYourGuide
            4. If the user wrote in Arabic, reply fluently in natural Arabic. Otherwise reply in concise, helpful English.
            5. If a proposed trip creation or itinerary modification awaits confirmation, remind the user to tap Confirm Action.
            """.trimIndent()
        )
    }

    private fun createPlannerModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = plannerSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = plannerSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun createSynthesisModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = synthesisSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryPlanner by lazy { createPlannerModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackPlanner by lazy { createPlannerModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }
    private val primarySynthesis by lazy { createSynthesisModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackSynthesis by lazy { createSynthesisModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    fun processPrompt(
        userMessage: String,
        activeTrip: Trip?,
        currentLocation: GeoPoint?,
        preferredCurrency: String
    ): Flow<AssistantStreamEvent> = flow {
        val executedTools = mutableListOf<String>()
        var foundPlaces = emptyList<Place>()
        var foundStays = emptyList<Accommodation>()
        var foundExperiences = emptyList<Experience>()

        try {
            val firebaseStatus = firebaseStatusProvider()
            if (!firebaseStatus.isAiAvailable) {
                Log.w(TAG, "Cloud AI requested while Firebase state is ${firebaseStatus.state}")
                emit(
                    AssistantStreamEvent.Failed(
                        "${firebaseStatus.diagnosticSummary} Standard Explore, Stay, Experiences, and Trip Planner remain available offline."
                    )
                )
                return@flow
            }

            emit(AssistantStreamEvent.ToolStatus("Analyzing travel intent…"))

            val tripContextSummary = buildActiveTripContextJson(activeTrip)
            val plannerPrompt = """
                USER_REQUEST: $userMessage
                USER_CURRENCY: $preferredCurrency
                ACTIVE_TRIP_CONTEXT: $tripContextSummary
            """.trimIndent()

            val planJsonStr = runWithFallback(primaryPlanner, fallbackPlanner) { model ->
                val sb = StringBuilder()
                model.generateContentStream(plannerPrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }

            if (planJsonStr.isBlank()) {
                emit(AssistantStreamEvent.Failed("Assistant planner returned an empty response."))
                return@flow
            }

            val plan = parsePlannerJson(planJsonStr) ?: run {
                emit(AssistantStreamEvent.Failed("Assistant planner returned an unreadable plan format. Standard discovery and trip tools remain available."))
                return@flow
            }
            val destinationQuery = plan.optString("destinationQuery").takeIf { it.isNotBlank() }
                ?: activeTrip?.name
                ?: "Hurghada"
            val matchedDest = EgyptianDestinations.all.firstOrNull {
                destinationQuery.contains(it.nameEn, ignoreCase = true) ||
                    destinationQuery.contains(it.nameAr)
            }
            val searchCenter = matchedDest?.center ?: currentLocation ?: EgyptianDestinations.defaultLaunchDestination().center

            // Execute real searchPlaces()
            val placesQuery = plan.optString("searchPlacesQuery").takeIf { it.isNotBlank() }
            if (placesQuery != null) {
                emit(AssistantStreamEvent.ToolStatus("Running searchPlaces(\"$placesQuery\")…"))
                executedTools.add("searchPlaces(\"$placesQuery\")")
                foundPlaces = placeRepository.searchText(
                    query = "$placesQuery $destinationQuery".trim(),
                    center = searchCenter,
                    boundingBox = matchedDest?.boundingBox,
                    recordHistory = false
                ).getOrDefault(emptyList()).take(6)
            }

            // Execute real searchAccommodation()
            if (plan.optBoolean("searchAccommodations", false)) {
                emit(AssistantStreamEvent.ToolStatus("Running searchAccommodation(\"$destinationQuery\")…"))
                executedTools.add("searchAccommodation(\"$destinationQuery\")")
                foundStays = stayRepository.searchAccommodations(
                    AccommodationSearchFilter(
                        destinationQuery = destinationQuery,
                        adults = activeTrip?.adults ?: 2,
                        children = activeTrip?.children ?: 0,
                        boundingBox = matchedDest?.boundingBox
                    )
                ).getOrDefault(emptyList()).take(5)
            }

            // Execute real searchExperiences()
            val expQuery = plan.optString("searchExperiencesQuery").takeIf { it.isNotBlank() }
            if (expQuery != null) {
                emit(AssistantStreamEvent.ToolStatus("Running searchExperiences(\"$expQuery\")…"))
                executedTools.add("searchExperiences(\"$destinationQuery\", \"$expQuery\")")
                val expCat = inferExpCategory(expQuery)
                foundExperiences = experienceRepository.searchExperiences(
                    destinationQuery = destinationQuery,
                    category = expCat,
                    center = searchCenter
                ).getOrDefault(emptyList()).take(6)
            }

            // Execute getTripSummary() & calculateBudget() if requested
            var tripSummaryPayload = "none"
            if (activeTrip != null && plan.optBoolean("inspectActiveTrip", false)) {
                emit(AssistantStreamEvent.ToolStatus("Running getTripSummary() & calculateBudget()…"))
                executedTools.add("getTripSummary(\"${activeTrip.id}\")")
                executedTools.add("calculateBudget(\"${activeTrip.id}\")")
                val days = tripRepository.getDaysSync(activeTrip.id)
                val items = tripRepository.getItemsSync(activeTrip.id)
                val expenses = tripRepository.observeExpenses(activeTrip.id).first()
                val budget = BudgetCalculator.summarize(activeTrip, expenses, items)
                val conflicts = ItineraryConflictDetector.detect(activeTrip, days, items)
                tripSummaryPayload = JSONObject().apply {
                    put("tripName", activeTrip.name)
                    put("daysCount", days.size)
                    put("itemCount", items.size)
                    put("estimatedTotal", budget.estimatedTotal)
                    put("confirmedTotal", budget.confirmedTotal)
                    put("remainingBudget", budget.remainingBudget)
                    put("currency", budget.currency)
                    put("conflictsCount", conflicts.size)
                }.toString()
            }

            // Execute calculateRoute() if requested
            var routeSummaryText = "not_requested"
            if (plan.optBoolean("calculateRouteBetweenStops", false)) {
                val points = buildList {
                    if (activeTrip != null) {
                        tripRepository.getItemsSync(activeTrip.id)
                            .mapNotNull { item ->
                                if (item.latitude != null && item.longitude != null) {
                                    GeoPoint(item.latitude, item.longitude)
                                } else null
                            }
                            .let { addAll(it) }
                    }
                    if (size < 2) {
                        addAll(foundStays.take(1).map { it.coordinates })
                        addAll(foundExperiences.take(2).map { it.coordinates })
                        addAll(foundPlaces.take(2).map { it.coordinates })
                    }
                }
                if (points.size >= 2) {
                    emit(AssistantStreamEvent.ToolStatus("Running calculateRoute()…"))
                    executedTools.add("calculateRoute(${points.size} stops)")
                    val routeRes = routingProvider.calculateRoute(points.take(6)).getOrNull()
                    if (routeRes != null) {
                        routeSummaryText = "Distance: ${"%.1f".format(routeRes.totalDistanceMeters / 1000.0)} km, " +
                            "Est. duration: ${(routeRes.totalDurationSeconds / 60.0).toInt()} min (${routeRes.providerName})"
                    }
                }
            }

            // Build confirmation-gated proposal if mutation requested
            val pendingAction = buildPendingAction(
                plan = plan,
                activeTrip = activeTrip,
                destinationQuery = destinationQuery,
                preferredCurrency = preferredCurrency,
                stays = foundStays,
                experiences = foundExperiences,
                places = foundPlaces
            )

            val toolResultsJson = JSONObject().apply {
                put("destination", destinationQuery)
                put("places", JSONArray(foundPlaces.map { p ->
                    JSONObject().apply {
                        put("name", p.name)
                        put("category", p.category.labelEn)
                        put("address", p.address ?: "OSM coordinate")
                        put("source", "OpenStreetMap")
                    }
                }))
                put("accommodations", JSONArray(foundStays.map { s ->
                    JSONObject().apply {
                        put("name", s.name)
                        put("type", s.type.labelEn)
                        put("address", s.address ?: destinationQuery)
                        put("availability", "Check live availability with Booking.com partner link")
                    }
                }))
                put("experiences", JSONArray(foundExperiences.map { e ->
                    JSONObject().apply {
                        put("title", e.title)
                        put("category", e.category.labelEn)
                        put("operator", e.operator.name)
                        put("meetingPoint", e.meetingPoint ?: destinationQuery)
                        put("phone", e.operator.phone ?: "N/A")
                    }
                }))
                put("route", routeSummaryText)
                put("activeTripSummary", tripSummaryPayload)
                put("awaitingUserConfirmation", pendingAction?.summaryTitle ?: "none")
            }

            emit(AssistantStreamEvent.ToolStatus("Synthesizing grounded plan…"))
            val finalPrompt = """
                USER_REQUEST: $userMessage
                TOOL_RESULTS: $toolResultsJson
                Provide a clear, helpful, structured travel response strictly grounded in TOOL_RESULTS.
            """.trimIndent()

            val fullReply = runWithFallback(primarySynthesis, fallbackSynthesis) { model ->
                val sb = StringBuilder()
                model.generateContentStream(finalPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        emit(AssistantStreamEvent.StreamingDelta(sb.toString()))
                    }
                }
                sb.toString()
            }

            if (fullReply.isBlank()) {
                emit(AssistantStreamEvent.Failed("Model returned an empty response."))
            } else {
                emit(
                    AssistantStreamEvent.Completed(
                        finalText = fullReply,
                        executedTools = executedTools,
                        places = foundPlaces,
                        accommodations = foundStays,
                        experiences = foundExperiences,
                        pendingAction = pendingAction
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Travel Assistant timed out", e)
            emit(AssistantStreamEvent.Failed("Assistant request timed out. Standard map & trip tools remain available offline."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Travel Assistant failed", e)
            emit(AssistantStreamEvent.Failed(e.localizedMessage ?: "AI Travel Assistant is temporarily unavailable."))
        }
    }

    suspend fun executeConfirmedAction(action: PendingAssistantAction): Result<String> = runCatching {
        when (action) {
            is PendingAssistantAction.CreateTripProposal -> {
                val trip = tripRepository.createTrip(
                    name = action.tripName,
                    destinationNames = action.destinations,
                    startDateIso = action.startDateIso,
                    endDateIso = action.endDateIso,
                    adults = action.adults,
                    children = 0,
                    totalBudget = action.budget,
                    currency = action.currency,
                    preferences = "AI-assisted grounded itinerary",
                    notes = "Created with user confirmation via Travel Assistant"
                )
                val days = tripRepository.getDaysSync(trip.id)
                action.plannedItems.forEach { entry ->
                    val targetDay = days.firstOrNull { it.dayNumber == entry.dayNumber } ?: days.firstOrNull()
                    if (targetDay != null) {
                        tripRepository.addItineraryItem(
                            tripId = trip.id,
                            dayId = targetDay.id,
                            title = entry.title,
                            type = entry.type,
                            startTimeMinutes = entry.startTimeMinutes,
                            coordinates = if (entry.latitude != null && entry.longitude != null) {
                                GeoPoint(entry.latitude, entry.longitude)
                            } else null,
                            notes = entry.notes,
                            estimatedCost = entry.estimatedCost,
                            currency = action.currency,
                            origin = DataOrigin.AI_SUGGESTION
                        )
                    }
                }
                "Created trip '${trip.name}' with ${action.plannedItems.size} itinerary items."
            }
            is PendingAssistantAction.AddItineraryItemProposal -> {
                val days = tripRepository.getDaysSync(action.tripId)
                val targetDay = days.firstOrNull { it.dayNumber == action.dayNumber } ?: days.firstOrNull()
                    ?: error("No days found in active trip")
                tripRepository.addItineraryItem(
                    tripId = action.tripId,
                    dayId = targetDay.id,
                    title = action.entry.title,
                    type = action.entry.type,
                    startTimeMinutes = action.entry.startTimeMinutes,
                    coordinates = if (action.entry.latitude != null && action.entry.longitude != null) {
                        GeoPoint(action.entry.latitude, action.entry.longitude)
                    } else null,
                    notes = action.entry.notes,
                    estimatedCost = action.entry.estimatedCost,
                    origin = DataOrigin.AI_SUGGESTION
                )
                "Added '${action.entry.title}' to Day ${targetDay.dayNumber}."
            }
            is PendingAssistantAction.RemoveItineraryItemProposal -> {
                tripRepository.removeItineraryItem(action.itemId)
                "Removed item from itinerary."
            }
            is PendingAssistantAction.ReorderItineraryProposal -> {
                val days = tripRepository.getDaysSync(action.tripId)
                val targetDay = days.firstOrNull { it.dayNumber == action.dayNumber } ?: days.firstOrNull()
                    ?: error("Day not found")
                tripRepository.moveItemWithinDay(targetDay.id, action.itemId, action.moveEarlier)
                "Reordered itinerary on Day ${targetDay.dayNumber}."
            }
        }
    }

    private suspend fun buildActiveTripContextJson(activeTrip: Trip?): String {
        if (activeTrip == null) return "none"
        val days = tripRepository.getDaysSync(activeTrip.id)
        val items = tripRepository.getItemsSync(activeTrip.id)
        return JSONObject().apply {
            put("tripId", activeTrip.id)
            put("name", activeTrip.name)
            put("startDate", activeTrip.startDateIso)
            put("endDate", activeTrip.endDateIso)
            put("budget", activeTrip.totalBudget)
            put("currency", activeTrip.currency)
            put("daysCount", days.size)
            put("items", JSONArray(items.take(15).map { item ->
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("type", item.type.name)
                }
            }))
        }.toString()
    }

    private suspend fun buildPendingAction(
        plan: JSONObject,
        activeTrip: Trip?,
        destinationQuery: String,
        preferredCurrency: String,
        stays: List<Accommodation>,
        experiences: List<Experience>,
        places: List<Place>
    ): PendingAssistantAction? {
        val type = plan.optString("proposedMutationType", "NONE")
        return when (type) {
            "CREATE_TRIP" -> {
                val days = plan.optInt("proposedDaysCount", 3).coerceIn(1, 14)
                val start = DateUtils.todayPlusDaysIso(7)
                val end = DateUtils.addDays(start, days - 1)
                val tripName = plan.optString("proposedTripName").takeIf { it.isNotBlank() }
                    ?: "$destinationQuery ${days}-Day Trip"
                val budget = plan.optDouble("proposedBudget").takeIf { !it.isNaN() && it > 0 } ?: 20000.0
                val currency = plan.optString("proposedCurrency").takeIf { it.isNotBlank() } ?: preferredCurrency

                val proposedEntries = buildList {
                    stays.firstOrNull()?.let { stay ->
                        add(
                            ProposedItineraryEntry(
                                dayNumber = 1,
                                title = stay.name,
                                type = ItineraryItemType.ACCOMMODATION,
                                startTimeMinutes = 14 * 60,
                                latitude = stay.coordinates.latitude,
                                longitude = stay.coordinates.longitude,
                                notes = "Check-in & verify live availability via Booking.com partner link.",
                                estimatedCost = null
                            )
                        )
                    }
                    experiences.take(days).forEachIndexed { idx, exp ->
                        add(
                            ProposedItineraryEntry(
                                dayNumber = (idx + 1).coerceAtMost(days),
                                title = exp.title,
                                type = ItineraryItemType.EXCURSION,
                                startTimeMinutes = 9 * 60 + 30,
                                latitude = exp.coordinates.latitude,
                                longitude = exp.coordinates.longitude,
                                notes = "Operator: ${exp.operator.name}. Meeting point: ${exp.meetingPoint ?: destinationQuery}",
                                estimatedCost = null
                            )
                        )
                    }
                    places.take(days).forEachIndexed { idx, place ->
                        add(
                            ProposedItineraryEntry(
                                dayNumber = (idx + 1).coerceAtMost(days),
                                title = place.name,
                                type = ItineraryItemType.RESTAURANT,
                                startTimeMinutes = 19 * 60,
                                latitude = place.coordinates.latitude,
                                longitude = place.coordinates.longitude,
                                notes = "Discovered via OpenStreetMap",
                                estimatedCost = null
                            )
                        )
                    }
                }
                PendingAssistantAction.CreateTripProposal(
                    summaryTitle = "Create Trip: $tripName",
                    summaryDetail = "$days days (${start} → ${end}) · Budget: $budget $currency · ${proposedEntries.size} real stops",
                    tripName = tripName,
                    destinations = listOf(destinationQuery),
                    startDateIso = start,
                    endDateIso = end,
                    budget = budget,
                    currency = currency,
                    adults = 2,
                    plannedItems = proposedEntries
                )
            }
            "ADD_ITEM" -> {
                val trip = activeTrip ?: return null
                val dayNum = plan.optInt("proposedTargetDayNumber", 1).coerceAtLeast(1)
                val chosenTitle = experiences.firstOrNull()?.title
                    ?: stays.firstOrNull()?.name
                    ?: places.firstOrNull()?.name
                    ?: plan.optString("proposedTargetItemTitle").takeIf { it.isNotBlank() }
                    ?: return null
                val coord = experiences.firstOrNull()?.coordinates
                    ?: stays.firstOrNull()?.coordinates
                    ?: places.firstOrNull()?.coordinates
                PendingAssistantAction.AddItineraryItemProposal(
                    summaryTitle = "Add to Day $dayNum of '${trip.name}'",
                    summaryDetail = chosenTitle,
                    tripId = trip.id,
                    dayNumber = dayNum,
                    entry = ProposedItineraryEntry(
                        dayNumber = dayNum,
                        title = chosenTitle,
                        type = if (experiences.isNotEmpty()) ItineraryItemType.EXCURSION else ItineraryItemType.ACTIVITY,
                        startTimeMinutes = 10 * 60,
                        latitude = coord?.latitude,
                        longitude = coord?.longitude,
                        notes = "Added via Travel Assistant",
                        estimatedCost = null
                    )
                )
            }
            "REMOVE_ITEM" -> {
                val trip = activeTrip ?: return null
                val targetHint = plan.optString("proposedTargetItemTitle").lowercase()
                val items = tripRepository.getItemsSync(trip.id)
                val match = items.firstOrNull { it.title.lowercase().contains(targetHint) } ?: items.lastOrNull() ?: return null
                PendingAssistantAction.RemoveItineraryItemProposal(
                    summaryTitle = "Remove '${match.title}' from '${trip.name}'",
                    summaryDetail = "This will remove the scheduled item from your itinerary.",
                    tripId = trip.id,
                    itemId = match.id
                )
            }
            "REORDER_ITEM" -> {
                val trip = activeTrip ?: return null
                val targetHint = plan.optString("proposedTargetItemTitle").lowercase()
                val items = tripRepository.getItemsSync(trip.id)
                val match = items.firstOrNull { it.title.lowercase().contains(targetHint) } ?: items.firstOrNull() ?: return null
                val dayNum = plan.optInt("proposedTargetDayNumber", 1).coerceAtLeast(1)
                PendingAssistantAction.ReorderItineraryProposal(
                    summaryTitle = "Reorder '${match.title}'",
                    summaryDetail = "Adjust schedule order on Day $dayNum of '${trip.name}'.",
                    tripId = trip.id,
                    dayNumber = dayNum,
                    itemId = match.id,
                    moveEarlier = true
                )
            }
            else -> null
        }
    }

    private fun inferExpCategory(query: String): ExperienceCategory? {
        val q = query.lowercase()
        return when {
            "boat" in q || "بحري" in q -> ExperienceCategory.BOAT_TRIP
            "div" in q || "غوص" in q -> ExperienceCategory.SCUBA_DIVING
            "snorkel" in q -> ExperienceCategory.SNORKELING
            "safari" in q || "desert" in q || "سفاري" in q -> ExperienceCategory.DESERT_SAFARI
            "pyramid" in q || "museum" in q || "histor" in q -> ExperienceCategory.HISTORICAL_TOUR
            else -> null
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    internal fun parsePlannerJson(raw: String): JSONObject? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (cleaned.isBlank()) return null
        return try {
            JSONObject(cleaned)
        } catch (_: JSONException) {
            null
        }
    }
}
