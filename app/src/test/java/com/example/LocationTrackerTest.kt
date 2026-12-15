package com.example

import android.location.Location
import com.example.core.location.isUsableForegroundFix
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocationTrackerTest {

    @Test
    fun `accepts a recent accurate foreground fix`() {
        val now = 10_000_000_000L
        val location = Location("test").apply {
            latitude = 30.0444
            longitude = 31.2357
            accuracy = 25f
            setElapsedRealtimeNanos(now - 5_000_000_000L)
        }

        assertTrue(isUsableForegroundFix(location, now))
    }

    @Test
    fun `rejects a stale last known fix`() {
        val now = 10_000_000_000L
        val location = Location("test").apply {
            latitude = 30.0444
            longitude = 31.2357
            accuracy = 25f
            setElapsedRealtimeNanos(now - 10L * 60L * 1_000_000_000L)
        }

        assertFalse(isUsableForegroundFix(location, now))
    }

    @Test
    fun `rejects coordinates outside valid latitude and longitude ranges`() {
        val now = 10_000_000_000L
        val location = Location("test").apply {
            latitude = 120.0
            longitude = 31.2357
            accuracy = 25f
            setElapsedRealtimeNanos(now - 1_000_000_000L)
        }

        assertFalse(isUsableForegroundFix(location, now))
    }

    @Test
    fun `rejects a low accuracy fix for nearby discovery`() {
        val now = 10_000_000_000L
        val location = Location("test").apply {
            latitude = 30.0444
            longitude = 31.2357
            accuracy = 15_000f
            setElapsedRealtimeNanos(now - 1_000_000_000L)
        }

        assertFalse(isUsableForegroundFix(location, now))
    }
}
