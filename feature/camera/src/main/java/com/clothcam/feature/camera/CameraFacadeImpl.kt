package com.clothcam.feature.camera

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.clothcam.core.deviceprofile.DefaultDeviceProfileProvider
import com.clothcam.core.deviceprofile.DeviceProfileProvider
import com.clothcam.data.media.MediaStoreRepository
import com.clothcam.data.media.CaptureMetadata
import com.clothcam.data.media.CaptureMetadataRepository
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class CameraFacadeImpl(
    private val context: Context,
    private val profileProvider: DeviceProfileProvider = DefaultDeviceProfileProvider(),
    private val mediaStoreRepository: MediaStoreRepository = MediaStoreRepository(context),
    private val captureMetadataRepository: CaptureMetadataRepository = CaptureMetadataRepository()
) : CameraFacade {
    private val profile = profileProvider.current()
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var preview: Preview? = null
    private var state = CameraState(zoomRange = profile.zoomRange)

    suspend fun bindToLifecycle(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView? = null
    ): Result<Unit> {
        return runCatching {
            cameraProvider = suspendCoroutine { continuation ->
                ProcessCameraProvider.getInstance(context).also { future ->
                    future.addListener(
                        { continuation.resume(future.get()) },
                        ContextCompat.getMainExecutor(context)
                    )
                }
            }
            val provider = cameraProvider ?: error("camera_provider_null")
            preview = Preview.Builder().build().apply {
                previewView?.let { setSurfaceProvider(it.surfaceProvider) }
            }
            imageCapture = ImageCapture.Builder().build()
            provider.unbindAll()
            camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture
            )
        }
    }

    override suspend fun capture(): Result<String> {
        val capture = imageCapture ?: return Result.failure(IllegalStateException("camera_not_initialized"))
        val uri = mediaStoreRepository.createImageUri() ?: return Result.failure(IllegalStateException("media_uri_create_failed"))
        return suspendCoroutine { continuation ->
            val output = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                uri,
                android.content.ContentValues()
            ).build()
            capture.takePicture(
                output,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        state = state.copy(lastPhotoUri = uri.toString(), isShooting = false)
                        captureMetadataRepository.add(
                            CaptureMetadata(
                                uri = uri.toString(),
                                timestamp = System.currentTimeMillis(),
                                modelKey = profile.modelKey,
                                lensMode = state.lensMode,
                                zoomRatio = state.zoomRatio
                            )
                        )
                        continuation.resume(Result.success(uri.toString()))
                    }

                    override fun onError(exception: ImageCaptureException) {
                        state = state.copy(lastError = exception.message ?: "capture_failed", isShooting = false)
                        continuation.resume(Result.failure(exception))
                    }
                }
            )
            state = state.copy(isShooting = true)
        }
    }

    override suspend fun setTorch(enabled: Boolean): Result<Unit> {
        val cameraControl = camera?.cameraControl ?: return Result.failure(IllegalStateException("camera_not_initialized"))
        return runCatching {
            cameraControl.enableTorch(enabled)
            state = state.copy(torchOn = enabled)
        }
    }

    override suspend fun setZoomRatio(ratio: Float): Result<Unit> {
        val cameraControl = camera?.cameraControl ?: return Result.failure(IllegalStateException("camera_not_initialized"))
        return runCatching {
            val clamped = ratio.coerceIn(profile.zoomRange.start, profile.zoomRange.endInclusive)
            cameraControl.setZoomRatio(clamped)
            state = state.copy(zoomRatio = clamped)
        }
    }

    override suspend fun switchLens(mode: String): Result<Unit> {
        state = state.copy(lensMode = mode)
        return when (mode.lowercase()) {
            "wide" -> setZoomRatio(1f)
            "tele" -> {
                val teleRatio = profile.telephotoPreferredRange?.start ?: 2f
                setZoomRatio(teleRatio)
            }
            else -> Result.failure(IllegalArgumentException("invalid_lens_mode"))
        }
    }

    override fun getCurrentState(): CameraState = state
}
