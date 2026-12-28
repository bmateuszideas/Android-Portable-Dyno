package com.roaddyno.app.gnss

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import androidx.core.content.ContextCompat
import com.roaddyno.app.domain.model.SpeedSample
import com.roaddyno.app.domain.source.SpeedSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Speed source backed by the phone GNSS: GPS_PROVIDER fixes at the fastest
 * platform cadence, forwarded unmodified as [SpeedSample]s.
 */
class PhoneGnssSpeedSource(
    private val context: Context,
    private val locationManager: LocationManager,
) : SpeedSource {

    private val channel = Channel<SpeedSample>(Channel.UNLIMITED)
    private var executor: ExecutorService? = null
    private var listener: LocationListener? = null
    private var stopped = false

    override val samples: Flow<SpeedSample> = channel.receiveAsFlow()

    override suspend fun start() {
        check(!stopped) { "Source already stopped." }
        if (listener != null) return
        check(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        ) { "Wymagane uprawnienie do dokładnej lokalizacji." }
        check(locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            "GPS jest wyłączony. Włącz lokalizację przed startem."
        }

        val request = LocationRequest.Builder(0L)
            .setMinUpdateIntervalMillis(0L)
            .setMinUpdateDistanceMeters(0f)
            .setMaxUpdateDelayMillis(0L)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .build()

        val newListener = LocationListener { location -> channel.trySend(location.toSpeedSample()) }
        val newExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "roaddyno-gnss") }
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, request, newExecutor, newListener)
        } catch (e: Exception) {
            newExecutor.shutdownNow()
            throw e
        }
        listener = newListener
        executor = newExecutor
    }

    override suspend fun stop() {
        if (stopped) return
        stopped = true
        listener?.let { locationManager.removeUpdates(it) }
        listener = null
        val exec = executor
        executor = null
        exec?.shutdown()
        exec?.awaitTermination(2, TimeUnit.SECONDS)
        exec?.shutdownNow()
        channel.close()
    }
}
