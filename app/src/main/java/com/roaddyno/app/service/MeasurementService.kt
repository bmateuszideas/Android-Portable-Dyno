package com.roaddyno.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.roaddyno.app.MainActivity
import com.roaddyno.app.RoadDynoApp
import com.roaddyno.app.data.MeasurementRepository
import com.roaddyno.app.domain.model.SpeedSample
import com.roaddyno.app.dyno.DynoEngine
import com.roaddyno.app.dyno.DynoResult
import com.roaddyno.app.dyno.RpmCalibration
import com.roaddyno.app.dyno.RpmCalibrationPoint
import com.roaddyno.app.dyno.RunConfiguration
import com.roaddyno.app.gnss.GnssStatusInfo
import com.roaddyno.app.gnss.GnssStatusMonitor
import com.roaddyno.app.gnss.PhoneGnssSpeedSource
import com.roaddyno.app.measurement.SamplingStatistics
import com.roaddyno.app.measurement.SamplingStatisticsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface MeasurementState {
    data object Idle : MeasurementState
    data class Recording(
        val sessionId: Long,
        val lastSample: SpeedSample? = null,
        val statistics: SamplingStatistics = SamplingStatistics(),
        val gnss: GnssStatusInfo = GnssStatusInfo(),
    ) : MeasurementState
    data class Completed(val sessionId: Long, val result: DynoResult? = null) : MeasurementState
    data class Error(val message: String) : MeasurementState
}

class MeasurementService : Service() {

    companion object {
        private const val CHANNEL_ID = "measurement"
        private const val NOTIFICATION_ID = 1
        const val ACTION_START = "com.roaddyno.app.action.START"
        const val ACTION_STOP = "com.roaddyno.app.action.STOP"

        private val mutableState = MutableStateFlow<MeasurementState>(MeasurementState.Idle)
        val state = mutableState.asStateFlow()

        fun start(context: Context, config: RunConfiguration) {
            config.validate()
            val intent = Intent(context, MeasurementService::class.java).setAction(ACTION_START).apply {
                putExtra("vehicle", config.vehicleName)
                putExtra("mass", config.massKg)
                putExtra("gear", config.gear ?: 0)
                putExtra("tyre", config.tyreSize)
                config.calibration?.points?.forEach { point ->
                    putExtra("speedAt${point.rpm.toInt()}", point.speedKmh)
                }
                config.ambientTemperatureC?.let { putExtra("ambientTemp", it) }
                config.ambientPressureMbar?.let { putExtra("ambientPressure", it) }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, MeasurementService::class.java).setAction(ACTION_STOP))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recordingJob: Job? = null
    private var activeSource: PhoneGnssSpeedSource? = null
    private var stopRequested = false

    private val repository: MeasurementRepository
        get() = (application as RoadDynoApp).repository

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(intent)
            ACTION_STOP -> requestStop()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(intent: Intent) {
        if (recordingJob != null) return
        stopRequested = false
        val gearExtra = intent.getIntExtra("gear", 0)
        val points = RpmCalibration.DEFAULT_RPM_POINTS.mapNotNull { rpm ->
            val speed = intent.getDoubleExtra("speedAt${rpm.toInt()}", Double.NaN)
            if (speed.isFinite() && speed > 0) RpmCalibrationPoint(rpm, speed) else null
        }
        val config = RunConfiguration(
            vehicleName = intent.getStringExtra("vehicle") ?: "",
            massKg = intent.getDoubleExtra("mass", 0.0),
            gear = gearExtra.takeIf { it > 0 },
            tyreSize = intent.getStringExtra("tyre"),
            calibration = points.takeIf { it.size >= 2 }?.let { RpmCalibration(it) },
            ambientTemperatureC = intent.getDoubleExtra("ambientTemp", Double.NaN).takeIf { it.isFinite() },
            ambientPressureMbar = intent.getDoubleExtra("ambientPressure", Double.NaN).takeIf { it.isFinite() },
        ).validate()

        startForegroundWithNotification()

        recordingJob = scope.launch {
            val sessionId = repository.createSession(config)
            mutableState.value = MeasurementState.Recording(sessionId)
            val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
            val gnssMonitor = GnssStatusMonitor(this@MeasurementService, locationManager)
            val source = PhoneGnssSpeedSource(this@MeasurementService, locationManager)
            activeSource = source
            gnssMonitor.start()
            launch {
                gnssMonitor.status.collect { gnss ->
                    mutableState.update {
                        if (it is MeasurementState.Recording) it.copy(gnss = gnss) else it
                    }
                }
            }

            val statistics = SamplingStatisticsCalculator()
            val buffer = mutableListOf<SpeedSample>()
            try {
                // STOP may have arrived before the source was started: skip straight to finalize.
                if (!stopRequested) {
                    source.start()
                    source.samples.collect { sample ->
                        buffer += sample
                        val stats = statistics.accept(sample)
                        mutableState.update {
                            if (it is MeasurementState.Recording) {
                                it.copy(lastSample = sample, statistics = stats)
                            } else it
                        }
                        if (buffer.size >= 100) {
                            repository.append(sessionId, buffer.toList())
                            buffer.clear()
                        }
                    }
                }
            } catch (e: Exception) {
                mutableState.value = MeasurementState.Error(e.message ?: "Błąd nagrywania.")
                repository.finish(sessionId, "INTERRUPTED")
                gnssMonitor.stop()
                activeSource = null
                recordingJob = null
                stopSelf()
                return@launch
            }

            // The sample flow ended because STOP was requested: persist, analyze, report.
            repository.append(sessionId, buffer.toList())
            repository.finish(sessionId, "COMPLETED")
            val samples = repository.getSamples(sessionId)
            val result = try {
                DynoEngine().analyze(samples, config)
            } catch (e: Exception) {
                null
            }
            gnssMonitor.stop()
            activeSource = null
            recordingJob = null
            mutableState.value = MeasurementState.Completed(sessionId, result)
            stopSelf()
        }
    }

    private fun requestStop() {
        stopRequested = true
        scope.launch { activeSource?.stop() }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Nagrywanie pomiaru", NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification() {
        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Android Portable Dyno")
            .setContentText("Nagrywanie przejazdu…")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            @Suppress("DEPRECATION")
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
