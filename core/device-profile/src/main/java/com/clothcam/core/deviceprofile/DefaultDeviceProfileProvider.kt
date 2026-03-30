package com.clothcam.core.deviceprofile

import android.os.Build

class DefaultDeviceProfileProvider : DeviceProfileProvider {
    override fun current(): DeviceProfile {
        val key = "${Build.MANUFACTURER}_${Build.MODEL}".lowercase()
        val profiles = mapOf(
            "samsung_sm-s9180" to DeviceProfile(
                modelKey = key,
                supportExternalDisplay = true,
                supportTorch = true,
                zoomRange = 1f..20f,
                telephotoPreferredRange = 3f..6f,
                preferredAspectRatio = "4:3",
                captureWidth = 4000,
                captureHeight = 3000,
                useCamera2Interop = false
            ),
            "google_pixel 8 pro" to DeviceProfile(
                modelKey = key,
                supportExternalDisplay = true,
                supportTorch = true,
                zoomRange = 1f..15f,
                telephotoPreferredRange = 2.8f..5f,
                preferredAspectRatio = "4:3",
                captureWidth = 4080,
                captureHeight = 3072,
                useCamera2Interop = false
            )
        )
        return profiles[key] ?: DeviceProfile(
            modelKey = key,
            supportExternalDisplay = true,
            supportTorch = true,
            zoomRange = 1f..10f,
            telephotoPreferredRange = null,
            preferredAspectRatio = "4:3",
            captureWidth = 4000,
            captureHeight = 3000,
            useCamera2Interop = false
        )
    }
}
