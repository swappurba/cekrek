package com.photobooth.photobooth.camera

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalLensFacing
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

enum class CameraBackend {
    CAMERAX,
    UVC,
    USB_PTP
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
 * (USB webcams, HDMI capture cards via UVC, and direct DSLR/mirrorless cameras
 * via USB PTP: Canon EOS, Nikon, Sony, Fujifilm, Panasonic, Olympus, and generic PTP).
 */
class CameraController(private val context: Context) {

    private val mainExecutor: Executor = ContextCompat.getMainExecutor(context)
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private val bindGeneration = AtomicInteger(0)

    private val _bindState = MutableStateFlow<CameraBindState>(CameraBindState.Idle)
    val bindState: StateFlow<CameraBindState> = _bindState.asStateFlow()

    private val _activeBackend = MutableStateFlow(CameraBackend.CAMERAX)
    val activeBackend: StateFlow<CameraBackend> = _activeBackend.asStateFlow()

    @Volatile
    private var activeExternalRequestGen: Int = 0

    private val uvcCameraManager = UvcCameraManager(
        context = context,
        onReady = {
            if (bindGeneration.get() == activeExternalRequestGen) {
                _bindState.value = CameraBindState.Ready
            }
        },
        onError = { cause ->
            if (bindGeneration.get() == activeExternalRequestGen) {
                _bindState.value = CameraBindState.Error(
                    cause = cause,
                    isExternalCameraError = true
                )
            }
        }
    )

    private val usbPtpCameraManager = UsbPtpCameraManager(
        context = context,
        onReady = {
            if (bindGeneration.get() == activeExternalRequestGen) {
                _bindState.value = CameraBindState.Ready
            }
        },
        onError = { cause ->
            if (bindGeneration.get() == activeExternalRequestGen) {
                _bindState.value = CameraBindState.Error(
                    cause = cause,
                    isExternalCameraError = true
                )
            }
        }
    )

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        uvcTextureView: TextureView,
        facing: CameraFacing,
        mirrorPreview: Boolean,
        forceReconnect: Boolean = false
    ) {
        val requestGen = bindGeneration.incrementAndGet()
        _bindState.value = CameraBindState.Binding

        if (facing == CameraFacing.EXTERNAL) {
            activeExternalRequestGen = requestGen
            bindExternalCamera(
                requestGen = requestGen,
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                uvcTextureView = uvcTextureView,
                mirrorPreview = mirrorPreview,
                forceReconnect = forceReconnect
            )
            return
        }

        // Release any previous external USB sessions before switching back to CameraX.
        uvcCameraManager.release()
        usbPtpCameraManager.release()
        _activeBackend.value = CameraBackend.CAMERAX
        bindCameraX(requestGen, lifecycleOwner, previewView, facing, mirrorPreview)
    }

