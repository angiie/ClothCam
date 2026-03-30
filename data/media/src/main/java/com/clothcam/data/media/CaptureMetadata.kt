package com.clothcam.data.media

data class CaptureMetadata(
    val uri: String,
    val timestamp: Long,
    val modelKey: String,
    val lensMode: String,
    val zoomRatio: Float,
    val exposureCompensation: Int = 0,
    val skuCode: String? = null,
    val batchCode: String? = null
)
