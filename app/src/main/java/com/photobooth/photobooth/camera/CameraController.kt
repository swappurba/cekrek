package com.photobooth.photobooth.camera

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.photobooth.photobooth.data.settings.CameraFacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.Executor
import kotlin.coroutines.resume

enum class CameraBackend {
    CAMERAX,
    UVC
}

sealed interface CameraBindState {
    data object Idle : CameraBindState
    data object Binding : CameraBindState
    data object Ready : CameraBindState
    data class Error(
        val cause: Throwable,
        val isExternalCameraError: Boolean = false
    ) : CameraBindState
}

/**
 * Coordinates both built-in/ROM cameras via CameraX and external USB OTG cameras
 * (USB webcams and DSLR/mirrorless cameras via HDMI capture card) via UvcCameraManager.
 */
class CameraController(private val context: Context) {

    private val mainExecutor: Executor = ContextCompat.getMainExecutor(context)
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null

    private val _bindState = MutableStateFlow<CameraBindState>(CameraBindState.Idle)
    val bindState: StateFlow<CameraBindState> = _bindState.asStateFlow()

    private val _activeBackend = MutableStateFlow(CameraBackend.CAMERAX)
    val activeBackend: StateFlow<CameraBackend> = _activeBackend.asStateFlow()

    private val uvcCameraManager = UvcCameraManager(
        context = context,
        onReady = { _bindState.value = CameraBindState.Ready },
        onError = { cause ->
            _bindState.value = CameraBindState.Error(
                cause = cause,
                isExternalCameraError = true
            )
        }
    )

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        uvcTextureView: TextureView,
        facing: CameraFacing,
        mirrorPreview: Boolean
    ) {
        _bindState.value = CameraBindState.Binding

        if (facing == CameraFacing.EXTERNAL) {
            bindExternalCamera(lifecycleOwner, previewView, uvcTextureView, mirrorPreview)
            return
        }

        // Release any previous UVC session before switching back to CameraX.
        uvcCameraManager.release()
        _activeBackend.value = CameraBackend.CAMERAX
        bindCameraX(lifecycleOwner, previewView, facing, mirrorPreview)
    }

    private fun bindExternalCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        uvcTextureView: TextureView,
        mirrorPreview: Boolean
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrNull()
            cameraProvider = provider

            // Prefer USB UVC (works across almost all OTG Android devices for webcam & capture card).
            // Fall back to CameraX LENS_FACING_EXTERNAL if the device ROM exposes it natively.
            val hasNativeExternal = provider != null && hasNativeExternalCamera(provider)
            val hasUsbUvc = runCatching {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as? android.hardware.usb.UsbManager
                usbManager?.deviceList?.values?.any { device ->
                    if (device.deviceClass == android.hardware.usb.UsbConstants.USB_CLASS_VIDEO) {
                        true
                    } else {
                        (0 until device.interfaceCount).any { idx ->
                            device.getInterface(idx).interfaceClass == android.hardware.usb.UsbConstants.USB_CLASS_VIDEO
                        }
                    }
                } == true
            }.getOrDefault(false)

            if (hasUsbUvc) {
                runCatching { provider?.unbindAll() }
                imageCapture = null
                _activeBackend.value = CameraBackend.UVC
                uvcCameraManager.start(uvcTextureView, mirror = mirrorPreview)
            } else if (hasNativeExternal && provider != null) {
                uvcCameraManager.release()
                _activeBackend.value = CameraBackend.CAMERAX
                bindCameraX(lifecycleOwner, previewView, CameraFacing.EXTERNAL, mirrorPreview)
            } else {
                _activeBackend.value = CameraBackend.UVC
                _bindState.value = CameraBindState.Error(
                    cause = IllegalStateException("No external camera detected"),
                    isExternalCameraError = true
                )
            }
        }, mainExecutor)
    }

    private fun bindCameraX(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        facing: CameraFacing,
        mirrorPreview: Boolean
    ) {
        // PreviewView mirrors front camera by default; invert scaleX only when needed.
        previewView.scaleX = when {
            facing == CameraFacing.FRONT && !mirrorPreview -> -1f
            facing == CameraFacing.EXTERNAL && mirrorPreview -> -1f
            else -> 1f
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val preview = Preview.Builder()
                    .setTargetRotation(rotation)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetRotation(rotation)
                    .build()

                val selector = selectAvailableCamera(provider, facing)
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)

                imageCapture = capture
                _bindState.value = CameraBindState.Ready
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to bind CameraX use cases", t)
                imageCapture = null
                _bindState.value = CameraBindState.Error(
                    cause = t,
                    isExternalCameraError = facing == CameraFacing.EXTERNAL
                )
            }
        }, mainExecutor)
    }

    @SuppressLint("RestrictedApi")
    private fun hasNativeExternalCamera(provider: ProcessCameraProvider): Boolean {
        val externalSelector = CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_EXTERNAL)
            .build()
        return runCatching { provider.hasCamera(externalSelector) }.getOrDefault(false)
    }

    private fun selectAvailableCamera(
        provider: ProcessCameraProvider,
        preferredFacing: CameraFacing
    ): CameraSelector {
        if (preferredFacing == CameraFacing.EXTERNAL) {
            val externalSelector = CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_EXTERNAL)
                .build()
            if (runCatching { provider.hasCamera(externalSelector) }.getOrDefault(false)) {
                return externalSelector
            }
            throw IllegalStateException("External CameraX lens not available")
        }

        val preferred = if (preferredFacing == CameraFacing.FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        val fallback = if (preferredFacing == CameraFacing.FRONT) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }
        return when {
            provider.hasCamera(preferred) -> preferred
            provider.hasCamera(fallback) -> fallback
            else -> throw IllegalStateException("No camera hardware available")
        }
    }

    suspend fun takePhoto(outputFile: File): Result<File> {
        if (_activeBackend.value == CameraBackend.UVC) {
            return uvcCameraManager.takePhoto(outputFile)
        }

        val capture = imageCapture
            ?: return Result.failure(IllegalStateException("Camera is not ready"))

        return suspendCancellableCoroutine { continuation ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
            capture.takePicture(
                outputOptions,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (continuation.isActive) {
                            continuation.resume(Result.success(outputFile))
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "Image capture failed", exception)
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(exception))
                        }
                    }
                }
            )
        }
    }

    fun unbind() {
        runCatching { cameraProvider?.unbindAll() }
        imageCapture = null
        uvcCameraManager.release()
        _bindState.value = CameraBindState.Idle
    }

    private companion object {
        const val TAG = "CameraController"
    }
}
