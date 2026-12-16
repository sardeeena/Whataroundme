package com.example.feature.stay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.DateUtils
import com.example.core.common.EgyptianDestinations
import com.example.core.common.GeoUtils
import com.example.core.common.IntentActions
import com.example.core.design.DataOriginBadge
import com.example.core.design.EmptyStatePanel
import com.example.core.design.HonestDisclosureBanner
import com.example.core.design.LocalizedAlertDialog
import com.example.core.maps.MapMarker
import com.example.core.maps.MapRepository
import com.example.core.maps.WhatAroundMeMapView
import com.example.core.model.Accommodation
import com.example.core.model.AccommodationType
import com.example.core.model.Amenity
import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.PlaceCategory
import com.example.core.model.Trip
import com.example.feature.explore.AddPlaceToTripDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StayScreen(
    viewModel: StayViewModel,
    mapRepository: MapRepository,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    defaultCurrency: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showFilterSheet by remember { mutableStateOf(false) }
    var stayForTripPicker by remember { mutableStateOf<Accommodation?>(null) }
    var stayForBookingDialog by remember { mutableStateOf<Accommodation?>(null) }

    LaunchedEffect(state.bookingSavedMessage) {
        val msg = state.bookingSavedMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Map/List Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.stay_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${state.filter.checkInDateIso ?: ""} → ${state.filter.checkOutDateIso ?: ""} · ${state.filter.adults + state.filter.children} ${stringResource(R.string.stay_guests)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !state.showMapMode,
                        onClick = { viewModel.toggleMapMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    ) { Text(stringResource(R.string.action_open_list)) }
                    SegmentedButton(
                        selected = state.showMapMode,
                        onClick = { viewModel.toggleMapMode(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    ) { Text(stringResource(R.string.action_open_map)) }
                }
            }

            // Search + Filters Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.filter.destinationQuery,
                    onValueChange = { viewModel.updateDestination(it) },
                    placeholder = { Text(stringResource(R.string.stay_destination_hint), maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.searchStays() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stay_destination_input")
                )
                FilledTonalButton(
                    onClick = { showFilterSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("stay_filters_button")
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.action_filter), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_filter))
                }
            }

            // Destination & Accommodation Category Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EgyptianDestinations.all.take(6), key = { it.id }) { dest ->
                    FilterChip(
                        selected = state.filter.destinationQuery.equals(dest.nameEn, ignoreCase = true),
                        onClick = {
                            viewModel.updateDestination(dest.nameEn)
                            viewModel.searchStays()
                        },
                        label = { Text(if (language == AppLanguage.ARABIC) dest.nameAr else dest.nameEn) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AccommodationType.entries, key = { it.name }) { type ->
                    FilterChip(
                        selected = type in state.filter.selectedTypes,
                        onClick = { viewModel.toggleType(type) },
                        label = { Text(if (language == AppLanguage.ARABIC) type.labelAr else type.labelEn) }
                    )
                }
            }

            HonestDisclosureBanner(text = stringResource(R.string.stay_provider_disclosure))

            if (state.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.showMapMode) {
                val markers = remember(state.accommodations) {
                    state.accommodations.map { acc ->
                        MapMarker(
                            id = acc.id,
                            title = acc.name,
                            coordinate = acc.coordinates,
                            category = PlaceCategory.HOTEL
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    WhatAroundMeMapView(
                        center = state.mapCenter,
                        zoom = 12.2,
                        markers = markers,
                        selectedMarkerId = state.selectedProperty?.id,
                        isDarkStyle = isDarkTheme,
                        mapRepository = mapRepository,
                        onMarkerClick = { id ->
                            viewModel.selectProperty(state.accommodations.firstOrNull { it.id == id })
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (state.accommodations.isEmpty() && !state.isLoading) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Hotel,
                    title = stringResource(R.string.stay_empty_title),
                    subtitle = state.errorMessage ?: stringResource(R.string.stay_empty_subtitle),
                    action = {
                        Button(onClick = { viewModel.searchStays() }) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.accommodations, key = { it.id }) { prop ->
                        AccommodationCard(
                            property = prop,
                            language = language,
                            distanceUnit = distanceUnit,
                            onClick = { viewModel.selectProperty(prop) },
                            onOpenPartner = { IntentActions.openHttpsUrl(context, viewModel.getPartnerUrl(prop)) }
                        )
                    }
                }
            }
        }
    }

    // Stay Filter Sheet
    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            var checkIn by remember { mutableStateOf(state.filter.checkInDateIso.orEmpty()) }
            var checkOut by remember { mutableStateOf(state.filter.checkOutDateIso.orEmpty()) }
            var adults by remember { mutableStateOf(state.filter.adults) }
            var children by remember { mutableStateOf(state.filter.children) }
            var rooms by remember { mutableStateOf(state.filter.rooms) }
            var dateValidationError by remember { mutableStateOf<String?>(null) }
            val invalidDatesMessage = stringResource(R.string.validation_invalid_dates)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.action_filter), style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = checkIn,
                        onValueChange = { checkIn = it; dateValidationError = null },
                        label = { Text(stringResource(R.string.stay_check_in)) },
                        leadingIcon = { Icon(Icons.Outlined.CalendarToday, null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = checkOut,
                        onValueChange = { checkOut = it; dateValidationError = null },
                        label = { Text(stringResource(R.string.stay_check_out)) },
                        leadingIcon = { Icon(Icons.Outlined.DateRange, null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                dateValidationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                StepperRow(stringResource(R.string.stay_adults), adults, 1, 12) { adults = it }
                StepperRow(stringResource(R.string.stay_children), children, 0, 8) { children = it }
                StepperRow(stringResource(R.string.stay_rooms), rooms, 1, 6) { rooms = it }

                Text(stringResource(R.string.stay_amenities_title), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Amenity.entries.forEach { amenity ->
                        FilterChip(
                            selected = amenity in state.filter.requiredAmenities,
                            onClick = { viewModel.toggleAmenity(amenity) },
                            label = { Text(if (language == AppLanguage.ARABIC) amenity.labelAr else amenity.labelEn) }
                        )
                    }
                }

                Button(
                    onClick = {
                        val cIn = checkIn.trim()
                        val cOut = checkOut.trim()
                        val bothBlank = cIn.isBlank() && cOut.isBlank()
                        val bothValid = DateUtils.parseEpochDay(cIn) != null &&
                            DateUtils.parseEpochDay(cOut) != null &&
                            !DateUtils.isBefore(cOut, cIn)
                        if (!bothBlank && !bothValid) {
                            dateValidationError = invalidDatesMessage
                        } else {
                            viewModel.updateDates(cIn, cOut)
                            viewModel.updateOccupancy(adults, children, rooms)
                            viewModel.searchStays()
                            showFilterSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_apply))
                }
            }
        }
    }

    // Property Details Sheet
    state.selectedProperty?.let { prop ->
        ModalBottomSheet(onDismissRequest = { viewModel.selectProperty(null) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(prop.name, style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DataOriginBadge(origin = prop.origin, language = language)
                    Text(
                        text = if (language == AppLanguage.ARABIC) prop.type.labelAr else prop.type.labelEn,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                prop.address?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = if (language == AppLanguage.ARABIC) prop.availabilityStatus.labelAr else prop.availabilityStatus.labelEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Button(
                    onClick = { IntentActions.openHttpsUrl(context, viewModel.getPartnerUrl(prop)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.stay_open_partner_booking))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { stayForTripPicker = prop },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_add_to_trip))
                    }
                    OutlinedButton(
                        onClick = { stayForBookingDialog = prop },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.BookmarkAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.stay_record_external_booking))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    prop.phone?.let { phone ->
                        OutlinedButton(onClick = { IntentActions.dialPhone(context, phone) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Phone, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_call))
                        }
                    }
                    prop.website?.let { url ->
                        OutlinedButton(onClick = { IntentActions.openHttpsUrl(context, url) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Language, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_website))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            IntentActions.openExternalDirections(
                                context,
                                prop.coordinates.latitude,
                                prop.coordinates.longitude,
                                prop.name
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Directions, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_directions))
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    stayForTripPicker?.let { prop ->
        AddPlaceToTripDialog(
            placeName = prop.name,
            trips = trips,
            getDays = { viewModel.getDaysForTrip(it) },
            onDismiss = { stayForTripPicker = null },
            onConfirm = { tripId, dayId ->
                viewModel.addStayToTrip(prop, tripId, dayId)
                stayForTripPicker = null
            }
        )
    }

    stayForBookingDialog?.let { prop ->
        RecordExternalBookingDialog(
            itemTitle = prop.name,
            defaultProvider = "Booking.com",
            defaultCurrency = defaultCurrency,
            trips = trips,
            onDismiss = { stayForBookingDialog = null },
            onSave = { tripId, provider, ref, amount ->
                viewModel.recordExternalBooking(prop, tripId, provider, ref, amount, defaultCurrency)
                stayForBookingDialog = null
            }
        )
    }
}

@Composable
private fun AccommodationCard(
    property: Accommodation,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit,
    onOpenPartner: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("stay_card_${property.id}"),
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Bed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (language == AppLanguage.ARABIC) property.type.labelAr else property.type.labelEn,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DataOriginBadge(origin = property.origin, language = language)
            }

            Text(
                text = if (language == AppLanguage.ARABIC && !property.localizedNameAr.isNullOrBlank()) {
                    property.localizedNameAr
                } else property.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                property.address?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                property.distanceMeters?.let { dist ->
                    Text(
                        GeoUtils.formatDistance(dist, distanceUnit, language),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stay_availability_unverified),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = onOpenPartner) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.stay_partner_rates_cta))
                }
            }
        }
    }
}

