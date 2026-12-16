package com.example.feature.tripplanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.CurrencyFormatter
import com.example.core.common.EgyptianDestinations
import com.example.core.common.GeoUtils
import com.example.core.common.IntentActions
import com.example.core.design.AmberWarning
import com.example.core.design.CoralError
import com.example.core.design.DataOriginBadge
import com.example.core.design.EmeraldStatus
import com.example.core.design.HonestDisclosureBanner
import com.example.core.design.LocalizedAlertDialog
import com.example.core.maps.MapMarker
import com.example.core.maps.MapRepository
import com.example.core.maps.WhatAroundMeMapView
import com.example.core.model.AppLanguage
import com.example.core.model.Booking
import com.example.core.model.BookingKind
import com.example.core.model.BookingStatus
import com.example.core.model.ConflictSeverity
import com.example.core.model.DataOrigin
import com.example.core.model.DistanceUnit
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.PlaceCategory
import com.example.core.model.TravelCompanion
import com.example.core.model.TravelNote
import com.example.core.model.TripExpense
import com.example.data.repository.ItineraryConflictDetector
import com.example.feature.stay.RecordExternalBookingDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    tripId: String,
    viewModel: TripPlannerViewModel,
    mapRepository: MapRepository,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    onBack: () -> Unit,
    onOpenAssistantForTrip: (String) -> Unit
) {
    val bundle by remember(tripId) { viewModel.observeTripBundle(tripId) }
        .collectAsStateWithLifecycle(initialValue = TripDetailBundle())
    val routeSummary by viewModel.routeState.collectAsStateWithLifecycle()
    val isRouting by viewModel.isCalculatingRoute.collectAsStateWithLifecycle()
    val operationError by viewModel.operationError.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableIntStateOf(0) }
    var selectedDayIndex by remember { mutableIntStateOf(0) }
    var showEditTripDialog by remember { mutableStateOf(false) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var itemToEdit by remember { mutableStateOf<ItineraryItem?>(null) }
    var itemPendingDelete by remember { mutableStateOf<ItineraryItem?>(null) }
    var itemToMoveDay by remember { mutableStateOf<ItineraryItem?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var expensePendingDelete by remember { mutableStateOf<TripExpense?>(null) }
    var showAddBookingDialog by remember { mutableStateOf(false) }
    var bookingPendingCancel by remember { mutableStateOf<Booking?>(null) }
    var bookingPendingDelete by remember { mutableStateOf<Booking?>(null) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var noteToEdit by remember { mutableStateOf<TravelNote?>(null) }
    var notePendingDelete by remember { mutableStateOf<TravelNote?>(null) }
    var showAddCompanionDialog by remember { mutableStateOf(false) }
    var companionToEdit by remember { mutableStateOf<TravelCompanion?>(null) }
    var companionPendingDelete by remember { mutableStateOf<TravelCompanion?>(null) }
    var showWholeTripMap by remember { mutableStateOf(false) }

    LaunchedEffect(operationError) {
        operationError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearOperationError()
        }
    }

    val trip = bundle.trip
    if (trip == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.trips_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                )
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.trip_loading))
            }
        }
        return
    }

    val days = bundle.days
    val safeDayIndex = selectedDayIndex.coerceIn(0, (days.size - 1).coerceAtLeast(0))
    val selectedDay = days.getOrNull(safeDayIndex)
    val dayItems = remember(bundle.items, selectedDay) {
        if (selectedDay == null) emptyList()
        else bundle.items.filter { it.dayId == selectedDay.id }
            .sortedWith(compareBy<ItineraryItem> { it.sortOrder }.thenBy { it.startTimeMinutes ?: Int.MAX_VALUE })
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(trip.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${trip.startDateIso} → ${trip.endDateIso}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showEditTripDialog = true },
                        modifier = Modifier.testTag("edit_trip_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                    IconButton(onClick = { onOpenAssistantForTrip(trip.id) }) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = stringResource(R.string.nav_assistant))
                    }
                    IconButton(onClick = {
                        val summary = viewModel.buildShareText(trip, days, bundle.items)
                        IntentActions.sharePlainText(context, trip.name, summary)
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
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
            SecondaryScrollableTabRow(
                selectedTabIndex = activeTab,
                edgePadding = 8.dp
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text(stringResource(R.string.trip_tab_itinerary)) },
                    modifier = Modifier.testTag("trip_tab_itinerary")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(stringResource(R.string.trip_tab_map)) },
                    modifier = Modifier.testTag("trip_tab_map")
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text(stringResource(R.string.trip_tab_budget)) },
                    modifier = Modifier.testTag("trip_tab_budget")
                )
                Tab(
                    selected = activeTab == 3,
                    onClick = { activeTab = 3 },
                    text = { Text(stringResource(R.string.trip_tab_bookings)) },
                    modifier = Modifier.testTag("trip_tab_bookings")
                )
                Tab(
                    selected = activeTab == 4,
                    onClick = { activeTab = 4 },
                    text = { Text(stringResource(R.string.trip_tab_notes)) },
                    modifier = Modifier.testTag("trip_tab_notes")
                )
            }

            when (activeTab) {
                0 -> ItineraryTabContent(
                    bundle = bundle,
                    days = days,
                    selectedDayIndex = safeDayIndex,
                    selectedDay = selectedDay,
                    dayItems = dayItems,
                    language = language,
                    onSelectDay = { selectedDayIndex = it },
                    onAddItem = { showAddItemDialog = true },
                    onEditItem = { itemToEdit = it },
                    onMoveUp = { item -> selectedDay?.let { viewModel.moveItemWithinDay(it.id, item.id, true) } },
                    onMoveDown = { item -> selectedDay?.let { viewModel.moveItemWithinDay(it.id, item.id, false) } },
                    onMoveDay = { itemToMoveDay = it },
                    onRemove = { itemPendingDelete = it }
                )

                1 -> TripMapTabContent(
                    bundle = bundle,
                    selectedDay = selectedDay,
                    dayItems = dayItems,
                    showWholeTripMap = showWholeTripMap,
                    routeSummary = routeSummary,
                    isRouting = isRouting,
                    language = language,
                    distanceUnit = distanceUnit,
                    isDarkTheme = isDarkTheme,
                    mapRepository = mapRepository,
                    onToggleWholeTrip = { showWholeTripMap = it },
                    onCalculateRoute = { coords -> viewModel.calculateRouteForPoints(coords) }
                )

                2 -> BudgetTabContent(
                    bundle = bundle,
                    language = language,
                    onAddExpense = { showAddExpenseDialog = true },
                    onDeleteExpense = { expensePendingDelete = it }
                )

                3 -> BookingsTabContent(
                    bundle = bundle,
                    language = language,
                    onAddBooking = { showAddBookingDialog = true },
                    onMarkCompleted = { viewModel.updateBookingStatus(it.id, BookingStatus.COMPLETED) },
                    onCancel = { bookingPendingCancel = it },
                    onDelete = { bookingPendingDelete = it }
                )

                else -> NotesAndCompanionsTabContent(
                    trip = trip,
                    bundle = bundle,
                    onAddCompanion = { showAddCompanionDialog = true },
                    onEditCompanion = { companionToEdit = it },
                    onDeleteCompanion = { companionPendingDelete = it },
                    onAddNote = { showAddNoteDialog = true },
                    onEditNote = { noteToEdit = it },
                    onDeleteNote = { notePendingDelete = it }
                )
            }
        }
    }

    if (showEditTripDialog) {
        TripEditorDialog(
            initialTrip = trip,
            initialDestinationsCsv = bundle.destinations.joinToString(", ") { it.name },
            defaultCurrency = trip.currency,
            onDismiss = { showEditTripDialog = false },
            onSubmit = { name, dests, start, end, adults, children, budget, currency, prefs, notes ->
                viewModel.updateTripDetails(
                    trip = trip.copy(
                        name = name,
                        startDateIso = start,
                        endDateIso = end,
                        adults = adults,
                        children = children,
                        totalBudget = budget,
                        currency = currency,
                        preferences = prefs.trim(),
                        notes = notes.trim()
                    ),
                    destinationsCsv = dests
                )
                showEditTripDialog = false
            }
        )
    }

    if (showAddItemDialog && selectedDay != null) {
        ItineraryItemEditorDialog(
            currency = trip.currency,
            language = language,
            onDismiss = { showAddItemDialog = false },
            onSubmit = { title, type, startMin, endMin, meeting, notes, cost ->
                viewModel.addManualItem(
                    tripId = trip.id,
                    dayId = selectedDay.id,
                    title = title,
                    type = type,
                    startTimeMinutes = startMin,
                    endTimeMinutes = endMin,
                    meetingPoint = meeting,
                    notes = notes,
                    estimatedCost = cost,
                    currency = trip.currency
                )
                showAddItemDialog = false
            }
        )
    }

    itemToEdit?.let { target ->
        ItineraryItemEditorDialog(
            initialItem = target,
            currency = target.currency,
            language = language,
            onDismiss = { itemToEdit = null },
            onSubmit = { title, type, startMin, endMin, meeting, notes, cost ->
                viewModel.updateItem(
                    target.copy(
                        title = title,
                        type = type,
                        startTimeMinutes = startMin,
                        endTimeMinutes = endMin,
                        meetingPoint = meeting,
                        notes = notes,
                        estimatedCost = cost
                    )
                )
                itemToEdit = null
            }
        )
    }

    itemToMoveDay?.let { item ->
        LocalizedAlertDialog(
            onDismissRequest = { itemToMoveDay = null },
            title = { Text(stringResource(R.string.trip_move_to_day_title, item.title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { d ->
                        OutlinedButton(
                            onClick = {
                                viewModel.moveItemToDay(item, d.id)
                                itemToMoveDay = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${stringResource(R.string.explore_day_label, d.dayNumber)} (${d.dateIso})")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { itemToMoveDay = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            currency = trip.currency,
            language = language,
            onDismiss = { showAddExpenseDialog = false },
            onAdd = { title, category, kind, amount ->
                viewModel.addExpense(trip.id, title, category, kind, amount, trip.currency)
                showAddExpenseDialog = false
            }
        )
    }

    if (showAddNoteDialog) {
        AddNoteDialog(
            onDismiss = { showAddNoteDialog = false },
            onAdd = { title, content ->
                viewModel.addNote(trip.id, title, content)
                showAddNoteDialog = false
            }
        )
    }

    noteToEdit?.let { target ->
        AddNoteDialog(
            initialNote = target,
            onDismiss = { noteToEdit = null },
            onAdd = { title, content ->
                viewModel.updateNote(
                    target.copy(
                        title = title,
                        content = content
                    )
                )
                noteToEdit = null
            }
        )
    }

    if (showAddCompanionDialog) {
        AddCompanionDialog(
            onDismiss = { showAddCompanionDialog = false },
            onAdd = { name, isChild ->
                viewModel.addCompanion(trip.id, name, isChild)
                showAddCompanionDialog = false
            }
        )
    }

    companionToEdit?.let { target ->
        AddCompanionDialog(
            initialCompanion = target,
            onDismiss = { companionToEdit = null },
            onAdd = { name, isChild ->
                viewModel.updateCompanion(
                    target.copy(
                        name = name,
                        isChild = isChild
                    )
                )
                companionToEdit = null
            }
        )
    }

    if (showAddBookingDialog) {
        RecordExternalBookingDialog(
            itemTitle = trip.name,
            defaultProvider = "External Operator / Partner",
            defaultCurrency = trip.currency,
            trips = listOf(trip),
            onDismiss = { showAddBookingDialog = false },
            onSave = { _, provider, ref, amountText ->
                viewModel.recordBooking(
                    tripId = trip.id,
                    title = "$provider Reservation",
                    type = ItineraryItemType.ACCOMMODATION,
                    providerName = provider,
                    confirmationRef = ref,
                    amount = amountText.trim().takeIf { it.isNotBlank() }?.toDoubleOrNull(),
                    currency = trip.currency
                )
                showAddBookingDialog = false
            }
        )
    }

    // Destructive / irreversible confirmation dialogs
    itemPendingDelete?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.trip_item_delete_confirm, target.title),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.removeItem(target.id); itemPendingDelete = null },
            onDismiss = { itemPendingDelete = null }
        )
    }

    expensePendingDelete?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.trip_expense_delete_confirm, target.title),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.deleteExpense(target.id); expensePendingDelete = null },
            onDismiss = { expensePendingDelete = null }
        )
    }

    notePendingDelete?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.trip_note_delete_confirm, target.title),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.deleteNote(target.id); notePendingDelete = null },
            onDismiss = { notePendingDelete = null }
        )
    }

    companionPendingDelete?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.trip_companion_delete_confirm, target.name),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.deleteCompanion(target.id); companionPendingDelete = null },
            onDismiss = { companionPendingDelete = null }
        )
    }

    bookingPendingCancel?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_cancel),
            message = stringResource(R.string.booking_cancel_confirm, target.title),
            confirmLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                viewModel.updateBookingStatus(target.id, BookingStatus.CANCELLED)
                bookingPendingCancel = null
            },
            onDismiss = { bookingPendingCancel = null }
        )
    }

    bookingPendingDelete?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.action_delete),
            message = stringResource(R.string.booking_delete_confirm, target.title),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.deleteBooking(target.id); bookingPendingDelete = null },
            onDismiss = { bookingPendingDelete = null }
        )
    }
}

