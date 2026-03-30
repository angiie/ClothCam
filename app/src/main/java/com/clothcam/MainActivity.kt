package com.clothcam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.clothcam.feature.camera.CameraFacadeImpl
import com.clothcam.feature.display.ExternalDisplayController
import com.clothcam.feature.remote.RemoteServer

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: MainViewModel
    private lateinit var displayController: ExternalDisplayController
    private lateinit var networkMonitor: NetworkStateMonitor
    private lateinit var thermalMonitor: ThermalStateMonitor
    private var hasCameraPermission = false
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            viewModel.setPermissionDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cameraFacade = CameraFacadeImpl(this)
        displayController = ExternalDisplayController(this)
        val remoteServer = RemoteServer(
            cameraFacade = cameraFacade,
            cameraStatusProvider = { cameraFacade.getCurrentState() }
        )
        viewModel = MainViewModel(cameraFacade, remoteServer)
        networkMonitor = NetworkStateMonitor(this) { connected ->
            viewModel.updateNetworkState(connected)
        }
        thermalMonitor = ThermalStateMonitor(this) { level ->
            viewModel.updateThermalLevel(level)
        }
        hasCameraPermission = checkCameraPermission()
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        setContent {
            MaterialTheme {
                val state by viewModel.state.collectAsState()
                LaunchedEffect(state.torchOn, state.zoomRatio, state.lensMode, state.lastError) {
                    val status = "Torch:${state.torchOn} Zoom:${"%.1f".format(state.zoomRatio)} Lens:${state.lensMode}"
                    displayController.updateStatus(status)
                }
                MainScreen(
                    state = state,
                    onCapture = viewModel::capture,
                    onTorch = viewModel::setTorch,
                    onZoom = viewModel::setZoom,
                    onLens = viewModel::setLens,
                    onBindPreview = { previewView ->
                        if (hasCameraPermission) {
                            viewModel.bindPreview(this, previewView)
                        } else {
                            viewModel.setPermissionDenied()
                        }
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        networkMonitor.start()
        thermalMonitor.start()
        viewModel.onAppForeground()
        displayController.start()
    }

    override fun onStop() {
        viewModel.onAppBackground()
        thermalMonitor.stop()
        networkMonitor.stop()
        displayController.stop()
        super.onStop()
    }

    private fun checkCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
}

@Composable
private fun MainScreen(
    state: com.clothcam.feature.camera.CameraState,
    onCapture: () -> Unit,
    onTorch: (Boolean) -> Unit,
    onZoom: (Float) -> Unit,
    onLens: (String) -> Unit,
    onBindPreview: (PreviewView) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "ClothCam", style = MaterialTheme.typography.headlineMedium)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { context ->
                    PreviewView(context).also { onBindPreview(it) }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (state.isShooting) {
                Text("Capturing...")
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Torch")
            Switch(checked = state.torchOn, onCheckedChange = onTorch)
        }
        Text(text = "Zoom ${"%.1f".format(state.zoomRatio)}x")
        Slider(
            value = state.zoomRatio,
            onValueChange = onZoom,
            valueRange = state.zoomRange
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onLens("wide") }) {
                Text("Wide")
            }
            Button(onClick = { onLens("tele") }) {
                Text("Tele")
            }
            Button(onClick = onCapture) {
                Text("Capture")
            }
        }
        Text(text = "Lens: ${state.lensMode}")
        Text(text = "Remote: ${if (state.remoteRunning) "Running" else "Stopped"}")
        Text(text = "Network: ${if (state.networkConnected) "Connected" else "Disconnected"}")
        Text(text = "Thermal: ${state.thermalLevel}")
        Text(text = "Last: ${state.lastPhotoUri ?: "-"}")
        Text(text = "Error: ${state.lastError ?: "-"}")
    }
}
