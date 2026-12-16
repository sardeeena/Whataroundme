package com.example.feature.explore

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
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
import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.Place
import com.example.core.model.PlaceCategory
import com.example.core.model.TripDay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    mapRepository: MapRepository,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    onOpenAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var sheetExpanded by remember { mutableStateOf(false) }
    var showHistoryDropdown by remember { mutableStateOf(false) }
    var placeForTripPicker by remember { mutableStateOf<Place?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = (perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true) ||
            (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true)
        viewModel.onPermissionResult(granted)
    }

    val favoriteIds = remember(favorites) {
        favorites.filter { it.targetType == "PLACE" }.map { it.targetId }.toSet()
    }

    val markers = remember(state.places) {
        state.places.map { place ->
            MapMarker(
                id = place.id,
                title = if (language == AppLanguage.ARABIC && !place.localizedNameAr.isNullOrBlank()) {
                    place.localizedNameAr
                } else place.name,
                coordinate = place.coordinates,
                category = place.category
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Central Interactive MapLibre Map
        WhatAroundMeMapView(
            center = state.mapCenter,
            zoom = state.mapZoom,
            markers = markers,
            selectedMarkerId = state.selectedPlace?.id,
            userLocation = state.userLocation,
            isDarkStyle = isDarkTheme,
            mapRepository = mapRepository,
            onMarkerClick = { markerId -> viewModel.selectPlaceById(markerId) },
            onBoundsChanged = { bounds, zoom -> viewModel.onMapBoundsChanged(bounds, zoom) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (sheetExpanded) 320.dp else 180.dp)
        )

        // Top Search + Destinations + Categories Overlay
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = {
                            viewModel.onQueryChanged(it)
                            showHistoryDropdown = it.isBlank() && history.isNotEmpty()
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.explore_search_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.action_search))
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.query.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            viewModel.onQueryChanged("")
                                            showHistoryDropdown = false
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                                    }
                                }
                                IconButton(
                                    onClick = { showHistoryDropdown = !showHistoryDropdown }
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.explore_history_cd))
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                showHistoryDropdown = false
                                viewModel.submitSearch()
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explore_search_input")
                    )

                    if (state.isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }

                    AnimatedVisibility(visible = showHistoryDropdown && history.isNotEmpty()) {
                        Column(modifier = Modifier.padding(top = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.explore_recent_searches),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = {
                                    viewModel.clearSearchHistory()
                                    showHistoryDropdown = false
                                }) {
                                    Text(stringResource(R.string.action_clear))
                                }
                            }
                            history.take(4).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.onQueryChanged(entry.query)
                                            viewModel.submitSearch(entry.query)
                                            showHistoryDropdown = false
                                            focusManager.clearFocus()
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(entry.query, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Egyptian Launch Destination Shortcuts
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(EgyptianDestinations.all, key = { it.id }) { dest ->
                    val selected = dest.id == state.selectedDestination.id
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectDestination(dest) },
                        label = {
                            Text(if (language == AppLanguage.ARABIC) dest.nameAr else dest.nameEn)
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("dest_chip_${dest.id}")
                    )
                }
            }

            // Extensible Category Shortcuts
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickCategories = listOf(
                    PlaceCategory.ATTRACTION,
                    PlaceCategory.RESTAURANT,
                    PlaceCategory.CAFE,
                    PlaceCategory.BEACH,
                    PlaceCategory.SUPERMARKET,
                    PlaceCategory.PHARMACY,
                    PlaceCategory.HOSPITAL,
                    PlaceCategory.ATM_BANK,
                    PlaceCategory.MUSEUM,
                    PlaceCategory.HISTORICAL,
                    PlaceCategory.MARINA,
                    PlaceCategory.FUEL,
                    PlaceCategory.POLICE,
                    PlaceCategory.SOUVENIR,
                    PlaceCategory.MALL,
                    PlaceCategory.HOTEL,
                    PlaceCategory.EXCURSION
                )
                items(quickCategories, key = { it.id }) { cat ->
                    val isSelected = state.selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.searchCategory(cat) },
                        label = { Text(if (language == AppLanguage.ARABIC) cat.labelAr else cat.labelEn) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("cat_chip_${cat.id}")
                    )
                }
            }

            // "Search this area" button when map panned
            AnimatedVisibility(
                visible = state.showSearchThisArea,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                FilledTonalButton(
                    onClick = { viewModel.searchVisibleArea() },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag("search_this_area_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.explore_search_this_area))
                }
            }
        }

        // Right-aligned Map Controls (GPS + AI Assistant FAB)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = if (sheetExpanded) 338.dp else 198.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            SmallFloatingActionButton(
                onClick = {
                    if (state.hasLocationPermission) {
                        viewModel.centerOnUserLocation()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.testTag("explore_my_location_button")
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(R.string.explore_my_location))
            }

            ExtendedFloatingActionButton(
                onClick = onOpenAssistant,
                icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                text = { Text(stringResource(R.string.explore_assistant_fab)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("explore_assistant_fab")
            )
        }

        // Expandable Results Bottom Panel
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(min = 175.dp, max = if (sheetExpanded) 420.dp else 188.dp),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Sheet Handle & Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { sheetExpanded = !sheetExpanded }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.explore_nearby_results)} (${state.places.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (language == AppLanguage.ARABIC) {
                                state.selectedDestination.nameAr
                            } else state.selectedDestination.nameEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AssistChip(
                            onClick = {
                                val next = if (state.sortOrder == ExploreSortOrder.RELEVANCE) {
                                    ExploreSortOrder.DISTANCE
                                } else ExploreSortOrder.RELEVANCE
                                viewModel.setSortOrder(next)
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (state.sortOrder == ExploreSortOrder.DISTANCE) {
                                            R.string.explore_sort_nearest
                                        } else {
                                            R.string.explore_sort_relevant
                                        }
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        IconButton(onClick = { sheetExpanded = !sheetExpanded }) {
                            Icon(
                                imageVector = if (sheetExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = stringResource(R.string.explore_toggle_sheet_cd)
                            )
                        }
                    }
                }

                if (state.locationPermissionDeniedBanner) {
                    HonestDisclosureBanner(
                        text = stringResource(R.string.explore_location_denied_notice),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                state.errorMessage?.let { msg ->
                    HonestDisclosureBanner(
                        text = msg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                if (state.places.isEmpty() && !state.isLoading) {
                    Box(modifier = Modifier.padding(14.dp)) {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Explore,
                            title = stringResource(R.string.explore_empty_title),
                            subtitle = stringResource(R.string.explore_empty_subtitle)
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.places, key = { it.id }) { place ->
                            PlaceResultCard(
                                place = place,
                                language = language,
                                distanceUnit = distanceUnit,
                                isFavorite = place.id in favoriteIds,
                                onClick = { viewModel.selectPlace(place) },
                                onToggleFavorite = { viewModel.toggleFavorite(place, place.id in favoriteIds) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Place Details Bottom Sheet
    state.selectedPlace?.let { place ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.selectPlace(null) },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PlaceDetailSheetContent(
                place = place,
                language = language,
                distanceUnit = distanceUnit,
                isFavorite = place.id in favoriteIds,
                onToggleFavorite = { viewModel.toggleFavorite(place, place.id in favoriteIds) },
                onAddToTrip = { placeForTripPicker = place },
                onCall = { place.phone?.let { IntentActions.dialPhone(context, it) } },
                onWhatsApp = { place.phone?.let { IntentActions.openWhatsApp(context, it) } },
                onWebsite = { place.website?.let { IntentActions.openHttpsUrl(context, it) } },
                onDirections = {
                    IntentActions.openExternalDirections(
                        context,
                        place.coordinates.latitude,
                        place.coordinates.longitude,
                        place.name
                    )
                }
            )
        }
    }

    // Add to Trip Day Picker Dialog
    placeForTripPicker?.let { targetPlace ->
        AddPlaceToTripDialog(
            placeName = targetPlace.name,
            trips = trips,
            getDays = { viewModel.getDaysForTrip(it) },
            onDismiss = { placeForTripPicker = null },
            onConfirm = { tripId, dayId ->
                viewModel.addPlaceToTrip(targetPlace, tripId, dayId)
                placeForTripPicker = null
            }
        )
    }
}

@Composable
private fun PlaceResultCard(
    place: Place,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("place_card_${place.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (language == AppLanguage.ARABIC && !place.localizedNameAr.isNullOrBlank()) {
                        place.localizedNameAr
                    } else place.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (language == AppLanguage.ARABIC) place.category.labelAr else place.category.labelEn,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    place.distanceMeters?.let { dist ->
                        Text(
                            text = GeoUtils.formatDistance(dist, distanceUnit, language),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                place.address?.let { addr ->
                    Text(
                        text = addr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.action_favorite),
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlaceDetailSheetContent(
    place: Place,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToTrip: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onWebsite: () -> Unit,
    onDirections: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(place.name, style = MaterialTheme.typography.headlineSmall)
                place.localizedNameAr?.let { ar ->
                    Text(ar, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DataOriginBadge(origin = place.origin, language = language)
                    place.distanceMeters?.let { d ->
                        Text(
                            GeoUtils.formatDistance(d, distanceUnit, language),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.action_favorite),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        place.address?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        place.openingHours?.let {
            Text(
                text = stringResource(R.string.explore_hours_format, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAddToTrip,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_add_to_trip))
            }
            OutlinedButton(
                onClick = onDirections,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_directions))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!place.phone.isNullOrBlank()) {
                OutlinedButton(onClick = onCall, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_call))
                }
                OutlinedButton(onClick = onWhatsApp, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_whatsapp))
                }
            }
            if (!place.website.isNullOrBlank()) {
                OutlinedButton(onClick = onWebsite, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_website))
                }
            }
        }

        Text(
            text = "${place.providerRef.attribution} (${place.providerRef.license})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun AddPlaceToTripDialog(
    placeName: String,
    trips: List<com.example.core.model.Trip>,
    getDays: suspend (String) -> List<TripDay>,
    onDismiss: () -> Unit,
    onConfirm: (tripId: String, dayId: String) -> Unit
) {
    var selectedTripId by remember { mutableStateOf(trips.firstOrNull()?.id) }
    var days by remember { mutableStateOf<List<TripDay>>(emptyList()) }
    var selectedDayId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTripId) {
        val tid = selectedTripId ?: return@LaunchedEffect
        days = getDays(tid)
        selectedDayId = days.firstOrNull()?.id
    }

    LocalizedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_to_trip)) },
        text = {
            if (trips.isEmpty()) {
                Text(stringResource(R.string.explore_no_trips_prompt))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(placeName, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.explore_picker_trip_label), style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(trips, key = { it.id }) { trip ->
                            FilterChip(
                                selected = trip.id == selectedTripId,
                                onClick = { selectedTripId = trip.id },
                                label = { Text(trip.name) }
                            )
                        }
                    }
                    if (days.isNotEmpty()) {
                        Text(stringResource(R.string.explore_picker_day_label), style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(days, key = { it.id }) { day ->
                                FilterChip(
                                    selected = day.id == selectedDayId,
                                    onClick = { selectedDayId = day.id },
                                    label = { Text(stringResource(R.string.explore_day_label, day.dayNumber)) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (trips.isNotEmpty() && selectedTripId != null && selectedDayId != null) {
                Button(onClick = { onConfirm(selectedTripId!!, selectedDayId!!) }) {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
