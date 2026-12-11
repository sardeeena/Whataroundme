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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.core.model.ExpenseCategory
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.PlaceCategory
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

    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedDayIndex by remember { mutableIntStateOf(0) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var itemToMoveDay by remember { mutableStateOf<ItineraryItem?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showAddBookingDialog by remember { mutableStateOf(false) }
    var showWholeTripMap by remember { mutableStateOf(false) }

    val trip = bundle.trip
    if (trip == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Trip") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                )
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Loading trip...")
            }
        }
        return
    }

    val days = bundle.days
    val selectedDay = days.getOrNull(selectedDayIndex) ?: days.firstOrNull()
    val dayItems = remember(bundle.items, selectedDay) {
        if (selectedDay == null) emptyList()
        else bundle.items.filter { it.dayId == selectedDay.id }
            .sortedWith(compareBy<ItineraryItem> { it.sortOrder }.thenBy { it.startTimeMinutes ?: Int.MAX_VALUE })
    }

    Scaffold(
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
            SecondaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text(stringResource(R.string.trip_tab_itinerary)) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text(stringResource(R.string.trip_tab_map)) })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text(stringResource(R.string.trip_tab_budget)) })
                Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text(stringResource(R.string.trip_tab_bookings)) })
            }

            when (activeTab) {
                0 -> {
                    // ITINERARY TAB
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
                                        onClick = { selectedDayIndex = index },
                                        label = { Text("Day ${d.dayNumber} · ${d.dateIso.takeLast(5)}") }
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
                                    text = selectedDay?.let { "Day ${it.dayNumber} (${it.dateIso})" } ?: "",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Button(onClick = { showAddItemDialog = true }) {
                                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (language == AppLanguage.ARABIC) "إضافة نشاط" else "Add Item")
                                }
                            }
                        }

                        if (dayItems.isEmpty()) {
                            item {
                                Text(
                                    text = "No stops scheduled for this day yet. Add places from Explore, Stay, Experiences, or tap Add Item.",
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
                                    onMoveUp = { selectedDay?.let { viewModel.moveItemWithinDay(it.id, item.id, true) } },
                                    onMoveDown = { selectedDay?.let { viewModel.moveItemWithinDay(it.id, item.id, false) } },
                                    onMoveDay = { itemToMoveDay = item },
                                    onRemove = { viewModel.removeItem(item.id) }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // TRIP MAP + ROUTE TAB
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
                                onClick = { showWholeTripMap = false },
                                label = { Text("Day ${selectedDay?.dayNumber ?: 1}") }
                            )
                            FilterChip(
                                selected = showWholeTripMap,
                                onClick = { showWholeTripMap = true },
                                label = { Text("Full Trip") }
                            )
                            Spacer(Modifier.weight(1f))
                            FilledTonalButton(
                                onClick = { viewModel.calculateRouteForPoints(coords) },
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
                                        text = "${GeoUtils.formatDistance(route.totalDistanceMeters, distanceUnit, language)} · ${(route.totalDurationSeconds / 60).toInt()} min",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = if (route.isEstimatedFallback) "Straight-line estimate" else "OSRM Road Route",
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

                2 -> {
                    // BUDGET TAB
                    val summary = bundle.budgetSummary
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
                                        Text("Budget Overview (${summary.currency})", style = MaterialTheme.typography.titleMedium)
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
                                Text("Expenses (${bundle.expenses.size})", style = MaterialTheme.typography.titleMedium)
                                Button(onClick = { showAddExpenseDialog = true }) {
                                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Expense")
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
                                        Text(
                                            "${exp.category.labelEn} · ${exp.kind.labelEn}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        CurrencyFormatter.format(exp.amount, exp.currency, language),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(onClick = { viewModel.deleteExpense(exp.id) }) {
                                        Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // BOOKINGS TAB
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            HonestDisclosureBanner(text = stringResource(R.string.booking_external_notice))
                        }
                        item {
                            Button(
                                onClick = { showAddBookingDialog = true },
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
                                onMarkCompleted = { viewModel.updateBookingStatus(booking.id, BookingStatus.COMPLETED) },
                                onCancel = { viewModel.updateBookingStatus(booking.id, BookingStatus.CANCELLED) },
                                onDelete = { viewModel.deleteBooking(booking.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddItemDialog && selectedDay != null) {
        AddItineraryItemDialog(
            currency = trip.currency,
            onDismiss = { showAddItemDialog = false },
            onAdd = { title, type, startMin, endMin, meeting, notes, cost ->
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

    itemToMoveDay?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToMoveDay = null },
            title = { Text("Move '${item.title}' to Day") },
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
                            Text("Day ${d.dayNumber} (${d.dateIso})")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { itemToMoveDay = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            currency = trip.currency,
            onDismiss = { showAddExpenseDialog = false },
            onAdd = { title, category, kind, amount ->
                viewModel.addExpense(trip.id, title, category, kind, amount, trip.currency)
                showAddExpenseDialog = false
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
                    amount = amountText.toDoubleOrNull(),
                    currency = trip.currency
                )
                showAddBookingDialog = false
            }
        )
    }
}

@Composable
private fun ItineraryItemCard(
    item: ItineraryItem,
    language: AppLanguage,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveDay: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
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
                IconButton(onClick = onMoveUp) { Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onMoveDown) { Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onMoveDay) { Icon(Icons.Rounded.SwapHoriz, "Move to another day", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete), modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

@Composable
private fun BudgetMetricRow(label: String, value: String, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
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
                text = "${stringResource(R.string.booking_status_label)}: ${booking.status.label(isArabic)} · ${booking.providerName} · Ref: ${booking.confirmationReference ?: "Draft"}",
                style = MaterialTheme.typography.bodySmall
            )
            booking.amount?.let { amt ->
                Text(CurrencyFormatter.format(amt, booking.currency, language), style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (booking.status.canTransitionTo(BookingStatus.COMPLETED)) {
                    OutlinedButton(onClick = onMarkCompleted) { Text(if (isArabic) "إكمال" else "Complete") }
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

@Composable
private fun AddItineraryItemDialog(
    currency: String,
    onDismiss: () -> Unit,
    onAdd: (
        title: String,
        type: ItineraryItemType,
        startMin: Int?,
        endMin: Int?,
        meetingPoint: String?,
        notes: String,
        estimatedCost: Double?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ItineraryItemType.ACTIVITY) }
    var startHour by remember { mutableStateOf("10") }
    var endHour by remember { mutableStateOf("12") }
    var meetingPoint by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Itinerary Stop") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ItineraryItemType.entries, key = { it.name }) { t ->
                        FilterChip(selected = t == selectedType, onClick = { selectedType = t }, label = { Text(t.labelEn) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it },
                        label = { Text("Start (Hr 0-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endHour,
                        onValueChange = { endHour = it },
                        label = { Text("End (Hr 0-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = meetingPoint, onValueChange = { meetingPoint = it }, label = { Text("Meeting point (optional)") }, singleLine = true)
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Estimated cost ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = startHour.toIntOrNull()?.coerceIn(0, 23)?.times(60)
                    val e = endHour.toIntOrNull()?.coerceIn(0, 23)?.times(60)
                    onAdd(title.ifBlank { selectedType.labelEn }, selectedType, s, e, meetingPoint, notes, costText.toDoubleOrNull())
                }
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun AddExpenseDialog(
    currency: String,
    onDismiss: () -> Unit,
    onAdd: (title: String, category: ExpenseCategory, kind: ExpenseKind, amount: Double) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.ACTIVITIES) }
    var kind by remember { mutableStateOf(ExpenseKind.ESTIMATED) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Trip Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense title") }, singleLine = true)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries, key = { it.name }) { c ->
                        FilterChip(selected = c == category, onClick = { category = c }, label = { Text(c.labelEn) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseKind.entries, key = { it.name }) { k ->
                        FilterChip(selected = k == kind, onClick = { kind = k }, label = { Text(k.labelEn) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onAdd(title.ifBlank { category.labelEn }, category, kind, amountText.toDoubleOrNull() ?: 0.0)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
