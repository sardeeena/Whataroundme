package com.example.feature.travelassistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.AmberWarning
import com.example.core.design.DataOriginBadge
import com.example.core.design.EmeraldStatus
import com.example.core.design.HonestDisclosureBanner
import com.example.core.design.LocalizedAlertDialog
import com.example.core.model.AppLanguage
import com.example.core.model.DataOrigin
import com.example.data.repository.PendingAssistantAction

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TravelAssistantScreen(
    viewModel: TravelAssistantViewModel,
    initialTripId: String?,
    language: AppLanguage,
    currency: String,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val firebaseStatus by viewModel.firebaseStatus.collectAsStateWithLifecycle()

    LaunchedEffect(initialTripId) {
        if (initialTripId != null) {
            viewModel.setActiveTripContext(initialTripId)
        }
    }

    val starterPrompts = if (language == AppLanguage.ARABIC) {
        listOf(
            "أزور الغردقة لمدة 5 أيام. ابحث لي عن منتجع جيد ورحلتين بحريتين وسفاري ومطاعم بميزانية 20000 EGP.",
            "خطط لي 3 أيام في القاهرة تشمل الأهرامات والمتاحف والمطاعم الجيدة.",
            "ابحث عن فنادق مناسبة للعائلات قريبة من الشاطئ في الغردقة."
        )
    } else {
        listOf(
            "I'm visiting Hurghada for 5 days. Find a resort, two boat trips, a desert safari, and restaurants. Budget 20,000 EGP.",
            "Plan 3 days in Cairo covering the pyramids, museums and good restaurants.",
            "Find family-friendly hotels near the beach in Hurghada."
        )
    }

    var editingMessageId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.assistant_title))
                        Text(
                            stringResource(R.string.assistant_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (trips.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedTripId == null,
                            onClick = { viewModel.setActiveTripContext(null) },
                            label = { Text(if (language == AppLanguage.ARABIC) "بدون رحلة محددة" else "General Context") }
                        )
                    }
                    items(trips, key = { it.id }) { trip ->
                        FilterChip(
                            selected = state.selectedTripId == trip.id,
                            onClick = { viewModel.setActiveTripContext(trip.id) },
                            label = { Text(trip.name) }
                        )
                    }
                }
            }

            HonestDisclosureBanner(
                text = stringResource(R.string.assistant_grounding_notice),
                icon = Icons.Rounded.AutoAwesome,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            if (!firebaseStatus.isAiAvailable) {
                HonestDisclosureBanner(
                    text = if (language == AppLanguage.ARABIC) {
                        "الذكاء الاصطناعي السحابي غير مهيأ حالياً؛ تظل ميزات الاستكشاف والإقامة والتجارب ومخطط الرحلات متاحة بالكامل دون إنترنت."
                    } else {
                        firebaseStatus.diagnosticSummary
                    },
                    accentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("assistant_firebase_unavailable_banner")
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Text(
                            text = if (language == AppLanguage.ARABIC) "جرّب أحد الطلبات التالية:" else "Try a grounded travel request:",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(starterPrompts) { prompt ->
                        Surface(
                            onClick = { viewModel.sendPrompt(prompt, currency, language) },
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                items(state.messages, key = { it.id }) { msg ->
                    AssistantMessageBubble(
                        message = msg,
                        language = language,
                        onConfirm = { viewModel.confirmPendingAction(msg.id) },
                        onDecline = { viewModel.declinePendingAction(msg.id) },
                        onEditProposal = { editingMessageId = msg.id }
                    )
                }

                if (state.toolStatus != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(state.toolStatus!!, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }

                if (state.streamingText != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.streamingText!!,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    item {
                        HonestDisclosureBanner(
                            text = err,
                            accentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("assistant_error_banner")
                        )
                    }
                }
            }

            // Input bar
            Surface(
                tonalElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = { viewModel.onInputChanged(it) },
                        placeholder = { Text(stringResource(R.string.assistant_input_hint)) },
                        maxLines = 3,
                        isError = state.inputText.length > TravelAssistantViewModel.MAX_PROMPT_LENGTH,
                        supportingText = {
                            Text(
                                stringResource(
                                    R.string.assistant_char_count_format,
                                    state.inputText.length,
                                    TravelAssistantViewModel.MAX_PROMPT_LENGTH
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { viewModel.sendPrompt(currency = currency, language = language) }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assistant_input")
                    )
                    IconButton(
                        onClick = { viewModel.sendPrompt(currency = currency, language = language) },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("assistant_send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.assistant_send_cd),
                            tint = if (!state.isBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    val targetEditMessage = editingMessageId?.let { id -> state.messages.firstOrNull { it.id == id } }
    val targetEditProposal = targetEditMessage?.pendingAction as? PendingAssistantAction.CreateTripProposal
    if (targetEditMessage != null && targetEditProposal != null) {
        EditTripProposalDialog(
            proposal = targetEditProposal,
            language = language,
            onDismiss = { editingMessageId = null },
            onSave = { tripName, startDate, endDate, budget, editedCurrency, adults ->
                val validationError = viewModel.updatePendingTripProposal(
                    messageId = targetEditMessage.id,
                    tripName = tripName,
                    startDateIso = startDate,
                    endDateIso = endDate,
                    budget = budget,
                    currency = editedCurrency,
                    adults = adults,
                    language = language
                )
                if (validationError == null) {
                    editingMessageId = null
                }
                validationError
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageBubble(
    message: AssistantChatMessage,
    language: AppLanguage,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
    onEditProposal: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (message.isUser) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!message.isUser) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DataOriginBadge(origin = DataOrigin.AI_SUGGESTION, language = language)
                    if (message.places.isNotEmpty() || message.accommodations.isNotEmpty() || message.experiences.isNotEmpty()) {
                        DataOriginBadge(origin = DataOrigin.OPEN_GEO_DATA, language = language)
                    }
                }
            }

            if (message.executedTools.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    message.executedTools.forEach { tool ->
                        AssistChip(
                            onClick = {},
                            label = { Text(tool, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Rounded.Build, null, modifier = Modifier.size(13.dp)) }
                        )
                    }
                }
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )

            // User Confirmation Card for Trip Creation / Modification
            message.pendingAction?.let { action ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(action.summaryTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(action.summaryDetail, style = MaterialTheme.typography.bodySmall)

                        if (action is PendingAssistantAction.CreateTripProposal) {
                            if (action.assumptions.hasAnyAssumedField()) {
                                Text(
                                    text = stringResource(R.string.assistant_assumptions_notice),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarning,
                                    modifier = Modifier.testTag("assistant_assumptions_notice")
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ProposalSourceRow(
                                    label = "${stringResource(R.string.trip_start_date)}: ${action.startDateIso} → ${action.endDateIso}",
                                    isAssumed = action.assumptions.isStartDateAssumed || action.assumptions.isDaysCountAssumed
                                )
                                ProposalSourceRow(
                                    label = "${stringResource(R.string.trip_budget_label)}: ${action.budget} ${action.currency}",
                                    isAssumed = action.assumptions.isBudgetAssumed || action.assumptions.isCurrencyAssumed
                                )
                                ProposalSourceRow(
                                    label = "${stringResource(R.string.assistant_adults_label)}: ${action.adults}",
                                    isAssumed = action.assumptions.isAdultsAssumed
                                )
                            }
                            OutlinedButton(
                                onClick = onEditProposal,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("assistant_edit_proposal_button")
                            ) {
                                Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.assistant_edit_details))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onConfirm,
                                modifier = Modifier.weight(1f).testTag("assistant_confirm_action")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.assistant_confirm_action))
                            }
                            OutlinedButton(
                                onClick = onDecline,
                                modifier = Modifier.weight(1f).testTag("assistant_decline_action")
                            ) {
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.assistant_decline_action))
                            }
                        }
                    }
                }
            }

            message.actionResolvedLabel?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldStatus
                )
            }
        }
    }
}

@Composable
private fun ProposalSourceRow(label: String, isAssumed: Boolean) {
    val badgeText = if (isAssumed) {
        stringResource(R.string.assistant_assumed_badge)
    } else {
        stringResource(R.string.assistant_user_value_badge)
    }
    val tint = if (isAssumed) AmberWarning else EmeraldStatus
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f))
    ) {
        Text(
            text = "$label · $badgeText",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EditTripProposalDialog(
    proposal: PendingAssistantAction.CreateTripProposal,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double, String, Int) -> String?
) {
    var tripName by remember(proposal) { mutableStateOf(proposal.tripName) }
    var startDate by remember(proposal) { mutableStateOf(proposal.startDateIso) }
    var endDate by remember(proposal) { mutableStateOf(proposal.endDateIso) }
    var budgetText by remember(proposal) { mutableStateOf(proposal.budget.toString()) }
    var currency by remember(proposal) { mutableStateOf(proposal.currency) }
    var adultsText by remember(proposal) { mutableStateOf(proposal.adults.toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.assistant_edit_proposal_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                validationError?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = tripName,
                    onValueChange = { tripName = it },
                    label = { Text(stringResource(R.string.trip_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_name")
                )
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text(stringResource(R.string.trip_start_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_start")
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = { Text(stringResource(R.string.trip_end_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_end")
                )
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it },
                    label = { Text(stringResource(R.string.trip_budget_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_budget")
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = { Text(stringResource(R.string.trip_currency_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_currency")
                )
                OutlinedTextField(
                    value = adultsText,
                    onValueChange = { adultsText = it },
                    label = { Text(stringResource(R.string.assistant_adults_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proposal_edit_adults")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedBudget = budgetText.trim().toDoubleOrNull() ?: Double.NaN
                    val parsedAdults = adultsText.trim().toIntOrNull() ?: -1
                    if (parsedAdults !in 1..20) {
                        validationError = if (language == AppLanguage.ARABIC) {
                            "أدخل عدداً صحيحاً للبالغين بين 1 و 20."
                        } else {
                            "Enter a whole number of adults between 1 and 20."
                        }
                        return@Button
                    }
                    validationError = onSave(tripName, startDate, endDate, parsedBudget, currency, parsedAdults)
                },
                modifier = Modifier.testTag("proposal_edit_save")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
