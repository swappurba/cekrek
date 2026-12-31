package com.photobooth.photobooth.camera

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.TextureView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Direct USB OTG Picture Transfer Protocol (PTP) camera manager supporting Sony
 * (PC Remote), Canon EOS, Nikon, Fujifilm, Panasonic, Olympus, and generic PTP
 * DSLR/mirrorless cameras without requiring an HDMI capture card.
 */
class UsbPtpCameraManager(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onError: (Throwable) -> Unit
) {

    private interface BrandPtpStrategy {
        val isLiveViewActive: Boolean get() = true
        suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo)
        suspend fun prepareShot(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) = Unit
        suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray?
        suspend fun captureAndDownloadJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray
        suspend fun closeSession(t: UsbPtpTransport) = Unit
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val usbMutex = Mutex()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var scope: CoroutineScope? = null
    private var liveViewJob: Job? = null
    private var pendingCloseJob: Job? = null
    private var transport: UsbPtpTransport? = null
    private var activeDeviceInfo = PtpDeviceInfo(0, "", "", emptySet())
    private var activeBrand = CameraPtpBrand.GENERIC_PTP
    private var activeStrategy: BrandPtpStrategy = GenericPtpStrategy()
    private var targetTextureView: TextureView? = null
    private var permissionReceiver: BroadcastReceiver? = null
    private var detachReceiver: BroadcastReceiver? = null
    private var mirrorPreview: Boolean = false

    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 36f
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        textAlign = Paint.Align.CENTER
        textSize = 26f
    }

    @Volatile
    private var isSurfaceAvailable = false

    @Volatile
    private var isCapturing = false

    @Volatile
    private var isPreviewPaused = false

    @Volatile
    private var isSessionReady = false

    @Volatile
    private var handshakeCompletedAtMs = 0L

    @Volatile
    private var lastUsbActivityAtMs = 0L

    @Volatile
    private var hasShownLiveViewFrame = false

    private val surfaceListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            isSurfaceAvailable = true
            if (!hasShownLiveViewFrame && transport != null) {
                drawStandbyBanner()
            }
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            isSurfaceAvailable = false
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    }

    fun findAttachedPtpDevice(): UsbDevice? {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        return usbManager.deviceList.values.firstOrNull { device ->
            findPtpInterface(device) != null
        }
    }

    fun hasAttachedPtpCamera(): Boolean = findAttachedPtpDevice() != null

    fun start(textureView: TextureView, mirror: Boolean, forceReconnect: Boolean = false) {
        val currentTransport = transport
        val attached = findAttachedPtpDevice()
        if (!forceReconnect &&
            isSessionReady &&
            currentTransport != null &&
            liveViewJob?.isActive == true &&
            attached != null &&
            attached.deviceId == currentTransport.device.deviceId
        ) {
            mirrorPreview = mirror
            targetTextureView = textureView
            textureView.setTransform(Matrix())
            textureView.surfaceTextureListener = surfaceListener
            isSurfaceAvailable = textureView.isAvailable
            isPreviewPaused = false
            hasShownLiveViewFrame = false
            if (!activeStrategy.isLiveViewActive) {
                drawStandbyBanner()
            }
            mainHandler.post(onReady)
            return
        }

        release()
        mirrorPreview = mirror
        targetTextureView = textureView
        textureView.setTransform(Matrix())
        textureView.surfaceTextureListener = surfaceListener
        isSurfaceAvailable = textureView.isAvailable
        isPreviewPaused = false
        hasShownLiveViewFrame = false

        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        if (usbManager == null || attached == null) {
            onError(IllegalStateException("No USB PTP camera connected"))
            return
        }

        if (usbManager.hasPermission(attached)) {
            connectAndStartLiveView(usbManager, attached)
        } else {
            requestUsbPermission(usbManager, attached)
        }
    }

    /**
     * Pauses active Live View polling when leaving CaptureScreen while keeping the USB PTP
     * session open in standby so retakes and back-to-back guests do not re-trigger USB resets.
     */
    fun pausePreview() {
        isPreviewPaused = true
        targetTextureView?.surfaceTextureListener = null
        targetTextureView = null
        isSurfaceAvailable = false
        hasShownLiveViewFrame = false
    }

    suspend fun prepareShot() = withContext(Dispatchers.IO) {
        val activeTransport = transport ?: return@withContext
        if (isCapturing) return@withContext
        usbMutex.withLock {
            runCatching {
                activeStrategy.prepareShot(activeTransport, activeDeviceInfo)
            }
        }
    }

    suspend fun takePhoto(outputFile: File): Result<File> = withContext(Dispatchers.IO) {
        val activeTransport = transport
            ?: return@withContext Result.failure(IllegalStateException("USB PTP camera is not ready"))

        isCapturing = true
        try {
            val requiresSettle = activeBrand == CameraPtpBrand.SONY &&
                SONY_STARTUP_SETTLE_MODELS.contains(activeDeviceInfo.model.trim().uppercase())
            if (requiresSettle && handshakeCompletedAtMs > 0L) {
                val sinceHandshake = System.currentTimeMillis() - handshakeCompletedAtMs
                if (sinceHandshake < STARTUP_CAPTURE_SETTLE_MS) {
                    delay(STARTUP_CAPTURE_SETTLE_MS - sinceHandshake)
                }
            }

            usbMutex.withLock {
                val jpegBytes = activeStrategy.captureAndDownloadJpeg(activeTransport, activeDeviceInfo)
                lastUsbActivityAtMs = System.currentTimeMillis()
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { fos ->
                    fos.write(jpegBytes)
                }

                // If the camera body has no USB live view, briefly show the captured photo as feedback.
                if (!hasShownLiveViewFrame) {
                    BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)?.let { bmp ->
                        try {
                            drawPreviewBitmap(bmp)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                Result.success(outputFile)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "${activeBrand.displayName} PTP capture failed", t)
            Result.failure(t)
        } finally {
            isCapturing = false
        }
    }

    fun release() {
        isSessionReady = false
        isPreviewPaused = false
        val previousJob = liveViewJob
        liveViewJob = null
        previousJob?.cancel()
        val previousScope = scope
        scope = null

        unregisterPermissionReceiver()
        unregisterDetachReceiver()

        val active = transport
        val strategyToClose = activeStrategy
        transport = null
        if (active != null) {
            val prevClose = pendingCloseJob
            // Serialize USB close after any in-flight liveViewJob exits and hold usbMutex on IO thread.
            pendingCloseJob = cleanupScope.launch {
                runCatching { prevClose?.join() }
                runCatching { previousJob?.join() }
                usbMutex.withLock {
                    runCatching { strategyToClose.closeSession(active) }
                    active.closeSession()
                }
                previousScope?.cancel()
            }
        } else {
            previousScope?.cancel()
        }

        targetTextureView?.surfaceTextureListener = null
        targetTextureView = null
        isSurfaceAvailable = false
        hasShownLiveViewFrame = false
    }

    private fun requestUsbPermission(usbManager: UsbManager, device: UsbDevice) {
        unregisterPermissionReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                unregisterPermissionReceiver()
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val targetDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                } ?: device

                if (granted) {
                    connectAndStartLiveView(usbManager, targetDevice)
                } else {
                    mainHandler.post {
                        onError(SecurityException("USB permission denied for PTP camera"))
                    }
                }
            }
        }
        permissionReceiver = receiver
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_EXPORTED
        )
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        usbManager.requestPermission(device, pi)
    }

    private fun unregisterPermissionReceiver() {
        val receiver = permissionReceiver ?: return
        permissionReceiver = null
        runCatching { context.applicationContext.unregisterReceiver(receiver) }
    }

    private fun registerDetachReceiver(device: UsbDevice) {
        unregisterDetachReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != UsbManager.ACTION_USB_DEVICE_DETACHED) return
                val detached = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (detached != null && detached.deviceId == device.deviceId) {
                    val wasPaused = isPreviewPaused
                    val brandName = activeBrand.displayName
                    release()
                    if (!wasPaused) {
                        mainHandler.post {
                            onError(IllegalStateException("$brandName USB OTG terlepas"))
                        }
                    }
                }
            }
        }
        detachReceiver = receiver
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun unregisterDetachReceiver() {
        val receiver = detachReceiver ?: return
        detachReceiver = null
        runCatching { context.applicationContext.unregisterReceiver(receiver) }
    }

    private fun connectAndStartLiveView(usbManager: UsbManager, device: UsbDevice) {
        val ptpInterface = findPtpInterface(device)
        if (ptpInterface == null) {
            onError(IllegalStateException("USB Still Image (PTP) interface not found"))
            return
        }

        var bulkOut: UsbEndpoint? = null
        var bulkIn: UsbEndpoint? = null
        var intrIn: UsbEndpoint? = null
        for (i in 0 until ptpInterface.endpointCount) {
            val ep = ptpInterface.getEndpoint(i)
            when {
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT -> bulkOut = ep
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_IN -> bulkIn = ep
                ep.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                    ep.direction == UsbConstants.USB_DIR_IN -> intrIn = ep
            }
        }
        if (bulkOut == null || bulkIn == null) {
            onError(IllegalStateException("Missing USB bulk endpoints on PTP camera"))
            return
        }

        val closeWaitJob = pendingCloseJob
        val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = managerScope

        liveViewJob = managerScope.launch {
            try {
                // Guarantee any previous USB session finishes closing before reclaiming the interface.
                runCatching { closeWaitJob?.join() }

                val connection = usbManager.openDevice(device)
                    ?: error("Could not open USB connection to camera")
                if (!connection.claimInterface(ptpInterface, true)) {
                    connection.close()
                    error("Could not claim USB PTP interface")
                }

                val activeTransport = UsbPtpTransport(
                    device = device,
                    connection = connection,
                    usbInterface = ptpInterface,
                    bulkOut = bulkOut,
                    bulkIn = bulkIn,
                    intrIn = intrIn
                )
                transport = activeTransport
                mainHandler.post {
                    if (isActive && transport === activeTransport) {
                        registerDetachReceiver(device)
                    }
                }

                usbMutex.withLock {
                    activeDeviceInfo = activeTransport.resetSessionAndOpen()
                    activeBrand = UsbPtpProtocol.detectBrand(
                        usbVendorId = device.vendorId,
                        vendorExtensionId = activeDeviceInfo.vendorExtensionId
                    )
                    activeStrategy = strategyForBrand(activeBrand)
                    activeStrategy.prepareSession(activeTransport, activeDeviceInfo)
                    // Refresh ops after vendor remote-mode activation (e.g. Canon EOS).
                    if (activeBrand == CameraPtpBrand.CANON) {
                        val refreshed = activeTransport.queryDeviceInfo()
                        if (refreshed.supportedOps.isNotEmpty()) {
                            activeDeviceInfo = refreshed
                        }
                    }
                    lastUsbActivityAtMs = System.currentTimeMillis()
                    isSessionReady = true
                }
                handshakeCompletedAtMs = System.currentTimeMillis()
                mainHandler.post(onReady)

                var consecutiveMisses = 0
                var lastLvError: Throwable? = null
                if (!activeStrategy.isLiveViewActive) {
                    drawStandbyBanner()
                }
                while (isActive) {
                    if (isCapturing) {
                        delay(40)
                        continue
                    }

                    if (isPreviewPaused || !activeStrategy.isLiveViewActive) {
                        if (findAttachedPtpDevice() == null) {
                            if (!isPreviewPaused) {
                                mainHandler.post {
                                    onError(IllegalStateException("${activeBrand.displayName} camera disconnected"))
                                }
                            }
                            break
                        }
                        val idleMs = System.currentTimeMillis() - lastUsbActivityAtMs
                        if (idleMs >= KEEP_ALIVE_INTERVAL_MS) {
                            val ok = usbMutex.withLock {
                                sendLightweightKeepAlive(activeTransport)
                            }
                            if (ok) {
                                lastUsbActivityAtMs = System.currentTimeMillis()
                            } else if (!isPreviewPaused) {
                                // Try one clean session recovery if camera timed out while plugged in.
                                val recovered = usbMutex.withLock {
                                    runCatching {
                                        activeTransport.clearPendingAndResetEndpoints()
                                        activeDeviceInfo = activeTransport.resetSessionAndOpen()
                                        activeStrategy.prepareSession(activeTransport, activeDeviceInfo)
                                        lastUsbActivityAtMs = System.currentTimeMillis()
                                    }.isSuccess
                                }
                                if (!recovered) {
                                    mainHandler.post {
                                        onError(IllegalStateException("Koneksi USB ${activeBrand.displayName} terputus"))
                                    }
                                    break
                                }
                            }
                        }
                        delay(400)
                        continue
                    }

                    val frameResult = usbMutex.withLock {
                        runCatching {
                            activeStrategy.fetchLiveViewJpeg(activeTransport, activeDeviceInfo)
                        }.onFailure { err ->
                            Log.w(TAG, "Transient Live View read error: ${err.message}")
                            activeTransport.clearPendingAndResetEndpoints()
                        }
                    }
                    val frameBytes = frameResult.getOrNull()
                    if (frameResult.isFailure) {
                        lastLvError = frameResult.exceptionOrNull()
                    } else if (frameBytes != null) {
                        lastUsbActivityAtMs = System.currentTimeMillis()
                    }

                    if (frameBytes != null) {
                        consecutiveMisses = 0
                        lastLvError = null
                        hasShownLiveViewFrame = true
                        val bmp = BitmapFactory.decodeByteArray(frameBytes, 0, frameBytes.size)
                        if (bmp != null) {
                            try {
                                drawPreviewBitmap(bmp)
                            } finally {
                                bmp.recycle()
                            }
                        }
                        delay(33)
                    } else {
                        consecutiveMisses++
                        if (!hasShownLiveViewFrame && consecutiveMisses == 6) {
                            drawStandbyBanner()
                        }
                        if (!activeStrategy.isLiveViewActive) {
                            lastLvError = null
                            drawStandbyBanner()
                            continue
                        }
                        if (consecutiveMisses > MAX_CONSECUTIVE_LV_MISSES) {
                            if (findAttachedPtpDevice() == null) {
                                mainHandler.post {
                                    onError(IllegalStateException("${activeBrand.displayName} camera disconnected"))
                                }
                                break
                            }
                            val lvErr = lastLvError
                            if (lvErr != null && !hasShownLiveViewFrame) {
                                mainHandler.post { onError(lvErr) }
                                break
                            }
                            consecutiveMisses = 0
                        }
                        delay(80)
                    }
                }
            } catch (t: Throwable) {
                if (isActive) {
                    Log.e(TAG, "USB PTP session/live-view failed", t)
                    mainHandler.post { onError(t) }
                }
            }
        }
    }

    private fun sendLightweightKeepAlive(t: UsbPtpTransport): Boolean {
        return runCatching {
            val opcode = when (activeBrand) {
                CameraPtpBrand.CANON ->
                    if (UsbPtpProtocol.OC_CANON_EOS_KEEP_DEVICE_ON in activeDeviceInfo.supportedOps) {
                        UsbPtpProtocol.OC_CANON_EOS_KEEP_DEVICE_ON
                    } else {
                        UsbPtpProtocol.OC_GET_DEVICE_INFO
                    }
                CameraPtpBrand.NIKON ->
                    if (UsbPtpProtocol.OC_NIKON_DEVICE_READY in activeDeviceInfo.supportedOps) {
                        UsbPtpProtocol.OC_NIKON_DEVICE_READY
                    } else {
                        UsbPtpProtocol.OC_GET_DEVICE_INFO
                    }
                else -> UsbPtpProtocol.OC_GET_DEVICE_INFO
            }
            val rc = t.getData(opcode, timeoutMs = 1500).responseCode
            rc == UsbPtpProtocol.RC_OK || rc == UsbPtpProtocol.RC_DEVICE_BUSY
        }.getOrDefault(false)
    }

    private fun strategyForBrand(brand: CameraPtpBrand): BrandPtpStrategy = when (brand) {
        CameraPtpBrand.SONY -> SonyPtpStrategy()
        CameraPtpBrand.CANON -> CanonEosPtpStrategy()
        CameraPtpBrand.NIKON -> NikonPtpStrategy()
        CameraPtpBrand.FUJIFILM -> FujifilmPtpStrategy()
        CameraPtpBrand.PANASONIC -> GenericPtpStrategy(isPanasonic = true)
        CameraPtpBrand.OLYMPUS -> GenericPtpStrategy(isOlympus = true)
        CameraPtpBrand.GENERIC_PTP -> GenericPtpStrategy()
    }

    private fun drawPreviewBitmap(bitmap: Bitmap) {
        val view = targetTextureView ?: return
        if (!isSurfaceAvailable || !view.isAvailable) return
        val canvas: Canvas = view.lockCanvas() ?: return
        try {
            val viewW = canvas.width.toFloat()
            val viewH = canvas.height.toFloat()
            if (viewW <= 0f || viewH <= 0f) return

            canvas.drawColor(Color.BLACK)
            val scale = max(viewW / bitmap.width.toFloat(), viewH / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val dx = (viewW - drawW) / 2f
            val dy = (viewH - drawH) / 2f

            val matrix = Matrix().apply {
                postScale(scale, scale)
                postTranslate(dx, dy)
                if (mirrorPreview) {
                    postScale(-1f, 1f, viewW / 2f, viewH / 2f)
                }
            }
            canvas.drawBitmap(bitmap, matrix, drawPaint)
        } finally {
            runCatching { view.unlockCanvasAndPost(canvas) }
        }
    }

    private fun drawStandbyBanner() {
        val view = targetTextureView ?: return
        if (!isSurfaceAvailable || !view.isAvailable) return
        val canvas: Canvas = view.lockCanvas() ?: return
        try {
            canvas.drawColor(Color.rgb(20, 22, 26))
            val cx = canvas.width / 2f
            val cy = canvas.height / 2f
            val title = activeDeviceInfo.model.ifBlank { activeBrand.displayName }
            textPaint.textSize = (canvas.width * 0.036f).coerceIn(24f, 40f)
            subTextPaint.textSize = (canvas.width * 0.025f).coerceIn(18f, 28f)
            canvas.drawText("$title terhubung (USB PTP)", cx, cy - 16f, textPaint)
            val subtitle = if (!activeStrategy.isLiveViewActive) {
                "Kamera siap memotret (tanpa Live View USB)"
            } else {
                "Memuat Live View kamera..."
            }
            canvas.drawText(subtitle, cx, cy + 26f, subTextPaint)
        } finally {
            runCatching { view.unlockCanvasAndPost(canvas) }
        }
    }

    private fun findPtpInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE) {
                var hasBulkIn = false
                var hasBulkOut = false
                for (e in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) hasBulkIn = true
                        if (ep.direction == UsbConstants.USB_DIR_OUT) hasBulkOut = true
                    }
                }
                if (hasBulkIn && hasBulkOut) return iface
            }
        }
        return null
    }

    /**
     * Sony Alpha / ZV-1 PC Remote (`0x054C`).
     */
    private class SonyPtpStrategy : BrandPtpStrategy {
        private var useGenericFallback = false
        private var liveViewSupported = true
        private var lvProbeFailures = 0
        private var cachedFocusMode: Int? = null
        private var halfPressPrepared = false

        override val isLiveViewActive: Boolean
            get() = liveViewSupported && !useGenericFallback

        override suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (UsbPtpProtocol.isSonyUsbLiveViewUnsupported(t.device.productId, deviceInfo.model)) {
                liveViewSupported = false
            }

            val c1 = t.getData(UsbPtpProtocol.OC_SONY_SDIO_CONNECT, 1, 0, 0)
            if (c1.responseCode != UsbPtpProtocol.RC_OK) {
                if (UsbPtpProtocol.OC_INITIATE_CAPTURE in deviceInfo.supportedOps) {
                    useGenericFallback = true
                    return
                }
                error("Kamera Sony belum dalam mode PC Remote (0x${c1.responseCode.toString(16)})")
            }

            val c2 = t.getData(UsbPtpProtocol.OC_SONY_SDIO_CONNECT, 2, 0, 0)
            check(c2.responseCode == UsbPtpProtocol.RC_OK) {
                "SDIOConnect step 2 failed: 0x${c2.responseCode.toString(16)}"
            }

            // libgphoto2 retries GetExtDeviceInfo briefly if the camera isn't ready right after step 2.
            var extInfo = SonyExtDeviceInfo(0, emptySet())
            repeat(5) {
                val res = t.getData(UsbPtpProtocol.OC_SONY_GET_EXT_DEVICE_INFO, 0x012C, 1)
                if (res.responseCode == UsbPtpProtocol.RC_OK && res.data != null && res.data.size >= 6) {
                    extInfo = UsbPtpProtocol.parseSonyExtDeviceInfo(res.data)
                    if (extInfo.extCodes.isNotEmpty()) return@repeat
                }
                delay(40)
            }

            val c3 = t.getData(UsbPtpProtocol.OC_SONY_SDIO_CONNECT, 3, 0, 0)
            check(c3.responseCode == UsbPtpProtocol.RC_OK) {
                "SDIOConnect step 3 failed: 0x${c3.responseCode.toString(16)}"
            }

            // Only send PriorityMode (0xD25A) when the camera firmware explicitly advertises it.
            if (UsbPtpProtocol.DPC_SONY_PRIORITY_MODE in extInfo.extCodes) {
                runCatching {
                    t.sendData(
                        opcode = UsbPtpProtocol.OC_SONY_SET_EXT_PROP_VALUE,
                        payload = UsbPtpProtocol.buildUint8Payload(1),
                        UsbPtpProtocol.DPC_SONY_PRIORITY_MODE
                    )
                }
            }
            delay(150)

            // Drain any leftover captured frame from camera RAM at connect time so shutter fires instantly.
            val props = runCatching { querySonyProps(t) }.getOrNull().orEmpty()
            cachedFocusMode = props[UsbPtpProtocol.DPC_FOCUS_MODE]
            if ((props[UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY] ?: 0) >= 0x8000) {
                runCatching {
                    val oi = t.getData(UsbPtpProtocol.OC_GET_OBJECT_INFO, UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE)
                    if (oi.responseCode == UsbPtpProtocol.RC_OK) {
                        t.getData(UsbPtpProtocol.OC_GET_OBJECT, UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE)
                    }
                }
            }
        }

        override suspend fun prepareShot(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (useGenericFallback || halfPressPrepared) return
            // Ensure camera RAM & event pipe are clear before locking focus for the next pose.
            drainRemainingSonyRam(t)
            while (t.pollInterruptEvent(timeoutMs = 5) != null) Unit
            val rc = t.sendData(
                UsbPtpProtocol.OC_SONY_CONTROL_DEVICE,
                UsbPtpProtocol.buildUint16Payload(2),
                UsbPtpProtocol.DPC_SONY_SHUTTER_HALF
            )
            if (rc == UsbPtpProtocol.RC_OK) {
                halfPressPrepared = true
            }
        }

        override suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray? {
            if (useGenericFallback || !liveViewSupported) return null

            // Strictly require GetObjectInfo(0xFFFFC002) == RC_OK before reading GetObject(0xFFFFC002);
            // older Sony Alpha bodies (e.g. a7R / a6000) stall USB if 0xFFFFC002 is read blindly.
            val infoRes = t.getData(
                UsbPtpProtocol.OC_GET_OBJECT_INFO,
                UsbPtpProtocol.SONY_HANDLE_LIVE_VIEW,
                timeoutMs = 1000
            )
            if (infoRes.responseCode != UsbPtpProtocol.RC_OK) {
                lvProbeFailures++
                if (infoRes.responseCode == UsbPtpProtocol.RC_OPERATION_NOT_SUPPORTED ||
                    lvProbeFailures >= 12
                ) {
                    liveViewSupported = false
                }
                return null
            }

            val objRes = t.getData(
                UsbPtpProtocol.OC_GET_OBJECT,
                UsbPtpProtocol.SONY_HANDLE_LIVE_VIEW,
                timeoutMs = 1500
            )
            if (objRes.responseCode != UsbPtpProtocol.RC_OK || objRes.data == null) return null
            lvProbeFailures = 0
            return UsbPtpProtocol.extractJpegFromPayload(objRes.data)
        }

        override suspend fun captureAndDownloadJpeg(
            t: UsbPtpTransport,
            deviceInfo: PtpDeviceInfo
        ): ByteArray {
            if (useGenericFallback) {
                return GenericPtpStrategy().captureAndDownloadJpeg(t, deviceInfo)
            }

            val wasHalfPressed = halfPressPrepared
            halfPressPrepared = false

            if (!wasHalfPressed) {
                drainRemainingSonyRam(t)
                while (t.pollInterruptEvent(timeoutMs = 5) != null) Unit
                t.sendData(
                    UsbPtpProtocol.OC_SONY_CONTROL_DEVICE,
                    UsbPtpProtocol.buildUint16Payload(2),
                    UsbPtpProtocol.DPC_SONY_SHUTTER_HALF
                )
                if (cachedFocusMode != 1) {
                    // Brief autofocus lock before pressing full shutter when no countdown pre-focus ran.
                    val focusDeadline = System.currentTimeMillis() + 500L
                    while (System.currentTimeMillis() < focusDeadline) {
                        val focusProps = querySonyProps(t)
                        val focusFound = focusProps[UsbPtpProtocol.DPC_SONY_FOCUS_FOUND] ?: 0
                        if (focusFound == 2 || focusFound == 3) break
                        delay(60)
                    }
                }
            }

            try {
                val fullDown = t.sendData(
                    UsbPtpProtocol.OC_SONY_CONTROL_DEVICE,
                    UsbPtpProtocol.buildUint16Payload(2),
                    UsbPtpProtocol.DPC_SONY_SHUTTER_FULL
                )
                check(fullDown == UsbPtpProtocol.RC_OK) {
                    "Sony shutter capture failed: 0x${fullDown.toString(16)}"
                }
                delay(70)
            } finally {
                releaseSonyShutter(t)
            }

            delay(80)

            var targetHandle: Int? = null
            val captureDeadline = System.currentTimeMillis() + CAPTURE_IMAGE_WAIT_MS
            while (System.currentTimeMillis() < captureDeadline) {
                val ev = t.pollInterruptEvent(timeoutMs = 5)
                if (ev?.code == UsbPtpProtocol.EC_SONY_OBJECT_ADDED) {
                    targetHandle = ev.param1
                    break
                }
                val props = querySonyProps(t)
                if ((props[UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY] ?: 0) >= 0x8000) {
                    targetHandle = UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE
                    break
                }
                delay(25)
            }

            val handle = targetHandle ?: error("Timed out waiting for Sony photo")
            val firstInfo = runCatching { t.getData(UsbPtpProtocol.OC_GET_OBJECT_INFO, handle) }.getOrNull()
            val firstFormat = firstInfo?.data?.let(UsbPtpProtocol::parseObjectInfoFormat) ?: 0
            val firstData = t.downloadObject(handle)
            var bestJpeg = UsbPtpProtocol.extractJpegFromPayload(firstData)

            // If camera is in RAW+JPEG and sent ARW first, look for the companion JPEG in RAM.
            val firstIsJpeg = firstFormat == 0 ||
                firstFormat == UsbPtpProtocol.OFC_EXIF_JPEG ||
                firstFormat == UsbPtpProtocol.OFC_JFIF
            if (!firstIsJpeg) {
                val postProps = runCatching { querySonyProps(t) }.getOrNull().orEmpty()
                if ((postProps[UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY] ?: 0) >= 0x8000) {
                    val secondInfo = runCatching {
                        t.getData(UsbPtpProtocol.OC_GET_OBJECT_INFO, UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE)
                    }.getOrNull()
                    val secondData = runCatching {
                        t.downloadObject(UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE)
                    }.getOrNull()
                    val secondJpeg = secondData?.let(UsbPtpProtocol::extractJpegFromPayload)
                    val secondFmt = secondInfo?.data?.let(UsbPtpProtocol::parseObjectInfoFormat) ?: 0
                    if (secondJpeg != null &&
                        (secondFmt == UsbPtpProtocol.OFC_EXIF_JPEG || secondFmt == UsbPtpProtocol.OFC_JFIF || bestJpeg == null)
                    ) {
                        bestJpeg = secondJpeg
                    }
                }
            }

            // Drain any leftover objects (e.g. companion RAW) so the next shot in a 3+ strip starts clean.
            drainRemainingSonyRam(t)

            return bestJpeg
                ?: error("Sony capture payload did not contain valid JPEG data")
        }

        private fun releaseSonyShutter(t: UsbPtpTransport) {
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_SONY_CONTROL_DEVICE,
                    UsbPtpProtocol.buildUint16Payload(1),
                    UsbPtpProtocol.DPC_SONY_SHUTTER_FULL
                )
            }
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_SONY_CONTROL_DEVICE,
                    UsbPtpProtocol.buildUint16Payload(1),
                    UsbPtpProtocol.DPC_SONY_SHUTTER_HALF
                )
            }
        }

        private suspend fun drainRemainingSonyRam(t: UsbPtpTransport) {
            repeat(3) {
                val props = runCatching { querySonyProps(t) }.getOrNull().orEmpty()
                if ((props[UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY] ?: 0) < 0x8000) return
                runCatching {
                    val oi = t.getData(
                        UsbPtpProtocol.OC_GET_OBJECT_INFO,
                        UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE,
                        timeoutMs = 1500
                    )
                    if (oi.responseCode == UsbPtpProtocol.RC_OK) {
                        t.getData(
                            UsbPtpProtocol.OC_GET_OBJECT,
                            UsbPtpProtocol.SONY_HANDLE_CAPTURED_IMAGE,
                            timeoutMs = 8000
                        )
                    }
                }
                delay(40)
            }
        }

        private fun querySonyProps(t: UsbPtpTransport): Map<Int, Int> {
            val res = t.getData(UsbPtpProtocol.OC_SONY_GET_ALL_EXT_PROP_INFO, timeoutMs = 2000)
            return res.data?.let(UsbPtpProtocol::parseSonyPropMap) ?: emptyMap()
        }
    }

    /**
     * Canon EOS DSLR & Mirrorless (`0x04A9`) plus PowerShot fallback.
     */
    private class CanonEosPtpStrategy : BrandPtpStrategy {
        private var evfConfigured = false
        private var useLegacyEvfParam = false
        private var evfNotReadyCount = 0
        private var powerShotViewfinderOn = false
        private var lastKeepAliveAtMs = 0L
        private var halfPressPrepared = false
        private var captureDestSummary = "none"

        override suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            halfPressPrepared = false
            useLegacyEvfParam = false
            evfNotReadyCount = 0
            captureDestSummary = "none"
            // Clear any stale Canon remote/event lock left from an earlier interrupted session (prevents stuck BUSY).
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_EVENT_MODE, 0, timeoutMs = 1000) }
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_REMOTE_MODE, 0, timeoutMs = 1000) }
            delay(80)
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_REMOTE_MODE, 1) }
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_EVENT_MODE, 1) }
            // Drain initial Canon event queue before enabling EVF (required on DIGIC 4 e.g. 550D).
            drainEosEvents(t)
            // Advertise host storage capacity and route captures to Host RAM (4) so photos
            // trigger RequestObjectTransfer immediately even without waiting on SD card writes.
            val hddRc = runCatching {
                t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_PC_HDD_CAPACITY, 0x0FFFFFFF, 0x1000, 1).responseCode
            }.getOrDefault(-1)
            runCatching {
                val rcHost = t.sendData(
                    UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                    UsbPtpProtocol.buildCanonEosSetPropPayload(
                        UsbPtpProtocol.DPC_CANON_EOS_CAPTURE_DESTINATION,
                        4
                    )
                )
                captureDestSummary = if (rcHost == UsbPtpProtocol.RC_OK) {
                    "4(ok),hdd=0x${hddRc.toString(16)}"
                } else {
                    val rcBoth = t.sendData(
                        UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                        UsbPtpProtocol.buildCanonEosSetPropPayload(
                            UsbPtpProtocol.DPC_CANON_EOS_CAPTURE_DESTINATION,
                            5
                        )
                    )
                    "4(0x${rcHost.toString(16)})/5(0x${rcBoth.toString(16)}),hdd=0x${hddRc.toString(16)}"
                }
            }
            enableEosLiveViewProps(t)
            evfConfigured = true
        }

        override suspend fun closeSession(t: UsbPtpTransport) {
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 2, timeoutMs = 600) }
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 1, timeoutMs = 600) }
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                    UsbPtpProtocol.buildCanonEosSetPropPayload(UsbPtpProtocol.DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 1),
                    timeoutMs = 800
                )
            }
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_EVENT_MODE, 0, timeoutMs = 800) }
            runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_SET_REMOTE_MODE, 0, timeoutMs = 800) }
        }

        override suspend fun prepareShot(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (halfPressPrepared) return
            if (UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON in deviceInfo.supportedOps) {
                val half = runCatching {
                    t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON, 1, 0)
                }.getOrNull()
                if (half?.responseCode == UsbPtpProtocol.RC_OK) {
                    halfPressPrepared = true
                }
            }
        }

        override suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray? {
            // Avoid polling EVF while half-press autofocus is locked right before shutter release.
            if (halfPressPrepared) return null

            if (UsbPtpProtocol.OC_CANON_EOS_GET_VIEWFINDER_DATA in deviceInfo.supportedOps ||
                deviceInfo.supportedOps.isEmpty()
            ) {
                keepAliveIfNeeded(t)
                // Drain EOS event buffer gently before fetching LV frames.
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_GET_EVENT, timeoutMs = 1200) }
                val res = if (useLegacyEvfParam) {
                    t.getData(
                        UsbPtpProtocol.OC_CANON_EOS_GET_VIEWFINDER_DATA,
                        0x00100000,
                        timeoutMs = 1500
                    )
                } else {
                    t.getData(
                        UsbPtpProtocol.OC_CANON_EOS_GET_VIEWFINDER_DATA,
                        0x00200000,
                        0,
                        0,
                        timeoutMs = 1500
                    )
                }
                if (res.responseCode == UsbPtpProtocol.RC_OK && res.data != null) {
                    evfNotReadyCount = 0
                    return UsbPtpProtocol.extractCanonEosViewFinderJpeg(res.data)
                }
                if (!useLegacyEvfParam && (
                        res.responseCode == UsbPtpProtocol.RC_PARAMETER_NOT_SUPPORTED ||
                            res.responseCode == UsbPtpProtocol.RC_OPERATION_NOT_SUPPORTED
                        )
                ) {
                    useLegacyEvfParam = true
                    return null
                }
                if (res.responseCode == UsbPtpProtocol.RC_CANON_EOS_NOT_READY ||
                    res.responseCode == UsbPtpProtocol.RC_DEVICE_BUSY
                ) {
                    evfNotReadyCount++
                    if (!useLegacyEvfParam && evfNotReadyCount >= 4) {
                        useLegacyEvfParam = true
                    }
                    if (!evfConfigured) {
                        enableEosLiveViewProps(t)
                        evfConfigured = true
                    }
                    return null
                }
            }

            // Canon PowerShot / IXUS fallback
            if (UsbPtpProtocol.OC_CANON_VIEWFINDER_ON in deviceInfo.supportedOps) {
                if (!powerShotViewfinderOn) {
                    runCatching { t.getData(UsbPtpProtocol.OC_CANON_VIEWFINDER_ON) }
                    powerShotViewfinderOn = true
                }
                val vf = t.getData(UsbPtpProtocol.OC_CANON_GET_VIEWFINDER_IMAGE, timeoutMs = 1500)
                if (vf.responseCode == UsbPtpProtocol.RC_OK && vf.data != null) {
                    return UsbPtpProtocol.extractJpegFromPayload(vf.data)
                }
            }
            return null
        }

        override suspend fun captureAndDownloadJpeg(
            t: UsbPtpTransport,
            deviceInfo: PtpDeviceInfo
        ): ByteArray {
            drainEosEvents(t)

            val handlesBefore = runCatching { t.getObjectHandles() }.getOrDefault(emptyList())
            val seenEventCodes = LinkedHashSet<Int>()
            val triggerTrace = mutableListOf<String>()
            var candidateEvent: CanonEosEvent? = null

            val wasHalfPressed = halfPressPrepared
            halfPressPrepared = false
            if (wasHalfPressed) {
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 1, timeoutMs = 800) }
            }

            // Stage 1: On bodies supporting legacy RemoteRelease (0x910F, e.g. DIGIC 4 550D), try it first.
            if (UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE in deviceInfo.supportedOps) {
                val rc = triggerCanonRemoteRelease(t)
                triggerTrace += "910F:0x${rc.toString(16)}"
                if (rc == UsbPtpProtocol.RC_OK) {
                    candidateEvent = waitForCanonCaptureEvent(
                        t = t,
                        handlesBefore = handlesBefore,
                        waitMs = 4_500L,
                        seenEventCodes = seenEventCodes
                    )
                }
            }

            // Stage 2: RemoteReleaseOn (0x9128) Immediate / Full-Press with AF bypass (3,1 / 2,1), then AF (2,0).
            if (candidateEvent == null &&
                UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON in deviceInfo.supportedOps
            ) {
                val rc = triggerCanonRemoteReleaseOn(t)
                triggerTrace += "9128:0x${rc.toString(16)}"
                if (rc == UsbPtpProtocol.RC_OK) {
                    candidateEvent = waitForCanonCaptureEvent(
                        t = t,
                        handlesBefore = handlesBefore,
                        waitMs = 4_500L,
                        seenEventCodes = seenEventCodes
                    )
                }
            }

            // Stage 3: Temporarily suspend PC Live View (EVF_OUTPUT_DEVICE=1) for older DIGIC 4 bodies
            // whose mirror/EVF lock prevents shutter release while streaming Live View.
            if (candidateEvent == null) {
                runCatching {
                    t.sendData(
                        UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                        UsbPtpProtocol.buildCanonEosSetPropPayload(
                            UsbPtpProtocol.DPC_CANON_EOS_EVF_OUTPUT_DEVICE,
                            1
                        )
                    )
                }
                delay(150)
                try {
                    val rc = when {
                        UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE in deviceInfo.supportedOps -> {
                            triggerCanonRemoteRelease(t).also {
                                triggerTrace += "evf1+910F:0x${it.toString(16)}"
                            }
                        }
                        UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON in deviceInfo.supportedOps -> {
                            triggerCanonRemoteReleaseOn(t).also {
                                triggerTrace += "evf1+9128:0x${it.toString(16)}"
                            }
                        }
                        else -> {
                            t.getData(UsbPtpProtocol.OC_INITIATE_CAPTURE, 0, 0, timeoutMs = 8000)
                                .responseCode.also { triggerTrace += "100E:0x${it.toString(16)}" }
                        }
                    }
                    if (rc == UsbPtpProtocol.RC_OK) {
                        candidateEvent = waitForCanonCaptureEvent(
                            t = t,
                            handlesBefore = handlesBefore,
                            waitMs = 5_500L,
                            seenEventCodes = seenEventCodes
                        )
                    }
                } finally {
                    enableEosLiveViewProps(t)
                }
            }

            val target = candidateEvent ?: run {
                val has9128 = UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON in deviceInfo.supportedOps
                val has910F = UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE in deviceInfo.supportedOps
                val evList = if (seenEventCodes.isEmpty()) {
                    "none"
                } else {
                    seenEventCodes.take(8).joinToString(",") { "0x${it.toString(16)}" }
                }
                error(
                    "Timed out waiting for Canon EOS photo " +
                        "[ops=${if (has9128) "9128" else "-"}/${if (has910F) "910F" else "-"}, " +
                        "try=${triggerTrace.joinToString("+")}, dest=$captureDestSummary, ev=$evList]"
                )
            }
            val handle = target.handle!!

            val partialOpcode = when {
                UsbPtpProtocol.OC_GET_PARTIAL_OBJECT in deviceInfo.supportedOps ->
                    UsbPtpProtocol.OC_GET_PARTIAL_OBJECT
                UsbPtpProtocol.OC_CANON_EOS_GET_PARTIAL_OBJECT in deviceInfo.supportedOps ->
                    UsbPtpProtocol.OC_CANON_EOS_GET_PARTIAL_OBJECT
                else -> null
            }

            val payload = t.downloadObject(handle = handle, partialOpcode = partialOpcode, timeoutMs = 15_000)
            if (target.isTransferRequest) {
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_TRANSFER_COMPLETE, handle) }
            }
            drainEosEvents(t)
            return UsbPtpProtocol.extractJpegFromPayload(payload)
                ?: error("Canon EOS photo did not contain a valid JPEG (pastikan kamera memotret JPEG atau RAW+JPEG)")
        }

        private suspend fun triggerCanonRemoteRelease(t: UsbPtpTransport): Int {
            var relRc = 0
            for (attempt in 0 until 6) {
                val rel = t.getData(
                    UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE,
                    timeoutMs = 8000
                )
                relRc = rel.responseCode
                if (relRc != UsbPtpProtocol.RC_DEVICE_BUSY) break
                delay(150)
            }
            return relRc
        }

        private suspend fun triggerCanonRemoteReleaseOn(t: UsbPtpTransport): Int {
            var lastRc = 0
            try {
                // Stage 1 half-press with AF bypass (1) so dark/MF lenses don't block shutter.
                val half = t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON, 1, 1)
                if (half.responseCode != UsbPtpProtocol.RC_OK) {
                    t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON, 1, 0)
                }
                delay(90)

                // Try Immediate (3,1) and Full (2,1) with AF bypass, falling back to AF (2,0).
                val candidates = listOf(
                    3 to 1,
                    2 to 1,
                    2 to 0
                )
                for (attempt in 0 until 3) {
                    for ((stage, afFlag) in candidates) {
                        val res = t.getData(
                            UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_ON,
                            stage,
                            afFlag,
                            timeoutMs = 8000
                        )
                        lastRc = res.responseCode
                        if (lastRc == UsbPtpProtocol.RC_OK) {
                            delay(150)
                            return lastRc
                        }
                    }
                    if (lastRc != UsbPtpProtocol.RC_DEVICE_BUSY) break
                    delay(150)
                }
                return lastRc
            } finally {
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 3) }
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 2) }
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_REMOTE_RELEASE_OFF, 1) }
            }
        }

        private suspend fun waitForCanonCaptureEvent(
            t: UsbPtpTransport,
            handlesBefore: List<Int>,
            waitMs: Long,
            seenEventCodes: MutableSet<Int>
        ): CanonEosEvent? {
            val startAt = System.currentTimeMillis()
            val deadline = startAt + waitMs
            var lastHandleCheckAtMs = 0L
            var lastEventError: Throwable? = null
            var consecutiveEventErrors = 0

            while (System.currentTimeMillis() < deadline) {
                val evResult = runCatching {
                    t.getData(UsbPtpProtocol.OC_CANON_EOS_GET_EVENT, timeoutMs = 3500)
                }
                if (evResult.isFailure) {
                    lastEventError = evResult.exceptionOrNull()
                    consecutiveEventErrors++
                    t.clearPendingAndResetEndpoints()
                    if (consecutiveEventErrors >= 4) {
                        throw (lastEventError ?: IllegalStateException("Canon EOS GetEvent failed"))
                    }
                    delay(150)
                    continue
                }
                consecutiveEventErrors = 0
                val evBytes = evResult.getOrNull()?.data
                if (evBytes != null) {
                    UsbPtpProtocol.extractCanonEosEventCodes(evBytes).forEach { seenEventCodes.add(it) }
                    val parsed = UsbPtpProtocol.parseCanonEosEvents(evBytes)
                        .filter { it.handle != null && it.objectFormat != UsbPtpProtocol.OFC_ASSOCIATION }
                    val hit = parsed.firstOrNull {
                        it.objectFormat == UsbPtpProtocol.OFC_EXIF_JPEG ||
                            it.objectFormat == UsbPtpProtocol.OFC_JFIF
                    } ?: parsed.firstOrNull()
                    if (hit != null) return hit
                }
                val intEv = t.pollInterruptEvent()
                if (intEv?.code == UsbPtpProtocol.EC_OBJECT_ADDED && !t.isFolderObject(intEv.param1)) {
                    return CanonEosEvent(
                        code = intEv.code,
                        handle = intEv.param1,
                        objectFormat = UsbPtpProtocol.OFC_EXIF_JPEG
                    )
                }
                val now = System.currentTimeMillis()
                if (now - startAt >= 1_500L && now - lastHandleCheckAtMs >= 600L) {
                    lastHandleCheckAtMs = now
                    val newHandles = runCatching {
                        UsbPtpProtocol.findNewHandles(handlesBefore, t.getObjectHandles())
                            .filterNot { t.isFolderObject(it) }
                    }.getOrDefault(emptyList())
                    if (newHandles.isNotEmpty()) {
                        val h = newHandles.firstOrNull { t.isJpegObject(it) } ?: newHandles.first()
                        return CanonEosEvent(
                            code = UsbPtpProtocol.EC_CANON_EOS_OBJECT_ADDED_EX,
                            handle = h,
                            objectFormat = UsbPtpProtocol.OFC_EXIF_JPEG
                        )
                    }
                }
                keepAliveIfNeeded(t)
                delay(70)
            }
            return null
        }

        private fun enableEosLiveViewProps(t: UsbPtpTransport) {
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                    UsbPtpProtocol.buildCanonEosSetPropPayload(UsbPtpProtocol.DPC_CANON_EOS_EVF_MODE, 1)
                )
            }
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                    UsbPtpProtocol.buildCanonEosSetPropPayload(UsbPtpProtocol.DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 2)
                )
            }
        }

        private suspend fun drainEosEvents(t: UsbPtpTransport) {
            repeat(5) {
                val res = runCatching {
                    t.getData(UsbPtpProtocol.OC_CANON_EOS_GET_EVENT, timeoutMs = 2500)
                }.getOrElse {
                    t.clearPendingAndResetEndpoints()
                    delay(80)
                    return
                }
                val data = res.data ?: return
                if (data.size <= 16) return
            }
        }

        private fun keepAliveIfNeeded(t: UsbPtpTransport) {
            val now = System.currentTimeMillis()
            if (now - lastKeepAliveAtMs > 10_000L) {
                lastKeepAliveAtMs = now
                runCatching { t.getData(UsbPtpProtocol.OC_CANON_EOS_KEEP_DEVICE_ON, timeoutMs = 1000) }
            }
        }
    }

    /**
     * Nikon DSLR & Z-series Mirrorless (`0x04B0`).
     */
    private class NikonPtpStrategy : BrandPtpStrategy {
        private var liveViewStarted = false
        private var skippedFirstFrame = false

        override suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (UsbPtpProtocol.OC_NIKON_CHANGE_CAMERA_MODE in deviceInfo.supportedOps) {
                runCatching { t.getData(UsbPtpProtocol.OC_NIKON_CHANGE_CAMERA_MODE, 1) }
            }
            runCatching {
                t.sendData(
                    UsbPtpProtocol.OC_SET_DEVICE_PROP_VALUE,
                    UsbPtpProtocol.buildUint8Payload(1),
                    UsbPtpProtocol.DPC_NIKON_RECORDING_MEDIA
                )
            }
            startLiveViewIfSupported(t, deviceInfo)
        }

        override suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray? {
            if (UsbPtpProtocol.OC_NIKON_GET_LIVE_VIEW_IMG !in deviceInfo.supportedOps) return null
            if (!liveViewStarted) {
                startLiveViewIfSupported(t, deviceInfo)
            }
            val res = t.getData(UsbPtpProtocol.OC_NIKON_GET_LIVE_VIEW_IMG, timeoutMs = 1500)
            if (res.responseCode == UsbPtpProtocol.RC_DEVICE_BUSY ||
                res.responseCode == UsbPtpProtocol.RC_NIKON_INVALID_STATUS
            ) {
                return null
            }
            if (res.responseCode != UsbPtpProtocol.RC_OK || res.data == null) return null
            val jpeg = UsbPtpProtocol.extractJpegFromPayload(res.data) ?: return null
            // Coolpix/older Nikon bodies occasionally send a corrupt first LV frame.
            if (!skippedFirstFrame) {
                skippedFirstFrame = true
                if (jpeg.size < 1024) return null
            }
            return jpeg
        }

        override suspend fun captureAndDownloadJpeg(
            t: UsbPtpTransport,
            deviceInfo: PtpDeviceInfo
        ): ByteArray {
            val handlesBefore = t.getObjectHandles()

            // Trigger Nikon capture via newest supported vendor opcode down to standard PTP.
            val captureRc = triggerNikonCapture(t, deviceInfo)
            check(captureRc == UsbPtpProtocol.RC_OK) {
                "Nikon capture failed: 0x${captureRc.toString(16)}"
            }

            waitNikonReady(t, deviceInfo)

            var capturedHandle: Int? = null
            var isSdramObject = false
            val deadline = System.currentTimeMillis() + CAPTURE_IMAGE_WAIT_MS
            while (System.currentTimeMillis() < deadline && capturedHandle == null) {
                if (UsbPtpProtocol.OC_NIKON_GET_EVENT in deviceInfo.supportedOps) {
                    val evRes = t.getData(UsbPtpProtocol.OC_NIKON_GET_EVENT, timeoutMs = 1500)
                    val events = evRes.data?.let(UsbPtpProtocol::parseNikonEvents).orEmpty()
                    for (ev in events) {
                        when (ev.code) {
                            UsbPtpProtocol.EC_NIKON_OBJECT_ADDED_IN_SDRAM -> {
                                capturedHandle = if (ev.param1 != 0) ev.param1 else UsbPtpProtocol.NIKON_HANDLE_SDRAM_FALLBACK
                                isSdramObject = true
                                break
                            }

                            UsbPtpProtocol.EC_OBJECT_ADDED -> {
                                if (!t.isFolderObject(ev.param1)) {
                                    capturedHandle = ev.param1
                                    break
                                }
                            }
                        }
                    }
                    if (capturedHandle != null) break
                } else {
                    val intEv = t.pollInterruptEvent()
                    if (intEv?.code == UsbPtpProtocol.EC_NIKON_OBJECT_ADDED_IN_SDRAM) {
                        capturedHandle = if (intEv.param1 != 0) intEv.param1 else UsbPtpProtocol.NIKON_HANDLE_SDRAM_FALLBACK
                        isSdramObject = true
                        break
                    } else if (intEv?.code == UsbPtpProtocol.EC_OBJECT_ADDED && !t.isFolderObject(intEv.param1)) {
                        capturedHandle = intEv.param1
                        break
                    }
                }

                // Fallback handle diff in case camera saved to SD card silently.
                val newHandles = UsbPtpProtocol.findNewHandles(handlesBefore, t.getObjectHandles())
                    .filterNot { t.isFolderObject(it) }
                if (newHandles.isNotEmpty()) {
                    capturedHandle = newHandles.firstOrNull { t.isJpegObject(it) } ?: newHandles.first()
                    break
                }
                delay(70)
            }

            val handle = capturedHandle ?: error("Timed out waiting for Nikon photo")
            val rawData = t.downloadObject(handle, timeoutMs = 15_000)

            if (isSdramObject || handle == UsbPtpProtocol.NIKON_HANDLE_SDRAM_FALLBACK) {
                runCatching { t.getData(UsbPtpProtocol.OC_DELETE_OBJECT, handle, 0) }
            }

            if (liveViewStarted) {
                startLiveViewIfSupported(t, deviceInfo)
            }

            return UsbPtpProtocol.extractJpegFromPayload(rawData)
                ?: error("Nikon photo did not contain valid JPEG data")
        }

        private suspend fun startLiveViewIfSupported(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (UsbPtpProtocol.OC_NIKON_START_LIVE_VIEW !in deviceInfo.supportedOps) return
            val rc = t.getData(UsbPtpProtocol.OC_NIKON_START_LIVE_VIEW).responseCode
            if (rc == UsbPtpProtocol.RC_OK || rc == UsbPtpProtocol.RC_DEVICE_BUSY) {
                waitNikonReady(t, deviceInfo)
                liveViewStarted = true
            }
        }

        private suspend fun triggerNikonCapture(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): Int {
            repeat(15) {
                val rc = when {
                    UsbPtpProtocol.OC_NIKON_INITIATE_CAPTURE_REC_IN_MEDIA in deviceInfo.supportedOps -> {
                        val twoArg = t.getData(
                            UsbPtpProtocol.OC_NIKON_INITIATE_CAPTURE_REC_IN_MEDIA,
                            0xFFFFFFFE.toInt(),
                            1
                        ).responseCode
                        when (twoArg) {
                            UsbPtpProtocol.RC_PARAMETER_NOT_SUPPORTED ->
                                t.getData(UsbPtpProtocol.OC_NIKON_INITIATE_CAPTURE_REC_IN_MEDIA).responseCode
                            UsbPtpProtocol.RC_NIKON_INVALID_STATUS ->
                                t.getData(
                                    UsbPtpProtocol.OC_NIKON_INITIATE_CAPTURE_REC_IN_MEDIA,
                                    0xFFFFFFFF.toInt(),
                                    1
                                ).responseCode
                            else -> twoArg
                        }
                    }

                    UsbPtpProtocol.OC_NIKON_CAPTURE_SDRAM in deviceInfo.supportedOps ->
                        t.getData(UsbPtpProtocol.OC_NIKON_CAPTURE_SDRAM, 0xFFFFFFFF.toInt()).responseCode

                    else -> t.getData(UsbPtpProtocol.OC_INITIATE_CAPTURE, 0, 0).responseCode
                }

                if (rc != UsbPtpProtocol.RC_DEVICE_BUSY && rc != UsbPtpProtocol.RC_NIKON_INVALID_STATUS) {
                    return rc
                }
                delay(120)
            }
            return UsbPtpProtocol.RC_DEVICE_BUSY
        }

        private suspend fun waitNikonReady(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (UsbPtpProtocol.OC_NIKON_DEVICE_READY !in deviceInfo.supportedOps) return
            repeat(40) {
                val rc = t.getData(UsbPtpProtocol.OC_NIKON_DEVICE_READY, timeoutMs = 1500).responseCode
                if (rc == UsbPtpProtocol.RC_OK) return
                delay(80)
            }
        }
    }

    /**
     * Fujifilm X / GFX USB Tether (`0x04CB`).
     */
    private class FujifilmPtpStrategy : BrandPtpStrategy {
        private var openCaptureActive = false

        override suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (UsbPtpProtocol.OC_INITIATE_OPEN_CAPTURE in deviceInfo.supportedOps) {
                val rc = t.getData(UsbPtpProtocol.OC_INITIATE_OPEN_CAPTURE, 0, 0).responseCode
                openCaptureActive = (rc == UsbPtpProtocol.RC_OK)
            }
        }

        override suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray? {
            if (UsbPtpProtocol.OC_FUJI_GET_CAPTURE_PREVIEW in deviceInfo.supportedOps) {
                val res = t.getData(UsbPtpProtocol.OC_FUJI_GET_CAPTURE_PREVIEW, timeoutMs = 1500)
                if (res.responseCode == UsbPtpProtocol.RC_OK && res.data != null) {
                    return UsbPtpProtocol.extractJpegFromPayload(res.data)
                }
            }

            if (openCaptureActive) {
                val info = t.getData(
                    UsbPtpProtocol.OC_GET_OBJECT_INFO,
                    UsbPtpProtocol.FUJI_HANDLE_LIVE_VIEW,
                    timeoutMs = 1000
                )
                if (info.responseCode != UsbPtpProtocol.RC_OK) return null
                val obj = t.getData(
                    UsbPtpProtocol.OC_GET_OBJECT,
                    UsbPtpProtocol.FUJI_HANDLE_LIVE_VIEW,
                    timeoutMs = 1500
                )
                if (obj.responseCode == UsbPtpProtocol.RC_OK && obj.data != null) {
                    runCatching { t.getData(UsbPtpProtocol.OC_DELETE_OBJECT, UsbPtpProtocol.FUJI_HANDLE_LIVE_VIEW, 0) }
                    return UsbPtpProtocol.extractJpegFromPayload(obj.data)
                }
            }
            return null
        }

        override suspend fun captureAndDownloadJpeg(
            t: UsbPtpTransport,
            deviceInfo: PtpDeviceInfo
        ): ByteArray {
            val handlesBefore = t.getObjectHandles()
            val init = t.getData(UsbPtpProtocol.OC_INITIATE_CAPTURE, 0, 0)
            check(init.responseCode == UsbPtpProtocol.RC_OK) {
                "Fujifilm capture failed: 0x${init.responseCode.toString(16)}"
            }
            return waitForNewHandleAndDownload(t, handlesBefore)
        }
    }

    /**
     * Generic USB Still Image Class (`USB_CLASS_STILL_IMAGE`) fallback, with vendor
     * live-view & trigger hooks for Panasonic Lumix (`0x04DA`), Olympus (`0x07B4`),
     * Pentax, Leica, and standard PTP cameras.
     */
    private class GenericPtpStrategy(
        private val isPanasonic: Boolean = false,
        private val isOlympus: Boolean = false
    ) : BrandPtpStrategy {
        private var lvEnabled = false

        override suspend fun prepareSession(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo) {
            if (isPanasonic && UsbPtpProtocol.OC_PANASONIC_LIVEVIEW in deviceInfo.supportedOps) {
                val rc = t.getData(UsbPtpProtocol.OC_PANASONIC_LIVEVIEW, 0x0D000010).responseCode
                lvEnabled = (rc == UsbPtpProtocol.RC_OK)
            }
            if (isOlympus && UsbPtpProtocol.OC_OLYMPUS_SET_CAMERA_CONTROL_MODE in deviceInfo.supportedOps) {
                runCatching { t.getData(UsbPtpProtocol.OC_OLYMPUS_SET_CAMERA_CONTROL_MODE, 1) }
            }
        }

        override suspend fun fetchLiveViewJpeg(t: UsbPtpTransport, deviceInfo: PtpDeviceInfo): ByteArray? {
            if (isPanasonic && UsbPtpProtocol.OC_PANASONIC_LIVEVIEW_IMAGE in deviceInfo.supportedOps) {
                if (!lvEnabled && UsbPtpProtocol.OC_PANASONIC_LIVEVIEW in deviceInfo.supportedOps) {
                    val rc = t.getData(UsbPtpProtocol.OC_PANASONIC_LIVEVIEW, 0x0D000010).responseCode
                    lvEnabled = (rc == UsbPtpProtocol.RC_OK)
                }
                val res = t.getData(UsbPtpProtocol.OC_PANASONIC_LIVEVIEW_IMAGE, timeoutMs = 1500)
                if (res.responseCode == UsbPtpProtocol.RC_OK && res.data != null) {
                    return UsbPtpProtocol.extractJpegFromPayload(res.data)
                }
            }

            if (isOlympus && UsbPtpProtocol.OC_OLYMPUS_GET_LIVE_VIEW_IMAGE in deviceInfo.supportedOps) {
                val res = t.getData(UsbPtpProtocol.OC_OLYMPUS_GET_LIVE_VIEW_IMAGE, timeoutMs = 1500)
                if (res.responseCode == UsbPtpProtocol.RC_OK && res.data != null) {
                    return UsbPtpProtocol.extractJpegFromPayload(res.data)
                }
            }
            return null
        }

        override suspend fun captureAndDownloadJpeg(
            t: UsbPtpTransport,
            deviceInfo: PtpDeviceInfo
        ): ByteArray {
            val handlesBefore = t.getObjectHandles()

            val triggerRc = when {
                isPanasonic && UsbPtpProtocol.OC_PANASONIC_INITIATE_CAPTURE in deviceInfo.supportedOps ->
                    t.getData(UsbPtpProtocol.OC_PANASONIC_INITIATE_CAPTURE, 0x03000011).responseCode
                isOlympus && UsbPtpProtocol.OC_OLYMPUS_OMD_CAPTURE in deviceInfo.supportedOps ->
                    t.getData(UsbPtpProtocol.OC_OLYMPUS_OMD_CAPTURE, 1).responseCode
                isOlympus && UsbPtpProtocol.OC_OLYMPUS_CAPTURE in deviceInfo.supportedOps ->
                    t.getData(UsbPtpProtocol.OC_OLYMPUS_CAPTURE, 0).responseCode
                else ->
                    t.getData(UsbPtpProtocol.OC_INITIATE_CAPTURE, 0, 0).responseCode
            }

            check(triggerRc == UsbPtpProtocol.RC_OK) {
                "PTP capture failed: 0x${triggerRc.toString(16)}"
            }
            return waitForNewHandleAndDownload(t, handlesBefore)
        }
    }

    private companion object {
        const val TAG = "UsbPtpCameraManager"
        const val ACTION_USB_PERMISSION = "com.photobooth.app.PTP_USB_PERMISSION"
        const val STARTUP_CAPTURE_SETTLE_MS = 2_500L
        const val CAPTURE_IMAGE_WAIT_MS = 12_000L
        const val KEEP_ALIVE_INTERVAL_MS = 8_000L
        const val MAX_CONSECUTIVE_LV_MISSES = 40
        private val SONY_STARTUP_SETTLE_MODELS = setOf(
            "ZV-1", "ZV-E10", "DSC-RX100M7", "DSC-RX0M2",
            "ILCE-7RM4", "ILCE-7RM4A", "ILCE-7M3", "ILCE-7SM3",
            "ILCE-7M4", "ILCE-7M5", "ILCE-9M2", "ILCE-1", "ILCE-7C"
        )

        suspend fun waitForNewHandleAndDownload(
            t: UsbPtpTransport,
            handlesBefore: List<Int>
        ): ByteArray {
            var targetHandle: Int? = null
            val deadline = System.currentTimeMillis() + CAPTURE_IMAGE_WAIT_MS
            while (System.currentTimeMillis() < deadline && targetHandle == null) {
                val intEv = t.pollInterruptEvent()
                if (intEv?.code == UsbPtpProtocol.EC_OBJECT_ADDED && !t.isFolderObject(intEv.param1)) {
                    targetHandle = intEv.param1
                    break
                }

                val newHandles = UsbPtpProtocol.findNewHandles(handlesBefore, t.getObjectHandles())
                    .filterNot { t.isFolderObject(it) }
                if (newHandles.isNotEmpty()) {
                    targetHandle = newHandles.firstOrNull { t.isJpegObject(it) } ?: newHandles.first()
                    break
                }
                delay(80)
            }

            val handle = targetHandle ?: error("Timed out waiting for camera to save captured photo")
            val rawData = t.downloadObject(handle, timeoutMs = 15_000)
            return UsbPtpProtocol.extractJpegFromPayload(rawData)
                ?: error("Captured camera payload did not contain valid JPEG data")
        }
    }
}