@Composable
private fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { Button(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

@Composable
private fun ItineraryTabContent(
    bundle: TripDetailBundle,
    days: List<com.example.core.model.TripDay>,
    selectedDayIndex: Int,
    selectedDay: com.example.core.model.TripDay?,
    dayItems: List<ItineraryItem>,
    language: AppLanguage,
    onSelectDay: (Int) -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (ItineraryItem) -> Unit,
    onMoveUp: (ItineraryItem) -> Unit,
    onMoveDown: (ItineraryItem) -> Unit,
    onMoveDay: (ItineraryItem) -> Unit,
    onRemove: (ItineraryItem) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bundle.conflicts.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberWarning.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                            Text("${stringResource(R.string.trip_conflicts_header)} (${bundle.conflicts.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        bundle.conflicts.forEach { c ->
                            val color = if (c.severity == ConflictSeverity.CRITICAL) CoralError else AmberWarning
                            Text(
                                text = "• ${if (language == AppLanguage.ARABIC) c.titleAr else c.titleEn}: ${if (language == AppLanguage.ARABIC) c.detailAr else c.detailEn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(days.size) { index ->
                    val d = days[index]
                    FilterChip(
                        selected = index == selectedDayIndex,
                        onClick = { onSelectDay(index) },
                        label = { Text("${stringResource(R.string.explore_day_label, d.dayNumber)} · ${d.dateIso.takeLast(5)}") }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedDay?.let { "${stringResource(R.string.explore_day_label, it.dayNumber)} (${it.dateIso})" } ?: "",
                    style = MaterialTheme.typography.titleMedium
                )
                Button(onClick = onAddItem, modifier = Modifier.testTag("add_itinerary_item_button")) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.trip_day_add_item))
                }
            }
        }

        if (dayItems.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.trip_day_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(dayItems, key = { it.id }) { item ->
                ItineraryItemCard(
                    item = item,
                    language = language,
                    onEdit = { onEditItem(item) },
                    onMoveUp = { onMoveUp(item) },
                    onMoveDown = { onMoveDown(item) },
                    onMoveDay = { onMoveDay(item) },
                    onRemove = { onRemove(item) }
                )
            }
        }
    }
}

