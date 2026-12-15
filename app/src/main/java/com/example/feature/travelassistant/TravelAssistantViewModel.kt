package com.example.feature.travelassistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.location.LocationTracker
import com.example.core.model.Accommodation
import com.example.core.model.Experience
import com.example.core.model.Place
import com.example.core.model.Trip
import com.example.core.security.FirebaseRuntimeRegistry
import com.example.core.security.FirebaseRuntimeStatus
import com.example.data.repository.AiTravelAssistantRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.AssistantStreamEvent
import com.example.data.repository.PendingAssistantAction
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
    private val locationTracker: LocationTracker,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TravelAssistantUiState())
    val uiState: StateFlow<TravelAssistantUiState> = _uiState.asStateFlow()

    val firebaseStatus: StateFlow<FirebaseRuntimeStatus> = FirebaseRuntimeRegistry.status

    val trips: StateFlow<List<Trip>> = tripRepository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activePromptJob: Job? = null

    fun setActiveTripContext(tripId: String?) {
        _uiState.update { it.copy(selectedTripId = tripId) }
    }

    fun onInputChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun sendPrompt(rawPrompt: String = _uiState.value.inputText, currency: String = "EGP") {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank() || _uiState.value.isBusy) return

        activePromptJob?.cancel()
        val userMsg = AssistantChatMessage(isUser = true, text = prompt)
        _uiState.update {
            it.copy(
                inputText = "",
                messages = it.messages + userMsg,
                isBusy = true,
                streamingText = null,
                toolStatus = "Starting Travel Assistant…",
                errorMessage = null
            )
        }

        activePromptJob = viewModelScope.launch {
            try {
                val activeTrip = _uiState.value.selectedTripId?.let { tripRepository.getTripByIdSync(it) }
                    ?: trips.value.firstOrNull()
                // Respect the user's foreground-location privacy preference across every feature.
                // When disabled, do not request a GPS fix or pass location context to Gemini.
                val allowForegroundLocation =
                    preferencesRepository?.preferences?.first()?.allowForegroundLocation ?: true
                val location = if (allowForegroundLocation) {
                    locationTracker.getCurrentLocation()
                } else {
                    null
                }

                aiRepository.processPrompt(
                    userMessage = prompt,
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
