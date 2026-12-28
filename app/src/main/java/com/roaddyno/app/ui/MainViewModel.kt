package com.roaddyno.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.roaddyno.app.RoadDynoApp
import com.roaddyno.app.data.SpeedSampleEntity
import com.roaddyno.app.data.MeasurementRepository
import com.roaddyno.app.data.toEntity
import com.roaddyno.app.dyno.DynoEngine
import com.roaddyno.app.dyno.DynoResult
import com.roaddyno.app.dyno.RpmCalibration
import com.roaddyno.app.dyno.RunConfiguration
import com.roaddyno.app.export.CsvExporter
import com.roaddyno.app.export.DynoCsvWriter
import com.roaddyno.app.service.MeasurementService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Setup : Screen
    data object Recording : Screen
    data class Result(val sessionId: Long) : Screen
    data object History : Screen
}

data class SetupState(
    val vehicle: String = "",
    val mass: String = "",
    val gear: String = "",
    val tyre: String = "",
    val calibration: RpmCalibration? = null,
    val ambientTemperature: String = "",
    val ambientPressure: String = "",
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: MeasurementRepository =
        (application as RoadDynoApp).repository

    val sessions = repository.sessions
    val measurement = MeasurementService.state

    private val mutableScreen = MutableStateFlow<Screen>(Screen.Setup)
    val screen = mutableScreen.asStateFlow()

    private val mutableSetup = MutableStateFlow(SetupState())
    val setup = mutableSetup.asStateFlow()

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()

    private val mutableResults = MutableStateFlow<Map<Long, DynoResult>>(emptyMap())

    fun updateSetup(update: (SetupState) -> SetupState) {
        mutableSetup.value = update(mutableSetup.value)
    }

    fun setCalibration(calibration: RpmCalibration?) {
        mutableSetup.value = mutableSetup.value.copy(calibration = calibration)
    }

    fun currentConfiguration(): RunConfiguration? = try {
        val ambientTemp = mutableSetup.value.ambientTemperature.replace(',', '.').toDoubleOrNull()
        val ambientPressure = mutableSetup.value.ambientPressure.replace(',', '.').toDoubleOrNull()
        RunConfiguration(
            vehicleName = mutableSetup.value.vehicle.trim(),
            massKg = mutableSetup.value.mass.replace(',', '.').toDouble(),
            gear = mutableSetup.value.gear.toIntOrNull(),
            tyreSize = mutableSetup.value.tyre.trim(),
            calibration = mutableSetup.value.calibration,
            ambientTemperatureC = ambientTemp,
            ambientPressureMbar = ambientPressure,
        ).validate()
    } catch (e: Exception) {
        mutableMessage.value = e.message
        null
    }

    fun startMeasurement() {
        val config = currentConfiguration() ?: return
        MeasurementService.start(getApplication(), config)
        mutableScreen.value = Screen.Recording
    }

    fun stopMeasurement() {
        MeasurementService.stop(getApplication())
    }

    fun showResult(sessionId: Long) {
        mutableScreen.value = Screen.Result(sessionId)
    }

    fun openHistory() {
        mutableScreen.value = Screen.History
    }

    fun backToSetup() {
        mutableScreen.value = Screen.Setup
    }

    fun dismissMessage() {
        mutableMessage.value = null
    }

    fun resultFor(sessionId: Long, onReady: (DynoResult?) -> Unit) {
        viewModelScope.launch { onReady(computeResult(sessionId)) }
    }

    private suspend fun computeResult(sessionId: Long): DynoResult? {
        mutableResults.value[sessionId]?.let { return it }
        val session = repository.getSession(sessionId)
        val config = session?.let { repository.configurationOf(it) } ?: return null
        val samples = repository.getSamples(sessionId)
        val result = try {
            DynoEngine().analyze(samples, config)
        } catch (e: Exception) {
            null
        }
        if (result != null) mutableResults.value = mutableResults.value + (sessionId to result)
        return result
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { repository.delete(sessionId) }
    }

    /** Renders the torque/power chart bitmap for a session (off the main thread). */
    fun chartFor(sessionId: Long, onReady: (android.graphics.Bitmap?) -> Unit) {
        viewModelScope.launch {
            val result = computeResult(sessionId)
            if (result == null) {
                onReady(null)
                return@launch
            }
            val session = repository.getSession(sessionId)
            val config = session?.let { repository.configurationOf(it) }
            val bitmap = if (config != null) {
                withContext(Dispatchers.Default) {
                    com.roaddyno.app.chart.PowerTorqueChartRenderer.render(result, config)
                }
            } else null
            onReady(bitmap)
        }
    }

    /** Saves the chart as PNG into Pictures/RoadDyno. onDone(errorMessage, uri). */
    fun saveChartPng(sessionId: Long, onDone: (String?, android.net.Uri?) -> Unit) {
        viewModelScope.launch {
            val result = computeResult(sessionId)
            val session = repository.getSession(sessionId)
            val config = session?.let { repository.configurationOf(it) }
            if (result == null || config == null) {
                onDone("Brak wyniku do narysowania.", null)
                return@launch
            }
            try {
                val bitmap = withContext(Dispatchers.Default) {
                    com.roaddyno.app.chart.PowerTorqueChartRenderer.render(result, config)
                }
                val name = "dyno_${sessionId}_${System.currentTimeMillis()}.png"
                val uri = com.roaddyno.app.chart.ChartPngSaver(getApplication()).savePng(bitmap, name)
                onDone(null, uri)
            } catch (e: Exception) {
                onDone(e.message, null)
            }
        }
    }

    fun exportRawCsv(sessionId: Long, uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                val entities: List<SpeedSampleEntity> = withContext(Dispatchers.IO) {
                    repository.getSamples(sessionId).mapIndexed { index, sample ->
                        sample.toEntity(sessionId, index)
                    }
                }
                CsvExporter(getApplication()).export(uri, entities)
                onDone(null)
            } catch (e: Exception) {
                onDone(e.message)
            }
        }
    }

    fun exportDynoCsv(sessionId: Long, uri: Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                val session = repository.getSession(sessionId)
                val config = session?.let { repository.configurationOf(it) }
                if (config == null) {
                    onDone("Brak konfiguracji sesji.")
                    return@launch
                }
                val samples = repository.getSamples(sessionId)
                val result = DynoEngine().analyze(samples, config)
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "w")?.use { stream ->
                        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                            DynoCsvWriter.write(writer, result, config)
                        }
                    } ?: throw java.io.IOException("Nie można otworzyć pliku.")
                }
                onDone(null)
            } catch (e: Exception) {
                onDone(e.message)
            }
        }
    }
}
