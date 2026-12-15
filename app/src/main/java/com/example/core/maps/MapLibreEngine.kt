package com.example.core.maps

import android.content.Context
import android.graphics.Color
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint
import com.example.core.model.PlaceCategory
import com.example.core.model.PlaceCategoryGroup
import com.example.core.providers.MapTileProvider
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class MapMarker(
    val id: String,
    val title: String,
    val coordinate: GeoPoint,
    val category: PlaceCategory = PlaceCategory.GENERAL,
    val badgeText: String? = null
)

class OpenFreeMapTileProvider : MapTileProvider {
    override val providerId: String = "openfreemap"
    override val displayName: String = "OpenFreeMap Vector Styles"
    override val attributionText: String = "© OpenFreeMap · © OpenMapTiles · © OpenStreetMap"

    override fun styleUrl(isDarkTheme: Boolean): String = if (isDarkTheme) {
        "https://tiles.openfreemap.org/styles/dark"
    } else {
        "https://tiles.openfreemap.org/styles/liberty"
    }
}

class MapRepository(
    val tileProvider: MapTileProvider = OpenFreeMapTileProvider()
) {
    fun getStyleUrl(isDarkTheme: Boolean): String = tileProvider.styleUrl(isDarkTheme)
    fun getAttribution(): String = tileProvider.attributionText
}

private const val TAG = "MapLibreEngine"
private const val MARKER_SOURCE_ID = "wam-markers-source"
private const val CLUSTER_CIRCLE_LAYER_ID = "wam-cluster-circles"
private const val CLUSTER_COUNT_LAYER_ID = "wam-cluster-count"
private const val UNCLUSTERED_PIN_LAYER_ID = "wam-unclustered-pins"
private const val UNCLUSTERED_LABEL_LAYER_ID = "wam-unclustered-labels"
private const val SELECTED_SOURCE_ID = "wam-selected-source"
private const val SELECTED_RING_LAYER_ID = "wam-selected-ring"
private const val ROUTE_SOURCE_ID = "wam-route-source"
private const val ROUTE_LINE_LAYER_ID = "wam-route-line"
private const val USER_LOC_SOURCE_ID = "wam-user-loc-source"
private const val USER_LOC_LAYER_ID = "wam-user-loc-layer"

