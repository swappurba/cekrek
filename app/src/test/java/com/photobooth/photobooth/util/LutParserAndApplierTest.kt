package com.photobooth.photobooth.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.photobooth.photobooth.domain.model.Lut3D
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.domain.usecase.ComposePhotoUseCase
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
class LutParserAndApplierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parseCube parses 3D LUT and applies channel swap accurately`() {
        val cubeText = buildString {
            appendLine("# Test swap R <-> B LUT")
            appendLine("TITLE \"SwapRB\"")
            appendLine("LUT_3D_SIZE 2")
            appendLine("DOMAIN_MIN 0.0 0.0 0.0")
            appendLine("DOMAIN_MAX 1.0 1.0 1.0")
            for (b in 0..1) {
                for (g in 0..1) {
                    for (r in 0..1) {
                        // Swap red & blue
                        appendLine("$b.0 $g.0 $r.0")
                    }
                }
            }
        }

        val lut = LutParser.parseCube(cubeText)
        assertEquals(2, lut.size)

        val src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(255, 20, 0)) // Pure red + slight green
        val graded = LutApplier.applyToBitmap(src, lut)
        try {
            val outPixel = graded.getPixel(2, 2)
            assertEquals(0, Color.red(outPixel))
            assertEquals(20, Color.green(outPixel))
            assertEquals(255, Color.blue(outPixel))
        } finally {
            src.recycle()
            graded.recycle()
        }
    }

    @Test
    fun `parsePngBitmap detects horizontal strip PNG LUT and applies inversion`() {
        // 16x16x16 strip -> 256 x 16
        val size = 16
        val width = size * size
        val height = size
        val stripBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val rr = ((1f - r / 15f) * 255f).toInt()
                    val gg = ((1f - g / 15f) * 255f).toInt()
                    val bb = ((1f - b / 15f) * 255f).toInt()
                    stripBmp.setPixel(b * size + r, g, Color.rgb(rr, gg, bb))
                }
            }
        }

        val lut = LutParser.parsePngBitmap(stripBmp)
        stripBmp.recycle()
        assertEquals(16, lut.size)

        val sampled = LutApplier.sampleTrilinear(lut, 1f, 0f, 0f)
        assertTrue(sampled[0] < 0.05f)
        assertTrue(sampled[1] > 0.95f)
        assertTrue(sampled[2] > 0.95f)
    }

    @Test
    fun `parsePngBitmap detects square 512x512 Hald CLUT and downsamples cleanly`() {
        // Hald CLUT Level 8 -> 512x512 (64x64x64 row-major)
        val size = 64
        val width = 512
        val haldBmp = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * width)
        var i = 0
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    // Slight warm boost: R=r, G=g*0.9, B=b*0.5
                    val rr = (r * 255 / 63)
                    val gg = ((g * 255 / 63) * 0.9f).toInt()
                    val bb = ((b * 255 / 63) * 0.5f).toInt()
                    pixels[i++] = Color.rgb(rr, gg, bb)
                }
            }
        }
        haldBmp.setPixels(pixels, 0, width, 0, 0, width, width)

        val lut = LutParser.parsePngBitmap(haldBmp)
        haldBmp.recycle()
        assertEquals(33, lut.size)

        val mappedWhite = LutApplier.sampleTrilinear(lut, 1f, 1f, 1f)
        assertTrue(mappedWhite[0] > 0.95f)
        assertTrue(mappedWhite[1] in 0.85f..0.95f)
        assertTrue(mappedWhite[2] in 0.45f..0.55f)
    }

    @Test
    fun `composePhotoUseCase applies Lut3D to slot photo beneath overlay`() = runTest {
        val photoFile = tempFolder.newFile("red_photo.jpg").also { file ->
            val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.rgb(255, 0, 0))
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bmp.recycle()
        }

        val overlayBmp = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBmp)
        canvas.drawColor(Color.WHITE)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawRect(100f, 100f, 1100f, 1700f, clearPaint)
        val overlayBytes = ByteArrayOutputStream().use { baos ->
            overlayBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        overlayBmp.recycle()

        // LUT that maps all red to pure blue
        val swapTable = floatArrayOf(
            0f, 0f, 0f,  0f, 0f, 1f,
            0f, 1f, 0f,  0f, 1f, 1f,
            1f, 0f, 0f,  1f, 0f, 1f,
            1f, 1f, 0f,  1f, 1f, 1f
        )
        val lut = Lut3D(2, swapTable)
        val template = Template(
            id = "test-lut",
            name = "Test LUT",
            orientation = TemplateOrientation.PORTRAIT,
            canvasWidth = 1200,
            canvasHeight = 1800,
            overlayFile = "overlay.png",
            slots = listOf(TemplateSlot(100, 100, 1000, 1600)),
            assetPath = ""
        )

        val composeUseCase = ComposePhotoUseCase()
        val resultBmp = composeUseCase.renderBitmap(
            photoFiles = listOf(photoFile),
            template = template,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            scale = 1f,
            mirrorHorizontally = false,
            lut = lut
        )
        try {
            val center = resultBmp.getPixel(600, 900)
            assertTrue("Expected red channel low after R<->B LUT, got ${Color.red(center)}", Color.red(center) < 35)
            assertTrue("Expected blue channel high after R<->B LUT, got ${Color.blue(center)}", Color.blue(center) > 220)
        } finally {
            resultBmp.recycle()
        }
    }

    @Test
    fun `applyToBitmap blends intensity and applies brightness offset`() {
        // LUT swaps R <-> B
        val swapTable = floatArrayOf(
            0f, 0f, 0f,  0f, 0f, 1f,
            0f, 1f, 0f,  0f, 1f, 1f,
            1f, 0f, 0f,  1f, 0f, 1f,
            1f, 1f, 0f,  1f, 1f, 1f
        )
        val lut = Lut3D(2, swapTable)
        val src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(200, 50, 0))
        val blended = LutApplier.applyToBitmap(
            source = src,
            lut = lut,
            intensity = 0.5f,
            brightnessOffset = 20f
        )
        try {
            val p = blended.getPixel(2, 2)
            // With 50% R<->B blend + 20 brightness: R ≈ 100+20=120, G ≈ 50+20=70, B ≈ 100+20=120
            assertTrue("Expected blended R ~120, got ${Color.red(p)}", Color.red(p) in 110..130)
            assertTrue("Expected brightened G ~70, got ${Color.green(p)}", Color.green(p) in 60..80)
            assertTrue("Expected blended B ~120, got ${Color.blue(p)}", Color.blue(p) in 110..130)
        } finally {
            src.recycle()
            blended.recycle()
        }
    }

    @Test
    fun `composePhotoUseCase draws eventFooterText pill and custom sticker stream`() = runTest {
        val photoFile = tempFolder.newFile("blue_photo.jpg").also { file ->
            val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.rgb(230, 230, 230))
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bmp.recycle()
        }
        val overlayBmp = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
        }
        val overlayBytes = ByteArrayOutputStream().use {
            overlayBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
        overlayBmp.recycle()

        val customStickerBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(255, 0, 255)) // Bright magenta sticker
        }
        val customStickerBytes = ByteArrayOutputStream().use {
            customStickerBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
        customStickerBmp.recycle()

        val template = Template(
            id = "test-footer-sticker",
            name = "Test Footer",
            orientation = TemplateOrientation.PORTRAIT,
            canvasWidth = 600,
            canvasHeight = 900,
            overlayFile = "overlay.png",
            slots = listOf(TemplateSlot(0, 0, 600, 900)),
            assetPath = ""
        )
        val composeUseCase = ComposePhotoUseCase()
        val resultBmp = composeUseCase.renderBitmap(
            photoFiles = listOf(photoFile),
            template = template,
            overlayStreamProvider = { ByteArrayInputStream(overlayBytes) },
            scale = 1f,
            mirrorHorizontally = false,
            eventFooterText = "Cekrek Gala 2026",
            stickers = listOf(
                PlacedSticker(
                    id = "custom-1",
                    sourceUri = "/custom/magenta.png",
                    normalizedX = 0.5f,
                    normalizedY = 0.25f,
                    normalizedSize = 0.3f
                )
            ),
            customStickerStreamProvider = { uri ->
                require(uri == "/custom/magenta.png")
                ByteArrayInputStream(customStickerBytes)
            }
        )
        try {
            // Magenta custom sticker should appear near (300, 225)
            val stickerPixel = resultBmp.getPixel(300, 225)
            assertTrue("Expected magenta sticker R high, got ${Color.red(stickerPixel)}", Color.red(stickerPixel) > 220)
            assertTrue("Expected magenta sticker G low, got ${Color.green(stickerPixel)}", Color.green(stickerPixel) < 40)
            assertTrue("Expected magenta sticker B high, got ${Color.blue(stickerPixel)}", Color.blue(stickerPixel) > 220)

            // Bottom footer pill should darken the light-gray background around center-bottom (~y = 900 - 38)
            val footerPixel = resultBmp.getPixel(300, 862)
            assertTrue("Expected dark navy footer pill around (300, 862), got RGB=${Color.red(footerPixel)},${Color.green(footerPixel)},${Color.blue(footerPixel)}", Color.red(footerPixel) < 100)
        } finally {
            resultBmp.recycle()
        }
    }
}
