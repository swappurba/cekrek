package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
class ComposePhotoUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val useCase = ComposePhotoUseCase()

    @Test
    fun `computeCenterFillRect crops wide source to portrait slot cleanly`() {
        val rect = useCase.computeCenterFillRect(
            srcWidth = 1600,
            srcHeight = 900,
            dstWidth = 1000,
            dstHeight = 1500
        )

        assertEquals(0, rect.top)
        assertEquals(900, rect.bottom)
        assertEquals(600, rect.width())
        assertEquals(500, rect.left)
    }

    @Test
    fun `computeOutputScale enforces minimum portrait and landscape dimensions`() {
        val smallPortrait = Template(
            id = "small-p",
            name = "Small Portrait",
            orientation = TemplateOrientation.PORTRAIT,
            canvasWidth = 600,
            canvasHeight = 900,
            overlayFile = "overlay.png",
            slots = listOf(TemplateSlot(0, 0, 600, 900)),
            assetPath = ""
        )
        assertEquals(2f, useCase.computeOutputScale(smallPortrait), 0.001f)

        val standardLandscape = Template(
            id = "std-l",
            name = "Standard Landscape",
            orientation = TemplateOrientation.LANDSCAPE,
            canvasWidth = 1800,
            canvasHeight = 1200,
            overlayFile = "overlay.png",
            slots = listOf(TemplateSlot(0, 0, 1800, 1200)),
            assetPath = ""
        )
        assertEquals(1f, useCase.computeOutputScale(standardLandscape), 0.001f)
    }

    @Test
    fun `compose places photo under transparent overlay and outputs 1200x1800 jpeg`() = runTest {
        val photoFile = tempFolder.newFile("raw_photo.jpg")
        val photoBitmap = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        photoBitmap.eraseColor(Color.BLUE)
        FileOutputStream(photoFile).use {
            photoBitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
        }
        photoBitmap.recycle()

        // Create red frame overlay with transparent center hole (100,140 -> 1100,1520)
        val overlayBitmap = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBitmap)
        canvas.drawColor(Color.RED)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawRect(100f, 140f, 1100f, 1520f, clearPaint)
        val overlayBytes = ByteArrayOutputStream().use { baos ->
            overlayBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        overlayBitmap.recycle()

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
        val outputFile = tempFolder.newFile("composed.jpg")

        val result = useCase.compose(
            photoFiles = listOf(photoFile),
            template = template,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            outputFile = outputFile,
            mirrorHorizontally = false
        )

        assertTrue(result.isSuccess)
        val decoded = BitmapFactory.decodeFile(outputFile.absolutePath)
        assertEquals(1200, decoded.width)
        assertEquals(1800, decoded.height)

        // Frame border should be reddish; slot center should be bluish
        val borderPixel = decoded.getPixel(20, 20)
        assertTrue(
            "Expected red border > 200, got #${Integer.toHexString(borderPixel)}",
            Color.red(borderPixel) > 200
        )
        assertTrue(
            "Expected blue border < 50, got #${Integer.toHexString(borderPixel)}",
            Color.blue(borderPixel) < 50
        )

        val centerPixel = decoded.getPixel(600, 800)
        assertTrue(
            "Expected blue center > 200, got #${Integer.toHexString(centerPixel)}",
            Color.blue(centerPixel) > 200
        )
        assertTrue(
            "Expected red center < 50, got #${Integer.toHexString(centerPixel)}",
            Color.red(centerPixel) < 50
        )
        decoded.recycle()
    }

    @Test
    fun `compose places 3 strip photos into their 3 respective slots`() = runTest {
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        val photoFiles = colors.mapIndexed { idx, color ->
            tempFolder.newFile("strip_$idx.jpg").also { file ->
                val bmp = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(color)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                bmp.recycle()
            }
        }

        val overlayBitmap = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBitmap)
        canvas.drawColor(Color.WHITE)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawRect(100f, 100f, 1100f, 600f, clearPaint)
        canvas.drawRect(100f, 650f, 1100f, 1150f, clearPaint)
        canvas.drawRect(100f, 1200f, 1100f, 1700f, clearPaint)
        val overlayBytes = ByteArrayOutputStream().use { baos ->
            overlayBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        overlayBitmap.recycle()

        val stripTemplate = Template(
            id = "strip-classic",
            name = "Strip Klasik",
            orientation = TemplateOrientation.PORTRAIT,
            canvasWidth = 1200,
            canvasHeight = 1800,
            overlayFile = "overlay.png",
            slots = listOf(
                TemplateSlot(100, 100, 1000, 500),
                TemplateSlot(100, 650, 1000, 500),
                TemplateSlot(100, 1200, 1000, 500)
            ),
            assetPath = ""
        )
        val outputFile = tempFolder.newFile("strip_composed.jpg")

        val result = useCase.compose(
            photoFiles = photoFiles,
            template = stripTemplate,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            outputFile = outputFile,
            mirrorHorizontally = false
        )

        assertTrue(result.isSuccess)
        val decoded = BitmapFactory.decodeFile(outputFile.absolutePath)
        assertEquals(1200, decoded.width)
        assertEquals(1800, decoded.height)

        val slot1Pixel = decoded.getPixel(600, 350)
        val slot2Pixel = decoded.getPixel(600, 900)
        val slot3Pixel = decoded.getPixel(600, 1450)
        assertTrue("Slot 1 should be red", Color.red(slot1Pixel) > 200 && Color.green(slot1Pixel) < 50)
        assertTrue("Slot 2 should be green", Color.green(slot2Pixel) > 200 && Color.red(slot2Pixel) < 50)
        assertTrue("Slot 3 should be blue", Color.blue(slot3Pixel) > 200 && Color.red(slot3Pixel) < 50)
        decoded.recycle()
    }

    @Test
    fun `compose applies grayscale filter and renders sticker inside slot`() = runTest {
        val photoFile = tempFolder.newFile("colored_photo.jpg")
        val photoBitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        photoBitmap.eraseColor(Color.RED)
        FileOutputStream(photoFile).use {
            photoBitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
        }
        photoBitmap.recycle()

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

        val stickerBitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        stickerBitmap.eraseColor(Color.GREEN)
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
        val outputFile = tempFolder.newFile("filtered_sticker.jpg")

        val result = useCase.compose(
            photoFiles = listOf(photoFile),
            template = template,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            outputFile = outputFile,
            mirrorHorizontally = false,
            filter = PhotoFilter.GRAYSCALE,
            stickers = listOf(
                PlacedSticker(
                    id = "s1",
                    asset = StickerAsset.HEART,
                    normalizedX = 0.5f,
                    normalizedY = 0.5f,
                    normalizedSize = 0.25f
                )
            ),
            stickerStreamProvider = { ByteArrayInputStream(stickerBytes) }
        )

        assertTrue(result.isSuccess)
        val decoded = BitmapFactory.decodeFile(outputFile.absolutePath)

        // Photo area outside sticker should be grayscale (R ≈ G ≈ B)
        val photoPixel = decoded.getPixel(200, 250)
        val channelSpread = kotlin.math.abs(Color.red(photoPixel) - Color.blue(photoPixel))
        assertTrue("Grayscale pixel should have balanced channels, spread=$channelSpread", channelSpread < 15)

        // Sticker at slot center (600, 830) should stay green (not affected by photo grayscale filter)
        val stickerPixel = decoded.getPixel(600, 830)
        assertTrue("Sticker center should be green", Color.green(stickerPixel) > 200 && Color.red(stickerPixel) < 50)
        decoded.recycle()
    }
}
