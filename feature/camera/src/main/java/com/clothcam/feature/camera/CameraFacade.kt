package com.clothcam.feature.camera

interface CameraFacade {
    suspend fun capture(): Result<String>
    suspend fun setTorch(enabled: Boolean): Result<Unit>
    suspend fun setZoomRatio(ratio: Float): Result<Unit>
    suspend fun switchLens(mode: String): Result<Unit>
    fun getCurrentState(): CameraState
}
