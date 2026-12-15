package com.photobooth.photobooth.util

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Self-contained GIF89a animated GIF encoder using a fast 256-color palette
 * (6x6x6 RGB cube + grayscale ramp) and LZW compression.
 */
class AnimatedGifEncoder {

    private var out: OutputStream? = null
    private var width = 0
    private var height = 0
    private var delayCs = 50 // 500 ms in centiseconds
    private var repeatCount = 0 // 0 = infinite loop
    private var started = false
    private var firstFrame = true

    private val paletteBytes = ByteArray(256 * 3)

    init {
        buildFastPalette()
    }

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
        if (firstFrame) {
            width = w
            height = h
            writeHeader(stream)
            writeLogicalScreenDescriptor(stream)
            writeGlobalColorTable(stream)
            writeNetscapeAppExtension(stream)
            firstFrame = false
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val indexedPixels = quantizePixels(pixels)

        writeGraphicControlExtension(stream)
        writeImageDescriptor(stream, w, h)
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

    private fun buildFastPalette() {
        var idx = 0
        // 216 web-safe RGB cube colors (indices 0..215)
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    paletteBytes[idx++] = (r * 51).toByte()
                    paletteBytes[idx++] = (g * 51).toByte()
                    paletteBytes[idx++] = (b * 51).toByte()
                }
            }
        }
        // 40 grayscale shades (indices 216..255) for smoother monochrome/skin gradients
        for (i in 0 until 40) {
            val gray = ((i * 255) / 39).toByte()
            paletteBytes[idx++] = gray
            paletteBytes[idx++] = gray
            paletteBytes[idx++] = gray
        }
    }

    private fun quantizePixels(argb: IntArray): ByteArray {
        val outIndices = ByteArray(argb.size)
        for (i in argb.indices) {
            val c = argb[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val rIdx = (r + 25) / 51
            val gIdx = (g + 25) / 51
            val bIdx = (b + 25) / 51
            outIndices[i] = (rIdx * 36 + gIdx * 6 + bIdx).toByte()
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
        stream.write(0) // Background color index
        stream.write(0) // Pixel aspect ratio
    }

    private fun writeGlobalColorTable(stream: OutputStream) {
        stream.write(paletteBytes)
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
        stream.write(0) // Disposal none, no transparency
        writeShort(stream, delayCs)
        stream.write(0)
        stream.write(0)
    }

    private fun writeImageDescriptor(stream: OutputStream, w: Int, h: Int) {
        stream.write(0x2C)
        writeShort(stream, 0)
        writeShort(stream, 0)
        writeShort(stream, w)
        writeShort(stream, h)
        stream.write(0) // Use Global Color Table
    }

    private fun writeLzwImageData(stream: OutputStream, indexedPixels: ByteArray) {
        val minCodeSize = 8
        stream.write(minCodeSize)

        val clearCode = 1 shl minCodeSize
        val eofCode = clearCode + 1
        val maxTableSize = 4096

        val lzwBytes = ByteArrayOutputStream()
        val bitWriter = BitPacker(lzwBytes)

        var codeSize = minCodeSize + 1
        var nextCode = eofCode + 1
        val dict = HashMap<Int, Int>(4096)

        fun resetDict() {
            dict.clear()
            codeSize = minCodeSize + 1
            nextCode = eofCode + 1
        }

        bitWriter.writeBits(clearCode, codeSize)
        if (indexedPixels.isNotEmpty()) {
            var prefix = indexedPixels[0].toInt() and 0xFF
            for (i in 1 until indexedPixels.size) {
                val ch = indexedPixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or ch
                val existing = dict[key]
                if (existing != null) {
                    prefix = existing
                } else {
                    bitWriter.writeBits(prefix, codeSize)
                    if (nextCode < maxTableSize) {
                        dict[key] = nextCode++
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
        stream.write(0) // Block terminator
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
