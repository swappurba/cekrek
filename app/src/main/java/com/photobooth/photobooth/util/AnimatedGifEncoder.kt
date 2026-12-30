package com.photobooth.photobooth.util

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.PriorityQueue
import kotlin.math.max
import kotlin.math.min

/**
 * Self-contained GIF89a animated GIF encoder with per-frame adaptive 256-color
 * Median Cut quantization, Floyd-Steinberg dithering, and zero-allocation primitive LZW.
 */
class AnimatedGifEncoder {

    private var out: OutputStream? = null
    private var width = 0
    private var height = 0
    private var delayCs = 50 // 500 ms in centiseconds
    private var repeatCount = 0 // 0 = infinite loop
    private var started = false
    private var firstFrame = true

    fun setDelay(ms: Int) {
        delayCs = (ms / 10).coerceAtLeast(1)
    }

    fun setRepeat(loopCount: Int) {
        repeatCount = loopCount.coerceAtLeast(0)
    }

    fun start(outputStream: OutputStream): Boolean {
        out = outputStream
        started = true
        firstFrame = true
        return true
    }

    fun addFrame(bitmap: Bitmap): Boolean {
        val stream = out ?: return false
        if (!started) return false

        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val palette = buildAdaptivePalette(pixels)
        val paletteBytes = paletteToBytes(palette)
        val indexedPixels = quantizeWithFloydSteinberg(pixels, w, h, palette)

        val writeLocalTable: Boolean
        if (firstFrame) {
            width = w
            height = h
            writeHeader(stream)
            writeLogicalScreenDescriptor(stream)
            stream.write(paletteBytes) // Global Color Table = frame 1 palette
            writeNetscapeAppExtension(stream)
            firstFrame = false
            writeLocalTable = false
        } else {
            writeLocalTable = true
        }

        writeGraphicControlExtension(stream)
        writeImageDescriptor(stream, w, h, hasLocalColorTable = writeLocalTable)
        if (writeLocalTable) {
            stream.write(paletteBytes)
        }
        writeLzwImageData(stream, indexedPixels)
        return true
    }

    fun finish(): Boolean {
        val stream = out ?: return false
        if (!started) return false
        stream.write(0x3B) // GIF Trailer
        stream.flush()
        started = false
        out = null
        return true
    }

    private class ColorBox(
        val start: Int,
        val end: Int,
        val keys: IntArray,
        val counts: IntArray
    ) {
        var minR = 31
        var maxR = 0
        var minG = 31
        var maxG = 0
        var minB = 31
        var maxB = 0
        var totalWeight = 0L

        init {
            for (i in start until end) {
                val key = keys[i]
                val r = (key ushr 10) and 0x1F
                val g = (key ushr 5) and 0x1F
                val b = key and 0x1F
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (g < minG) minG = g
                if (g > maxG) maxG = g
                if (b < minB) minB = b
                if (b > maxB) maxB = b
                totalWeight += counts[key]
            }
        }

        val spanR: Int get() = maxR - minR
        val spanG: Int get() = maxG - minG
        val spanB: Int get() = maxB - minB
        val volumeScore: Int get() = max(spanR, max(spanG, spanB))
        val canSplit: Boolean get() = (end - start) > 1 && volumeScore > 0
    }

