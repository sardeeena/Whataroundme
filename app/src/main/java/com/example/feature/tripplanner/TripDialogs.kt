package com.example.feature.tripplanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.DateUtils
import com.example.core.design.LocalizedAlertDialog
import com.example.core.model.AppLanguage
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.Trip
import com.example.core.model.TravelNote
import com.example.core.model.TravelCompanion

@Composable
fun TripEditorDialog(
    initialTrip: Trip? = null,
    initialDestinationsCsv: String = "Hurghada",
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        destinationsCsv: String,
        startDateIso: String,
        endDateIso: String,
        adults: Int,
        children: Int,
        budget: Double,
        currency: String,
        preferences: String,
        notes: String
    ) -> Unit
) {
    var name by remember(initialTrip?.id) { mutableStateOf(initialTrip?.name.orEmpty()) }
    var destinations by remember(initialTrip?.id, initialDestinationsCsv) {
        mutableStateOf(initialDestinationsCsv.ifBlank { "Hurghada" })
    }
    var startDate by remember(initialTrip?.id) {
        mutableStateOf(initialTrip?.startDateIso ?: DateUtils.todayPlusDaysIso(7))
    }
    var endDate by remember(initialTrip?.id) {
        mutableStateOf(initialTrip?.endDateIso ?: DateUtils.todayPlusDaysIso(11))
    }
    var adultsText by remember(initialTrip?.id) {
        mutableStateOf((initialTrip?.adults ?: 2).toString())
    }
    var childrenText by remember(initialTrip?.id) {
        mutableStateOf((initialTrip?.children ?: 0).toString())
    }
    var budgetText by remember(initialTrip?.id) {
        mutableStateOf((initialTrip?.totalBudget?.toLong() ?: 20000L).toString())
    }
    var currency by remember(initialTrip?.id) {
        mutableStateOf(initialTrip?.currency ?: defaultCurrency)
    }
    var preferences by remember(initialTrip?.id) {
        mutableStateOf(initialTrip?.preferences.orEmpty())
    }
    var notes by remember(initialTrip?.id) {
        mutableStateOf(initialTrip?.notes.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredNameError = stringResource(R.string.validation_required_name)
    val invalidDatesError = stringResource(R.string.validation_invalid_dates)
    val invalidAmountError = stringResource(R.string.validation_invalid_amount)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initialTrip == null) R.string.trips_create else R.string.trips_edit
                )
            )
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 390.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; validationError = null },
                        label = { Text(stringResource(R.string.trip_name_label)) },
                        placeholder = { Text(stringResource(R.string.trip_name_placeholder)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trip_name_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = destinations,
                        onValueChange = { destinations = it; validationError = null },
                        label = { Text(stringResource(R.string.trip_destinations_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it; validationError = null },
                            label = { Text(stringResource(R.string.trip_start_date)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("trip_start_date_input")
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it; validationError = null },
                            label = { Text(stringResource(R.string.trip_end_date)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("trip_end_date_input")
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = adultsText,
                            onValueChange = { adultsText = it; validationError = null },
                            label = { Text(stringResource(R.string.stay_adults)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = childrenText,
                            onValueChange = { childrenText = it; validationError = null },
                            label = { Text(stringResource(R.string.stay_children)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = budgetText,
                            onValueChange = { budgetText = it; validationError = null },
                            label = { Text(stringResource(R.string.trip_budget_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("trip_budget_input")
                        )
                        OutlinedTextField(
                            value = currency,
                            onValueChange = { currency = it.uppercase().take(3) },
                            label = { Text(stringResource(R.string.trip_currency_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = preferences,
                        onValueChange = { preferences = it },
                        label = { Text(stringResource(R.string.trip_preferences_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.trip_notes_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                validationError?.let { err ->
                    item {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("trip_dialog_error")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanStart = startDate.trim()
                    val cleanEnd = endDate.trim()
                    val parsedBudget = budgetText.trim().toDoubleOrNull()
                    val parsedAdults = adultsText.trim().toIntOrNull()
                    val parsedChildren = childrenText.trim().toIntOrNull()
                    when {
                        cleanName.isBlank() -> validationError = requiredNameError
                        DateUtils.parseEpochDay(cleanStart) == null ||
                            DateUtils.parseEpochDay(cleanEnd) == null ||
                            DateUtils.isBefore(cleanEnd, cleanStart) -> validationError = invalidDatesError
                        parsedBudget == null || !parsedBudget.isFinite() || parsedBudget < 0.0 ->
                            validationError = invalidAmountError
                        parsedAdults == null || parsedAdults < 1 || parsedChildren == null || parsedChildren < 0 ->
                            validationError = invalidAmountError
                        else -> onSubmit(
                            cleanName,
                            destinations,
                            cleanStart,
                            cleanEnd,
                            parsedAdults,
                            parsedChildren,
                            parsedBudget,
                            currency.ifBlank { defaultCurrency },
                            preferences,
                            notes
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_create_trip_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun ItineraryItemEditorDialog(
    initialItem: ItineraryItem? = null,
    currency: String,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        type: ItineraryItemType,
        startMin: Int?,
        endMin: Int?,
        meetingPoint: String?,
        notes: String,
        estimatedCost: Double?
    ) -> Unit
) {
    var title by remember(initialItem?.id) { mutableStateOf(initialItem?.title.orEmpty()) }
    var selectedType by remember(initialItem?.id) {
        mutableStateOf(initialItem?.type ?: ItineraryItemType.ACTIVITY)
    }
    var startHour by remember(initialItem?.id) {
        mutableStateOf((initialItem?.startTimeMinutes?.div(60) ?: 10).toString())
    }
    var endHour by remember(initialItem?.id) {
        mutableStateOf((initialItem?.endTimeMinutes?.div(60) ?: 12).toString())
    }
    var meetingPoint by remember(initialItem?.id) {
        mutableStateOf(initialItem?.meetingPoint.orEmpty())
    }
    var notes by remember(initialItem?.id) {
        mutableStateOf(initialItem?.notes.orEmpty())
    }
    var costText by remember(initialItem?.id) {
        mutableStateOf(initialItem?.estimatedCost?.let {
            if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
        }.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredNameError = stringResource(R.string.validation_required_name)
    val invalidHoursError = stringResource(R.string.validation_invalid_hours)
    val invalidAmountError = stringResource(R.string.validation_invalid_amount)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initialItem == null) R.string.trip_item_add_title else R.string.trip_item_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_item_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("itinerary_item_title_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ItineraryItemType.entries, key = { it.name }) { t ->
                        FilterChip(
                            selected = t == selectedType,
                            onClick = { selectedType = t },
                            label = { Text(if (language == AppLanguage.ARABIC) t.labelAr else t.labelEn) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it; validationError = null },
                        label = { Text(stringResource(R.string.trip_item_start_hr_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endHour,
                        onValueChange = { endHour = it; validationError = null },
                        label = { Text(stringResource(R.string.trip_item_end_hr_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = meetingPoint,
                    onValueChange = { meetingPoint = it },
                    label = { Text(stringResource(R.string.trip_item_meeting_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_item_cost_label, currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.trip_notes_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val startHrTrim = startHour.trim()
                    val endHrTrim = endHour.trim()
                    val parsedStart = if (startHrTrim.isBlank()) null else startHrTrim.toIntOrNull()
                    val parsedEnd = if (endHrTrim.isBlank()) null else endHrTrim.toIntOrNull()
                    val costTrim = costText.trim()
                    val parsedCost = if (costTrim.isBlank()) null else costTrim.toDoubleOrNull()

                    val invalidHours = (startHrTrim.isNotBlank() && (parsedStart == null || parsedStart !in 0..23)) ||
                        (endHrTrim.isNotBlank() && (parsedEnd == null || parsedEnd !in 0..23)) ||
                        (parsedStart != null && parsedEnd != null && parsedEnd < parsedStart)
                    val invalidCost = costTrim.isNotBlank() &&
                        (parsedCost == null || !parsedCost.isFinite() || parsedCost < 0.0)

                    when {
                        cleanTitle.isBlank() -> validationError = requiredNameError
                        invalidHours -> validationError = invalidHoursError
                        invalidCost -> validationError = invalidAmountError
                        else -> onSubmit(
                            cleanTitle,
                            selectedType,
                            parsedStart?.times(60),
                            parsedEnd?.times(60),
                            meetingPoint.trim().takeIf { it.isNotBlank() },
                            notes.trim(),
                            parsedCost
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_itinerary_item_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun AddExpenseDialog(
    currency: String,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onAdd: (title: String, category: ExpenseCategory, kind: ExpenseKind, amount: Double) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.ACTIVITIES) }
    var kind by remember { mutableStateOf(ExpenseKind.ESTIMATED) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredNameError = stringResource(R.string.validation_required_name)
    val invalidAmountError = stringResource(R.string.validation_invalid_amount)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_add_expense_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_expense_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_expense_amount_label, currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries, key = { it.name }) { c ->
                        FilterChip(
                            selected = c == category,
                            onClick = { category = c },
                            label = { Text(if (language == AppLanguage.ARABIC) c.labelAr else c.labelEn) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseKind.entries, key = { it.name }) { k ->
                        FilterChip(
                            selected = k == kind,
                            onClick = { kind = k },
                            label = { Text(if (language == AppLanguage.ARABIC) k.labelAr else k.labelEn) }
                        )
                    }
                }
                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val parsedAmount = amountText.trim().toDoubleOrNull()
                    when {
                        cleanTitle.isBlank() -> validationError = requiredNameError
                        parsedAmount == null || !parsedAmount.isFinite() || parsedAmount < 0.0 ->
                            validationError = invalidAmountError
                        else -> onAdd(cleanTitle, category, kind, parsedAmount)
                    }
                },
                modifier = Modifier.testTag("confirm_add_expense_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun AddNoteDialog(
    initialNote: TravelNote? = null,
    onDismiss: () -> Unit,
    onAdd: (title: String, content: String) -> Unit
) {
    var title by remember(initialNote) { mutableStateOf(initialNote?.title.orEmpty()) }
    var content by remember(initialNote) { mutableStateOf(initialNote?.content.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredNoteError = stringResource(R.string.validation_required_note)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initialNote == null) R.string.trip_notes_add else R.string.action_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_note_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_note_content_label)) },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_content_input")
                )
                validationError?.let { err ->
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("note_dialog_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanContent = content.trim()
                    if (cleanTitle.isBlank() && cleanContent.isBlank()) {
                        validationError = requiredNoteError
                    } else {
                        onAdd(cleanTitle, cleanContent)
                    }
                },
                modifier = Modifier.testTag("confirm_add_note_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_note_dialog_button")
            ) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun AddCompanionDialog(
    initialCompanion: TravelCompanion? = null,
    onDismiss: () -> Unit,
    onAdd: (name: String, isChild: Boolean) -> Unit
) {
    var name by remember(initialCompanion) { mutableStateOf(initialCompanion?.name.orEmpty()) }
    var isChild by remember(initialCompanion) { mutableStateOf(initialCompanion?.isChild ?: false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredNameError = stringResource(R.string.validation_required_name)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initialCompanion == null) R.string.trip_companions_add else R.string.action_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text(stringResource(R.string.trip_companion_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("companion_name_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.trip_companion_child_label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = isChild,
                        onCheckedChange = { isChild = it },
                        modifier = Modifier.testTag("companion_child_switch")
                    )
                }
                validationError?.let { err ->
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("companion_dialog_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isBlank()) {
                        validationError = requiredNameError
                    } else {
                        onAdd(cleanName, isChild)
                    }
                },
                modifier = Modifier.testTag("confirm_add_companion_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_companion_dialog_button")
            ) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
