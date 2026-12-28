package com.photobooth.photobooth.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.photobooth.photobooth.domain.model.Lut3D
import kotlin.math.cbrt
import kotlin.math.roundToInt

/**
 * Parses `.cube` 3D LUT files and `.png` LUT images (Hald CLUT, GPUImage square grids,
 * and horizontal LUT strips) into compact normalized [Lut3D] tables.
 */
object LutParser {

    private const val MAX_RUNTIME_GRID_SIZE = 33

    fun parseCube(text: String): Lut3D {
        var lutSize = -1
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        var expectedValues = 0
        var values: FloatArray? = null
        var cursor = 0

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach

            val tokens = line.split(WHITESPACE_REGEX)
            when (tokens[0].uppercase()) {
                "TITLE" -> Unit
                "LUT_1D_SIZE" -> error("LUT 1D belum didukung; gunakan file 3D LUT (.cube)")
                "LUT_3D_SIZE" -> {
                    val parsed = tokens.getOrNull(1)?.toIntOrNull()
                        ?: error("Ukuran LUT_3D_SIZE tidak valid")
                    require(parsed in 2..65) { "Ukuran 3D LUT harus antara 2 hingga 65" }
                    lutSize = parsed
                    expectedValues = parsed * parsed * parsed * 3
                    values = FloatArray(expectedValues)
                }
                "DOMAIN_MIN" -> {
                    if (tokens.size >= 4) {
                        domainMin = floatArrayOf(
                            tokens[1].toFloatOrNull() ?: 0f,
                            tokens[2].toFloatOrNull() ?: 0f,
                            tokens[3].toFloatOrNull() ?: 0f
                        )
                    }
                }
                "DOMAIN_MAX" -> {
                    if (tokens.size >= 4) {
                        domainMax = floatArrayOf(
                            tokens[1].toFloatOrNull() ?: 1f,
                            tokens[2].toFloatOrNull() ?: 1f,
                            tokens[3].toFloatOrNull() ?: 1f
                        )
                    }
                }
                else -> {
                    val r = tokens.getOrNull(0)?.toFloatOrNull() ?: return@forEach
                    val g = tokens.getOrNull(1)?.toFloatOrNull() ?: return@forEach
                    val b = tokens.getOrNull(2)?.toFloatOrNull() ?: return@forEach

                    val target = values
                        ?: error("Header LUT_3D_SIZE tidak ditemukan dalam file .cube")
                    if (cursor + 3 <= expectedValues) {
                        target[cursor++] = normalizeDomain(r, domainMin[0], domainMax[0])
                        target[cursor++] = normalizeDomain(g, domainMin[1], domainMax[1])
                        target[cursor++] = normalizeDomain(b, domainMin[2], domainMax[2])
                    }
                }
            }
        }

        val table = values ?: error("File .cube tidak berisi data 3D LUT")
        require(lutSize >= 2 && cursor == expectedValues) {
            "Jumlah baris RGB (.cube) tidak sesuai LUT_3D_SIZE=$lutSize"
        }

