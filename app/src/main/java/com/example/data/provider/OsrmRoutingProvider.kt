package com.example.data.provider

import com.example.core.common.GeoUtils
import com.example.core.model.GeoPoint
import com.example.core.model.RouteSummary
import com.example.core.network.NetworkClients
import com.example.core.providers.RoutingProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Computes driving/road routes via OSRM public API when online,
 * with honest Haversine straight-line fallback when offline or rate-limited.
 */
class OsrmRoutingProvider(
    private val client: OkHttpClient = NetworkClients.okHttpClient
) : RoutingProvider {

    override val providerId: String = "osrm_public"
    override val displayName: String = "OSRM OpenStreetMap Routing"

    override suspend fun calculateRoute(waypoints: List<GeoPoint>): Result<RouteSummary> =
        withContext(Dispatchers.IO) {
            if (waypoints.size < 2) {
                return@withContext Result.failure(IllegalArgumentException("At least 2 waypoints are required"))
            }
            try {
                val coordParam = waypoints.joinToString(";") { "${it.longitude},${it.latitude}" }
                val url = "https://router.project-osrm.org/route/v1/driving/$coordParam?overview=full&geometries=geojson"
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.success(buildEstimatedFallback(waypoints))
                    }
                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val routes = json.optJSONArray("routes")
                    if (routes == null || routes.length() == 0) {
                        return@withContext Result.success(buildEstimatedFallback(waypoints))
                    }
                    val route = routes.optJSONObject(0)
                        ?: return@withContext Result.success(buildEstimatedFallback(waypoints))
                    val distance = route.optDouble("distance", Double.NaN)
                    val duration = route.optDouble("duration", Double.NaN)
                    if (distance.isNaN() || distance <= 0.0 || duration.isNaN() || duration < 0.0) {
                        return@withContext Result.success(buildEstimatedFallback(waypoints))
                    }
                    val geometry = route.optJSONObject("geometry")
                    val coords = geometry?.optJSONArray("coordinates")
                    val points = buildList {
                        if (coords != null) {
                            for (i in 0 until coords.length()) {
                                val pair = coords.optJSONArray(i) ?: continue
                                if (pair.length() >= 2) {
                                    val lon = pair.optDouble(0, Double.NaN)
                                    val lat = pair.optDouble(1, Double.NaN)
                                    if (!lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                                        add(GeoPoint(lat, lon))
                                    }
                                }
                            }
                        }
                    }.ifEmpty { waypoints }

                    Result.success(
                        RouteSummary(
                            totalDistanceMeters = distance,
                            totalDurationSeconds = duration,
                            polylinePoints = points,
                            providerName = displayName,
                            isEstimatedFallback = false
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Result.success(buildEstimatedFallback(waypoints))
            }
        }

    internal fun buildEstimatedFallback(waypoints: List<GeoPoint>): RouteSummary {
        var totalMeters = 0.0
        for (i in 0 until waypoints.lastIndex) {
            totalMeters += GeoUtils.distanceMeters(waypoints[i], waypoints[i + 1])
        }
        // Conservative ~35 km/h urban/tourist average for straight-line estimate
        val estimatedSeconds = (totalMeters / 9.7).coerceAtLeast(60.0)
        return RouteSummary(
            totalDistanceMeters = totalMeters,
            totalDurationSeconds = estimatedSeconds,
            polylinePoints = waypoints,
            providerName = "Straight-line Haversine Estimate (Offline/Fallback)",
            isEstimatedFallback = true
        )
    }
}
