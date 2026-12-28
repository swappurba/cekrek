package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import com.photobooth.photobooth.domain.model.Lut3D
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Encodes multi-shot frames into a smooth Boomerang-style H.264 MP4 video clip ready for
 * Instagram Reels, TikTok, and WhatsApp Status using Android's MediaCodec + MediaMuxer.
 */
class ComposeMp4UseCase(
    private val composePhotoUseCase: ComposePhotoUseCase
) {

    suspend fun composeBoomerang(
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
    ): Result<File> = withContext(Dispatchers.Default) {
        runCatching {
            require(photoFiles.size >= 2) { "At least 2 frames are required for MP4 Boomerang" }

            val (canvasW, canvasH) = when (orientation) {
                TemplateOrientation.PORTRAIT -> 1200 to 1800
                TemplateOrientation.LANDSCAPE -> 1800 to 1200
            }
            val singleFrameTemplate = Template(
                id = "boomerang-mp4",
                name = "Boomerang MP4",
                orientation = orientation,
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                overlayFile = "transparent.png",
                slots = listOf(TemplateSlot(x = 0, y = 0, width = canvasW, height = canvasH)),
                assetPath = "",
                isBundled = true
            )

            val longestSide = max(canvasW, canvasH).toFloat()
            val scale = (MAX_MP4_DIMENSION / longestSide).coerceAtMost(1f)
            // H.264 encoders require even dimensions.
            val videoWidth = ((canvasW * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
            val videoHeight = ((canvasH * scale).roundToInt() and 1.inv()).coerceAtLeast(2)

            val transparentOverlay = ComposeGifUseCase.createTransparentOverlayPngBytes()
            val renderedFrames = mutableListOf<Bitmap>()
            try {
                photoFiles.forEach { file ->
                    val bmp = composePhotoUseCase.renderBitmap(
                        photoFiles = listOf(file),
                        template = singleFrameTemplate,
                        overlayStreamProvider = { ByteArrayInputStream(transparentOverlay) },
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
                    renderedFrames.add(bmp)
                }

                // Ping-pong Boomerang sequence repeated twice (~3.5s at ~3.5fps effective pose rate)
                val sequence = buildBoomerangSequence(renderedFrames)
                outputFile.parentFile?.mkdirs()
                encodeFramesToMp4(sequence, videoWidth, videoHeight, outputFile)
                outputFile
            } finally {
                renderedFrames.forEach { it.recycle() }
            }
        }
    }

    internal fun buildBoomerangSequence(frames: List<Bitmap>): List<Bitmap> {
        if (frames.size <= 1) return frames
        val singleCycle = frames + frames.drop(1).dropLast(1).reversed()
        return singleCycle + singleCycle
    }

    private fun encodeFramesToMp4(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        outputFile: File
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var inputSurface: Surface? = null
        var trackIndex = -1
        var muxerStarted = false

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                encoder.signalEndOfInputStream()
            }
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                val status = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!muxerStarted) { "Format changed twice" }
                        muxer = MediaMuxer(
                            outputFile.absolutePath,
                            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                        ).also { m ->
                            trackIndex = m.addTrack(encoder.outputFormat)
                            m.start()
                            muxerStarted = true
                        }
                    }
                    status >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(status)
                        if (encodedData != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer?.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(status, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            // Duplicate each pose across multiple video ticks for smooth ~3.5 poses/sec pacing.
            val dstRect = Rect(0, 0, width, height)
            frames.forEach { frame ->
                repeat(TICKS_PER_POSE) {
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawBitmap(frame, null, dstRect, null)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(endOfStream = false)
                }
            }
            drainEncoder(endOfStream = true)
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private companion object {
        const val MAX_MP4_DIMENSION = 720f
        const val TICKS_PER_POSE = 9 // ~0.3s per pose at 30fps surface pacing
    }
}