@Composable
private fun TripMapTabContent(
    bundle: TripDetailBundle,
    selectedDay: com.example.core.model.TripDay?,
    dayItems: List<ItineraryItem>,
    showWholeTripMap: Boolean,
    routeSummary: com.example.core.model.RouteSummary?,
    isRouting: Boolean,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    mapRepository: MapRepository,
    onToggleWholeTrip: (Boolean) -> Unit,
    onCalculateRoute: (List<GeoPoint>) -> Unit
) {
    val mapItems = if (showWholeTripMap) bundle.items else dayItems
    val coords = mapItems.mapNotNull {
        if (it.latitude != null && it.longitude != null) GeoPoint(it.latitude, it.longitude) else null
    }
    val markers = mapItems.mapIndexedNotNull { idx, item ->
        if (item.latitude != null && item.longitude != null) {
            MapMarker(
                id = item.id,
                title = item.title,
                coordinate = GeoPoint(item.latitude, item.longitude),
                category = PlaceCategory.ATTRACTION,
                badgeText = "${idx + 1}. ${item.title.take(14)}"
            )
        } else null
    }
    val center = coords.firstOrNull() ?: EgyptianDestinations.defaultLaunchDestination().center

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !showWholeTripMap,
                onClick = { onToggleWholeTrip(false) },
                label = { Text(stringResource(R.string.explore_day_label, selectedDay?.dayNumber ?: 1)) }
            )
            FilterChip(
                selected = showWholeTripMap,
                onClick = { onToggleWholeTrip(true) },
                label = { Text(stringResource(R.string.trip_map_full)) }
            )
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                onClick = { onCalculateRoute(coords) },
                enabled = coords.size >= 2 && !isRouting
            ) {
                Icon(Icons.Outlined.Route, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.trip_calculate_route))
            }
        }
        if (isRouting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        routeSummary?.let { route ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.trip_route_minutes_format,
                            GeoUtils.formatDistance(route.totalDistanceMeters, distanceUnit, language),
                            (route.totalDurationSeconds / 60).toInt()
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(
                            if (route.isEstimatedFallback) R.string.trip_route_fallback_label
                            else R.string.trip_route_osrm_label
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        WhatAroundMeMapView(
            center = center,
            zoom = 11.8,
            markers = markers,
            selectedMarkerId = null,
            routePolyline = routeSummary?.polylinePoints ?: coords,
            isDarkStyle = isDarkTheme,
            mapRepository = mapRepository,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun BudgetTabContent(
    bundle: TripDetailBundle,
    language: AppLanguage,
    onAddExpense: () -> Unit,
    onDeleteExpense: (TripExpense) -> Unit
) {
    val summary = bundle.budgetSummary
    val isArabic = language == AppLanguage.ARABIC
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (summary != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.trip_budget_overview_format, summary.currency),
                            style = MaterialTheme.typography.titleMedium
                        )
                        BudgetMetricRow(stringResource(R.string.trip_budget_label), CurrencyFormatter.format(summary.totalBudget, summary.currency, language))
                        BudgetMetricRow(stringResource(R.string.trip_budget_estimated), CurrencyFormatter.format(summary.estimatedTotal, summary.currency, language), AmberWarning)
                        BudgetMetricRow(stringResource(R.string.trip_budget_confirmed), CurrencyFormatter.format(summary.confirmedTotal, summary.currency, language), EmeraldStatus)
                        BudgetMetricRow(stringResource(R.string.trip_budget_actual), CurrencyFormatter.format(summary.actualTotal, summary.currency, language))
                        BudgetMetricRow(stringResource(R.string.trip_budget_remaining), CurrencyFormatter.format(summary.remainingBudget, summary.currency, language), MaterialTheme.colorScheme.primary)
                        BudgetMetricRow(stringResource(R.string.trip_budget_per_person), CurrencyFormatter.format(summary.perPersonEstimated, summary.currency, language))
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.trip_expenses_count_format, bundle.expenses.size),
                    style = MaterialTheme.typography.titleMedium
                )
                Button(onClick = onAddExpense) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.trip_add_expense))
                }
            }
        }

        items(bundle.expenses, key = { it.id }) { exp ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall)
                        val catLabel = if (isArabic) exp.category.labelAr else exp.category.labelEn
                        val kindLabel = if (isArabic) exp.kind.labelAr else exp.kind.labelEn
                        Text(
                            "$catLabel · $kindLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        CurrencyFormatter.format(exp.amount, exp.currency, language),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = { onDeleteExpense(exp) }) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingsTabContent(
    bundle: TripDetailBundle,
    language: AppLanguage,
    onAddBooking: () -> Unit,
    onMarkCompleted: (Booking) -> Unit,
    onCancel: (Booking) -> Unit,
    onDelete: (Booking) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            HonestDisclosureBanner(text = stringResource(R.string.booking_external_notice))
        }
        item {
            Button(
                onClick = onAddBooking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.booking_add_reference))
            }
        }
        items(bundle.bookings, key = { it.id }) { booking ->
            BookingRecordCard(
                booking = booking,
                language = language,
                onMarkCompleted = { onMarkCompleted(booking) },
                onCancel = { onCancel(booking) },
                onDelete = { onDelete(booking) }
            )
        }
    }
}

