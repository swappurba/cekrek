package com.photobooth.photobooth.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.TextureView
import com.serenegiant.usb.IFrameCallback
import com.serenegiant.usb.Size
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

/**
 * Manages USB UVC external cameras (USB webcams and DSLR/mirrorless cameras connected
 * via an HDMI-to-USB capture card or native USB webcam mode) over Android USB Host OTG.
 */
class UvcCameraManager(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onError: (Throwable) -> Unit
) {

    private data class CaptureRequest(
        val outputFile: File,
        val deferred: CompletableDeferred<Result<File>>
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingCapture = AtomicReference<CaptureRequest?>(null)

    private var usbMonitor: USBMonitor? = null
    private var uvcCamera: UVCCamera? = null
    private var targetTextureView: TextureView? = null
    private var activeSurfaceTexture: SurfaceTexture? = null
    private var pendingControlBlock: USBMonitor.UsbControlBlock? = null
    private var mirrorPreview: Boolean = false

    @Volatile
    private var previewWidth: Int = UVCCamera.DEFAULT_PREVIEW_WIDTH

    @Volatile
    private var previewHeight: Int = UVCCamera.DEFAULT_PREVIEW_HEIGHT

    private val frameCallback = IFrameCallback { frame: ByteBuffer? ->
        val request = pendingCapture.getAndSet(null) ?: return@IFrameCallback
        if (frame == null) {
            request.deferred.complete(Result.failure(IllegalStateException("Empty UVC frame")))
            return@IFrameCallback
        }

        val w = previewWidth
        val h = previewHeight
        val expectedBytes = w * h * 4
        if (frame.remaining() < expectedBytes) {
            request.deferred.complete(
                Result.failure(IllegalStateException("Unexpected UVC frame buffer size"))
            )
            return@IFrameCallback
        }

        try {
            frame.rewind()
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                bitmap.copyPixelsFromBuffer(frame)
                request.outputFile.parentFile?.mkdirs()
                FileOutputStream(request.outputFile).use { fos ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, UVC_JPEG_QUALITY, fos)) {
                        "Failed to compress UVC frame"
                    }
                }
                request.deferred.complete(Result.success(request.outputFile))
            } finally {
                bitmap.recycle()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save UVC captured frame", t)
            request.deferred.complete(Result.failure(t))
        }
    }

    private val connectListener = object : USBMonitor.OnDeviceConnectListener {
        override fun onAttach(device: UsbDevice?) {
            if (device != null && isUvcVideoDevice(device) && uvcCamera == null) {
                usbMonitor?.requestPermission(device)
            }
        }

        override fun onDettach(device: UsbDevice?) {
            if (device != null && uvcCamera?.device?.deviceName == device.deviceName) {
                closeUvcCamera()
                mainHandler.post {
                    onError(IllegalStateException("External USB camera disconnected"))
                }
            }
        }

        override fun onConnect(
            device: UsbDevice?,
            ctrlBlock: USBMonitor.UsbControlBlock?,
            createNew: Boolean
        ) {
            if (ctrlBlock == null) return
            if (activeSurfaceTexture != null) {
                openAndStartPreview(ctrlBlock)
            } else {
                pendingControlBlock = ctrlBlock
            }
        }

        override fun onDisconnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
            closeUvcCamera()
        }

        override fun onCancel(device: UsbDevice?) {
            mainHandler.post {
                onError(SecurityException("USB permission denied by user"))
            }
        }
    }

    private val surfaceListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            activeSurfaceTexture = surface
            val pending = pendingControlBlock
            if (pending != null) {
                pendingControlBlock = null
                openAndStartPreview(pending)
            } else {
                applyTextureTransform()
            }
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            applyTextureTransform()
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            activeSurfaceTexture = null
            closeUvcCamera()
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    }

    fun hasAttachedUvcDevice(): Boolean {
        return findUvcDevices().isNotEmpty()
    }

    fun start(textureView: TextureView, mirror: Boolean) {
        release()
        mirrorPreview = mirror
        targetTextureView = textureView
        textureView.surfaceTextureListener = surfaceListener
        if (textureView.isAvailable) {
            activeSurfaceTexture = textureView.surfaceTexture
        }

        val monitor = USBMonitor(context.applicationContext, connectListener)
        usbMonitor = monitor
        try {
            monitor.register()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to register USBMonitor", t)
            onError(t)
            return
        }

        val uvcDevices = findUvcDevices()
        if (uvcDevices.isEmpty()) {
            onError(IllegalStateException("No USB UVC camera connected"))
            return
        }

        // Request permission on the first detected UVC camera (webcam / capture card).
        monitor.requestPermission(uvcDevices.first())
    }

    suspend fun takePhoto(outputFile: File): Result<File> = withContext(Dispatchers.IO) {
        if (uvcCamera == null) {
            return@withContext Result.failure(IllegalStateException("UVC camera is not active"))
        }
        val deferred = CompletableDeferred<Result<File>>()
        pendingCapture.getAndSet(CaptureRequest(outputFile, deferred))?.deferred?.cancel()

        val result = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
            deferred.await()
        }
        if (result == null) {
            pendingCapture.compareAndSet(pendingCapture.get(), null)
            Result.failure(IllegalStateException("Timed out waiting for UVC camera frame"))
        } else {
            result
        }
    }

    fun release() {
        pendingCapture.getAndSet(null)?.deferred?.cancel()
        pendingControlBlock = null
        closeUvcCamera()
        runCatching {
            usbMonitor?.unregister()
            usbMonitor?.destroy()
        }
        usbMonitor = null
        targetTextureView?.surfaceTextureListener = null
        targetTextureView = null
        activeSurfaceTexture = null
    }

    private fun openAndStartPreview(ctrlBlock: USBMonitor.UsbControlBlock) {
        val surface = activeSurfaceTexture ?: return
        try {
            closeUvcCamera()
            val camera = UVCCamera()
            camera.open(ctrlBlock)

            val selectedSize = selectBestSize(camera.supportedSizeList)
            if (selectedSize != null) {
                previewWidth = selectedSize.width
                previewHeight = selectedSize.height
                val mode = if (selectedSize.type == UVCCamera.FRAME_FORMAT_YUYV) {
                    UVCCamera.FRAME_FORMAT_YUYV
                } else {
                    UVCCamera.FRAME_FORMAT_MJPEG
                }
                camera.setPreviewSize(previewWidth, previewHeight, mode)
            } else {
                previewWidth = UVCCamera.DEFAULT_PREVIEW_WIDTH
                previewHeight = UVCCamera.DEFAULT_PREVIEW_HEIGHT
                camera.setPreviewSize(
                    previewWidth,
                    previewHeight,
                    UVCCamera.DEFAULT_PREVIEW_MODE
                )
            }

            camera.setPreviewTexture(surface)
            camera.setFrameCallback(frameCallback, UVCCamera.PIXEL_FORMAT_RGBX)
            camera.startPreview()
            uvcCamera = camera

            mainHandler.post {
                applyTextureTransform()
                onReady()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to open/start UVCCamera", t)
            closeUvcCamera()
            mainHandler.post { onError(t) }
        }
    }

    private fun closeUvcCamera() {
        runCatching {
            uvcCamera?.stopPreview()
            uvcCamera?.close()
            uvcCamera?.destroy()
        }
        uvcCamera = null
    }

    private fun selectBestSize(sizes: List<Size>?): Size? {
        if (sizes.isNullOrEmpty()) return null
        val capped = sizes.filter { it.width <= 1920 && it.height <= 1080 }
        val pool = capped.ifEmpty { sizes }
        val mjpeg = pool.filter { it.type != UVCCamera.FRAME_FORMAT_YUYV }
        val preferredPool = mjpeg.ifEmpty { pool }
        return preferredPool.maxByOrNull { it.width * it.height }
    }

    private fun applyTextureTransform() {
        val view = targetTextureView ?: return
        val viewWidth = view.width.toFloat()
        val viewHeight = view.height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) return

        val camWidth = previewWidth.toFloat()
        val camHeight = previewHeight.toFloat()
        if (camWidth <= 0f || camHeight <= 0f) return

        // Center-fill scale matching CameraX PreviewView.ScaleType.FILL_CENTER
        val scaleX = viewWidth / camWidth
        val scaleY = viewHeight / camHeight
        val fillScale = max(scaleX, scaleY)

        val matrix = Matrix()
        val pivotX = viewWidth / 2f
        val pivotY = viewHeight / 2f
        val sx = (fillScale / scaleX) * if (mirrorPreview) -1f else 1f
        val sy = fillScale / scaleY
        matrix.setScale(sx, sy, pivotX, pivotY)
        view.setTransform(matrix)
    }

    private fun findUvcDevices(): List<UsbDevice> {
        val allDevices = runCatching { usbMonitor?.deviceList.orEmpty() }.getOrDefault(emptyList())
        return allDevices.filter(::isUvcVideoDevice)
    }

    private fun isUvcVideoDevice(device: UsbDevice): Boolean {
        if (device.deviceClass == UsbConstants.USB_CLASS_VIDEO) return true
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_VIDEO) {
                return true
            }
        }
        return false
    }

    private companion object {
        const val TAG = "UvcCameraManager"
        const val UVC_JPEG_QUALITY = 95
        const val CAPTURE_TIMEOUT_MS = 5000L
    }
}
