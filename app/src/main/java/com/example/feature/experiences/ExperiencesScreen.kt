package com.example.feature.experiences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.common.EgyptianDestinations
import com.example.core.common.IntentActions
import com.example.core.design.DataOriginBadge
import com.example.core.design.EmptyStatePanel
import com.example.core.design.HonestDisclosureBanner
import com.example.core.maps.MapMarker
import com.example.core.maps.MapRepository
import com.example.core.maps.WhatAroundMeMapView
import com.example.core.model.AppLanguage
import com.example.core.model.Experience
import com.example.core.model.ExperienceCategory
import com.example.core.model.PlaceCategory
import com.example.feature.explore.AddPlaceToTripDialog
import com.example.feature.stay.RecordExternalBookingDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExperiencesScreen(
    viewModel: ExperiencesViewModel,
    mapRepository: MapRepository,
    language: AppLanguage,
    defaultCurrency: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var expForTripPicker by remember { mutableStateOf<Experience?>(null) }
    var expForBookingDialog by remember { mutableStateOf<Experience?>(null) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.experiences_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !state.showMapMode,
                        onClick = { viewModel.toggleMapMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.AutoMirrored.Rounded.List, null, modifier = Modifier.size(16.dp)) }
                    ) { Text(stringResource(R.string.action_open_list)) }
                    SegmentedButton(
                        selected = state.showMapMode,
                        onClick = { viewModel.toggleMapMode(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Outlined.Map, null, modifier = Modifier.size(16.dp)) }
                    ) { Text(stringResource(R.string.action_open_map)) }
                }
            }

            OutlinedTextField(
                value = state.destinationQuery,
                onValueChange = { viewModel.updateDestination(it) },
                placeholder = { Text(stringResource(R.string.experiences_destination_hint), maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.searchExperiences() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("experiences_destination_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EgyptianDestinations.all, key = { it.id }) { dest ->
                    FilterChip(
                        selected = state.destinationQuery.equals(dest.nameEn, ignoreCase = true),
                        onClick = {
                            viewModel.updateDestination(dest.nameEn)
                            viewModel.searchExperiences()
                        },
                        label = { Text(if (language == AppLanguage.ARABIC) dest.nameAr else dest.nameEn) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExperienceCategory.entries, key = { it.id }) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(if (language == AppLanguage.ARABIC) cat.labelAr else cat.labelEn) }
                    )
                }
            }

            HonestDisclosureBanner(text = stringResource(R.string.experiences_provider_disclosure))

            if (state.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.showMapMode) {
                val markers = remember(state.experiences) {
                    state.experiences.map { exp ->
                        MapMarker(
                            id = exp.id,
                            title = exp.title,
                            coordinate = exp.coordinates,
                            category = PlaceCategory.EXCURSION
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    WhatAroundMeMapView(
                        center = state.mapCenter,
                        zoom = 12.0,
                        markers = markers,
                        selectedMarkerId = state.selectedExperience?.id,
                        isDarkStyle = isDarkTheme,
                        mapRepository = mapRepository,
                        onMarkerClick = { id ->
                            viewModel.selectExperience(state.experiences.firstOrNull { it.id == id })
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (state.experiences.isEmpty() && !state.isLoading) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Sailing,
                    title = stringResource(R.string.experiences_empty_title),
                    subtitle = state.errorMessage ?: stringResource(R.string.experiences_empty_subtitle),
                    action = {
                        Button(onClick = {
                            viewModel.selectCategory(null)
                        }) {
                            Text(stringResource(R.string.action_reset))
                        }
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.experiences, key = { it.id }) { exp ->
                        ExperienceCard(
                            experience = exp,
                            language = language,
                            onClick = { viewModel.selectExperience(exp) },
                            onExternalSearch = {
                                IntentActions.openHttpsUrl(context, viewModel.buildExternalPartnerUrl(exp))
                            }
                        )
                    }
                }
            }
        }
    }

    state.selectedExperience?.let { exp ->
        ModalBottomSheet(onDismissRequest = { viewModel.selectExperience(null) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(exp.title, style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DataOriginBadge(origin = exp.origin, language = language)
                    Text(
                        if (language == AppLanguage.ARABIC) exp.category.labelAr else exp.category.labelEn,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(stringResource(R.string.experiences_operator_format, exp.operator.name), style = MaterialTheme.typography.titleSmall)
                exp.meetingPoint?.let { mp ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOn, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("${stringResource(R.string.experiences_meeting_point)}: $mp", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Button(
                    onClick = { IntentActions.openHttpsUrl(context, viewModel.buildExternalPartnerUrl(exp)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.experiences_partner_check_full))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { expForTripPicker = exp }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_add_to_trip))
                    }
                    OutlinedButton(onClick = { expForBookingDialog = exp }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.BookmarkAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.stay_record_external_booking))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    exp.operator.phone?.let { phone ->
                        OutlinedButton(onClick = { IntentActions.dialPhone(context, phone) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Phone, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_call))
                        }
                        OutlinedButton(onClick = { IntentActions.openWhatsApp(context, phone, "Hello, inquiring about ${exp.title}") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_whatsapp))
                        }
                    }
                    exp.operator.website?.let { url ->
                        OutlinedButton(onClick = { IntentActions.openHttpsUrl(context, url) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Language, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_website))
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        IntentActions.openExternalDirections(
                            context,
                            exp.coordinates.latitude,
                            exp.coordinates.longitude,
                            exp.title
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Directions, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_directions))
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    expForTripPicker?.let { exp ->
        AddPlaceToTripDialog(
            placeName = exp.title,
            trips = trips,
            getDays = { viewModel.getDaysForTrip(it) },
            onDismiss = { expForTripPicker = null },
            onConfirm = { tripId, dayId ->
                viewModel.addExperienceToTrip(exp, tripId, dayId)
                expForTripPicker = null
            }
        )
    }

    expForBookingDialog?.let { exp ->
        RecordExternalBookingDialog(
            itemTitle = exp.title,
            defaultProvider = exp.operator.name,
            defaultCurrency = defaultCurrency,
            trips = trips,
            onDismiss = { expForBookingDialog = null },
            onSave = { tripId, provider, ref, amount ->
                viewModel.recordExternalBooking(exp, tripId, provider, ref, amount, defaultCurrency)
                expForBookingDialog = null
            }
        )
    }
}

@Composable
private fun ExperienceCard(
    experience: Experience,
    language: AppLanguage,
    onClick: () -> Unit,
    onExternalSearch: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("experience_card_${experience.id}"),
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
                    Icon(Icons.Outlined.Explore, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (language == AppLanguage.ARABIC) experience.category.labelAr else experience.category.labelEn,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DataOriginBadge(origin = experience.origin, language = language)
            }
            Text(
                text = if (language == AppLanguage.ARABIC && !experience.localizedTitleAr.isNullOrBlank()) {
                    experience.localizedTitleAr
                } else experience.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            experience.meetingPoint?.let {
                Text(
                    text = "${stringResource(R.string.experiences_meeting_point)}: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = experience.operator.phone?.let { stringResource(R.string.experiences_tel_format, it) } ?: experience.locationName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = onExternalSearch) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.experiences_partner_check_short))
                }
            }
        }
    }
}
