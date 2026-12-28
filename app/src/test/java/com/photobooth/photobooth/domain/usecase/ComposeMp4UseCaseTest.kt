package com.photobooth.photobooth.domain.usecase

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposeMp4UseCaseTest {

    @Test
    fun `buildBoomerangSequence creates smooth ping-pong sequence repeated twice`() {
        val useCase = ComposeMp4UseCase(ComposePhotoUseCase())
        val a = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val b = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val c = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }

        try {
            val seq = useCase.buildBoomerangSequence(listOf(a, b, c))
            // [A, B, C] -> forward+reverse without duplicate ends = [A, B, C, B] -> x2 = [A, B, C, B, A, B, C, B]
            assertEquals(listOf(a, b, c, b, a, b, c, b), seq)

            val twoFrames = useCase.buildBoomerangSequence(listOf(a, b))
            assertEquals(listOf(a, b, a, b), twoFrames)

            val singleFrame = useCase.buildBoomerangSequence(listOf(a))
            assertEquals(listOf(a), singleFrame)
        } finally {
            a.recycle()
            b.recycle()
            c.recycle()
        }
    }
}
