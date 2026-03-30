package com.clothcam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import android.util.Log
import com.clothcam.feature.camera.CameraFacade
import com.clothcam.feature.camera.CameraFacadeImpl
import com.clothcam.feature.camera.CameraState
import com.clothcam.feature.remote.RemoteServer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(
    private val cameraFacade: CameraFacade,
    private val remoteServer: RemoteServer
) : ViewModel() {
    private var lifecycleOwnerRef: LifecycleOwner? = null
    private var previewViewRef: PreviewView? = null
    private var healthJob: Job? = null
    private val _state = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = _state.asStateFlow()

    fun startRemote() {
        remoteServer.start()
        _state.value = _state.value.copy(remoteRunning = true)
    }

    fun stopRemote() {
        remoteServer.stop()
        _state.value = _state.value.copy(remoteRunning = false)
    }

    fun capture() {
        viewModelScope.launch {
            val result = cameraFacade.capture()
            result.onSuccess {
                _state.value = _state.value.copy(lastPhotoUri = it, isShooting = false)
                remoteServer.broadcastCaptureDone(it)
                remoteServer.broadcastStatus()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message ?: "capture_failed", isShooting = false)
                remoteServer.broadcastError(_state.value.lastError)
            }
        }
    }

    fun setTorch(enabled: Boolean) {
        viewModelScope.launch {
            val result = cameraFacade.setTorch(enabled)
            result.onSuccess {
                _state.value = _state.value.copy(torchOn = enabled)
                remoteServer.broadcastStatus()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message ?: "torch_failed")
                remoteServer.broadcastError(_state.value.lastError)
            }
        }
    }

    fun setZoom(ratio: Float) {
        viewModelScope.launch {
            val result = cameraFacade.setZoomRatio(ratio)
            result.onSuccess {
                _state.value = _state.value.copy(zoomRatio = cameraFacade.getCurrentState().zoomRatio)
                remoteServer.broadcastStatus()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message ?: "zoom_failed")
                remoteServer.broadcastError(_state.value.lastError)
            }
        }
    }

    fun setLens(mode: String) {
        viewModelScope.launch {
            val result = cameraFacade.switchLens(mode)
            result.onSuccess {
                _state.value = _state.value.copy(
                    lensMode = mode,
                    zoomRatio = cameraFacade.getCurrentState().zoomRatio
                )
                remoteServer.broadcastStatus()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message ?: "lens_failed")
                remoteServer.broadcastError(_state.value.lastError)
            }
        }
    }

    fun bindPreview(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        lifecycleOwnerRef = lifecycleOwner
        previewViewRef = previewView
        val facade = cameraFacade as? CameraFacadeImpl ?: return
        viewModelScope.launch {
            val bindResult = facade.bindToLifecycle(lifecycleOwner, previewView)
            bindResult.onSuccess {
                syncState()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message ?: "camera_bind_failed", remoteRunning = _state.value.remoteRunning)
            }
        }
    }

    fun onAppForeground() {
        startRemote()
        recoverCameraSession()
        startHealthSampling()
    }

    fun onAppBackground() {
        stopHealthSampling()
        stopRemote()
    }

    fun updateNetworkState(connected: Boolean) {
        _state.value = _state.value.copy(networkConnected = connected)
        if (!connected) {
            _state.value = _state.value.copy(lastError = "network_disconnected")
            remoteServer.broadcastError("network_disconnected")
        }
    }

    fun updateThermalLevel(level: Int) {
        _state.value = _state.value.copy(thermalLevel = level)
        if (level >= 4) {
            remoteServer.broadcastError("thermal_warning_$level")
        }
    }

    fun setPermissionDenied() {
        _state.value = _state.value.copy(lastError = "camera_permission_denied")
        remoteServer.broadcastError("camera_permission_denied")
    }

    private fun recoverCameraSession() {
        val owner = lifecycleOwnerRef
        val preview = previewViewRef
        if (owner == null || preview == null) return
        bindPreview(owner, preview)
    }

    private fun startHealthSampling() {
        if (healthJob?.isActive == true) return
        healthJob = viewModelScope.launch {
            while (isActive) {
                syncState()
                val current = _state.value
                Log.i(
                    "ClothCamHealth",
                    "shooting=${current.isShooting}, torch=${current.torchOn}, zoom=${current.zoomRatio}, net=${current.networkConnected}, thermal=${current.thermalLevel}"
                )
                if (current.thermalLevel >= 4) {
                    remoteServer.broadcastError("thermal_protection_active")
                }
                delay(10000)
            }
        }
    }

    private fun stopHealthSampling() {
        healthJob?.cancel()
        healthJob = null
    }

    private fun syncState() {
        val current = cameraFacade.getCurrentState()
        _state.value = _state.value.copy(
            torchOn = current.torchOn,
            zoomRatio = current.zoomRatio,
            zoomRange = current.zoomRange,
            isShooting = current.isShooting,
            lensMode = current.lensMode,
            lastPhotoUri = current.lastPhotoUri,
            lastError = current.lastError ?: _state.value.lastError,
            lastSampleAt = System.currentTimeMillis()
        )
        remoteServer.broadcastStatus()
    }
}
