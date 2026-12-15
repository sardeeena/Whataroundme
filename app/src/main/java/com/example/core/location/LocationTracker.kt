package com.example.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.core.model.GeoPoint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * A location is suitable for nearby discovery only when it is recent and reasonably precise.
 * In particular, never turn an old last-known fix into a "nearby" search center.
 */
internal fun isUsableForegroundFix(
    location: Location,
    nowElapsedRealtimeNanos: Long = SystemClock.elapsedRealtimeNanos()
): Boolean {
    val ageNanos = nowElapsedRealtimeNanos - location.elapsedRealtimeNanos
    val maxAgeNanos = 2L * 60L * 1_000_000_000L
    if (ageNanos < 0L || ageNanos > maxAgeNanos) return false
    if (location.hasAccuracy() && location.accuracy > 10_000f) return false
    return location.latitude.isFinite() &&
        location.longitude.isFinite() &&
        location.latitude in -90.0..90.0 &&
        location.longitude in -180.0..180.0
}

class LocationTracker(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    /**
     * Requests a single foreground location fix. A stale or very inaccurate last-known
     * location is rejected instead of silently searching thousands of kilometres away.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): GeoPoint? {
        if (!hasLocationPermission()) return null

        val client = runCatching {
            LocationServices.getFusedLocationProviderClient(context)
        }.getOrNull() ?: return null

        return withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }

                fun resumeIfUsable(location: Location?) {
                    if (!cont.isActive) return
                    cont.resume(
                        location
                            ?.takeIf { isUsableForegroundFix(it) }
                            ?.let { GeoPoint(it.latitude, it.longitude) }
                    )
                }

                runCatching {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { location ->
                            if (location != null && isUsableForegroundFix(location)) {
                                resumeIfUsable(location)
                            } else {
                                // Last-known is only a fallback when it is still fresh.
                                client.lastLocation
                                    .addOnSuccessListener(::resumeIfUsable)
                                    .addOnFailureListener {
                                        if (cont.isActive) cont.resume(null)
                                    }
                            }
                        }
                        .addOnFailureListener {
                            client.lastLocation
                                .addOnSuccessListener(::resumeIfUsable)
                                .addOnFailureListener {
                                    if (cont.isActive) cont.resume(null)
                                }
                        }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}
