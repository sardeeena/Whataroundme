package com.example.feature.travelassistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.DateUtils
import com.example.core.location.ForegroundLocationProvider
import com.example.core.model.Accommodation
import com.example.core.model.AppLanguage
import com.example.core.model.Experience
import com.example.core.model.Place
import com.example.core.model.Trip
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.example.core.security.SecurityValidators
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.AssistantStreamEvent
import com.example.data.repository.PendingAssistantAction
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.TripRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AssistantChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val executedTools: List<String> = emptyList(),
    val places: List<Place> = emptyList(),
    val accommodations: List<Accommodation> = emptyList(),
    val experiences: List<Experience> = emptyList(),
    val pendingAction: PendingAssistantAction? = null,
    val actionResolvedLabel: String? = null
)

data class TravelAssistantUiState(
    val inputText: String = "",
    val selectedTripId: String? = null,
    val messages: List<AssistantChatMessage> = emptyList(),
    val streamingText: String? = null,
    val toolStatus: String? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

class TravelAssistantViewModel(
    private val aiRepository: AiTravelAssistantRepository,
    private val tripRepository: TripRepository,
    private val locationTracker: ForegroundLocationProvider,
    private val preferencesRepository: PreferencesRepository? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    companion object {
        const val MAX_PROMPT_LENGTH = AiTravelAssistantRepository.MAX_PROMPT_LENGTH
        const val PROMPT_COOLDOWN_MS = 2_000L
    }

    private val _uiState = MutableStateFlow(TravelAssistantUiState())
    val uiState: StateFlow<TravelAssistantUiState> = _uiState.asStateFlow()

    val firebaseStatus: StateFlow<FirebaseRuntimeStatus> = FirebaseRuntimeRegistry.status

    val trips: StateFlow<List<Trip>> = tripRepository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activePromptJob: Job? = null
    private var lastPromptAcceptedAtMs: Long = Long.MIN_VALUE

    fun setActiveTripContext(tripId: String?) {
        _uiState.update { it.copy(selectedTripId = tripId) }
    }

    fun onInputChanged(text: String) {
        _uiState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun sendPrompt(
        rawPrompt: String = _uiState.value.inputText,
        currency: String = "EGP",
        language: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (_uiState.value.isBusy) return

        val sanitized = SecurityValidators.sanitizeUserText(rawPrompt, maxLength = MAX_PROMPT_LENGTH + 1)
        if (sanitized.isBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = if (language == AppLanguage.ARABIC) {
                        "يرجى إدخال سؤال أو طلب سفر قبل الإرسال."
                    } else {
                        "Please enter a travel question or request before sending."
                    }
                )
            }
            return
        }

        if (sanitized.length > MAX_PROMPT_LENGTH) {
            _uiState.update {
                it.copy(
                    errorMessage = if (language == AppLanguage.ARABIC) {
                        "يتجاوز الطلب الحد الأقصى البالغ $MAX_PROMPT_LENGTH حرف. يرجى اختصار رسالتك."
                    } else {
                        "Request exceeds the $MAX_PROMPT_LENGTH-character limit. Please shorten your prompt."
                    }
                )
            }
            return
        }

        val now = clockMs()
        if (lastPromptAcceptedAtMs != Long.MIN_VALUE && (now - lastPromptAcceptedAtMs) in 0 until PROMPT_COOLDOWN_MS) {
            _uiState.update {
                it.copy(
                    errorMessage = if (language == AppLanguage.ARABIC) {
                        "يرجى الانتظار لحظة قبل إرسال طلب آخر."
                    } else {
                        "Please wait a moment before sending another request."
                    }
                )
            }
            return
        }
        lastPromptAcceptedAtMs = now

        activePromptJob?.cancel()
        val userMsg = AssistantChatMessage(isUser = true, text = sanitized)
        _uiState.update {
            it.copy(
                inputText = "",
                messages = it.messages + userMsg,
                isBusy = true,
                streamingText = null,
                toolStatus = if (language == AppLanguage.ARABIC) "بدء تشغيل مساعد السفر…" else "Starting Travel Assistant…",
                errorMessage = null
            )
        }

        activePromptJob = viewModelScope.launch {
            try {
                val activeTrip = _uiState.value.selectedTripId?.let { tripRepository.getTripByIdSync(it) }
                    ?: trips.value.firstOrNull()
                val allowLocation = preferencesRepository?.preferences?.first()?.allowForegroundLocation ?: true
                val location = if (allowLocation && locationTracker.hasLocationPermission()) {
                    locationTracker.getCurrentLocation()
                } else {
                    null
                }

                aiRepository.processPrompt(
                    userMessage = sanitized,
                    activeTrip = activeTrip,
                    currentLocation = location,
                    preferredCurrency = currency
                ).collect { event ->
                    when (event) {
                        is AssistantStreamEvent.ToolStatus -> {
                            _uiState.update { it.copy(toolStatus = event.label) }
                        }
                        is AssistantStreamEvent.StreamingDelta -> {
                            _uiState.update { it.copy(streamingText = event.fullText, toolStatus = null) }
                        }
                        is AssistantStreamEvent.Completed -> {
                            val replyMsg = AssistantChatMessage(
                                isUser = false,
                                text = event.finalText,
                                executedTools = event.executedTools,
                                places = event.places,
                                accommodations = event.accommodations,
                                experiences = event.experiences,
                                pendingAction = event.pendingAction
                            )
                            _uiState.update {
                                it.copy(
                                    messages = it.messages + replyMsg,
                                    isBusy = false,
                                    streamingText = null,
                                    toolStatus = null
                                )
                            }
                        }
                        is AssistantStreamEvent.Failed -> {
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    streamingText = null,
                                    toolStatus = null,
                                    errorMessage = event.message
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        streamingText = null,
                        toolStatus = null,
                        errorMessage = e.localizedMessage ?: "AI Travel Assistant is temporarily unavailable."
                    )
                }
            }
        }
    }

    fun updatePendingTripProposal(
        messageId: String,
        tripName: String,
        startDateIso: String,
        endDateIso: String,
        budget: Double,
        currency: String,
        adults: Int,
        language: AppLanguage = AppLanguage.ENGLISH
    ): String? {
        val cleanName = tripName.trim()
        if (cleanName.isBlank()) {
            return if (language == AppLanguage.ARABIC) "يرجى إدخال اسم رحلة غير فارغ." else "Please enter a non-blank trip name."
        }
        val cleanStart = startDateIso.trim()
        val cleanEnd = endDateIso.trim()
        if (DateUtils.parseEpochDay(cleanStart) == null ||
            DateUtils.parseEpochDay(cleanEnd) == null ||
            DateUtils.isBefore(cleanEnd, cleanStart)
        ) {
            return if (language == AppLanguage.ARABIC) {
                "أدخل تواريخ صحيحة بصيغة YYYY-MM-DD بحيث يكون تاريخ النهاية في أو بعد البداية."
            } else {
                "Enter valid YYYY-MM-DD dates with end date on or after start date."
            }
        }
        if (!budget.isFinite() || budget < 0.0) {
            return if (language == AppLanguage.ARABIC) "أدخل ميزانية صالحة غير سالبة." else "Enter a valid non-negative budget."
        }
        val cleanAdults = adults.coerceIn(1, 20)
        val cleanCurrency = currency.trim().ifBlank { "EGP" }.uppercase()
        val daysCount = DateUtils.daysBetweenInclusive(cleanStart, cleanEnd)

        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    val existing = msg.pendingAction
                    if (msg.id == messageId && existing is PendingAssistantAction.CreateTripProposal) {
                        val updatedAssumptions = existing.assumptions.copy(
                            isTripNameAssumed = if (cleanName != existing.tripName) false else existing.assumptions.isTripNameAssumed,
                            isStartDateAssumed = if (cleanStart != existing.startDateIso) false else existing.assumptions.isStartDateAssumed,
                            isDaysCountAssumed = if (cleanEnd != existing.endDateIso) false else existing.assumptions.isDaysCountAssumed,
                            isBudgetAssumed = if (budget != existing.budget) false else existing.assumptions.isBudgetAssumed,
                            isCurrencyAssumed = if (cleanCurrency != existing.currency) false else existing.assumptions.isCurrencyAssumed,
                            isAdultsAssumed = if (cleanAdults != existing.adults) false else existing.assumptions.isAdultsAssumed
                        )
                        msg.copy(
                            pendingAction = existing.copy(
                                summaryTitle = "Create Trip: $cleanName",
                                summaryDetail = "$daysCount days ($cleanStart → $cleanEnd) · Budget: $budget $cleanCurrency · $cleanAdults adults · ${existing.plannedItems.size} real stops",
                                tripName = cleanName,
                                startDateIso = cleanStart,
                                endDateIso = cleanEnd,
                                budget = budget,
                                currency = cleanCurrency,
                                adults = cleanAdults,
                                assumptions = updatedAssumptions
                            )
                        )
                    } else {
                        msg
                    }
                },
                errorMessage = null
            )
        }
        return null
    }

    fun confirmPendingAction(messageId: String) {
        val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val action = msg.pendingAction ?: return
        viewModelScope.launch {
            aiRepository.executeConfirmedAction(action).fold(
                onSuccess = { outcome ->
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.map {
                                if (it.id == messageId) it.copy(pendingAction = null, actionResolvedLabel = "Confirmed: $outcome")
                                else it
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to apply trip change.") }
                }
            )
        }
    }

    fun declinePendingAction(messageId: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map {
                    if (it.id == messageId) it.copy(pendingAction = null, actionResolvedLabel = "Declined by user — no changes saved.")
                    else it
                }
            )
        }
    }
}