    /**
     * Builds an adaptive 256-color RGB palette using Median Cut over a 15-bit (5-5-5) histogram.
     */
    private fun buildAdaptivePalette(argb: IntArray): IntArray {
        val counts = IntArray(32768)
        for (c in argb) {
            val r5 = (c ushr 19) and 0x1F
            val g5 = (c ushr 11) and 0x1F
            val b5 = (c ushr 3) and 0x1F
            counts[(r5 shl 10) or (g5 shl 5) or b5]++
        }

        var uniqueCount = 0
        for (i in counts.indices) {
            if (counts[i] > 0) uniqueCount++
        }
        if (uniqueCount == 0) return IntArray(256)

        val keys = IntArray(uniqueCount)
        var k = 0
        for (i in counts.indices) {
            if (counts[i] > 0) keys[k++] = i
        }

        if (uniqueCount <= 256) {
            val palette = IntArray(256)
            for (i in 0 until uniqueCount) {
                val key = keys[i]
                val r = (((key ushr 10) and 0x1F) shl 3) or (((key ushr 10) and 0x1F) ushr 2)
                val g = (((key ushr 5) and 0x1F) shl 3) or (((key ushr 5) and 0x1F) ushr 2)
                val b = ((key and 0x1F) shl 3) or ((key and 0x1F) ushr 2)
                palette[i] = (r shl 16) or (g shl 8) or b
            }
            return palette
        }

        val queue = PriorityQueue<ColorBox>(256) { a, b ->
            // Prefer splitting boxes covering more pixels * widest color span.
            val scoreA = a.totalWeight * a.volumeScore
            val scoreB = b.totalWeight * b.volumeScore
            scoreB.compareTo(scoreA)
        }
        queue.add(ColorBox(0, uniqueCount, keys, counts))

        val finalBoxes = ArrayList<ColorBox>(256)
        while (queue.isNotEmpty() && (queue.size + finalBoxes.size) < 256) {
            val box = queue.poll() ?: break
            if (!box.canSplit) {
                finalBoxes.add(box)
                continue
            }

            val axis = when {
                box.spanR >= box.spanG && box.spanR >= box.spanB -> 0
                box.spanG >= box.spanB -> 1
                else -> 2
            }

            sortBoxByAxis(keys, box.start, box.end, axis)

            val halfWeight = box.totalWeight / 2L
            var acc = 0L
            var splitIdx = box.start + 1
            for (i in box.start until (box.end - 1)) {
                acc += counts[keys[i]]
                splitIdx = i + 1
                if (acc >= halfWeight) break
            }

            queue.add(ColorBox(box.start, splitIdx, keys, counts))
            queue.add(ColorBox(splitIdx, box.end, keys, counts))
        }

        while (queue.isNotEmpty()) {
            finalBoxes.add(queue.poll()!!)
        }

        val palette = IntArray(256)
        val limit = min(256, finalBoxes.size)
        for (i in 0 until limit) {
            val box = finalBoxes[i]
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L
            var wSum = 0L
            for (j in box.start until box.end) {
                val key = keys[j]
                val w = counts[key].toLong()
                val r8 = (((key ushr 10) and 0x1F) shl 3) or (((key ushr 10) and 0x1F) ushr 2)
                val g8 = (((key ushr 5) and 0x1F) shl 3) or (((key ushr 5) and 0x1F) ushr 2)
                val b8 = ((key and 0x1F) shl 3) or ((key and 0x1F) ushr 2)
                sumR += r8 * w
                sumG += g8 * w
                sumB += b8 * w
                wSum += w
            }
            if (wSum > 0L) {
                val avgR = (sumR / wSum).toInt().coerceIn(0, 255)
                val avgG = (sumG / wSum).toInt().coerceIn(0, 255)
                val avgB = (sumB / wSum).toInt().coerceIn(0, 255)
                palette[i] = (avgR shl 16) or (avgG shl 8) or avgB
            }
        }
        return palette
    }

    private fun sortBoxByAxis(keys: IntArray, start: Int, end: Int, axis: Int) {
        // Counting sort over 32 levels (0..31) in O(N) time — faster than boxing sort.
        val buckets = IntArray(32)
        val shift = when (axis) {
            0 -> 10
            1 -> 5
            else -> 0
        }
        for (i in start until end) {
            buckets[(keys[i] ushr shift) and 0x1F]++
        }
        val offsets = IntArray(32)
        var pos = 0
        for (b in 0 until 32) {
            offsets[b] = pos
            pos += buckets[b]
        }
        val temp = IntArray(end - start)
        for (i in start until end) {
            val v = (keys[i] ushr shift) and 0x1F
            temp[offsets[v]++] = keys[i]
        }
        temp.copyInto(keys, start)
    }

    private fun paletteToBytes(palette: IntArray): ByteArray {
        val bytes = ByteArray(256 * 3)
        var idx = 0
        for (i in 0 until 256) {
            val c = palette[i]
            bytes[idx++] = ((c ushr 16) and 0xFF).toByte()
            bytes[idx++] = ((c ushr 8) and 0xFF).toByte()
            bytes[idx++] = (c and 0xFF).toByte()
        }
        return bytes
    }