@Composable
private fun StepperRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.People, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (value > min) onChange(value - 1) }) {
                Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.stay_decrease_cd, label))
            }
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { if (value < max) onChange(value + 1) }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.stay_increase_cd, label))
            }
        }
    }
}

@Composable
fun RecordExternalBookingDialog(
    itemTitle: String,
    defaultProvider: String,
    defaultCurrency: String,
    trips: List<Trip>,
    onDismiss: () -> Unit,
    onSave: (tripId: String?, providerName: String, confirmationRef: String, amountText: String) -> Unit
) {
    var selectedTripId by remember { mutableStateOf(trips.firstOrNull()?.id) }
    var provider by remember { mutableStateOf(defaultProvider) }
    var reference by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val requiredProviderError = stringResource(R.string.validation_required_provider)
    val invalidAmountError = stringResource(R.string.validation_invalid_amount)

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.booking_add_reference)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(itemTitle, style = MaterialTheme.typography.titleSmall)
                HonestDisclosureBanner(text = stringResource(R.string.booking_external_notice))
                OutlinedTextField(
                    value = provider,
                    onValueChange = { provider = it; validationError = null },
                    label = { Text(stringResource(R.string.booking_provider_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text(stringResource(R.string.booking_reference_code)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it; validationError = null },
                    label = { Text("${stringResource(R.string.booking_price_amount)} ($defaultCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (trips.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(trips, key = { it.id }) { trip ->
                            FilterChip(
                                selected = trip.id == selectedTripId,
                                onClick = { selectedTripId = trip.id },
                                label = { Text(trip.name) }
                            )
                        }
                    }
                }
                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanProvider = provider.trim()
                val amountTrim = amount.trim()
                val parsedAmount = if (amountTrim.isBlank()) null else amountTrim.toDoubleOrNull()
                val invalidAmount = amountTrim.isNotBlank() &&
                    (parsedAmount == null || !parsedAmount.isFinite() || parsedAmount < 0.0)
                when {
                    cleanProvider.isBlank() -> validationError = requiredProviderError
                    invalidAmount -> validationError = invalidAmountError
                    else -> onSave(selectedTripId, cleanProvider, reference.trim(), amountTrim)
                }
            }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
