package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composes captured photo(s) beneath a transparent PNG template overlay on a background
 * thread, applying center-fill cropping, optional color filter, and stickers per slot,
 * then exporting JPEG at quality 95.
 */
class ComposePhotoUseCase {

    suspend fun compose(
        photoFiles: List<File>,
        template: Template,
        overlayStreamProvider: () -> InputStream,
        outputFile: File,
        mirrorHorizontally: Boolean,
        filter: PhotoFilter = PhotoFilter.NONE,
        stickers: List<PlacedSticker> = emptyList(),
        stickerStreamProvider: ((StickerAsset) -> InputStream)? = null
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
                stickers = stickers,
                stickerStreamProvider = stickerStreamProvider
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
     * Renders photos + filter + stickers + template overlay into an ARGB Bitmap.
     * Shared by both still JPEG composition and animated GIF frame generation.
     */
    internal fun renderBitmap(
        photoFiles: List<File>,
        template: Template,
        overlayStreamProvider: () -> InputStream,
        scale: Float,
        mirrorHorizontally: Boolean,
        filter: PhotoFilter = PhotoFilter.NONE,
        stickers: List<PlacedSticker> = emptyList(),
        stickerStreamProvider: ((StickerAsset) -> InputStream)? = null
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
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            filter.toColorMatrix()?.let { matrix ->
                colorFilter = ColorMatrixColorFilter(matrix)
            }
        }

        val decodedStickers = mutableMapOf<StickerAsset, Bitmap>()
        try {
            if (stickers.isNotEmpty() && stickerStreamProvider != null) {
                stickers.map { it.asset }.distinct().forEach { asset ->
                    val bmp = stickerStreamProvider(asset).use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                    if (bmp != null) {
                        decodedStickers[asset] = bmp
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
                try {
                    val srcRect = computeCenterFillRect(
                        srcWidth = decodedPhoto.width,
                        srcHeight = decodedPhoto.height,
                        dstWidth = scaledSlotWidth,
                        dstHeight = scaledSlotHeight
                    )
                    val dstRect = Rect(
                        scaledSlotLeft,
                        scaledSlotTop,
                        scaledSlotLeft + scaledSlotWidth,
                        scaledSlotTop + scaledSlotHeight
                    )
                    canvas.drawBitmap(decodedPhoto, srcRect, dstRect, photoPaint)

                    // Draw placed stickers inside the slot bounds before applying frame overlay.
                    stickers.forEach { placed ->
                        val stickerBmp = decodedStickers[placed.asset] ?: return@forEach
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
                    decodedPhoto.recycle()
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

            return resultBitmap
        } catch (t: Throwable) {
            resultBitmap.recycle()
            throw t
        } finally {
            decodedStickers.values.forEach { it.recycle() }
        }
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

    private fun decodeOrientedBitmap(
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
