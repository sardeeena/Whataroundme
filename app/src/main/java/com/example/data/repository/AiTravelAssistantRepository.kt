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
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.Place
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.providers.RoutingProvider
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.example.core.security.SecurityValidators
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

data class TripProposalFieldAssumptions(
    val isTripNameAssumed: Boolean = false,
    val isStartDateAssumed: Boolean = false,
    val isDaysCountAssumed: Boolean = false,
    val isBudgetAssumed: Boolean = false,
    val isCurrencyAssumed: Boolean = false,
    val isAdultsAssumed: Boolean = false
) {
    fun hasAnyAssumedField(): Boolean =
        isTripNameAssumed || isStartDateAssumed || isDaysCountAssumed ||
            isBudgetAssumed || isCurrencyAssumed || isAdultsAssumed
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
        val plannedItems: List<ProposedItineraryEntry>,
        val assumptions: TripProposalFieldAssumptions = TripProposalFieldAssumptions()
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
open class AiTravelAssistantRepository(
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
        const val MAX_PROMPT_LENGTH = 1000
        const val MAX_PLANNER_JSON_CHARS = 16_384
        const val MAX_AI_RESPONSE_CHARS = 32_768
        const val MIN_TARGET_HINT_LENGTH = 3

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
            "proposedStartDateIso" to Schema.string(description = "YYYY-MM-DD start date ONLY if explicitly provided by the user", nullable = true),
            "proposedDaysCount" to Schema.integer(description = "Day count ONLY if explicitly provided by the user", nullable = true),
            "proposedBudget" to Schema.double(description = "Total budget ONLY if explicitly provided by the user", nullable = true),
            "proposedCurrency" to Schema.string(description = "Currency code ONLY if explicitly provided by the user", nullable = true),
            "proposedAdults" to Schema.integer(description = "Adult traveler count ONLY if explicitly provided by the user", nullable = true),
            "proposedTargetDayNumber" to Schema.integer(nullable = true),
            "proposedTargetItemTitle" to Schema.string(description = "Exact itinerary item title matching ACTIVE_TRIP_CONTEXT items for REMOVE_ITEM or REORDER_ITEM", nullable = true),
            "proposedMoveDirection" to Schema.enumeration(
                values = listOf("EARLIER", "LATER"),
                description = "For REORDER_ITEM only: EARLIER moves an item earlier/up in the day, LATER moves it later/down."
            )
        ),
        optionalProperties = listOf(
            "destinationQuery",
            "searchPlacesQuery",
            "searchExperiencesQuery",
            "proposedTripName",
            "proposedStartDateIso",
            "proposedDaysCount",
            "proposedBudget",
            "proposedCurrency",
            "proposedAdults",
            "proposedTargetDayNumber",
            "proposedTargetItemTitle",
            "proposedMoveDirection"
        )
    )

    private val plannerSystemInstruction = content {
        text(
            """
            You are the tool-dispatch planner for 'What around me?', an Egypt-first travel assistant.
            Analyze the user's request and active trip context and choose which real tools to run.
            Never invent hotels, prices, ratings, or confirmation numbers.
            Only populate proposedStartDateIso, proposedDaysCount, proposedBudget, proposedCurrency, or proposedAdults when the user explicitly supplied them; otherwise leave them null.
            For REMOVE_ITEM or REORDER_ITEM, copy the exact matching item title from ACTIVE_TRIP_CONTEXT into proposedTargetItemTitle, and for REORDER_ITEM set proposedMoveDirection to EARLIER or LATER. If the target item or direction is unclear, leave proposedMutationType as NONE.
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
               - [Estimated] for any rough travel budget guidance, assumed defaults (such as default start dates, trip durations, guest counts, or placeholder budgets), or straight-line fallback
               - [AI Suggestion] for day-by-day sequencing advice
               - [Partner Link Required] whenever live room rates/availability require opening Booking.com/Expedia/Viator/GetYourGuide
            4. Never claim that assumed defaults listed in TOOL_RESULTS.assumedDefaults were supplied by the user. Present them transparently as editable suggestions.
            5. If the user wrote in Arabic, reply fluently in natural Arabic. Otherwise reply in concise, helpful English.
            6. If a proposed trip creation or itinerary modification awaits confirmation, remind the user to review/edit and tap Confirm Action.
            7. If TOOL_RESULTS.mutationValidationError is non-empty, explain why the itinerary change could not be staged and ask the user for clarification; never claim an edit was applied.
            8. If TOOL_RESULTS indicates "cached_offline_fallback" or "error" in placesStatus/staysStatus/experiencesStatus/route, inform the user transparently that live data could not be fetched.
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

    open fun processPrompt(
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

            val sanitizedMessage = SecurityValidators.sanitizeUserText(userMessage, maxLength = MAX_PROMPT_LENGTH + 1)
            if (sanitizedMessage.isBlank()) {
                emit(AssistantStreamEvent.Failed("Please enter a travel request before contacting the assistant."))
                return@flow
            }
            if (sanitizedMessage.length > MAX_PROMPT_LENGTH) {
                emit(AssistantStreamEvent.Failed("Prompt exceeds the $MAX_PROMPT_LENGTH-character limit. Please shorten your request."))
                return@flow
            }

            emit(AssistantStreamEvent.ToolStatus("Analyzing travel intent…"))

            val tripContextSummary = buildActiveTripContextJson(activeTrip)
            val plannerPrompt = """
                USER_REQUEST: $sanitizedMessage
                USER_CURRENCY: $preferredCurrency
                ACTIVE_TRIP_CONTEXT: $tripContextSummary
            """.trimIndent()

            var plannerExceededLimit = false
            val planJsonStr = runWithFallback(primaryPlanner, fallbackPlanner) { model ->
                val sb = StringBuilder()
                model.generateContentStream(plannerPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (sb.length + piece.length > MAX_PLANNER_JSON_CHARS) {
                        plannerExceededLimit = true
                    } else {
                        sb.append(piece)
                    }
                }
                sb.toString()
            }

            if (plannerExceededLimit) {
                emit(AssistantStreamEvent.Failed("Assistant planner response exceeded safe size limits. Please refine your request."))
                return@flow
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

            val executed = dispatchGroundedTools(
                plan = plan,
                activeTrip = activeTrip,
                currentLocation = currentLocation,
                destinationQuery = destinationQuery,
                matchedDest = matchedDest,
                searchCenter = searchCenter,
                preferredCurrency = preferredCurrency,
                onToolStatus = { status -> emit(AssistantStreamEvent.ToolStatus(status)) }
            )
            executedTools.addAll(executed.executedTools)
            foundPlaces = executed.places
            foundStays = executed.stays
            foundExperiences = executed.experiences
            val pendingAction = executed.pendingAction
            val toolResultsJson = executed.toolResultsJson

            emit(AssistantStreamEvent.ToolStatus("Synthesizing grounded plan…"))
            val finalPrompt = """
                USER_REQUEST: $sanitizedMessage
                TOOL_RESULTS: $toolResultsJson
                Provide a clear, helpful, structured travel response strictly grounded in TOOL_RESULTS.
            """.trimIndent()

            val fullReply = runWithFallback(primarySynthesis, fallbackSynthesis) { model ->
                val sb = StringBuilder()
                var truncated = false
                model.generateContentStream(finalPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty() && !truncated) {
                        val remaining = MAX_AI_RESPONSE_CHARS - sb.length
                        if (remaining <= 0) {
                            truncated = true
                        } else if (delta.length > remaining) {
                            sb.append(delta.take(remaining))
                            sb.append("\n\n[Response truncated at safe length limit.]")
                            truncated = true
                        } else {
                            sb.append(delta)
                            emit(AssistantStreamEvent.StreamingDelta(sb.toString()))
                        }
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

    open suspend fun executeConfirmedAction(action: PendingAssistantAction): Result<String> = runCatching {
        when (action) {
            is PendingAssistantAction.CreateTripProposal -> {
                val cleanName = action.tripName.trim()
                require(cleanName.isNotBlank()) { "Trip name must not be blank." }
                require(DateUtils.parseEpochDay(action.startDateIso) != null) { "Invalid start date: ${action.startDateIso}" }
                require(DateUtils.parseEpochDay(action.endDateIso) != null) { "Invalid end date: ${action.endDateIso}" }
                require(!DateUtils.isBefore(action.endDateIso, action.startDateIso)) { "End date cannot precede start date." }
                require(action.budget.isFinite() && action.budget >= 0.0) { "Budget must be finite and non-negative." }
                val trip = tripRepository.createTrip(
                    name = cleanName,
                    destinationNames = action.destinations,
                    startDateIso = action.startDateIso,
                    endDateIso = action.endDateIso,
                    adults = action.adults.coerceAtLeast(1),
                    children = 0,
                    totalBudget = action.budget,
                    currency = action.currency.trim().ifBlank { "EGP" },
                    preferences = "AI-assisted grounded itinerary",
                    notes = "Created with user confirmation via Travel Assistant"
                )
                val days = tripRepository.getDaysSync(trip.id)
                var addedCount = 0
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
                        addedCount++
                    }
                }
                "Created trip '${trip.name}' with $addedCount itinerary items."
            }
            is PendingAssistantAction.AddItineraryItemProposal -> {
                val trip = tripRepository.getTripByIdSync(action.tripId)
                    ?: error("Target trip no longer exists.")
                val days = tripRepository.getDaysSync(trip.id)
                val targetDay = days.firstOrNull { it.dayNumber == action.dayNumber }
                    ?: error("Day ${action.dayNumber} does not exist in '${trip.name}'.")
                val added = tripRepository.addItineraryItem(
                    tripId = trip.id,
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
                val persisted = tripRepository.getItemsSync(trip.id).any { it.id == added.id }
                check(persisted) { "Itinerary item was not persisted." }
                "Added '${action.entry.title}' to Day ${targetDay.dayNumber}."
            }
            is PendingAssistantAction.RemoveItineraryItemProposal -> {
                val existing = tripRepository.getItemsSync(action.tripId)
                    .firstOrNull { it.id == action.itemId }
                    ?: error("Target itinerary item no longer exists in this trip.")
                tripRepository.removeItineraryItem(existing.id)
                val stillPresent = tripRepository.getItemsSync(action.tripId).any { it.id == existing.id }
                check(!stillPresent) { "Failed to verify itinerary item removal." }
                "Removed '${existing.title}' from itinerary."
            }
            is PendingAssistantAction.ReorderItineraryProposal -> {
                val trip = tripRepository.getTripByIdSync(action.tripId)
                    ?: error("Target trip no longer exists.")
                val days = tripRepository.getDaysSync(trip.id)
                val targetDay = days.firstOrNull { it.dayNumber == action.dayNumber }
                    ?: error("Day ${action.dayNumber} does not exist in '${trip.name}'.")
                val beforeOrder = tripRepository.getItemsSync(trip.id)
                    .filter { it.dayId == targetDay.id }
                    .sortedBy { it.sortOrder }
                val beforeIdx = beforeOrder.indexOfFirst { it.id == action.itemId }
                if (beforeIdx == -1) {
                    error("Target item does not belong to Day ${targetDay.dayNumber} of '${trip.name}'.")
                }
                val expectedIdx = if (action.moveEarlier) beforeIdx - 1 else beforeIdx + 1
                if (expectedIdx !in beforeOrder.indices) {
                    val boundary = if (action.moveEarlier) "first" else "last"
                    error("'${beforeOrder[beforeIdx].title}' is already the $boundary stop on Day ${targetDay.dayNumber}.")
                }
                val moved = tripRepository.moveItemWithinDay(targetDay.id, action.itemId, action.moveEarlier)
                check(moved) { "Could not reorder '${beforeOrder[beforeIdx].title}' on Day ${targetDay.dayNumber}." }
                val afterOrder = tripRepository.getItemsSync(trip.id)
                    .filter { it.dayId == targetDay.id }
                    .sortedBy { it.sortOrder }
                val afterIdx = afterOrder.indexOfFirst { it.id == action.itemId }
                check(afterIdx == expectedIdx) { "Itinerary order did not change as expected." }
                "Moved '${afterOrder[afterIdx].title}' ${if (action.moveEarlier) "earlier" else "later"} on Day ${targetDay.dayNumber}."
            }
        }
    }

    private suspend fun buildActiveTripContextJson(activeTrip: Trip?): String {
        if (activeTrip == null) return "none"
        val days = tripRepository.getDaysSync(activeTrip.id)
        val dayNumbersById = days.associate { it.id to it.dayNumber }
        val items = tripRepository.getItemsSync(activeTrip.id)
        return JSONObject().apply {
            put("tripId", activeTrip.id)
            put("name", activeTrip.name)
            put("startDate", activeTrip.startDateIso)
            put("endDate", activeTrip.endDateIso)
            put("budget", activeTrip.totalBudget)
            put("currency", activeTrip.currency)
            put("daysCount", days.size)
            put("items", JSONArray(items.take(25).map { item ->
                JSONObject().apply {
                    put("id", item.id)
                    put("dayNumber", dayNumbersById[item.dayId] ?: 0)
                    put("sortOrder", item.sortOrder)
                    put("title", item.title)
                    put("type", item.type.name)
                }
            }))
        }.toString()
    }

    internal data class ActionResolution(
        val pendingAction: PendingAssistantAction? = null,
        val validationError: String? = null
    )

    private sealed interface TargetItemResolution {
        data class Resolved(val item: ItineraryItem, val day: TripDay) : TargetItemResolution
        data class Rejected(val reason: String) : TargetItemResolution
    }

    private fun resolveTargetDay(
        plan: JSONObject,
        days: List<TripDay>,
        tripName: String
    ): Result<TripDay?> {
        if (!plan.has("proposedTargetDayNumber") || plan.isNull("proposedTargetDayNumber")) {
            return Result.success(null)
        }
        val dayNum = plan.optInt("proposedTargetDayNumber", -1)
        if (dayNum < 1) {
            return Result.failure(IllegalArgumentException("invalid_target_day: Target day must be 1 or greater."))
        }
        val matched = days.firstOrNull { it.dayNumber == dayNum }
            ?: return Result.failure(
                IllegalArgumentException("invalid_target_day: Day $dayNum does not exist in '$tripName' (valid days: 1..${days.size}).")
            )
        return Result.success(matched)
    }

    private fun resolveUniqueTargetItem(
        rawTitleHint: String?,
        tripName: String,
        days: List<TripDay>,
        items: List<ItineraryItem>,
        requestedDay: TripDay?
    ): TargetItemResolution {
        val hint = SecurityValidators.sanitizeUserText(rawTitleHint.orEmpty(), 200).trim()
        if (hint.isBlank()) {
            return TargetItemResolution.Rejected("missing_target_item: Exact itinerary item title was not specified.")
        }
        val candidates = if (requestedDay != null) {
            items.filter { it.dayId == requestedDay.id }
        } else {
            items
        }
        if (candidates.isEmpty()) {
            val scope = if (requestedDay != null) "Day ${requestedDay.dayNumber} of '$tripName'" else "'$tripName'"
            return TargetItemResolution.Rejected("target_item_not_found: No itinerary items exist in $scope.")
        }

        val normalizedHint = hint.lowercase()
        val exactMatches = candidates.filter { it.title.trim().lowercase() == normalizedHint }
        val resolvedMatches = when {
            exactMatches.size == 1 -> exactMatches
            exactMatches.size > 1 -> return TargetItemResolution.Rejected(
                "ambiguous_target_item: Multiple items are named '$hint' (${exactMatches.joinToString { "'${it.title}'" }}). Please specify which day."
            )
            hint.length < MIN_TARGET_HINT_LENGTH -> return TargetItemResolution.Rejected(
                "ambiguous_target_item: Item reference '$hint' is too short to uniquely identify a stop."
            )
            else -> {
                val partialMatches = candidates.filter { it.title.trim().lowercase().contains(normalizedHint) }
                when {
                    partialMatches.isEmpty() -> return TargetItemResolution.Rejected(
                        "target_item_not_found: No itinerary item matching '$hint' was found."
                    )
                    partialMatches.size > 1 -> return TargetItemResolution.Rejected(
                        "ambiguous_target_item: '$hint' matches multiple items (${partialMatches.joinToString { "'${it.title}'" }}). Please name the exact stop."
                    )
                    else -> partialMatches
                }
            }
        }

        val matchedItem = resolvedMatches.single()
        val itemDay = days.firstOrNull { it.id == matchedItem.dayId }
            ?: return TargetItemResolution.Rejected("invalid_target_day: Target item '${matchedItem.title}' does not belong to a valid trip day.")
        if (requestedDay != null && itemDay.id != requestedDay.id) {
            return TargetItemResolution.Rejected(
                "wrong_target_day: '${matchedItem.title}' belongs to Day ${itemDay.dayNumber}, not Day ${requestedDay.dayNumber}."
            )
        }
        return TargetItemResolution.Resolved(matchedItem, itemDay)
    }

    internal suspend fun buildPendingAction(
        plan: JSONObject,
        activeTrip: Trip?,
        destinationQuery: String,
        preferredCurrency: String,
        stays: List<Accommodation>,
        experiences: List<Experience>,
        places: List<Place>
    ): ActionResolution {
        val type = plan.optString("proposedMutationType", "NONE")
        return when (type) {
            "CREATE_TRIP" -> {
                val rawDays = if (plan.has("proposedDaysCount") && !plan.isNull("proposedDaysCount")) {
                    plan.optInt("proposedDaysCount", -1)
                } else -1
                val isDaysAssumed = rawDays !in 1..14
                val days = if (isDaysAssumed) 3 else rawDays

                val rawStart = plan.optString("proposedStartDateIso").trim()
                val isStartAssumed = rawStart.isBlank() || DateUtils.parseEpochDay(rawStart) == null
                val start = if (isStartAssumed) DateUtils.todayPlusDaysIso(7) else rawStart
                val end = DateUtils.addDays(start, days - 1)

                val rawTripName = SecurityValidators.sanitizeUserText(plan.optString("proposedTripName"), 80)
                val isTripNameAssumed = rawTripName.isBlank()
                val tripName = if (isTripNameAssumed) "$destinationQuery ${days}-Day Trip" else rawTripName

                val rawBudget = if (plan.has("proposedBudget") && !plan.isNull("proposedBudget")) {
                    plan.optDouble("proposedBudget", Double.NaN)
                } else Double.NaN
                val isBudgetAssumed = !(rawBudget.isFinite() && rawBudget > 0.0)
                val budget = if (isBudgetAssumed) 20_000.0 else rawBudget

                val rawCurrency = plan.optString("proposedCurrency").trim()
                val isCurrencyAssumed = rawCurrency.isBlank()
                val currency = if (isCurrencyAssumed) preferredCurrency else rawCurrency.uppercase()

                val rawAdults = if (plan.has("proposedAdults") && !plan.isNull("proposedAdults")) {
                    plan.optInt("proposedAdults", -1)
                } else -1
                val isAdultsAssumed = rawAdults !in 1..20
                val adults = if (isAdultsAssumed) 2 else rawAdults

                val assumptions = TripProposalFieldAssumptions(
                    isTripNameAssumed = isTripNameAssumed,
                    isStartDateAssumed = isStartAssumed,
                    isDaysCountAssumed = isDaysAssumed,
                    isBudgetAssumed = isBudgetAssumed,
                    isCurrencyAssumed = isCurrencyAssumed,
                    isAdultsAssumed = isAdultsAssumed
                )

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
                ActionResolution(
                    pendingAction = PendingAssistantAction.CreateTripProposal(
                        summaryTitle = "Create Trip: $tripName",
                        summaryDetail = "$days days ($start → $end) · Budget: $budget $currency · $adults adults · ${proposedEntries.size} real stops",
                        tripName = tripName,
                        destinations = listOf(destinationQuery),
                        startDateIso = start,
                        endDateIso = end,
                        budget = budget,
                        currency = currency,
                        adults = adults,
                        plannedItems = proposedEntries,
                        assumptions = assumptions
                    )
                )
            }
            "ADD_ITEM" -> {
                val trip = activeTrip
                    ?: return ActionResolution(validationError = "no_active_trip: Select or create an active trip first.")
                val days = tripRepository.getDaysSync(trip.id)
                val dayResult = resolveTargetDay(plan, days, trip.name)
                if (dayResult.isFailure) {
                    return ActionResolution(validationError = dayResult.exceptionOrNull()?.message)
                }
                val targetDay = dayResult.getOrNull() ?: days.firstOrNull()
                    ?: return ActionResolution(validationError = "invalid_target_day: '${trip.name}' has no itinerary days.")
                val chosenTitle = experiences.firstOrNull()?.title
                    ?: stays.firstOrNull()?.name
                    ?: places.firstOrNull()?.name
                    ?: SecurityValidators.sanitizeUserText(plan.optString("proposedTargetItemTitle"), 200).takeIf { it.isNotBlank() }
                    ?: return ActionResolution(validationError = "missing_target_item: Could not determine which stop to add.")
                val coord = experiences.firstOrNull()?.coordinates
                    ?: stays.firstOrNull()?.coordinates
                    ?: places.firstOrNull()?.coordinates
                ActionResolution(
                    pendingAction = PendingAssistantAction.AddItineraryItemProposal(
                        summaryTitle = "Add to Day ${targetDay.dayNumber} of '${trip.name}'",
                        summaryDetail = chosenTitle,
                        tripId = trip.id,
                        dayNumber = targetDay.dayNumber,
                        entry = ProposedItineraryEntry(
                            dayNumber = targetDay.dayNumber,
                            title = chosenTitle,
                            type = if (experiences.isNotEmpty()) ItineraryItemType.EXCURSION else ItineraryItemType.ACTIVITY,
                            startTimeMinutes = 10 * 60,
                            latitude = coord?.latitude,
                            longitude = coord?.longitude,
                            notes = "Added via Travel Assistant",
                            estimatedCost = null
                        )
                    )
                )
            }
            "REMOVE_ITEM" -> {
                val trip = activeTrip
                    ?: return ActionResolution(validationError = "no_active_trip: Select an active trip before removing an item.")
                val days = tripRepository.getDaysSync(trip.id)
                val items = tripRepository.getItemsSync(trip.id)
                val dayResult = resolveTargetDay(plan, days, trip.name)
                if (dayResult.isFailure) {
                    return ActionResolution(validationError = dayResult.exceptionOrNull()?.message)
                }
                when (val resolution = resolveUniqueTargetItem(
                    rawTitleHint = plan.optString("proposedTargetItemTitle"),
                    tripName = trip.name,
                    days = days,
                    items = items,
                    requestedDay = dayResult.getOrNull()
                )) {
                    is TargetItemResolution.Rejected -> ActionResolution(validationError = resolution.reason)
                    is TargetItemResolution.Resolved -> ActionResolution(
                        pendingAction = PendingAssistantAction.RemoveItineraryItemProposal(
                            summaryTitle = "Remove '${resolution.item.title}' from '${trip.name}' (Day ${resolution.day.dayNumber})",
                            summaryDetail = "Removes '${resolution.item.title}' from Day ${resolution.day.dayNumber} of your itinerary.",
                            tripId = trip.id,
                            itemId = resolution.item.id
                        )
                    )
                }
            }
            "REORDER_ITEM" -> {
                val trip = activeTrip
                    ?: return ActionResolution(validationError = "no_active_trip: Select an active trip before reordering items.")
                val days = tripRepository.getDaysSync(trip.id)
                val items = tripRepository.getItemsSync(trip.id)
                val dayResult = resolveTargetDay(plan, days, trip.name)
                if (dayResult.isFailure) {
                    return ActionResolution(validationError = dayResult.exceptionOrNull()?.message)
                }
                val direction = plan.optString("proposedMoveDirection").trim().uppercase()
                val moveEarlier = when (direction) {
                    "EARLIER" -> true
                    "LATER" -> false
                    else -> return ActionResolution(
                        validationError = "missing_reorder_direction: Specify whether to move the stop EARLIER or LATER."
                    )
                }
                when (val resolution = resolveUniqueTargetItem(
                    rawTitleHint = plan.optString("proposedTargetItemTitle"),
                    tripName = trip.name,
                    days = days,
                    items = items,
                    requestedDay = dayResult.getOrNull()
                )) {
                    is TargetItemResolution.Rejected -> ActionResolution(validationError = resolution.reason)
                    is TargetItemResolution.Resolved -> {
                        val dayItems = items.filter { it.dayId == resolution.day.id }.sortedBy { it.sortOrder }
                        val idx = dayItems.indexOfFirst { it.id == resolution.item.id }
                        if (dayItems.size < 2) {
                            return ActionResolution(
                                validationError = "cannot_reorder_single_item: Day ${resolution.day.dayNumber} only has one item."
                            )
                        }
                        if (moveEarlier && idx == 0) {
                            return ActionResolution(
                                validationError = "already_at_start: '${resolution.item.title}' is already the first stop on Day ${resolution.day.dayNumber}."
                            )
                        }
                        if (!moveEarlier && idx == dayItems.lastIndex) {
                            return ActionResolution(
                                validationError = "already_at_end: '${resolution.item.title}' is already the last stop on Day ${resolution.day.dayNumber}."
                            )
                        }
                        val dirLabel = if (moveEarlier) "earlier" else "later"
                        ActionResolution(
                            pendingAction = PendingAssistantAction.ReorderItineraryProposal(
                                summaryTitle = "Move '${resolution.item.title}' $dirLabel",
                                summaryDetail = "Adjust schedule order on Day ${resolution.day.dayNumber} of '${trip.name}' ($dirLabel).",
                                tripId = trip.id,
                                dayNumber = resolution.day.dayNumber,
                                itemId = resolution.item.id,
                                moveEarlier = moveEarlier
                            )
                        )
                    }
                }
            }
            else -> ActionResolution()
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

    internal data class ToolDispatchOutput(
        val executedTools: List<String>,
        val places: List<Place>,
        val stays: List<Accommodation>,
        val experiences: List<Experience>,
        val pendingAction: PendingAssistantAction?,
        val toolResultsJson: JSONObject
    )

    internal suspend fun dispatchGroundedTools(
        plan: JSONObject,
        activeTrip: Trip?,
        currentLocation: GeoPoint?,
        destinationQuery: String,
        matchedDest: com.example.core.model.Destination?,
        searchCenter: GeoPoint,
        preferredCurrency: String,
        onToolStatus: suspend (String) -> Unit = {}
    ): ToolDispatchOutput {
        val executedTools = mutableListOf<String>()
        var foundPlaces = emptyList<Place>()
        var placesStatus = "not_requested"
        var foundStays = emptyList<Accommodation>()
        var staysStatus = "not_requested"
        var foundExperiences = emptyList<Experience>()
        var experiencesStatus = "not_requested"

        val placesQuery = plan.optString("searchPlacesQuery").takeIf { it.isNotBlank() }
        if (placesQuery != null) {
            onToolStatus("Running searchPlaces(\"$placesQuery\")…")
            executedTools.add("searchPlaces(\"$placesQuery\")")
            val placesRes = placeRepository.searchText(
                query = "$placesQuery $destinationQuery".trim(),
                center = searchCenter,
                boundingBox = matchedDest?.boundingBox,
                recordHistory = false
            )
            placesRes.fold(
                onSuccess = { list ->
                    foundPlaces = list.take(6)
                    placesStatus = if (foundPlaces.isEmpty()) "ok_empty" else "ok"
                },
                onFailure = { err ->
                    val cached = placeRepository.getCachedPlacesFallback()
                        .filter { p ->
                            p.city.equals(destinationQuery, ignoreCase = true) ||
                                p.name.contains(destinationQuery, ignoreCase = true) ||
                                (p.address?.contains(destinationQuery, ignoreCase = true) == true)
                        }
                        .ifEmpty { placeRepository.getCachedPlacesFallback() }
                        .take(6)
                    foundPlaces = cached
                    val reason = err.localizedMessage ?: "provider unavailable"
                    placesStatus = if (cached.isNotEmpty()) {
                        "cached_offline_fallback ($reason)"
                    } else {
                        "error: $reason"
                    }
                }
            )
        }

        if (plan.optBoolean("searchAccommodations", false)) {
            onToolStatus("Running searchAccommodation(\"$destinationQuery\")…")
            executedTools.add("searchAccommodation(\"$destinationQuery\")")
            val stayRes = stayRepository.searchAccommodations(
                AccommodationSearchFilter(
                    destinationQuery = destinationQuery,
                    adults = activeTrip?.adults ?: 2,
                    children = activeTrip?.children ?: 0,
                    boundingBox = matchedDest?.boundingBox
                )
            )
            stayRes.fold(
                onSuccess = { list ->
                    foundStays = list.take(5)
                    staysStatus = if (foundStays.isEmpty()) "ok_empty" else "ok"
                },
                onFailure = { err ->
                    foundStays = emptyList()
                    staysStatus = "error: ${err.localizedMessage ?: "provider unavailable"}"
                }
            )
        }

        val expQuery = plan.optString("searchExperiencesQuery").takeIf { it.isNotBlank() }
        if (expQuery != null) {
            onToolStatus("Running searchExperiences(\"$expQuery\")…")
            executedTools.add("searchExperiences(\"$destinationQuery\", \"$expQuery\")")
            val expCat = inferExpCategory(expQuery)
            val expRes = experienceRepository.searchExperiences(
                destinationQuery = destinationQuery,
                category = expCat,
                center = searchCenter
            )
            expRes.fold(
                onSuccess = { list ->
                    foundExperiences = list.take(6)
                    experiencesStatus = if (foundExperiences.isEmpty()) "ok_empty" else "ok"
                },
                onFailure = { err ->
                    foundExperiences = emptyList()
                    experiencesStatus = "error: ${err.localizedMessage ?: "provider unavailable"}"
                }
            )
        }

        var tripSummaryPayload = "none"
        if (activeTrip != null && plan.optBoolean("inspectActiveTrip", false)) {
            onToolStatus("Running getTripSummary() & calculateBudget()…")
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
                onToolStatus("Running calculateRoute()…")
                executedTools.add("calculateRoute(${points.size} stops)")
                routingProvider.calculateRoute(points.take(6)).fold(
                    onSuccess = { routeRes ->
                        val km = String.format(java.util.Locale.US, "%.1f", routeRes.totalDistanceMeters / 1000.0)
                        routeSummaryText = "Distance: $km km, " +
                            "Est. duration: ${(routeRes.totalDurationSeconds / 60.0).toInt()} min (${routeRes.providerName})"
                    },
                    onFailure = { err ->
                        routeSummaryText = "error: ${err.localizedMessage ?: "routing unavailable"}"
                    }
                )
            }
        }

        val actionResolution = buildPendingAction(
            plan = plan,
            activeTrip = activeTrip,
            destinationQuery = destinationQuery,
            preferredCurrency = preferredCurrency,
            stays = foundStays,
            experiences = foundExperiences,
            places = foundPlaces
        )
        val pendingAction = actionResolution.pendingAction

        val assumedDefaultsList = buildList {
            if (pendingAction is PendingAssistantAction.CreateTripProposal) {
                val a = pendingAction.assumptions
                if (a.isTripNameAssumed) add("tripName")
                if (a.isStartDateAssumed) add("startDate (${pendingAction.startDateIso})")
                if (a.isDaysCountAssumed) add("daysCount")
                if (a.isBudgetAssumed) add("budget (${pendingAction.budget})")
                if (a.isCurrencyAssumed) add("currency (${pendingAction.currency})")
                if (a.isAdultsAssumed) add("adults (${pendingAction.adults})")
            }
        }

        val toolResultsJson = JSONObject().apply {
            put("destination", destinationQuery)
            put("placesStatus", placesStatus)
            put("places", JSONArray(foundPlaces.map { p ->
                JSONObject().apply {
                    put("name", p.name)
                    put("category", p.category.labelEn)
                    put("address", p.address ?: "OSM coordinate")
                    put("source", if (placesStatus.startsWith("cached_offline_fallback")) "OpenStreetMap (cached offline)" else "OpenStreetMap")
                }
            }))
            put("staysStatus", staysStatus)
            put("accommodations", JSONArray(foundStays.map { s ->
                JSONObject().apply {
                    put("name", s.name)
                    put("type", s.type.labelEn)
                    put("address", s.address ?: destinationQuery)
                    put("availability", "Check live availability with Booking.com partner link")
                }
            }))
            put("experiencesStatus", experiencesStatus)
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
            put("assumedDefaults", JSONArray(assumedDefaultsList))
            put("mutationValidationError", actionResolution.validationError ?: "")
        }

        return ToolDispatchOutput(
            executedTools = executedTools,
            places = foundPlaces,
            stays = foundStays,
            experiences = foundExperiences,
            pendingAction = pendingAction,
            toolResultsJson = toolResultsJson
        )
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
