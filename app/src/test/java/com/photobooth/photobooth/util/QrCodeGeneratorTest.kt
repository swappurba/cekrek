package com.photobooth.photobooth.util

import android.graphics.Color
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QrCodeGeneratorTest {

    @Test
    fun `generateQrBitmap creates square bitmap with black and white modules`() = runTest {
        val bitmap = QrCodeGenerator.generateQrBitmap(
            content = "http://192.168.1.10:8080/download/abc123",
            sizePx = 256
        )

        assertEquals(256, bitmap.width)
        assertEquals(256, bitmap.height)

        // Quiet zone at corner is white; QR code body contains black pixels.
        assertEquals(Color.WHITE, bitmap.getPixel(0, 0))
        var hasBlack = false
        for (x in 0 until bitmap.width step 4) {
            for (y in 0 until bitmap.height step 4) {
                if (bitmap.getPixel(x, y) == Color.BLACK) {
                    hasBlack = true
                    break
                }
            }
            if (hasBlack) break
        }
        assertTrue("QR bitmap should contain black modules", hasBlack)
        bitmap.recycle()
    }
}