    /**
     * Maps pixels to the adaptive palette using cached 15-bit nearest-neighbor lookup
     * combined with Floyd-Steinberg error diffusion to remove color banding.
     */
    private fun quantizeWithFloydSteinberg(
        argb: IntArray,
        w: Int,
        h: Int,
        palette: IntArray
    ): ByteArray {
        val outIndices = ByteArray(w * h)
        val cache = IntArray(32768) { -1 }
        val palR = IntArray(256) { (palette[it] ushr 16) and 0xFF }
        val palG = IntArray(256) { (palette[it] ushr 8) and 0xFF }
        val palB = IntArray(256) { palette[it] and 0xFF }

        fun nearestColorIndex(r: Int, g: Int, b: Int): Int {
            val key = ((r ushr 3) shl 10) or ((g ushr 3) shl 5) or (b ushr 3)
            val cached = cache[key]
            if (cached >= 0) return cached

            var bestIdx = 0
            var bestDist = Int.MAX_VALUE
            for (i in 0 until 256) {
                val dr = r - palR[i]
                val dg = g - palG[i]
                val db = b - palB[i]
                // Perceptual luminance-weighted squared RGB distance.
                val dist = dr * dr * 3 + dg * dg * 4 + db * db * 2
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                    if (dist == 0) break
                }
            }
            cache[key] = bestIdx
            return bestIdx
        }

        // Two-row signed RGB error diffusion buffers (padded by 1 pixel on left and right).
        val rowStride = (w + 2) * 3
        var errCurr = IntArray(rowStride)
        var errNext = IntArray(rowStride)

        for (y in 0 until h) {
            errNext.fill(0)
            val rowOffset = y * w
            for (x in 0 until w) {
                val c = argb[rowOffset + x]
                val errPos = (x + 1) * 3

                val r = (((c ushr 16) and 0xFF) + (errCurr[errPos] shr 4)).coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) + (errCurr[errPos + 1] shr 4)).coerceIn(0, 255)
                val b = ((c and 0xFF) + (errCurr[errPos + 2] shr 4)).coerceIn(0, 255)

                val idx = nearestColorIndex(r, g, b)
                outIndices[rowOffset + x] = idx.toByte()

                val er = (r - palR[idx]).coerceIn(-64, 64)
                val eg = (g - palG[idx]).coerceIn(-64, 64)
                val eb = (b - palB[idx]).coerceIn(-64, 64)

                // Floyd-Steinberg diffusion (pre-multiplied by 16 via shr 4 above):
                // right: 7/16, bottom-left: 3/16, bottom: 5/16, bottom-right: 1/16
                val rightPos = errPos + 3
                errCurr[rightPos] += er * 7
                errCurr[rightPos + 1] += eg * 7
                errCurr[rightPos + 2] += eb * 7

                val blPos = errPos - 3
                errNext[blPos] += er * 3
                errNext[blPos + 1] += eg * 3
                errNext[blPos + 2] += eb * 3

                errNext[errPos] += er * 5
                errNext[errPos + 1] += eg * 5
                errNext[errPos + 2] += eb * 5

