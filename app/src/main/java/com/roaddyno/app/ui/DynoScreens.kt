package com.roaddyno.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import com.roaddyno.app.dyno.DynoResult
import com.roaddyno.app.dyno.RpmCalibration
import com.roaddyno.app.service.MeasurementState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DynoApp(
    viewModel: MainViewModel,
    onOpenCalibration: () -> Unit,
    onExportRaw: (Long) -> Unit,
    onExportDyno: (Long) -> Unit,
) {
    val screen by viewModel.screen.collectAsState()
    val message by viewModel.message.collectAsState()
    val measurement by viewModel.measurement.collectAsState()
    LaunchedEffect(measurement) {
        val s = measurement
        if (s is MeasurementState.Completed) viewModel.showResult(s.sessionId)
    }
    when (val s = screen) {
        Screen.Setup -> SetupScreen(viewModel, onOpenCalibration)
        Screen.Recording -> RecordingScreen(viewModel)
        is Screen.Result -> ResultScreen(viewModel, s.sessionId)
        Screen.History -> HistoryScreen(viewModel, onExportRaw, onExportDyno)
    }
    if (message != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissMessage() },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissMessage() }) { Text("OK") }
            },
            text = { Text(message ?: "") },
        )
    }
}

@Composable
fun SetupScreen(viewModel: MainViewModel, onOpenCalibration: () -> Unit) {
    val setup by viewModel.setup.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Android Portable Dyno", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = setup.vehicle, onValueChange = { viewModel.updateSetup { s -> s.copy(vehicle = it) } },
            label = { Text("Pojazd") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = setup.mass,
            onValueChange = { viewModel.updateSetup { s -> s.copy(mass = it) } },
            label = { Text("Masa pojazdu z kierowcą i ładunkiem [kg]") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = setup.gear,
            onValueChange = { viewModel.updateSetup { s -> s.copy(gear = it) } },
            label = { Text("Bieg pomiarowy") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = setup.tyre,
            onValueChange = { viewModel.updateSetup { s -> s.copy(tyre = it) } },
            label = { Text("Rozmiar opony, np. 225/45 R17") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = setup.ambientTemperature,
            onValueChange = { viewModel.updateSetup { s -> s.copy(ambientTemperature = it) } },
            label = { Text("Temperatura otoczenia [°C] (DIN 70020)") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = setup.ambientPressure,
            onValueChange = { viewModel.updateSetup { s -> s.copy(ambientPressure = it) } },
            label = { Text("Ciśnienie otoczenia [mbar] (DIN 70020)") },
            modifier = Modifier.fillMaxWidth(),
        )
        val calibration = setup.calibration
        Text(
            if (calibration != null) {
                "Kalibracja: ${"%.2f".format(calibration.rpmPerKmh)} RPM przy 100 km/h " +
                    "(rozrzut ${"%.1f".format(calibration.maxDeviationPercent)}%)"
            } else "Brak kalibracji przełożenia",
        )
        Button(onClick = onOpenCalibration, modifier = Modifier.fillMaxWidth()) {
            Text("Kalibracja przełożenia (1000/2000/3000 RPM)")
        }
        Button(onClick = { viewModel.startMeasurement() }, modifier = Modifier.fillMaxWidth()) {
            Text("START pomiaru")
        }
        OutlinedButton(onClick = { viewModel.openHistory() }, modifier = Modifier.fillMaxWidth()) {
            Text("Historia pomiarów")
        }
    }
}

@Composable
fun CalibrationDialog(viewModel: CalibrationViewModel, onDismiss: (RpmCalibration?) -> Unit) {
    val currentKmh by viewModel.currentKmh.collectAsState()
    val points by viewModel.points.collectAsState()
    val error by viewModel.error.collectAsState()
    LaunchedEffect(Unit) { viewModel.start() }
    AlertDialog(
        onDismissRequest = { onDismiss(null) },
        title = { Text("Kalibracja przełożenia") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (error != null) Text("Błąd: $error", color = MaterialTheme.colorScheme.error)
                Text("Aktualna prędkość GPS: ${currentKmh?.let { "%.1f km/h".format(it) } ?: "—"}")
                Text("Utrzymaj wskazane obroty na wybranym biegu i zapisz punkt:")
                RpmCalibration.DEFAULT_RPM_POINTS.forEach { rpm ->
                    val captured = points.firstOrNull { it.rpm == rpm }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("${rpm.toInt()} RPM")
                        if (captured != null) {
                            Text("${"%.1f km/h".format(captured.speedKmh)}")
                        } else {
                            TextButton(onClick = { viewModel.capture(rpm) }) { Text("Zapisz") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(viewModel.calibration) }) { Text("Zatwierdź") }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss(null) }) { Text("Anuluj") }
        },
    )
}

@Composable
fun RecordingScreen(viewModel: MainViewModel) {
    val state by viewModel.measurement.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Nagrywanie przejazdu", style = MaterialTheme.typography.headlineSmall)
        when (val s = state) {
            is MeasurementState.Recording -> {
                val kmh = s.lastSample?.let { it.speedMps * 3.6 }
                Text("Prędkość: ${kmh?.let { "%.1f km/h".format(it) } ?: "—"}")
                Text("Częstotliwość próbkowania: ${s.statistics.currentRateHz?.let { "%.1f Hz".format(it) } ?: "—"}")
                Text("Próbki: ${s.statistics.sampleCount}, przerwy: ${s.statistics.gapCount}")
                Text("Satelity: ${s.gnss.usedInFix ?: "?"} używane / ${s.gnss.visibleSatellites ?: "?"} widoczne")
                Text("Rozpędź do maksymalnych obrotów, wciśnij sprzęgło i pozwól samochodowi się toczyć, potem STOP.")
            }
            is MeasurementState.Completed -> Text("Zapis zakończony.")
            is MeasurementState.Error -> Text("Błąd: ${s.message}")
            MeasurementState.Idle -> Text("Oczekiwanie…")
        }
        Button(onClick = { viewModel.stopMeasurement() }, modifier = Modifier.fillMaxWidth()) {
            Text("STOP (zakończ wybieg)")
        }
        OutlinedButton(onClick = { viewModel.backToSetup() }, modifier = Modifier.fillMaxWidth()) {
            Text("Wróć")
        }
    }
}

@Composable
fun ResultScreen(viewModel: MainViewModel, sessionId: Long) {
    var result by remember(sessionId) { mutableStateOf<DynoResult?>(null) }
    var error by remember(sessionId) { mutableStateOf<String?>(null) }
    var chart by remember(sessionId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var saveMessage by remember(sessionId) { mutableStateOf<String?>(null) }
    LaunchedEffect(sessionId) {
        viewModel.resultFor(sessionId) { r ->
            result = r
            if (r == null) error = "Nie udało się obliczyć krzywej (za mało danych lub kilka rozpędzeń)."
        }
        viewModel.chartFor(sessionId) { chart = it }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Wynik pomiaru", style = MaterialTheme.typography.headlineSmall)
        if (error != null) Text(error!!)
        result?.let { r ->
            Text("Maksymalny moment na kołach: ${"%.1f Nm".format(r.peakWheelTorqueNm)}")
            r.peakCorrectedTorqueNm?.let {
                Text("Maksymalny moment skorygowany (silnik): ${"%.1f Nm".format(it)}")
            }
            Text("Maksymalna moc na kołach: ${"%.1f kW".format(r.peakWheelPowerKw)}")
            r.peakCorrectedPowerKw?.let {
                Text("Maksymalna moc skorygowana (silnik): ${"%.1f kW".format(it)}")
            }
            if (r.din70020Factor != null) {
                Text("Współczynnik DIN 70020: ${"%.4f".format(r.din70020Factor)} (1013 mbar, 20 °C)")
                r.peakCorrectedTorqueNmDin?.let {
                    Text("Moment wg DIN 70020: ${"%.1f Nm".format(it)}")
                }
                r.peakCorrectedPowerKwDin?.let {
                    Text("Moc wg DIN 70020: ${"%.1f kW".format(it)}")
                }
            }
        }
        chart?.let { bitmap ->
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Wykres mocy i momentu obrotowego",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (saveMessage != null) Text(saveMessage!!)
        Button(
            onClick = {
                viewModel.saveChartPng(sessionId) { err, uri ->
                    saveMessage = if (err == null) {
                        "Zapisano PNG: Pictures/RoadDyno/"
                    } else "Błąd zapisu: $err"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = chart != null,
        ) {
            Text("Zapisz wykres PNG")
        }
        Button(onClick = { viewModel.backToSetup() }, modifier = Modifier.fillMaxWidth()) {
            Text("OK")
        }
    }
}

@Composable
fun HistoryScreen(
    viewModel: MainViewModel,
    onExportRaw: (Long) -> Unit,
    onExportDyno: (Long) -> Unit,
) {
    val sessions by viewModel.sessions.collectAsState(initial = emptyList())
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text("Historia pomiarów", style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = { viewModel.backToSetup() }) { Text("Wróć") }
        }
        items(sessions, key = { it.id }) { session ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${session.vehicleName.ifBlank { "Pojazd" }} — ${dateFormat.format(Date(session.createdAtMillis))}")
                    Text("Status: ${session.status}, próbki: ${session.sampleCount}, masa: ${session.massKg ?: "?"} kg")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { viewModel.showResult(session.id) }) { Text("Wynik") }
                        TextButton(onClick = { onExportRaw(session.id) }) { Text("CSV raw") }
                        TextButton(onClick = { onExportDyno(session.id) }) { Text("CSV dyno") }
                        TextButton(onClick = { viewModel.deleteSession(session.id) }) { Text("Usuń") }
                    }
                }
            }
        }
    }
}
