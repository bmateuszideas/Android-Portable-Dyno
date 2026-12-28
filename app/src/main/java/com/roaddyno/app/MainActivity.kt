package com.roaddyno.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.roaddyno.app.ui.CalibrationDialog
import com.roaddyno.app.ui.CalibrationViewModel
import com.roaddyno.app.ui.DynoApp
import com.roaddyno.app.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private var pendingExport by mutableStateOf<Pair<Long, Boolean>?>(null) // sessionId, isDynoCsv

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        val pending = pendingExport
        pendingExport = null
        val vm: MainViewModel = mainViewModel ?: return@registerForActivityResult
        if (uri != null && pending != null) {
            val (sessionId, isDyno) = pending
            if (isDyno) vm.exportDynoCsv(sessionId, uri) { } else vm.exportRawCsv(sessionId, uri) { }
        }
    }

    private var mainViewModel: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: MainViewModel = viewModel()
            val calibrationViewModel: CalibrationViewModel = viewModel()
            mainViewModel = viewModel
            PermissionGate {
                DynoAppHost(viewModel, calibrationViewModel)
            }
        }
    }

    @Composable
    private fun PermissionGate(content: @Composable () -> Unit) {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        var granted by remember {
            mutableStateOf(
                permissions.all {
                    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
                }
            )
        }
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result -> granted = result.values.all { it } }
        if (granted) {
            content()
        } else {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                androidx.compose.material3.Button(onClick = { launcher.launch(permissions.toTypedArray()) }) {
                    androidx.compose.material3.Text("Przyznaj uprawnienia do lokalizacji")
                }
            }
        }
    }

    @Composable
    private fun DynoAppHost(viewModel: MainViewModel, calibrationViewModel: CalibrationViewModel) {
        var showCalibration by remember { mutableStateOf(false) }
        Surface(modifier = Modifier.fillMaxSize()) {
            DynoApp(
                viewModel = viewModel,
                onOpenCalibration = { showCalibration = true },
                onExportRaw = { sessionId ->
                    pendingExport = sessionId to false
                    exportLauncher.launch("raw_${sessionId}.csv")
                },
                onExportDyno = { sessionId ->
                    pendingExport = sessionId to true
                    exportLauncher.launch("dyno_${sessionId}.csv")
                },
            )
        }
        if (showCalibration) {
            CalibrationDialog(
                viewModel = calibrationViewModel,
                onDismiss = { calibration ->
                    showCalibration = false
                    if (calibration != null) viewModel.setCalibration(calibration)
                },
            )
        }
    }
}
