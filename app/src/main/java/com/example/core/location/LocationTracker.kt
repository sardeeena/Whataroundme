package com.example.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.core.model.GeoPoint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

interface ForegroundLocationProvider {
    fun hasLocationPermission(): Boolean
    suspend fun getCurrentLocation(): GeoPoint?
}

class LocationTracker(private val context: Context) : ForegroundLocationProvider {

    override fun hasLocationPermission(): Boolean {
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
     * Requests a single foreground location fix without continuous background tracking.
     * Returns null gracefully when permission is declined or location services are unavailable.
     */
    @SuppressLint("MissingPermission")
    override suspend fun getCurrentLocation(): GeoPoint? {
        if (!hasLocationPermission()) return null

        val client = runCatching {
            LocationServices.getFusedLocationProviderClient(context)
        }.getOrNull() ?: return null

        return withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }

                runCatching {
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                        .addOnSuccessListener { location ->
                            if (cont.isActive) {
                                if (location != null) {
                                    cont.resume(GeoPoint(location.latitude, location.longitude))
                                } else {
                                    // Fallback to last known location
                                    client.lastLocation
                                        .addOnSuccessListener { last ->
                                            if (cont.isActive) {
                                                cont.resume(last?.let { GeoPoint(it.latitude, it.longitude) })
                                            }
                                        }
                                        .addOnFailureListener {
                                            if (cont.isActive) cont.resume(null)
                                        }
                                }
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}
