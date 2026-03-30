package com.clothcam.data.media

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import java.time.Instant

class MediaStoreRepository(
    private val context: Context
) {
    fun createImageUri(displayName: String = "clothcam_${Instant.now().epochSecond}.jpg"): android.net.Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ClothCam")
        }
        return context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    }
}
