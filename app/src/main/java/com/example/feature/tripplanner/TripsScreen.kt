package com.example.feature.tripplanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.CurrencyFormatter
import com.example.core.design.EmptyStatePanel
import com.example.core.model.AppLanguage
import com.example.core.common.DateUtils
import com.example.core.model.Trip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(
    viewModel: TripPlannerViewModel,
    language: AppLanguage,
    defaultCurrency: String,
    onOpenTripDetail: (String) -> Unit,
    onOpenAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categorized by viewModel.categorizedTrips.collectAsStateWithLifecycle()
    val operationError by viewModel.operationError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var tripPendingDelete by remember { mutableStateOf<Trip?>(null) }

    LaunchedEffect(operationError) {
        operationError?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearOperationError()
        }
    }

    val displayedTrips = when (selectedTab) {
        0 -> categorized.upcoming
        1 -> categorized.active
        else -> categorized.pastOrArchived
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                ExtendedFloatingActionButton(
                    onClick = onOpenAssistant,
                    icon = { Icon(Icons.Rounded.AutoAwesome, null) },
                    text = { Text(stringResource(R.string.nav_assistant)) },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text(stringResource(R.string.trips_create)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("create_trip_fab")
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.trips_title),
                style = MaterialTheme.typography.headlineMedium
            )

            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${stringResource(R.string.trips_tab_upcoming)} (${categorized.upcoming.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${stringResource(R.string.trips_tab_active)} (${categorized.active.size})") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("${stringResource(R.string.trips_tab_past)} (${categorized.pastOrArchived.size})") }
                )
            }

            if (displayedTrips.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Luggage,
                    title = stringResource(R.string.trips_empty_title),
                    subtitle = stringResource(R.string.trips_empty_subtitle),
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showCreateDialog = true }) {
                                Text(stringResource(R.string.trips_create))
                            }
                            OutlinedButton(onClick = onOpenAssistant) {
                                Text(stringResource(R.string.nav_assistant))
                            }
                        }
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedTrips, key = { it.id }) { trip ->
                        TripSummaryCard(
                            trip = trip,
                            language = language,
                            onClick = { onOpenTripDetail(trip.id) },
                            onDuplicate = { viewModel.duplicateTrip(trip.id) },
                            onToggleArchive = { viewModel.archiveTrip(trip, !trip.isArchived) },
                            onDelete = { tripPendingDelete = trip }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTripDialog(
            defaultCurrency = defaultCurrency,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, dests, start, end, adults, children, budget, currency, prefs, notes ->
                viewModel.createTrip(name, dests, start, end, adults, children, budget, currency, prefs, notes)
                showCreateDialog = false
            }
        )
    }

    tripPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { tripPendingDelete = null },
            title = { Text(stringResource(R.string.action_delete)) },
            text = { Text("Delete '${target.name}' and all its itinerary items, expenses, and notes?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteTrip(target.id)
                    tripPendingDelete = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { tripPendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun TripSummaryCard(
    trip: Trip,
    language: AppLanguage,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("trip_card_${trip.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${trip.startDateIso} → ${trip.endDateIso}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row {
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate trip", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            if (trip.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            contentDescription = "Archive trip",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${trip.adults} ${stringResource(R.string.stay_adults)}, ${trip.children} ${stringResource(R.string.stay_children)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.format(trip.totalBudget, trip.currency, language),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CreateTripDialog(
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        dests: String,
        start: String,
        end: String,
        adults: Int,
        children: Int,
        budget: Double,
        currency: String,
        prefs: String,
        notes: String
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var destinations by remember { mutableStateOf("Hurghada") }
    var startDate by remember { mutableStateOf(DateUtils.todayPlusDaysIso(7)) }
    var endDate by remember { mutableStateOf(DateUtils.todayPlusDaysIso(11)) }
    var adultsText by remember { mutableStateOf("2") }
    var childrenText by remember { mutableStateOf("0") }
    var budgetText by remember { mutableStateOf("20000") }
    var currency by remember { mutableStateOf(defaultCurrency) }
    var preferences by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trips_create)) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(380.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.trip_name_label)) },
                        placeholder = { Text("e.g. Red Sea Escape") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("trip_name_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = destinations,
                        onValueChange = { destinations = it },
                        label = { Text(stringResource(R.string.trip_destinations_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text(stringResource(R.string.trip_start_date)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text(stringResource(R.string.trip_end_date)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = adultsText,
                            onValueChange = { adultsText = it },
                            label = { Text(stringResource(R.string.stay_adults)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = childrenText,
                            onValueChange = { childrenText = it },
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
                            onValueChange = { budgetText = it },
                            label = { Text(stringResource(R.string.trip_budget_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        name,
                        destinations,
                        startDate,
                        endDate,
                        adultsText.toIntOrNull() ?: 2,
                        childrenText.toIntOrNull() ?: 0,
                        budgetText.toDoubleOrNull() ?: 0.0,
                        currency.ifBlank { defaultCurrency },
                        preferences,
                        notes
                    )
                },
                modifier = Modifier.testTag("confirm_create_trip_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
