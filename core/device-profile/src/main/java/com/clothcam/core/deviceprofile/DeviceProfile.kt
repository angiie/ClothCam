package com.clothcam.core.deviceprofile

data class DeviceProfile(
    val modelKey: String,
    val supportExternalDisplay: Boolean,
    val supportTorch: Boolean,
    val zoomRange: ClosedFloatingPointRange<Float>,
    val telephotoPreferredRange: ClosedFloatingPointRange<Float>?,
    val preferredAspectRatio: String,
    val captureWidth: Int,
    val captureHeight: Int,
    val useCamera2Interop: Boolean
)