                errNext[rightPos] += er
                errNext[rightPos + 1] += eg
                errNext[rightPos + 2] += eb
            }
            val tmp = errCurr
            errCurr = errNext
            errNext = tmp
        }
        return outIndices
    }

    private fun writeHeader(stream: OutputStream) {
        stream.write("GIF89a".toByteArray(Charsets.US_ASCII))
    }

    private fun writeLogicalScreenDescriptor(stream: OutputStream) {
        writeShort(stream, width)
        writeShort(stream, height)
        // Global Color Table Flag (1) | Color Res (7) | Sort (0) | Size of GCT (7 => 256 colors)
        stream.write(0xF7)
        stream.write(0)
        stream.write(0)
    }

    private fun writeNetscapeAppExtension(stream: OutputStream) {
        stream.write(0x21)
        stream.write(0xFF)
        stream.write(11)
        stream.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        stream.write(3)
        stream.write(1)
        writeShort(stream, repeatCount)
        stream.write(0)
    }

    private fun writeGraphicControlExtension(stream: OutputStream) {
        stream.write(0x21)
        stream.write(0xF9)
        stream.write(4)
        stream.write(0)
        writeShort(stream, delayCs)
        stream.write(0)
        stream.write(0)
    }

    private fun writeImageDescriptor(
        stream: OutputStream,
        w: Int,
        h: Int,
        hasLocalColorTable: Boolean
    ) {
        stream.write(0x2C)
        writeShort(stream, 0)
        writeShort(stream, 0)
        writeShort(stream, w)
        writeShort(stream, h)
        // 0x87 = Local Color Table Flag (1) + Size (7 => 256 colors)
        stream.write(if (hasLocalColorTable) 0x87 else 0x00)
    }

    private fun writeLzwImageData(stream: OutputStream, indexedPixels: ByteArray) {
        val minCodeSize = 8
        stream.write(minCodeSize)

        val clearCode = 1 shl minCodeSize
        val eofCode = clearCode + 1
        val maxTableSize = 4096
        val hashSize = 8192 // Power of 2 > 4096 for fast open-addressing lookup

        val lzwBytes = ByteArrayOutputStream(indexedPixels.size / 2 + 1024)
        val bitWriter = BitPacker(lzwBytes)

        var codeSize = minCodeSize + 1
        var nextCode = eofCode + 1
        val hashKeys = IntArray(hashSize) { -1 }
        val hashVals = IntArray(hashSize)

        fun resetDict() {
            hashKeys.fill(-1)
            codeSize = minCodeSize + 1
            nextCode = eofCode + 1
        }

        bitWriter.writeBits(clearCode, codeSize)
        if (indexedPixels.isNotEmpty()) {
            var prefix = indexedPixels[0].toInt() and 0xFF
            for (i in 1 until indexedPixels.size) {
                val ch = indexedPixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or ch
                var slot = ((key * 0x9E3779B1.toInt()) ushr 19) and (hashSize - 1)
                var foundCode = -1
                while (true) {
                    val existingKey = hashKeys[slot]
                    if (existingKey == key) {
                        foundCode = hashVals[slot]
                        break
                    }
                    if (existingKey == -1) break
                    slot = (slot + 1) and (hashSize - 1)
                }

                if (foundCode >= 0) {
                    prefix = foundCode
                } else {
                    bitWriter.writeBits(prefix, codeSize)
                    if (nextCode < maxTableSize) {
                        hashKeys[slot] = key
                        hashVals[slot] = nextCode++
                        if (nextCode > (1 shl codeSize) && codeSize < 12) {
                            codeSize++
                        }
                    } else {
                        bitWriter.writeBits(clearCode, codeSize)
                        resetDict()
                    }
                    prefix = ch
                }
            }
            bitWriter.writeBits(prefix, codeSize)
        }
        bitWriter.writeBits(eofCode, codeSize)
        bitWriter.flush()

        val encoded = lzwBytes.toByteArray()
        var offset = 0
        while (offset < encoded.size) {
            val blockSize = minOf(255, encoded.size - offset)
            stream.write(blockSize)
            stream.write(encoded, offset, blockSize)
            offset += blockSize
        }
        stream.write(0)
    }

    private fun writeShort(stream: OutputStream, value: Int) {
        stream.write(value and 0xFF)
        stream.write((value ushr 8) and 0xFF)
    }

    private class BitPacker(private val out: ByteArrayOutputStream) {
        private var currentAccum = 0
        private var currentBits = 0

        fun writeBits(code: Int, bitCount: Int) {
            currentAccum = currentAccum or (code shl currentBits)
            currentBits += bitCount
            while (currentBits >= 8) {
                out.write(currentAccum and 0xFF)
                currentAccum = currentAccum ushr 8
                currentBits -= 8
            }
        }

        fun flush() {
            if (currentBits > 0) {
                out.write(currentAccum and 0xFF)
                currentAccum = 0
                currentBits = 0
            }
        }
    }
}
