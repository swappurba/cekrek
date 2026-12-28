package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import com.photobooth.photobooth.domain.model.Lut3D
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.util.AnimatedGifEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max

/**
 * Renders captured frames with the chosen template overlay, filter/LUT, brightness, stickers,
 * and optional event footer into an animated GIF89a file on Dispatchers.Default.
 */
class ComposeGifUseCase(
    private val composePhotoUseCase: ComposePhotoUseCase
) {

    suspend fun compose(
        photoFiles: List<File>,
        template: Template,
        overlayStreamProvider: () -> InputStream,
        outputFile: File,
        mirrorHorizontally: Boolean,
        filter: PhotoFilter = PhotoFilter.NONE,
        lut: Lut3D? = null,
        lutIntensity: Float = 1f,
        brightnessOffset: Float = 0f,
        eventFooterText: String = "",
        stickers: List<PlacedSticker> = emptyList(),
        stickerStreamProvider: ((StickerAsset) -> InputStream)? = null,
        customStickerStreamProvider: ((String) -> InputStream)? = null
    ): Result<File> = withContext(Dispatchers.Default) {
        runCatching {
            require(photoFiles.isNotEmpty()) { "At least one frame is required for GIF" }

            // Scale frames so longest side is 720px for smooth encoding and fast sharing.
            val longestSide = max(template.canvasWidth, template.canvasHeight).toFloat()
            val gifScale = (MAX_GIF_DIMENSION / longestSide).coerceAtMost(1f)

            outputFile.parentFile?.mkdirs()
            val encoder = AnimatedGifEncoder().apply {
                setRepeat(0)
                setDelay(FRAME_DELAY_MS)
            }

            FileOutputStream(outputFile).use { fos ->
                check(encoder.start(fos)) { "Failed to start GIF encoder" }
                photoFiles.forEach { frameFile ->
                    val frameBitmap = composePhotoUseCase.renderBitmap(
                        photoFiles = listOf(frameFile),
                        template = template,
                        overlayStreamProvider = overlayStreamProvider,
                        scale = gifScale,
                        mirrorHorizontally = mirrorHorizontally,
                        filter = filter,
                        lut = lut,
                        lutIntensity = lutIntensity,
                        brightnessOffset = brightnessOffset,
                        eventFooterText = eventFooterText,
                        stickers = stickers,
                        stickerStreamProvider = stickerStreamProvider,
                        customStickerStreamProvider = customStickerStreamProvider
                    )
                    try {
                        check(encoder.addFrame(frameBitmap)) { "Failed to encode GIF frame" }
                    } finally {
                        frameBitmap.recycle()
                    }
                }
                check(encoder.finish()) { "Failed to finalize GIF file" }
            }
            outputFile
        }
    }

    /**
     * Renders a full-frame animated GIF companion from multi-shot sessions (e.g. Strip mode)
     * without repeating multi-slot strip frames inside each individual animation frame.
     */
    suspend fun composeCompanionGif(
        photoFiles: List<File>,
        orientation: TemplateOrientation,
        outputFile: File,
        mirrorHorizontally: Boolean,
        filter: PhotoFilter = PhotoFilter.NONE,
        lut: Lut3D? = null,
        lutIntensity: Float = 1f,
        brightnessOffset: Float = 0f,
        eventFooterText: String = "",
        stickers: List<PlacedSticker> = emptyList(),
        stickerStreamProvider: ((StickerAsset) -> InputStream)? = null,
        customStickerStreamProvider: ((String) -> InputStream)? = null
    ): Result<File> {
        val (w, h) = when (orientation) {
            TemplateOrientation.PORTRAIT -> 1200 to 1800
            TemplateOrientation.LANDSCAPE -> 1800 to 1200
        }
        val singleFrameTemplate = Template(
            id = "companion-gif",
            name = "Companion GIF",
            orientation = orientation,
            canvasWidth = w,
            canvasHeight = h,
            overlayFile = "transparent.png",
            slots = listOf(TemplateSlot(x = 0, y = 0, width = w, height = h)),
            assetPath = "",
            isBundled = true
        )
        val transparentOverlayBytes = createTransparentOverlayPngBytes()
        return compose(
            photoFiles = photoFiles,
            template = singleFrameTemplate,
            overlayStreamProvider = { ByteArrayInputStream(transparentOverlayBytes) },
            outputFile = outputFile,
            mirrorHorizontally = mirrorHorizontally,
            filter = filter,
            lut = lut,
            lutIntensity = lutIntensity,
            brightnessOffset = brightnessOffset,
            eventFooterText = eventFooterText,
            stickers = stickers,
            stickerStreamProvider = stickerStreamProvider,
            customStickerStreamProvider = customStickerStreamProvider
        )
    }

    companion object {
        private const val MAX_GIF_DIMENSION = 720f
        private const val FRAME_DELAY_MS = 450

        fun createTransparentOverlayPngBytes(): ByteArray {
            return ByteArrayOutputStream().use { baos ->
                val emptyBmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                try {
                    emptyBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                } finally {
                    emptyBmp.recycle()
                }
                baos.toByteArray()
            }
        }
    }
}