        val rawLut = Lut3D(lutSize, table)
        return if (lutSize > MAX_RUNTIME_GRID_SIZE) {
            resample(rawLut, MAX_RUNTIME_GRID_SIZE)
        } else {
            rawLut
        }
    }

    fun parsePngBytes(bytes: ByteArray): Lut3D {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: error("File gambar PNG LUT tidak dapat dibaca")
        return try {
            parsePngBitmap(bmp)
        } finally {
            bmp.recycle()
        }
    }

    fun parsePngBitmap(bitmap: Bitmap): Lut3D {
        val width = bitmap.width
        val height = bitmap.height
        require(width >= 16 && height >= 16) { "Dimensi gambar LUT PNG terlalu kecil" }

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Format 1: Horizontal strip LUT (e.g., 1024x32 or 256x16 where width == height * height)
        if (width == height * height && height in 8..65) {
            val size = height
            val table = FloatArray(size * size * size * 3)
            for (b in 0 until size) {
                for (g in 0 until size) {
                    val rowStart = g * width + b * size
                    val outBase = (b * size * size + g * size) * 3
                    for (r in 0 until size) {
                        val c = pixels[rowStart + r]
                        val idx = outBase + r * 3
                        table[idx] = ((c ushr 16) and 0xFF) / 255f
                        table[idx + 1] = ((c ushr 8) and 0xFF) / 255f
                        table[idx + 2] = (c and 0xFF) / 255f
                    }
                }
            }
            val raw = Lut3D(size, table)
            return if (size > MAX_RUNTIME_GRID_SIZE) resample(raw, MAX_RUNTIME_GRID_SIZE) else raw
        }

        // Format 2: Square Hald CLUT or GPUImage grid (width == height, totalPixels = size^3)
        require(width == height) {
            "Dimensi PNG LUT harus persegi (mis. 512×512) atau strip horizontal (N²×N)"
        }
        val totalPixels = width * height
        val cubeSize = cbrt(totalPixels.toDouble()).roundToInt()
        require(cubeSize in 8..65 && cubeSize * cubeSize * cubeSize == totalPixels) {
            "Resolusi PNG LUT ($width×$height) tidak valid untuk 3D LUT"
        }

        val isSquareTileGrid = detectSquareTileGrid(pixels, width, cubeSize)
        val table = FloatArray(totalPixels * 3)

        if (isSquareTileGrid) {
            val tilesPerRow = width / cubeSize
            for (b in 0 until cubeSize) {
                val tileX = (b % tilesPerRow) * cubeSize
                val tileY = (b / tilesPerRow) * cubeSize
                for (g in 0 until cubeSize) {
                    val rowOffset = (tileY + g) * width + tileX
                    val outBase = (b * cubeSize * cubeSize + g * cubeSize) * 3
                    for (r in 0 until cubeSize) {
                        val c = pixels[rowOffset + r]
                        val idx = outBase + r * 3
                        table[idx] = ((c ushr 16) and 0xFF) / 255f
                        table[idx + 1] = ((c ushr 8) and 0xFF) / 255f
                        table[idx + 2] = (c and 0xFF) / 255f
                    }
                }
            }
        } else {
            // Standard row-major Hald CLUT: index = r + size * (g + size * b)
            for (i in 0 until totalPixels) {
                val c = pixels[i]
                val outIdx = i * 3
                table[outIdx] = ((c ushr 16) and 0xFF) / 255f
                table[outIdx + 1] = ((c ushr 8) and 0xFF) / 255f
                table[outIdx + 2] = (c and 0xFF) / 255f
            }
        }

        val raw = Lut3D(cubeSize, table)
        return if (cubeSize > MAX_RUNTIME_GRID_SIZE) resample(raw, MAX_RUNTIME_GRID_SIZE) else raw
    }

    /**
     * Distinguishes tiled square LUT grids (GPUImage 8x8 tiles on 512x512) from row-major Hald CLUT:
     * In Hald CLUT, moving down `(width / size - 1)` rows advances green near 100%,
     * whereas in a tiled grid green stays near `(tilesPerRow - 1) / size`.
     */
    private fun detectSquareTileGrid(pixels: IntArray, width: Int, cubeSize: Int): Boolean {
        if (width % cubeSize != 0) return false
        val tilesPerRow = width / cubeSize
        if (tilesPerRow <= 1) return false

        val probeRow = tilesPerRow - 1
        val probeColor = pixels[probeRow * width]
        val haldGreen = ((probeColor ushr 8) and 0xFF) / 255f
        return haldGreen < 0.45f
    }

    private fun normalizeDomain(value: Float, minVal: Float, maxVal: Float): Float {
        val span = maxVal - minVal
        if (span <= 1e-6f) return value.coerceIn(0f, 1f)
        return ((value - minVal) / span).coerceIn(0f, 1f)
    }

    private fun resample(source: Lut3D, targetSize: Int): Lut3D {
        val out = FloatArray(targetSize * targetSize * targetSize * 3)
        val denom = (targetSize - 1).toFloat()
        var idx = 0
        for (b in 0 until targetSize) {
            val bf = b / denom
            for (g in 0 until targetSize) {
                val gf = g / denom
                for (r in 0 until targetSize) {
                    val rf = r / denom
                    val sampled = LutApplier.sampleTrilinear(source, rf, gf, bf)
                    out[idx++] = sampled[0]
                    out[idx++] = sampled[1]
                    out[idx++] = sampled[2]
                }
            }
        }
        return Lut3D(targetSize, out)
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
