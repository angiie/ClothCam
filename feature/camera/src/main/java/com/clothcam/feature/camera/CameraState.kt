package com.clothcam.feature.camera

data class CameraState(
    val torchOn: Boolean = false,
    val zoomRatio: Float = 1f,
    val zoomRange: ClosedFloatingPointRange<Float> = 1f..10f,
    val isShooting: Boolean = false,
    val lensMode: String = "wide",
    val lastPhotoUri: String? = null,
    val lastError: String? = null,
    val networkConnected: Boolean = true,
    val remoteRunning: Boolean = false,
    val thermalLevel: Int = 0,
    val lastSampleAt: Long = 0L
)
