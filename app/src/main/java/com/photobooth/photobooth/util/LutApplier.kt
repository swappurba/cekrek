package com.photobooth.photobooth.util

import android.graphics.Bitmap
import android.graphics.Color
import com.photobooth.photobooth.domain.model.Lut3D

/**
 * Applies a 3D LUT via trilinear interpolation on ARGB bitmaps with adjustable
 * blend intensity (0..1) and optional brightness offset (-45..+45).
 */
object LutApplier {

    fun sampleTrilinear(lut: Lut3D, rNorm: Float, gNorm: Float, bNorm: Float): FloatArray {
        val size = lut.size
        val maxIdx = size - 1
        val table = lut.table

        val rf = rNorm.coerceIn(0f, 1f) * maxIdx
        val gf = gNorm.coerceIn(0f, 1f) * maxIdx
        val bf = bNorm.coerceIn(0f, 1f) * maxIdx

        val r0 = rf.toInt().coerceAtMost(maxIdx)
        val g0 = gf.toInt().coerceAtMost(maxIdx)
        val b0 = bf.toInt().coerceAtMost(maxIdx)
        val r1 = (r0 + 1).coerceAtMost(maxIdx)
        val g1 = (g0 + 1).coerceAtMost(maxIdx)
        val b1 = (b0 + 1).coerceAtMost(maxIdx)

        val dr = rf - r0
        val dg = gf - g0
        val db = bf - b0

        val rowStride = size
        val sliceStride = size * size

        val i000 = (b0 * sliceStride + g0 * rowStride + r0) * 3
        val i100 = (b0 * sliceStride + g0 * rowStride + r1) * 3
        val i010 = (b0 * sliceStride + g1 * rowStride + r0) * 3
        val i110 = (b0 * sliceStride + g1 * rowStride + r1) * 3
        val i001 = (b1 * sliceStride + g0 * rowStride + r0) * 3
        val i101 = (b1 * sliceStride + g0 * rowStride + r1) * 3
        val i011 = (b1 * sliceStride + g1 * rowStride + r0) * 3
        val i111 = (b1 * sliceStride + g1 * rowStride + r1) * 3

        val out = FloatArray(3)
        for (c in 0 until 3) {
            val c00 = table[i000 + c] * (1f - dr) + table[i100 + c] * dr
            val c10 = table[i010 + c] * (1f - dr) + table[i110 + c] * dr
            val c01 = table[i001 + c] * (1f - dr) + table[i101 + c] * dr
            val c11 = table[i011 + c] * (1f - dr) + table[i111 + c] * dr
            val c0 = c00 * (1f - dg) + c10 * dg
            val c1 = c01 * (1f - dg) + c11 * dg
            out[c] = (c0 * (1f - db) + c1 * db).coerceIn(0f, 1f)
        }
        return out
    }

    fun generateSwatchColors(lut: Lut3D): List<Int> {
        val probes = listOf(
            floatArrayOf(0.22f, 0.30f, 0.45f),
            floatArrayOf(0.80f, 0.56f, 0.44f),
            floatArrayOf(0.92f, 0.80f, 0.56f)
        )
        return probes.map { rgb ->
            val mapped = sampleTrilinear(lut, rgb[0], rgb[1], rgb[2])
            Color.rgb(
                (mapped[0] * 255f + 0.5f).toInt().coerceIn(0, 255),
                (mapped[1] * 255f + 0.5f).toInt().coerceIn(0, 255),
                (mapped[2] * 255f + 0.5f).toInt().coerceIn(0, 255)
            )
        }
    }

    fun applyToBitmap(
        source: Bitmap,
        lut: Lut3D,
        intensity: Float = 1f,
        brightnessOffset: Float = 0f
    ): Bitmap {
        val blend = intensity.coerceIn(0f, 1f)
        val invBlend = 1f - blend
        val brightNorm = brightnessOffset / 255f

        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val size = lut.size
        val maxIdx = size - 1
        val table = lut.table
        val rowStride = size
        val sliceStride = size * size
        val scale = maxIdx / 255f

        for (i in pixels.indices) {
            val argb = pixels[i]
            val a = argb and 0xFF000000.toInt()
            val origR = ((argb ushr 16) and 0xFF) / 255f
            val origG = ((argb ushr 8) and 0xFF) / 255f
            val origB = (argb and 0xFF) / 255f

            val rf = ((argb ushr 16) and 0xFF) * scale
            val gf = ((argb ushr 8) and 0xFF) * scale
            val bf = (argb and 0xFF) * scale

            val r0 = rf.toInt().coerceAtMost(maxIdx)
            val g0 = gf.toInt().coerceAtMost(maxIdx)
            val b0 = bf.toInt().coerceAtMost(maxIdx)
            val r1 = (r0 + 1).coerceAtMost(maxIdx)
            val g1 = (g0 + 1).coerceAtMost(maxIdx)
            val b1 = (b0 + 1).coerceAtMost(maxIdx)

            val dr = rf - r0
            val dg = gf - g0
            val db = bf - b0
            val invR = 1f - dr
            val invG = 1f - dg
            val invB = 1f - db

            val i000 = (b0 * sliceStride + g0 * rowStride + r0) * 3
            val i100 = (b0 * sliceStride + g0 * rowStride + r1) * 3
            val i010 = (b0 * sliceStride + g1 * rowStride + r0) * 3
            val i110 = (b0 * sliceStride + g1 * rowStride + r1) * 3
            val i001 = (b1 * sliceStride + g0 * rowStride + r0) * 3
            val i101 = (b1 * sliceStride + g0 * rowStride + r1) * 3
            val i011 = (b1 * sliceStride + g1 * rowStride + r0) * 3
            val i111 = (b1 * sliceStride + g1 * rowStride + r1) * 3

            val rOut00 = table[i000] * invR + table[i100] * dr
            val rOut10 = table[i010] * invR + table[i110] * dr
            val rOut01 = table[i001] * invR + table[i101] * dr
            val rOut11 = table[i011] * invR + table[i111] * dr
            val rLut = (rOut00 * invG + rOut10 * dg) * invB + (rOut01 * invG + rOut11 * dg) * db

            val gOut00 = table[i000 + 1] * invR + table[i100 + 1] * dr
            val gOut10 = table[i010 + 1] * invR + table[i110 + 1] * dr
            val gOut01 = table[i001 + 1] * invR + table[i101 + 1] * dr
            val gOut11 = table[i011 + 1] * invR + table[i111 + 1] * dr
            val gLut = (gOut00 * invG + gOut10 * dg) * invB + (gOut01 * invG + gOut11 * dg) * db

            val bOut00 = table[i000 + 2] * invR + table[i100 + 2] * dr
            val bOut10 = table[i010 + 2] * invR + table[i110 + 2] * dr
            val bOut01 = table[i001 + 2] * invR + table[i101 + 2] * dr
            val bOut11 = table[i011 + 2] * invR + table[i111 + 2] * dr
            val bLut = (bOut00 * invG + bOut10 * dg) * invB + (bOut01 * invG + bOut11 * dg) * db

            val rFinal = origR * invBlend + rLut * blend + brightNorm
            val gFinal = origG * invBlend + gLut * blend + brightNorm
            val bFinal = origB * invBlend + bLut * blend + brightNorm

            val rr = (rFinal * 255f + 0.5f).toInt().coerceIn(0, 255)
            val gg = (gFinal * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bb = (bFinal * 255f + 0.5f).toInt().coerceIn(0, 255)
            pixels[i] = a or (rr shl 16) or (gg shl 8) or bb
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }
}