    private fun bindExternalCamera(
        requestGen: Int,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        uvcTextureView: TextureView,
        mirrorPreview: Boolean,
        forceReconnect: Boolean
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (bindGeneration.get() != requestGen) return@addListener
            val provider = runCatching { providerFuture.get() }.getOrNull()
            cameraProvider = provider

            // Prefer USB UVC (works across almost all OTG Android devices for webcam & capture card).
            // Fall back to CameraX LENS_FACING_EXTERNAL if the device ROM exposes it natively.
            val hasNativeExternal = provider != null && hasNativeExternalCamera(provider)
            val usbManager = context.getSystemService(Context.USB_SERVICE) as? android.hardware.usb.UsbManager
            val usbDevices = usbManager?.deviceList?.values?.toList().orEmpty()
            val hasUsbUvc = usbDevices.any { device ->
                if (device.deviceClass == android.hardware.usb.UsbConstants.USB_CLASS_VIDEO) {
                    true
                } else {
                    (0 until device.interfaceCount).any { idx ->
                        device.getInterface(idx).interfaceClass == android.hardware.usb.UsbConstants.USB_CLASS_VIDEO
                    }
                }
            }

            if (hasUsbUvc) {
                runCatching { provider?.unbindAll() }
                imageCapture = null
                usbPtpCameraManager.release()
                _activeBackend.value = CameraBackend.UVC
                uvcCameraManager.start(uvcTextureView, mirror = mirrorPreview)
            } else if (usbPtpCameraManager.hasAttachedPtpCamera()) {
                runCatching { provider?.unbindAll() }
                imageCapture = null
                uvcCameraManager.release()
                _activeBackend.value = CameraBackend.USB_PTP
                usbPtpCameraManager.start(uvcTextureView, mirror = mirrorPreview, forceReconnect = forceReconnect)
            } else if (hasNativeExternal) {
                uvcCameraManager.release()
                usbPtpCameraManager.release()
                _activeBackend.value = CameraBackend.CAMERAX
                bindCameraX(requestGen, lifecycleOwner, previewView, CameraFacing.EXTERNAL, mirrorPreview)
            } else {
                uvcCameraManager.release()
                usbPtpCameraManager.release()
                _activeBackend.value = CameraBackend.UVC
                val nonPtpBrand = usbDevices.firstNotNullOfOrNull { dev ->
                    when (dev.vendorId) {
                        UsbPtpProtocol.VID_SONY -> "Sony"
                        UsbPtpProtocol.VID_CANON -> "Canon"
                        UsbPtpProtocol.VID_NIKON -> "Nikon"
                        UsbPtpProtocol.VID_FUJIFILM -> "Fujifilm"
                        UsbPtpProtocol.VID_PANASONIC -> "Panasonic"
                        UsbPtpProtocol.VID_OLYMPUS -> "Olympus"
                        else -> null
                    }
                }
                val msg = if (nonPtpBrand != null) {
                    "Kamera $nonPtpBrand terdeteksi via USB tetapi belum berada di mode PC Remote / Tether / PTP"
                } else {
                    "Tidak ada kamera USB (UVC/PTP) atau kamera eksternal yang terdeteksi (${usbDevices.size} perangkat USB)"
                }
                _bindState.value = CameraBindState.Error(
                    cause = IllegalStateException(msg),
                    isExternalCameraError = true
                )
            }
        }, mainExecutor)
    }

    private fun bindCameraX(
        requestGen: Int,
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
            if (bindGeneration.get() != requestGen) return@addListener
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
    @androidx.annotation.OptIn(markerClass = [ExperimentalLensFacing::class])
    private fun hasNativeExternalCamera(provider: ProcessCameraProvider): Boolean {
        val externalSelector = CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_EXTERNAL)
            .build()
        return runCatching { provider.hasCamera(externalSelector) }.getOrDefault(false)
    }

    @androidx.annotation.OptIn(markerClass = [ExperimentalLensFacing::class])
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

    suspend fun prepareShot() {
        if (_activeBackend.value == CameraBackend.USB_PTP) {
            usbPtpCameraManager.prepareShot()
        }
    }

    suspend fun takePhoto(outputFile: File): Result<File> {
        if (_activeBackend.value == CameraBackend.UVC) {
            return uvcCameraManager.takePhoto(outputFile)
        }
        if (_activeBackend.value == CameraBackend.USB_PTP) {
            return usbPtpCameraManager.takePhoto(outputFile)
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
        bindGeneration.incrementAndGet()
        runCatching { cameraProvider?.unbindAll() }
        imageCapture = null
        uvcCameraManager.release()
        // Keep USB PTP session warm across Review/Retake/Next Guest so DSLR does not drop/reset between screens.
        usbPtpCameraManager.pausePreview()
        _bindState.value = CameraBindState.Idle
    }

    fun releaseAll() {
        bindGeneration.incrementAndGet()
        runCatching { cameraProvider?.unbindAll() }
        imageCapture = null
        uvcCameraManager.release()
        usbPtpCameraManager.release()
        _bindState.value = CameraBindState.Idle
    }

    private companion object {
        const val TAG = "CameraController"
    }
}
