package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposeGifUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gifUseCase = ComposeGifUseCase(ComposePhotoUseCase())

    @Test
    fun `compose encodes 4 frames with filter and sticker into valid GIF89a file`() = runTest {
        val frameColors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)
        val photoFiles = frameColors.mapIndexed { idx, color ->
            tempFolder.newFile("gif_frame_$idx.jpg").also { file ->
                val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(color)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bmp.recycle()
            }
        }

        val overlayBitmap = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBitmap)
        canvas.drawColor(Color.WHITE)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawRect(100f, 140f, 1100f, 1520f, clearPaint)
        val overlayBytes = ByteArrayOutputStream().use { baos ->
            overlayBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        overlayBitmap.recycle()

        val stickerBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        stickerBitmap.eraseColor(Color.MAGENTA)
        val stickerBytes = ByteArrayOutputStream().use { baos ->
            stickerBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        stickerBitmap.recycle()

        val template = Template(
            id = "classic-single",
            name = "Klasik Tunggal",
            orientation = TemplateOrientation.PORTRAIT,
            canvasWidth = 1200,
            canvasHeight = 1800,
            overlayFile = "overlay.png",
            slots = listOf(TemplateSlot(100, 140, 1000, 1380)),
            assetPath = ""
        )
        val outputFile = tempFolder.newFile("animated.gif")

        val result = gifUseCase.compose(
            photoFiles = photoFiles,
            template = template,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            outputFile = outputFile,
            mirrorHorizontally = false,
            filter = PhotoFilter.WARM,
            stickers = listOf(PlacedSticker(id = "s1", asset = StickerAsset.STAR)),
            stickerStreamProvider = { ByteArrayInputStream(stickerBytes) }
        )

        assertTrue(result.isSuccess)
        val bytes = outputFile.readBytes()
        assertTrue(bytes.size > 100)
        assertEquals("GIF89a", String(bytes.copyOfRange(0, 6), Charsets.US_ASCII))
        assertEquals(0x3B.toByte(), bytes.last())
    }

    @Test
    fun `composeCompanionGif renders 3 strip frames into full-frame GIF89a`() = runTest {
        val frameColors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        val photoFiles = frameColors.mapIndexed { idx, color ->
            tempFolder.newFile("strip_frame_$idx.jpg").also { file ->
                val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(color)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bmp.recycle()
            }
        }
        val outputFile = tempFolder.newFile("companion.gif")

        val result = gifUseCase.composeCompanionGif(
            photoFiles = photoFiles,
            orientation = TemplateOrientation.PORTRAIT,
            outputFile = outputFile,
            mirrorHorizontally = false,
            filter = PhotoFilter.COOL
        )

        assertTrue(result.isSuccess)
        val bytes = outputFile.readBytes()
        assertTrue(bytes.size > 100)
        assertEquals("GIF89a", String(bytes.copyOfRange(0, 6), Charsets.US_ASCII))
        assertEquals(0x3B.toByte(), bytes.last())
    }

    @Test
    fun `AnimatedGifEncoder adapts palette per frame for smooth skin-tone gradients`() {
        val w = 120
        val h = 120
        val frame1 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val frame2 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            // Frame 1: smooth warm skin-tone gradient; Frame 2: smooth cool blue gradient.
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val t = (x + y) / (w + h - 2).toFloat()
                    frame1.setPixel(x, y, Color.rgb((160 + t * 85).toInt(), (100 + t * 90).toInt(), (75 + t * 70).toInt()))
                    frame2.setPixel(x, y, Color.rgb((40 + t * 70).toInt(), (110 + t * 90).toInt(), (170 + t * 80).toInt()))
                }
            }

            val baos = ByteArrayOutputStream()
            val enc = com.photobooth.photobooth.util.AnimatedGifEncoder().apply {
                setRepeat(0)
                setDelay(450)
            }
            assertTrue(enc.start(baos))
            assertTrue(enc.addFrame(frame1))
            assertTrue(enc.addFrame(frame2))
            assertTrue(enc.finish())

            val bytes = baos.toByteArray()
            assertEquals("GIF89a", String(bytes.copyOfRange(0, 6), Charsets.US_ASCII))
            assertEquals(0x3B.toByte(), bytes.last())

            // Global Color Table starts at byte 13 (768 bytes) and should contain diverse warm tones
            // rather than only multiples of 51 (0, 51, 102, 153, 204, 255).
            val gct = bytes.copyOfRange(13, 13 + 768)
            val nonWebSafeChannels = gct.count { b ->
                val v = b.toInt() and 0xFF
                v != 0 && v != 51 && v != 102 && v != 153 && v != 204 && v != 255
            }
            assertTrue("Expected adaptive non-web-safe palette entries, found $nonWebSafeChannels", nonWebSafeChannels > 30)
        } finally {
            frame1.recycle()
            frame2.recycle()
        }
    }
}
