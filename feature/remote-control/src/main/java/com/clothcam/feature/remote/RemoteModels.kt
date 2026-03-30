package com.clothcam.feature.remote

import kotlinx.serialization.Serializable

@Serializable
data class RemoteCommand(
    val type: String,
    val enabled: Boolean? = null,
    val ratio: Float? = null,
    val mode: String? = null
)

@Serializable
data class RemoteEvent(
    val type: String,
    val message: String? = null,
    val uri: String? = null,
    val torchOn: Boolean? = null,
    val zoomRatio: Float? = null,
    val shooting: Boolean? = null,
    val errorCode: String? = null
)

enum class ErrorCode {
    PARAM_INVALID,
    EXECUTION_FAILED,
    CAMERA_BUSY
}
