package com.roaddyno.app.ui

import android.app.Application
import android.location.LocationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.roaddyno.app.dyno.RpmCalibration
import com.roaddyno.app.dyno.RpmCalibrationPoint
import com.roaddyno.app.gnss.PhoneGnssSpeedSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Live GPS speed used by the calibration dialog: the user holds 1000, 2000 and
 * 3000 RPM and captures the speed at each point on the selected gear.
 */
class CalibrationViewModel(application: Application) : AndroidViewModel(application) {

    private val locationManager =
        application.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager

    private var source: PhoneGnssSpeedSource? = null

    private val mutableCurrentKmh = MutableStateFlow<Double?>(null)
    val currentKmh = mutableCurrentKmh.asStateFlow()

    private val mutablePoints = MutableStateFlow<List<RpmCalibrationPoint>>(emptyList())
    val points = mutablePoints.asStateFlow()

    private val mutableError = MutableStateFlow<String?>(null)
    val error = mutableError.asStateFlow()

    val calibration: RpmCalibration?
        get() = mutablePoints.value.takeIf { it.size >= 2 }?.let { RpmCalibration(it) }

    fun start() {
        if (source != null) return
        val newSource = PhoneGnssSpeedSource(getApplication(), locationManager)
        source = newSource
        viewModelScope.launch {
            try {
                newSource.start()
                newSource.samples.collect { sample ->
                    if (sample.hasSpeed && sample.speedMps.isFinite()) {
                        mutableCurrentKmh.value = sample.speedMps * 3.6
                    }
                }
            } catch (e: Exception) {
                mutableCurrentKmh.value = null
                mutableError.value = e.message ?: "Nie można odczytać GPS."
            }
        }
    }

    fun capture(rpm: Double) {
        val kmh = mutableCurrentKmh.value ?: return
        if (kmh <= 0) return
        mutablePoints.value = (mutablePoints.value.filterNot { it.rpm == rpm } + RpmCalibrationPoint(rpm, kmh))
            .sortedBy { it.rpm }
    }

    fun clear() {
        mutablePoints.value = emptyList()
    }

    fun stop() {
        viewModelScope.launch { source?.stop() }
        source = null
    }

    override fun onCleared() {
        super.onCleared()
        stop()
    }
}