@Composable
fun WhatAroundMeMapView(
    center: GeoPoint,
    zoom: Double,
    markers: List<MapMarker>,
    selectedMarkerId: String?,
    routePolyline: List<GeoPoint> = emptyList(),
    userLocation: GeoPoint? = null,
    isDarkStyle: Boolean = isSystemInDarkTheme(),
    mapRepository: MapRepository = remember { MapRepository() },
    onMarkerClick: (String) -> Unit = {},
    onBoundsChanged: (GeoBoundingBox, Double) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentMarkers by rememberUpdatedState(markers)
    val currentSelectedId by rememberUpdatedState(selectedMarkerId)
    val currentRoute by rememberUpdatedState(routePolyline)
    val currentUserLoc by rememberUpdatedState(userLocation)
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnBoundsChanged by rememberUpdatedState(onBoundsChanged)

    val nativeReady = remember(context, isPreview) {
        if (isPreview) false
        else runCatching {
            MapLibre.getInstance(context)
            true
        }.onFailure {
            Log.w(TAG, "MapLibre native unavailable in this environment; using fallback view", it)
        }.getOrDefault(false)
    }

    if (!nativeReady) {
        MapUnavailableNotice(
            attribution = mapRepository.getAttribution(),
            modifier = modifier
        )
        return
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var mapLoadError by remember { mutableStateOf<String?>(null) }
    var fallbackStyleAttempted by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        // MapView may enter composition after the Activity is already STARTED/RESUMED.
        // Lifecycle observers do not replay earlier events, so explicitly catch up once.
        var started = false
        var resumed = false
        var destroyed = false

        fun startIfNeeded() {
            if (!started && !destroyed) {
                mapView.onStart()
                started = true
            }
        }
        fun resumeIfNeeded() {
            startIfNeeded()
            if (!resumed && !destroyed) {
                mapView.onResume()
                resumed = true
            }
        }
        fun pauseIfNeeded() {
            if (resumed && !destroyed) {
                mapView.onPause()
                resumed = false
            }
        }
        fun stopIfNeeded() {
            pauseIfNeeded()
            if (started && !destroyed) {
                mapView.onStop()
                started = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startIfNeeded()
                Lifecycle.Event.ON_RESUME -> resumeIfNeeded()
                Lifecycle.Event.ON_PAUSE -> pauseIfNeeded()
                Lifecycle.Event.ON_STOP -> stopIfNeeded()
                Lifecycle.Event.ON_DESTROY -> {
                    stopIfNeeded()
                    if (!destroyed) {
                        mapView.onDestroy()
                        destroyed = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        when {
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> resumeIfNeeded()
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> startIfNeeded()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopIfNeeded()
            if (!destroyed) {
                runCatching { mapView.onDestroy() }
                destroyed = true
            }
        }
    }

    val styleUrl = remember(isDarkStyle) { mapRepository.getStyleUrl(isDarkStyle) }

    LaunchedEffect(mapLibreMap, styleUrl) {
        val map = mapLibreMap ?: return@LaunchedEffect
        styleReady = false
        mapLoadError = null
        fallbackStyleAttempted = false
        map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
            installOverlaySourcesAndLayers(style)
            styleReady = true
            mapLoadError = null
            syncOverlayData(
                style = style,
                markers = currentMarkers,
                selectedMarkerId = currentSelectedId,
                route = currentRoute,
                userLoc = currentUserLoc
            )
        }
    }

    LaunchedEffect(mapLibreMap, center, zoom) {
        val map = mapLibreMap ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(center.latitude, center.longitude), zoom),
            550
        )
    }

    LaunchedEffect(mapLibreMap, styleReady, markers, selectedMarkerId, routePolyline, userLocation) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (styleReady && style.isFullyLoaded) {
            syncOverlayData(style, markers, selectedMarkerId, routePolyline, userLocation)
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                mapView.apply {
                    addOnDidFailLoadingMapListener { errorMessage ->
                        Log.e(TAG, "MapLibre failed to load map/style: $errorMessage")
                        val liveMap = mapLibreMap
                        if (!fallbackStyleAttempted && liveMap != null) {
                            // Retry once with OpenFreeMap Bright if Liberty/Dark style fails.
                            fallbackStyleAttempted = true
                            liveMap.setStyle(
                                Style.Builder().fromUri("https://tiles.openfreemap.org/styles/bright")
                            ) { fallbackStyle ->
                                runCatching {
                                    installOverlaySourcesAndLayers(fallbackStyle)
                                    styleReady = true
                                    mapLoadError = null
                                    syncOverlayData(
                                        style = fallbackStyle,
                                        markers = currentMarkers,
                                        selectedMarkerId = currentSelectedId,
                                        route = currentRoute,
                                        userLoc = currentUserLoc
                                    )
                                }.onFailure { installError ->
                                    mapLoadError = "Fallback map style failed: ${installError.message ?: "unknown error"}"
                                }
                            }
                        } else {
                            mapLoadError = errorMessage.take(240)
                        }
                    }
                    addOnDidFinishLoadingStyleListener {
                        mapLoadError = null
                    }
                    getMapAsync { map ->
                        mapLibreMap = map
                        map.uiSettings.apply {
                            isAttributionEnabled = false // Rendered cleanly in Compose overlay
                            isLogoEnabled = false
                            isCompassEnabled = true
                            isRotateGesturesEnabled = true
                        }
                        map.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(center.latitude, center.longitude),
                                zoom
                            )
                        )
                        map.addOnCameraIdleListener {
                            val region = map.projection.visibleRegion
                            val bounds: LatLngBounds = region.latLngBounds
                            currentOnBoundsChanged(
                                GeoBoundingBox(
                                    south = bounds.latitudeSouth,
                                    west = bounds.longitudeWest,
                                    north = bounds.latitudeNorth,
                                    east = bounds.longitudeEast
                                ),
                                map.cameraPosition.zoom
                            )
                        }
                        map.addOnMapClickListener { latLng ->
                            val screenPoint = map.projection.toScreenLocation(latLng)
                            val pinFeatures = map.queryRenderedFeatures(screenPoint, UNCLUSTERED_PIN_LAYER_ID)
                            val clickedId = pinFeatures.firstOrNull()?.getStringProperty("id")
                            if (!clickedId.isNullOrBlank()) {
                                currentOnMarkerClick(clickedId)
                                return@addOnMapClickListener true
                            }
                            val clusterFeatures = map.queryRenderedFeatures(screenPoint, CLUSTER_CIRCLE_LAYER_ID)
                            if (clusterFeatures.isNotEmpty()) {
                                val nextZoom = (map.cameraPosition.zoom + 2.0).coerceAtMost(17.0)
                                map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, nextZoom), 400)
                                return@addOnMapClickListener true
                            }
                            false
                        }
                    }
                }
            }
        )

        // Required OpenStreetMap + OpenFreeMap attribution badge
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = mapRepository.getAttribution(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        mapLoadError?.let { error ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Live map failed to load",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

private fun installOverlaySourcesAndLayers(style: Style) {
    if (style.getSource(ROUTE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
        style.addLayer(
            LineLayer(ROUTE_LINE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                PropertyFactory.lineColor(Color.parseColor("#D4AF37")),
                PropertyFactory.lineWidth(4.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource(MARKER_SOURCE_ID) == null) {
        val clusterOpts = GeoJsonOptions()
            .withCluster(true)
            .withClusterMaxZoom(13)
            .withClusterRadius(46)
        style.addSource(GeoJsonSource(MARKER_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray()), clusterOpts))

        // Clustered circles
        style.addLayer(
            CircleLayer(CLUSTER_CIRCLE_LAYER_ID, MARKER_SOURCE_ID).apply {
                setFilter(Expression.has("point_count"))
                setProperties(
                    PropertyFactory.circleColor(Color.parseColor("#D4AF37")),
                    PropertyFactory.circleRadius(
                        Expression.step(
                            Expression.get("point_count"),
                            Expression.literal(17f),
                            Expression.stop(10, 21f),
                            Expression.stop(30, 25f)
                        )
                    ),
                    PropertyFactory.circleStrokeWidth(2.5f),
                    PropertyFactory.circleStrokeColor(Color.parseColor("#0E1116"))
                )
            }
        )

        // Cluster counts
        style.addLayer(
            SymbolLayer(CLUSTER_COUNT_LAYER_ID, MARKER_SOURCE_ID).apply {
                setFilter(Expression.has("point_count"))
                setProperties(
                    PropertyFactory.textField(Expression.toString(Expression.get("point_count"))),
                    PropertyFactory.textSize(12f),
                    PropertyFactory.textColor(Color.parseColor("#0E1116")),
                    PropertyFactory.textIgnorePlacement(true),
                    PropertyFactory.textAllowOverlap(true)
                )
            }
        )

        // Unclustered category pins
        style.addLayer(
            CircleLayer(UNCLUSTERED_PIN_LAYER_ID, MARKER_SOURCE_ID).apply {
                setFilter(Expression.not(Expression.has("point_count")))
                setProperties(
                    PropertyFactory.circleColor(Expression.get("color")),
                    PropertyFactory.circleRadius(8.5f),
                    PropertyFactory.circleStrokeWidth(2.2f),
                    PropertyFactory.circleStrokeColor(Color.WHITE)
                )
            }
        )

        // Labels / stop numbers
        style.addLayer(
            SymbolLayer(UNCLUSTERED_LABEL_LAYER_ID, MARKER_SOURCE_ID).apply {
                setFilter(Expression.not(Expression.has("point_count")))
                setProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textSize(10.5f),
                    PropertyFactory.textOffset(arrayOf(0f, 1.45f)),
                    PropertyFactory.textColor(Color.parseColor("#F5F2EB")),
                    PropertyFactory.textHaloColor(Color.parseColor("#0E1116")),
                    PropertyFactory.textHaloWidth(1.5f),
                    PropertyFactory.textOptional(true)
                )
            }
        )
    }

    if (style.getSource(SELECTED_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(SELECTED_SOURCE_ID))
        style.addLayer(
            CircleLayer(SELECTED_RING_LAYER_ID, SELECTED_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(Color.parseColor("#F3D98B")),
                PropertyFactory.circleRadius(13f),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(Color.parseColor("#0E1116"))
            )
        )
    }

    if (style.getSource(USER_LOC_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(USER_LOC_SOURCE_ID))
        style.addLayer(
            CircleLayer(USER_LOC_LAYER_ID, USER_LOC_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(Color.parseColor("#3B82F6")),
                PropertyFactory.circleRadius(7.5f),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(Color.WHITE)
            )
        )
    }
}

private fun syncOverlayData(
    style: Style,
    markers: List<MapMarker>,
    selectedMarkerId: String?,
    route: List<GeoPoint>,
    userLoc: GeoPoint?
) {
    val markerSource = style.getSourceAs<GeoJsonSource>(MARKER_SOURCE_ID)
    if (markerSource != null) {
        val features = markers.map { m ->
            val f = Feature.fromGeometry(Point.fromLngLat(m.coordinate.longitude, m.coordinate.latitude))
            f.addStringProperty("id", m.id)
            f.addStringProperty("label", m.badgeText ?: m.title.take(18))
            f.addStringProperty("color", categoryHexColor(m.category))
            f
        }
        markerSource.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    val selectedSource = style.getSourceAs<GeoJsonSource>(SELECTED_SOURCE_ID)
    if (selectedSource != null) {
        val selected = markers.firstOrNull { it.id == selectedMarkerId }
        if (selected != null) {
            selectedSource.setGeoJson(
                Feature.fromGeometry(
                    Point.fromLngLat(selected.coordinate.longitude, selected.coordinate.latitude)
                )
            )
        } else {
            selectedSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    val routeSource = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
    if (routeSource != null) {
        if (route.size >= 2) {
            val pts = route.map { Point.fromLngLat(it.longitude, it.latitude) }
            routeSource.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(pts)))
        } else {
            routeSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    val userSource = style.getSourceAs<GeoJsonSource>(USER_LOC_SOURCE_ID)
    if (userSource != null) {
        if (userLoc != null) {
            userSource.setGeoJson(Feature.fromGeometry(Point.fromLngLat(userLoc.longitude, userLoc.latitude)))
        } else {
            userSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }
}

private fun categoryHexColor(category: PlaceCategory): String = when (category.group) {
    PlaceCategoryGroup.FOOD_AND_DRINK -> "#E07A5F"
    PlaceCategoryGroup.SHOPPING -> "#2A9D8F"
    PlaceCategoryGroup.ATTRACTIONS -> "#D4AF37"
    PlaceCategoryGroup.SERVICES -> "#5B8DEF"
    PlaceCategoryGroup.ACCOMMODATION -> "#9B6BFF"
    PlaceCategoryGroup.EXPERIENCES -> "#F4A261"
    PlaceCategoryGroup.OTHER -> "#D4AF37"
}

@Composable
private fun MapUnavailableNotice(
    attribution: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Live map unavailable",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "The MapLibre map engine could not initialize. No simulated map or sample locations are shown.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = attribution,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}