@Composable
private fun NotesAndCompanionsTabContent(
    trip: com.example.core.model.Trip,
    bundle: TripDetailBundle,
    onAddCompanion: () -> Unit,
    onEditCompanion: (TravelCompanion) -> Unit,
    onDeleteCompanion: (TravelCompanion) -> Unit,
    onAddNote: () -> Unit,
    onEditNote: (TravelNote) -> Unit,
    onDeleteNote: (TravelNote) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("trip_notes_list")
    ) {
        if (trip.preferences.isNotBlank() || trip.notes.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.trip_notes_overview_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (trip.preferences.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.trip_preferences_label)}: ${trip.preferences}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (trip.notes.isNotBlank()) {
                            Text(text = trip.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Travel Companions section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.trip_companions_header_format, bundle.companions.size),
                    style = MaterialTheme.typography.titleMedium
                )
                FilledTonalButton(
                    onClick = onAddCompanion,
                    modifier = Modifier.testTag("add_companion_button")
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.trip_companions_add))
                }
            }
        }

        if (bundle.companions.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.trip_companions_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(bundle.companions, key = { it.id }) { companion ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("companion_card_${companion.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.PersonOutline, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(companion.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = stringResource(
                                        if (companion.isChild) R.string.trip_companion_child_badge
                                        else R.string.trip_companion_adult_badge
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onEditCompanion(companion) },
                                modifier = Modifier.testTag("edit_companion_${companion.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.action_edit),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteCompanion(companion) },
                                modifier = Modifier.testTag("delete_companion_${companion.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Travel Notes section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.trip_notes_header_format, bundle.notes.size),
                    style = MaterialTheme.typography.titleMedium
                )
                Button(
                    onClick = onAddNote,
                    modifier = Modifier.testTag("add_note_button")
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.trip_notes_add))
                }
            }
        }

        if (bundle.notes.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.trip_notes_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(bundle.notes, key = { it.id }) { note ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_card_${note.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.StickyNote2,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(note.title, style = MaterialTheme.typography.titleSmall)
                                if (note.content.isNotBlank()) {
                                    Text(
                                        note.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onEditNote(note) },
                                modifier = Modifier.testTag("edit_note_${note.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.action_edit),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteNote(note) },
                                modifier = Modifier.testTag("delete_note_${note.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItineraryItemCard(
    item: ItineraryItem,
    language: AppLanguage,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveDay: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("itinerary_item_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    item.startTimeMinutes?.let { st ->
                        Text(
                            text = ItineraryConflictDetector.formatMinutes(st),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = if (language == AppLanguage.ARABIC) item.type.labelAr else item.type.labelEn,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DataOriginBadge(origin = item.origin, language = language)
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            if (item.notes.isNotBlank()) {
                Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveUp) {
                    Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.trip_move_up_cd), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown) {
                    Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.trip_move_down_cd), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDay) {
                    Icon(Icons.Rounded.SwapHoriz, stringResource(R.string.trip_move_day_cd), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BudgetMetricRow(label: String, value: String, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = tint)
    }
}

@Composable
fun BookingRecordCard(
    booking: Booking,
    language: AppLanguage,
    onMarkCompleted: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val isArabic = language == AppLanguage.ARABIC
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("booking_card_${booking.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(booking.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                DataOriginBadge(
                    origin = if (booking.isProviderVerified) DataOrigin.VERIFIED_PROVIDER else DataOrigin.USER_REPORTED,
                    language = language
                )
            }
            Text(
                text = booking.provenanceLabel(isArabic),
                style = MaterialTheme.typography.labelMedium,
                color = if (booking.kind == BookingKind.EXTERNAL_USER_REPORTED) AmberWarning else EmeraldStatus,
                modifier = Modifier.testTag("booking_provenance_${booking.id}")
            )
            Text(
                text = "${stringResource(R.string.booking_status_label)}: ${booking.status.label(isArabic)} · ${booking.providerName} · ${stringResource(R.string.booking_ref_label)} ${booking.confirmationReference ?: stringResource(R.string.booking_draft_label)}",
                style = MaterialTheme.typography.bodySmall
            )
            booking.amount?.let { amt ->
                Text(CurrencyFormatter.format(amt, booking.currency, language), style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (booking.status.canTransitionTo(BookingStatus.COMPLETED)) {
                    OutlinedButton(onClick = onMarkCompleted) {
                        Text(stringResource(R.string.booking_complete_action))
                    }
                }
                if (booking.status.canTransitionTo(BookingStatus.CANCELLED)) {
                    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete)) }
            }
        }
    }
}
