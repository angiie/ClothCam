package com.clothcam.data.media

class CaptureMetadataRepository {
    private val records = mutableListOf<CaptureMetadata>()

    fun add(metadata: CaptureMetadata) {
        records.add(metadata)
    }

    fun latest(): CaptureMetadata? = records.lastOrNull()

    fun all(): List<CaptureMetadata> = records.toList()
}
