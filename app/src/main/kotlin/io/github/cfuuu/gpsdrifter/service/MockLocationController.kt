package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.LocationServices
import io.github.cfuuu.gpsdrifter.simulation.LocationSample

/**
 * Registers mock ("test") location providers and pushes locations to them.
 *
 * Covers the framework `gps` and `network` providers plus Google Play services' fused provider,
 * because most apps (e.g. Google Maps) read location through the fused provider.
 *
 * The fused mock calls need a location permission. That is guaranteed by the caller: the location-type
 * foreground service cannot start without it, and any failure is reported through the task listeners.
 */
@SuppressLint("MissingPermission")
class MockLocationController(context: Context) {
    private val locationManager = context.getSystemService(LocationManager::class.java)
    private val fused = LocationServices.getFusedLocationProviderClient(context)
    private var started = false

    /**
     * @throws SecurityException if this app is not the selected mock location app.
     */
    fun start() {
        try {
            for (name in FRAMEWORK_PROVIDERS) {
                // Clean up a leftover from a crashed run; harmless if it does not exist.
                ignoringErrors { locationManager.removeTestProvider(name) }
                addTestProvider(name)
                locationManager.setTestProviderEnabled(name, true)
            }
        } catch (e: Exception) {
            stop()
            throw e
        }
        started = true
        runCatching {
            fused.setMockMode(true).addOnFailureListener { Log.w(TAG, "fused setMockMode(true) failed", it) }
        }.onFailure { Log.w(TAG, "fused unavailable", it) }
    }

    /** @throws SecurityException if the mock location app selection was revoked while running. */
    @SuppressLint("InlinedApi") // "fused" is a compile-time String constant, valid on every API level.
    fun push(sample: LocationSample) {
        check(started) { "push() before start()" }
        for (name in FRAMEWORK_PROVIDERS) {
            locationManager.setTestProviderLocation(name, buildLocation(name, sample))
        }
        ignoringErrors {
            fused.setMockLocation(buildLocation(LocationManager.FUSED_PROVIDER, sample))
                .addOnFailureListener { Log.w(TAG, "fused setMockLocation failed", it) }
        }
    }

    fun stop() {
        started = false
        ignoringErrors { fused.setMockMode(false) }
        for (name in FRAMEWORK_PROVIDERS) {
            ignoringErrors { locationManager.setTestProviderEnabled(name, false) }
            ignoringErrors { locationManager.removeTestProvider(name) }
        }
    }

    // ProviderProperties constants are compile-time ints, so they are safe to reference below API 31.
    @SuppressLint("InlinedApi")
    private fun addTestProvider(name: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val properties = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            locationManager.addTestProvider(name, properties)
        } else {
            @Suppress("DEPRECATION")
            locationManager.addTestProvider(
                name,
                false, false, false, false,
                true, true, true,
                ProviderProperties.POWER_USAGE_LOW,
                ProviderProperties.ACCURACY_FINE,
            )
        }
    }

    private fun buildLocation(provider: String, sample: LocationSample) = Location(provider).apply {
        latitude = sample.point.latitude
        longitude = sample.point.longitude
        accuracy = sample.accuracyMeters.toFloat()
        bearing = sample.bearingDegrees.toFloat()
        speed = sample.speedMetersPerSecond.toFloat()
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

    /** Best-effort call: cleanup must keep going even if one step throws (e.g. provider already gone). */
    private inline fun ignoringErrors(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            // intentionally ignored
        }
    }

    private companion object {
        const val TAG = "MockLocationController"

        val FRAMEWORK_PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }
}
