package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import com.photobooth.photobooth.domain.model.Lut3D
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.util.LutApplier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composes captured photo(s) beneath a transparent PNG template overlay on a background
 * thread, applying center-fill cropping, optional color filter/3D LUT, brightness offset,
 * stickers per slot, and optional dynamic event footer watermark, then exporting JPEG at quality 95.
 */
class ComposePhotoUseCase {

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
            val scale = computeOutputScale(template)
            val resultBitmap = renderBitmap(
                photoFiles = photoFiles,
                template = template,
                overlayStreamProvider = overlayStreamProvider,
                scale = scale,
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
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { fos ->
                    val written = resultBitmap.compress(
                        Bitmap.CompressFormat.JPEG,
                        OUTPUT_JPEG_QUALITY,
                        fos
                    )
                    check(written) { "Failed to encode composed JPEG" }
                }
                outputFile
            } finally {
                resultBitmap.recycle()
            }
        }
    }

    /**
     * Renders photos + filter/LUT + brightness + stickers + template overlay + event footer into
     * an ARGB Bitmap. Shared by still JPEG composition, animated GIFs, and MP4 Boomerangs.
     */
    internal fun renderBitmap(
        photoFiles: List<File>,
        template: Template,
        overlayStreamProvider: () -> InputStream,
        scale: Float,
        mirrorHorizontally: Boolean,
        filter: PhotoFilter = PhotoFilter.NONE,
        lut: Lut3D? = null,
        lutIntensity: Float = 1f,
        brightnessOffset: Float = 0f,
        eventFooterText: String = "",
        stickers: List<PlacedSticker> = emptyList(),
        stickerStreamProvider: ((StickerAsset) -> InputStream)? = null,
        customStickerStreamProvider: ((String) -> InputStream)? = null
    ): Bitmap {
        require(photoFiles.isNotEmpty()) { "At least one captured photo is required" }

        val targetWidth = (template.canvasWidth * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (template.canvasHeight * scale).roundToInt().coerceAtLeast(1)

        val resultBitmap = Bitmap.createBitmap(
            targetWidth,
            targetHeight,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(resultBitmap)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // When a LUT is active, LutApplier handles both LUT blending and brightnessOffset in one pass.
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            val baseMatrix = filter.toColorMatrix()
            val needsBrightness = lut == null && abs(brightnessOffset) > 0.5f
            if (baseMatrix != null || needsBrightness) {
                val combined = ColorMatrix()
                if (baseMatrix != null) {
                    combined.postConcat(baseMatrix)
                }
                if (needsBrightness) {
                    combined.postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                1f, 0f, 0f, 0f, brightnessOffset,
                                0f, 1f, 0f, 0f, brightnessOffset,
                                0f, 0f, 1f, 0f, brightnessOffset,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                colorFilter = ColorMatrixColorFilter(combined)
            }
        }

        val decodedStickers = mutableMapOf<String, Bitmap>()
        try {
            if (stickers.isNotEmpty()) {
                stickers.distinctBy { it.resolvedSourceUri() }.forEach { placed ->
                    val key = placed.resolvedSourceUri()
                    val bmp = runCatching {
                        val stream = when {
                            placed.asset != null && stickerStreamProvider != null ->
                                stickerStreamProvider(placed.asset)
                            key.isNotBlank() && customStickerStreamProvider != null ->
                                customStickerStreamProvider(key)
                            else -> null
                        }
                        stream?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    if (bmp != null) {
                        decodedStickers[key] = bmp
                    }
                }
            }

            // Draw each photo underneath the overlay, center-fill cropped to its slot.
            template.slots.forEachIndexed { index, slot ->
                val photoFile = photoFiles.getOrElse(index) { photoFiles.last() }
                val scaledSlotLeft = (slot.x * scale).roundToInt()
                val scaledSlotTop = (slot.y * scale).roundToInt()
                val scaledSlotWidth = (slot.width * scale).roundToInt().coerceAtLeast(1)
                val scaledSlotHeight = (slot.height * scale).roundToInt().coerceAtLeast(1)

                val decodedPhoto = decodeOrientedBitmap(
                    file = photoFile,
                    reqWidth = scaledSlotWidth,
                    reqHeight = scaledSlotHeight,
                    mirrorHorizontally = mirrorHorizontally
                )
                val gradedPhoto = if (lut != null) {
                    LutApplier.applyToBitmap(
                        source = decodedPhoto,
                        lut = lut,
                        intensity = lutIntensity,
                        brightnessOffset = brightnessOffset
                    ).also { decodedPhoto.recycle() }
                } else {
                    decodedPhoto
                }
                try {
                    val srcRect = computeCenterFillRect(
                        srcWidth = gradedPhoto.width,
                        srcHeight = gradedPhoto.height,
                        dstWidth = scaledSlotWidth,
                        dstHeight = scaledSlotHeight
                    )
                    val dstRect = Rect(
                        scaledSlotLeft,
                        scaledSlotTop,
                        scaledSlotLeft + scaledSlotWidth,
                        scaledSlotTop + scaledSlotHeight
                    )
                    canvas.drawBitmap(gradedPhoto, srcRect, dstRect, photoPaint)

                    // Draw placed stickers inside the slot bounds before applying frame overlay.
                    stickers.forEach { placed ->
                        val stickerBmp = decodedStickers[placed.resolvedSourceUri()] ?: return@forEach
                        val stickerSize =
                            (min(scaledSlotWidth, scaledSlotHeight) * placed.normalizedSize)
                                .roundToInt()
                                .coerceAtLeast(1)
                        val centerX = scaledSlotLeft + (placed.normalizedX * scaledSlotWidth)
                        val centerY = scaledSlotTop + (placed.normalizedY * scaledSlotHeight)
                        val left = (centerX - stickerSize / 2f).roundToInt()
                        val top = (centerY - stickerSize / 2f).roundToInt()
                        val stickerDst = Rect(left, top, left + stickerSize, top + stickerSize)
                        canvas.drawBitmap(stickerBmp, null, stickerDst, basePaint)
                    }
                } finally {
                    gradedPhoto.recycle()
                }
            }

            // Draw transparent PNG overlay above the placed photos and stickers.
            val overlayBitmap = overlayStreamProvider().use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: error("Failed to decode template overlay PNG")

            try {
                val overlayDst = Rect(0, 0, targetWidth, targetHeight)
                canvas.drawBitmap(overlayBitmap, null, overlayDst, basePaint)
            } finally {
                overlayBitmap.recycle()
            }

            // Draw optional dynamic event footer / watermark cleanly near bottom edge.
            val trimmedFooter = eventFooterText.trim()
            if (trimmedFooter.isNotEmpty()) {
                drawEventFooterWatermark(canvas, trimmedFooter, targetWidth, targetHeight, scale)
            }

            return resultBitmap
        } catch (t: Throwable) {
            resultBitmap.recycle()
            throw t
        } finally {
            decodedStickers.values.forEach { it.recycle() }
        }
    }

    private fun drawEventFooterWatermark(
        canvas: Canvas,
        text: String,
        targetWidth: Int,
        targetHeight: Int,
        scale: Float
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 26f * scale
        }
        val maxTextWidth = targetWidth * 0.80f
        while (textPaint.measureText(text) > maxTextWidth && textPaint.textSize > 14f * scale) {
            textPaint.textSize -= 2f * scale
        }

        val textWidth = textPaint.measureText(text)
        val padH = 24f * scale
        val padV = 12f * scale
        val metrics = textPaint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        val pillWidth = (textWidth + padH * 2f).coerceAtMost(targetWidth * 0.92f)
        val pillHeight = textHeight + padV * 2f

        val bottomMargin = 22f * scale
        val bottom = targetHeight - bottomMargin
        val top = bottom - pillHeight
        val left = (targetWidth - pillWidth) / 2f
        val right = left + pillWidth

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 20, 29, 61)
        }
        val corner = pillHeight / 2f
        canvas.drawRoundRect(RectF(left, top, right, bottom), corner, corner, pillPaint)

        val baseline = top + padV - metrics.ascent
        canvas.drawText(text, targetWidth / 2f, baseline, textPaint)
    }

    /**
     * Ensures final output meets minimum SPEC dimensions:
     * 1200x1800 (portrait) or 1800x1200 (landscape).
     */
    internal fun computeOutputScale(template: Template): Float {
        val (minWidth, minHeight) = when (template.orientation) {
            TemplateOrientation.PORTRAIT -> MIN_PORTRAIT_WIDTH to MIN_PORTRAIT_HEIGHT
            TemplateOrientation.LANDSCAPE -> MIN_LANDSCAPE_WIDTH to MIN_LANDSCAPE_HEIGHT
        }
        val scaleW = minWidth.toFloat() / template.canvasWidth.toFloat()
        val scaleH = minHeight.toFloat() / template.canvasHeight.toFloat()
        return max(1f, max(scaleW, scaleH))
    }

    /**
     * Computes source crop rectangle that fills the destination slot without distortion,
     * cropping equally from both sides along the overflowing axis.
     */
    internal fun computeCenterFillRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int
    ): Rect {
        val srcRatio = srcWidth.toFloat() / srcHeight.toFloat()
        val dstRatio = dstWidth.toFloat() / dstHeight.toFloat()

        return if (srcRatio > dstRatio) {
            val cropWidth = (srcHeight * dstRatio).roundToInt().coerceIn(1, srcWidth)
            val left = (srcWidth - cropWidth) / 2
            Rect(left, 0, left + cropWidth, srcHeight)
        } else {
            val cropHeight = (srcWidth / dstRatio).roundToInt().coerceIn(1, srcHeight)
            val top = (srcHeight - cropHeight) / 2
            Rect(0, top, srcWidth, top + cropHeight)
        }
    }

    fun decodeOrientedBitmap(
        file: File,
        reqWidth: Int,
        reqHeight: Int,
        mirrorHorizontally: Boolean
    ): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: error("Unable to decode captured photo: ${file.name}")

        val exifOrientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }

        if (matrix.isIdentity) {
            return rawBitmap
        }

        val transformed = Bitmap.createBitmap(
            rawBitmap,
            0,
            0,
            rawBitmap.width,
            rawBitmap.height,
            matrix,
            true
        )
        if (transformed !== rawBitmap) {
            rawBitmap.recycle()
        }
        return transformed
    }

    private fun calculateInSampleSize(
        outWidth: Int,
        outHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (outHeight > reqHeight || outWidth > reqWidth) {
            val halfHeight = outHeight / 2
            val halfWidth = outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight &&
                (halfWidth / inSampleSize) >= reqWidth
            ) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    companion object {
        const val OUTPUT_JPEG_QUALITY = 95
        const val MIN_PORTRAIT_WIDTH = 1200
        const val MIN_PORTRAIT_HEIGHT = 1800
        const val MIN_LANDSCAPE_WIDTH = 1800
        const val MIN_LANDSCAPE_HEIGHT = 1200
    }
}
