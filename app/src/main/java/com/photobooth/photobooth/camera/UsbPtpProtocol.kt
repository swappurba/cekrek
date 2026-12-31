package com.photobooth.photobooth.camera

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class CameraPtpBrand(val displayName: String) {
    SONY("Sony"),
    CANON("Canon EOS"),
    NIKON("Nikon"),
    FUJIFILM("Fujifilm"),
    PANASONIC("Panasonic Lumix"),
    OLYMPUS("Olympus / OM System"),
    GENERIC_PTP("Kamera PTP USB")
}

internal data class PtpContainerHeader(
    val length: Int,
    val type: Int,
    val code: Int,
    val transactionId: Int
)

internal data class PtpDeviceInfo(
    val vendorExtensionId: Int,
    val manufacturer: String,
    val model: String,
    val supportedOps: Set<Int>
)

internal data class SonyExtDeviceInfo(
    val version: Int,
    val extCodes: Set<Int>
)

internal data class CanonEosEvent(
    val code: Int,
    val handle: Int? = null,
    val objectFormat: Int? = null,
    val isTransferRequest: Boolean = false
)

internal data class NikonEvent(
    val code: Int,
    val param1: Int
)

/**
 * Pure Kotlin Picture Transfer Protocol (PTP / USB Still Image Class 1.0) encoder
 * and binary response/event parser supporting Sony, Canon EOS, Nikon, Fujifilm,
 * Panasonic, Olympus, and standard PTP DSLR/mirrorless cameras over USB OTG.
 */
internal object UsbPtpProtocol {
    // USB Vendor IDs (USB-IF)
    const val VID_CANON = 0x04A9
    const val VID_NIKON = 0x04B0
    const val VID_SONY = 0x054C
    const val VID_FUJIFILM = 0x04CB
    const val VID_PANASONIC = 0x04DA
    const val VID_OLYMPUS = 0x07B4
    const val VID_PENTAX = 0x0A17
    const val VID_RICOH_PENTAX = 0x25FB

    // PTP Vendor Extension IDs (DeviceInfo.VendorExtensionID)
    const val VENDOR_EXT_NIKON = 0x0000000A
    const val VENDOR_EXT_CANON = 0x0000000B
    const val VENDOR_EXT_PENTAX = 0x0000000D
    const val VENDOR_EXT_FUJI = 0x0000000E
    const val VENDOR_EXT_SONY = 0x00000011
    const val VENDOR_EXT_PANASONIC = 0x0000001C

    const val CONTAINER_COMMAND = 0x0001
    const val CONTAINER_DATA = 0x0002
    const val CONTAINER_RESPONSE = 0x0003
    const val CONTAINER_EVENT = 0x0004

    // Standard PTP operation codes
    const val OC_GET_DEVICE_INFO = 0x1001
    const val OC_OPEN_SESSION = 0x1002
    const val OC_CLOSE_SESSION = 0x1003
    const val OC_GET_OBJECT_HANDLES = 0x1007
    const val OC_GET_OBJECT_INFO = 0x1008
    const val OC_GET_OBJECT = 0x1009
    const val OC_DELETE_OBJECT = 0x100A
    const val OC_INITIATE_CAPTURE = 0x100E
    const val OC_GET_DEVICE_PROP_VALUE = 0x1015
    const val OC_SET_DEVICE_PROP_VALUE = 0x1016
    const val OC_GET_PARTIAL_OBJECT = 0x101B
    const val OC_INITIATE_OPEN_CAPTURE = 0x101C
    const val OC_TERMINATE_OPEN_CAPTURE = 0x1018

    // Standard PTP response codes
    const val RC_OK = 0x2001
    const val RC_OPERATION_NOT_SUPPORTED = 0x2005
    const val RC_PARAMETER_NOT_SUPPORTED = 0x2006
    const val RC_INVALID_OBJECT_HANDLE = 0x2009
    const val RC_ACCESS_DENIED = 0x200F
    const val RC_DEVICE_BUSY = 0x2019
    const val RC_SESSION_ALREADY_OPEN = 0x201E

    // Standard PTP event & object format codes
    const val EC_OBJECT_ADDED = 0x4002
    const val EC_CAPTURE_COMPLETE = 0x400D
    const val OFC_ASSOCIATION = 0x3001
    const val OFC_EXIF_JPEG = 0x3801
    const val OFC_JFIF = 0x3808
    const val SPECIAL_STORAGE_ALL = 0xFFFFFFFF.toInt()

    // Sony SDIO PC Remote vendor operations & properties
    const val OC_SONY_SDIO_CONNECT = 0x9201
    const val OC_SONY_GET_EXT_DEVICE_INFO = 0x9202
    const val OC_SONY_SET_EXT_PROP_VALUE = 0x9205
    const val OC_SONY_CONTROL_DEVICE = 0x9207
    const val OC_SONY_GET_ALL_EXT_PROP_INFO = 0x9209
    const val EC_SONY_OBJECT_ADDED = 0xC201
    const val DPC_FOCUS_MODE = 0x500A
    const val DPC_SONY_FOCUS_FOUND = 0xD213
    const val DPC_SONY_OBJECT_IN_MEMORY = 0xD215
    const val DPC_SONY_PRIORITY_MODE = 0xD25A
    const val DPC_SONY_SHUTTER_HALF = 0xD2C1
    const val DPC_SONY_SHUTTER_FULL = 0xD2C2
    val SONY_HANDLE_CAPTURED_IMAGE: Int = 0xFFFFC001.toInt()
    val SONY_HANDLE_LIVE_VIEW: Int = 0xFFFFC002.toInt()

    // Canon EOS vendor operations, properties & events
    const val OC_CANON_EOS_GET_PARTIAL_OBJECT = 0x9107
    const val OC_CANON_EOS_REMOTE_RELEASE = 0x910F
    const val OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX = 0x9110
    const val OC_CANON_EOS_SET_REMOTE_MODE = 0x9114
    const val OC_CANON_EOS_SET_EVENT_MODE = 0x9115
    const val OC_CANON_EOS_GET_EVENT = 0x9116
    const val OC_CANON_EOS_TRANSFER_COMPLETE = 0x9117
    const val OC_CANON_EOS_SET_PC_HDD_CAPACITY = 0x911A
    const val OC_CANON_EOS_KEEP_DEVICE_ON = 0x911D
    const val OC_CANON_EOS_REMOTE_RELEASE_ON = 0x9128
    const val OC_CANON_EOS_REMOTE_RELEASE_OFF = 0x9129
    const val OC_CANON_EOS_GET_VIEWFINDER_DATA = 0x9153
    const val OC_CANON_EOS_DO_AF = 0x9154
    const val OC_CANON_VIEWFINDER_ON = 0x900B
    const val OC_CANON_GET_VIEWFINDER_IMAGE = 0x901D
    const val RC_CANON_EOS_NOT_READY = 0xA102
    const val DPC_CANON_EOS_CAPTURE_DESTINATION = 0xD11C
    const val DPC_CANON_EOS_EVF_OUTPUT_DEVICE = 0xD1B0
    const val DPC_CANON_EOS_EVF_MODE = 0xD1B1
    const val EC_CANON_EOS_OBJECT_ADDED_EX = 0xC181
    const val EC_CANON_EOS_REQUEST_OBJECT_TRANSFER = 0xC186
    const val EC_CANON_EOS_OBJECT_ADDED_EX64 = 0xC1A7
    const val EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_64 = 0xC1A9
    const val EC_CANON_EOS_OBJECT_ADDED_EX64_LFN = 0xC1B6
    const val EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_64_LFN = 0xC1B8
    const val EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_DT = 0xC190
    const val EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_DEVELOP = 0xC197

    // Nikon vendor operations, properties & events
    const val OC_NIKON_CAPTURE_SDRAM = 0x90C0
    const val OC_NIKON_CHANGE_CAMERA_MODE = 0x90C2
    const val OC_NIKON_GET_EVENT = 0x90C7
    const val OC_NIKON_DEVICE_READY = 0x90C8
    const val OC_NIKON_START_LIVE_VIEW = 0x9201
    const val OC_NIKON_END_LIVE_VIEW = 0x9202
    const val OC_NIKON_GET_LIVE_VIEW_IMG = 0x9203
    const val OC_NIKON_INITIATE_CAPTURE_REC_IN_MEDIA = 0x9207
    const val RC_NIKON_INVALID_STATUS = 0xA002
    const val RC_NIKON_CHANGE_MODE_FAILED = 0xA003
    const val DPC_NIKON_RECORDING_MEDIA = 0xD10B
    const val EC_NIKON_OBJECT_ADDED_IN_SDRAM = 0xC101
    const val EC_NIKON_CAPTURE_COMPLETE_SDRAM = 0xC102
    val NIKON_HANDLE_SDRAM_FALLBACK: Int = 0xFFFF0001.toInt()

    // Fujifilm vendor operations & virtual live-view handle
    const val OC_FUJI_GET_CAPTURE_PREVIEW = 0x9022
    val FUJI_HANDLE_LIVE_VIEW: Int = 0x80000001.toInt()

    // Panasonic & Olympus vendor operations
    const val OC_PANASONIC_INITIATE_CAPTURE = 0x9404
    const val OC_PANASONIC_LIVEVIEW = 0x9412
    const val OC_PANASONIC_LIVEVIEW_IMAGE = 0x9706
    const val OC_OLYMPUS_CAPTURE = 0x9101
    const val OC_OLYMPUS_SET_CAMERA_CONTROL_MODE = 0x910B
    const val OC_OLYMPUS_OMD_CAPTURE = 0x9481
    const val OC_OLYMPUS_GET_LIVE_VIEW_IMAGE = 0x9484

    // PTP Data Types
    private const val DTC_INT8 = 0x0001
    private const val DTC_UINT8 = 0x0002
    private const val DTC_INT16 = 0x0003
    private const val DTC_UINT16 = 0x0004
    private const val DTC_INT32 = 0x0005
    private const val DTC_UINT32 = 0x0006
    private const val DTC_INT64 = 0x0007
    private const val DTC_UINT64 = 0x0008
    private const val DTC_INT128 = 0x0009
    private const val DTC_UINT128 = 0x000A
    private const val DTC_ARRAY_MASK = 0x4000
    private const val DTC_STR = 0xFFFF

    private const val DPFF_RANGE = 0x01
    private const val DPFF_ENUMERATION = 0x02

    fun detectBrand(usbVendorId: Int, vendorExtensionId: Int? = null): CameraPtpBrand {
        return when (usbVendorId) {
            VID_SONY -> CameraPtpBrand.SONY
            VID_CANON -> CameraPtpBrand.CANON
            VID_NIKON -> CameraPtpBrand.NIKON
            VID_FUJIFILM -> CameraPtpBrand.FUJIFILM
            VID_PANASONIC -> CameraPtpBrand.PANASONIC
            VID_OLYMPUS -> CameraPtpBrand.OLYMPUS
            else -> when (vendorExtensionId) {
                VENDOR_EXT_SONY -> CameraPtpBrand.SONY
                VENDOR_EXT_CANON -> CameraPtpBrand.CANON
                VENDOR_EXT_NIKON -> CameraPtpBrand.NIKON
                VENDOR_EXT_FUJI -> CameraPtpBrand.FUJIFILM
                VENDOR_EXT_PANASONIC -> CameraPtpBrand.PANASONIC
                else -> CameraPtpBrand.GENERIC_PTP
            }
        }
    }

    fun buildCommandContainer(
        opcode: Int,
        transactionId: Int,
        vararg params: Int
    ): ByteArray {
        val length = 12 + params.size * 4
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(CONTAINER_COMMAND.toShort())
        buf.putShort(opcode.toShort())
        buf.putInt(transactionId)
        for (p in params) {
            buf.putInt(p)
        }
        return buf.array()
    }

    fun buildDataContainer(
        opcode: Int,
        transactionId: Int,
        payload: ByteArray
    ): ByteArray {
        val length = 12 + payload.size
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(CONTAINER_DATA.toShort())
        buf.putShort(opcode.toShort())
        buf.putInt(transactionId)
        buf.put(payload)
        return buf.array()
    }

    fun buildUint8Payload(value: Int): ByteArray = byteArrayOf(value.toByte())

    fun buildUint16Payload(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()

    fun buildCanonEosSetPropPayload(propCode: Int, value: Int): ByteArray =
        ByteBuffer.allocate(12)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(12)
            .putInt(propCode)
            .putInt(value)
            .array()

    fun parseContainerHeader(bytes: ByteArray, availableLength: Int = bytes.size): PtpContainerHeader? {
        if (availableLength < 12 || bytes.size < 12) return null
        val buf = ByteBuffer.wrap(bytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
        val length = buf.int
        val type = buf.short.toInt() and 0xFFFF
        val code = buf.short.toInt() and 0xFFFF
        val transId = buf.int
        return PtpContainerHeader(
            length = length,
            type = type,
            code = code,
            transactionId = transId
        )
    }

    fun isSonyUsbLiveViewUnsupported(usbProductId: Int, model: String): Boolean {
        if (usbProductId == 0x094C || usbProductId == 0x094D || usbProductId == 0x094E) {
            return true
        }
        val normalized = model.trim().uppercase()
        return normalized == "ILCE-7" ||
            normalized == "ILCE-7R" ||
            normalized == "ILCE-6000"
    }

    fun parseSonyExtDeviceInfo(blob: ByteArray): SonyExtDeviceInfo {
        if (blob.size < 6) return SonyExtDeviceInfo(0, emptySet())
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val version = buf.short.toInt() and 0xFFFF
        val props = readUint16Array(buf)
        val controls = readUint16Array(buf)
        return SonyExtDeviceInfo(version = version, extCodes = (props + controls).toSet())
    }

    fun parseDeviceInfo(blob: ByteArray): PtpDeviceInfo {
        if (blob.size < 12) {
            return PtpDeviceInfo(0, "", "", emptySet())
        }
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        buf.short // StandardVersion
        val vendorExtId = buf.int
        buf.short // VendorExtensionVersion
        skipPtpString(buf) // VendorExtensionDesc
        if (buf.remaining() < 2) {
            return PtpDeviceInfo(vendorExtId, "", "", emptySet())
        }
        buf.short // FunctionalMode
        val ops = readUint16Array(buf).toSet()
        readUint16Array(buf) // EventsSupported
        readUint16Array(buf) // DevicePropertiesSupported
        readUint16Array(buf) // CaptureFormats
        readUint16Array(buf) // ImageFormats
        val manufacturer = readPtpString(buf)
        val model = readPtpString(buf)
        return PtpDeviceInfo(
            vendorExtensionId = vendorExtId,
            manufacturer = manufacturer,
            model = model,
            supportedOps = ops
        )
    }

    fun parseObjectHandles(blob: ByteArray): List<Int> {
        if (blob.size < 4) return emptyList()
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val count = buf.int
        if (count <= 0 || count > buf.remaining() / 4) return emptyList()
        return List(count) { buf.int }
    }

    fun findNewHandles(before: List<Int>, after: List<Int>): List<Int> {
        val beforeSet = before.toHashSet()
        return after.filter { it !in beforeSet }.asReversed()
    }

    fun parseObjectInfoFormat(blob: ByteArray): Int {
        if (blob.size < 6) return 0
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        buf.int // StorageID
        return buf.short.toInt() and 0xFFFF
    }

    /**
     * Parses Canon EOS `GetViewFinderData` (`0x9153`) response segments (`[len, type, ...]`)
     * and returns the JPEG slice (types 1, 9, or 11), falling back to raw SOI scan.
     */
    fun extractCanonEosViewFinderJpeg(blob: ByteArray): ByteArray? {
        if (blob.size < 10) return null
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 0
        while (offset + 8 <= blob.size) {
            buf.position(offset)
            val segLen = buf.int
            val segType = buf.int
            if (segLen < 8 || segLen > blob.size - offset) break
            if ((segType == 1 || segType == 9 || segType == 11) && segLen > 8) {
                val jpegSlice = blob.copyOfRange(offset + 8, offset + segLen)
                return extractJpegFromPayload(jpegSlice) ?: jpegSlice
            }
            offset += segLen
        }
        return extractJpegFromPayload(blob)
    }

    /**
     * Parses Canon EOS `GetEvent` (`0x9116`) variable-size event records into
     * typed transfer/added object notifications.
     */
    fun parseCanonEosEvents(blob: ByteArray): List<CanonEosEvent> {
        if (blob.size < 8) return emptyList()
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val events = mutableListOf<CanonEosEvent>()
        var offset = 0
        while (offset + 8 <= blob.size) {
            buf.position(offset)
            val size = buf.int
            val code = buf.int
            if (size == 8 && code == 0) break
            if (size < 8 || size > blob.size - offset) break

            when (code) {
                EC_CANON_EOS_REQUEST_OBJECT_TRANSFER,
                EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_64,
                EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_64_LFN,
                EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_DT,
                EC_CANON_EOS_REQUEST_OBJECT_TRANSFER_DEVELOP -> {
                    if (size >= 0x0C) {
                        buf.position(offset + 0x08)
                        val handle = buf.int
                        val format = if (size >= 0x10) {
                            buf.short.toInt() and 0xFFFF
                        } else {
                            null
                        }
                        events += CanonEosEvent(
                            code = code,
                            handle = handle,
                            objectFormat = format,
                            isTransferRequest = true
                        )
                    }
                }

                EC_CANON_EOS_OBJECT_ADDED_EX,
                EC_CANON_EOS_OBJECT_ADDED_EX64 -> {
                    if (size >= 0x0C) {
                        buf.position(offset + 0x08)
                        val handle = buf.int
                        val format = if (size >= 0x14) {
                            buf.int // StorageID
                            buf.short.toInt() and 0xFFFF
                        } else {
                            null
                        }
                        events += CanonEosEvent(
                            code = code,
                            handle = handle,
                            objectFormat = format,
                            isTransferRequest = false
                        )
                    }
                }

                EC_CANON_EOS_OBJECT_ADDED_EX64_LFN -> {
                    if (size >= 0x12) {
                        buf.position(offset + 0x08)
                        val handle = buf.int
                        buf.position(offset + 0x10)
                        val format = buf.short.toInt() and 0xFFFF
                        events += CanonEosEvent(
                            code = code,
                            handle = handle,
                            objectFormat = format,
                            isTransferRequest = false
                        )
                    }
                }
            }
            offset += size
        }
        return events
    }

    fun extractCanonEosEventCodes(blob: ByteArray): List<Int> {
        if (blob.size < 8) return emptyList()
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val codes = mutableListOf<Int>()
        var offset = 0
        while (offset + 8 <= blob.size) {
            buf.position(offset)
            val size = buf.int
            val code = buf.int
            if (size == 8 && code == 0) break
            if (size < 8 || size > blob.size - offset) break
            codes += code
            offset += size
        }
        return codes
    }

    /**
     * Parses Nikon `GetEvent` (`0x90C7`) packed array: `uint16 count` followed by
     * `[uint16 code, uint32 param1]` tuples.
     */
    fun parseNikonEvents(blob: ByteArray): List<NikonEvent> {
        if (blob.size < 2) return emptyList()
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val count = buf.short.toInt() and 0xFFFF
        val maxPossible = (blob.size - 2) / 6
        val safeCount = count.coerceAtMost(maxPossible)
        if (safeCount <= 0) return emptyList()
        return List(safeCount) {
            val code = buf.short.toInt() and 0xFFFF
            val param1 = buf.int
            NikonEvent(code = code, param1 = param1)
        }
    }

    /**
     * Extracts JPEG bytes from Live View or captured payloads across brands:
     * handles Sony's 4-byte LE offset prefix, direct JPEG at index 0, and
     * Nikon/Panasonic/RAW-preview wrapper headers via SOI/EOI marker scan.
     */
    fun extractJpegFromPayload(payload: ByteArray): ByteArray? {
        if (payload.size < 4) return null

        // Sony Live View & virtual buffer objects often carry a 4-byte LE offset to JPEG SOI.
        val leOffset = (payload[0].toInt() and 0xFF) or
            ((payload[1].toInt() and 0xFF) shl 8) or
            ((payload[2].toInt() and 0xFF) shl 16) or
            ((payload[3].toInt() and 0xFF) shl 24)
        if (leOffset in 0 until (payload.size - 1) &&
            (payload[leOffset].toInt() and 0xFF) == 0xFF &&
            (payload[leOffset + 1].toInt() and 0xFF) == 0xD8
        ) {
            return payload.copyOfRange(leOffset, payload.size)
        }

        // Direct JPEG starting at index 0.
        if ((payload[0].toInt() and 0xFF) == 0xFF &&
            (payload[1].toInt() and 0xFF) == 0xD8
        ) {
            return payload
        }

        // Scan for the largest embedded JPEG (handles Nikon LV headers or RAW-embedded preview).
        var bestStart = -1
        var bestEnd = -1
        var bestLen = 0
        var i = 0
        while (i < payload.size - 1) {
            if ((payload[i].toInt() and 0xFF) == 0xFF &&
                (payload[i + 1].toInt() and 0xFF) == 0xD8
            ) {
                var j = i + 2
                var foundEnd = -1
                while (j < payload.size - 1) {
                    if ((payload[j].toInt() and 0xFF) == 0xFF &&
                        (payload[j + 1].toInt() and 0xFF) == 0xD9
                    ) {
                        foundEnd = j + 2
                        break
                    }
                    j++
                }
                val candidateEnd = if (foundEnd > i) foundEnd else payload.size
                val len = candidateEnd - i
                if (len > bestLen) {
                    bestStart = i
                    bestEnd = candidateEnd
                    bestLen = len
                }
                if (foundEnd > i) {
                    i = foundEnd
                    continue
                } else {
                    break
                }
            }
            i++
        }
        return if (bestStart >= 0 && bestEnd > bestStart) {
            payload.copyOfRange(bestStart, bestEnd)
        } else {
            null
        }
    }

    /**
     * Parses Sony's `0x9209` (`SDIO_GetAllExtDevicePropInfo`) bulk property blob into
     * a map of `DevicePropCode -> currentIntValue` for scalar integer properties.
     */
    fun parseSonyPropMap(blob: ByteArray): Map<Int, Int> {
        if (blob.size <= 8) return emptyMap()
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(8) // Skip 32-bit entry count + 32-bit zero padding.

        val result = mutableMapOf<Int, Int>()
        while (buf.remaining() >= 6) {
            val propCode = buf.short.toInt() and 0xFFFF
            val dataType = buf.short.toInt() and 0xFFFF
            buf.get() // getSet
            buf.get() // isEnabled

            if (!skipOrReadValue(buf, dataType, store = false).ok) break
            if (dataType == DTC_STR && !buf.hasRemaining()) break

            val current = skipOrReadValue(buf, dataType, store = true)
            if (!current.ok) break
            if (current.intValue != null) {
                result[propCode] = current.intValue
            }

            if (!buf.hasRemaining()) break
            val formFlag = buf.get().toInt() and 0xFF
            when (formFlag) {
                DPFF_RANGE -> {
                    if (!skipOrReadValue(buf, dataType, store = false).ok) break
                    if (!skipOrReadValue(buf, dataType, store = false).ok) break
                    if (!skipOrReadValue(buf, dataType, store = false).ok) break
                }

                DPFF_ENUMERATION -> {
                    if (buf.remaining() < 2) break
                    val count = buf.short.toInt() and 0xFFFF
                    var enumOk = true
                    for (idx in 0 until count) {
                        if (!skipOrReadValue(buf, dataType, store = false).ok) {
                            enumOk = false
                            break
                        }
                    }
                    if (!enumOk) break

                    if (buf.remaining() >= 2) {
                        val peekPos = buf.position()
                        val peek = buf.short.toInt() and 0xFFFF
                        if (peek < 0x200) {
                            for (idx in 0 until peek) {
                                if (!skipOrReadValue(buf, dataType, store = false).ok) {
                                    enumOk = false
                                    break
                                }
                            }
                            if (!enumOk) break
                        } else {
                            buf.position(peekPos)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun readUint16Array(buf: ByteBuffer): List<Int> {
        if (buf.remaining() < 4) return emptyList()
        val count = buf.int
        if (count <= 0 || count > buf.remaining() / 2) return emptyList()
        return List(count) { buf.short.toInt() and 0xFFFF }
    }

    private fun readPtpString(buf: ByteBuffer): String {
        if (buf.remaining() < 1) return ""
        val charCount = buf.get().toInt() and 0xFF
        if (charCount == 0 || buf.remaining() < charCount * 2) return ""
        val chars = CharArray(charCount)
        for (i in 0 until charCount) {
            chars[i] = buf.short.toInt().toChar()
        }
        return String(chars).trimEnd('\u0000')
    }

    private fun skipPtpString(buf: ByteBuffer) {
        if (buf.remaining() < 1) return
        val charCount = buf.get().toInt() and 0xFF
        val bytesToSkip = charCount * 2
        if (buf.remaining() >= bytesToSkip) {
            buf.position(buf.position() + bytesToSkip)
        } else {
            buf.position(buf.limit())
        }
    }

    private data class ParsedScalar(
        val ok: Boolean,
        val intValue: Int? = null
    )

    private fun skipOrReadValue(
        buf: ByteBuffer,
        dataType: Int,
        store: Boolean
    ): ParsedScalar {
        if ((dataType and DTC_ARRAY_MASK) != 0) {
            if (buf.remaining() < 4) return ParsedScalar(false)
            val count = buf.int
            val elemType = dataType and DTC_ARRAY_MASK.inv()
            val elemSize = scalarSizeBytes(elemType) ?: return ParsedScalar(false)
            val bytesNeeded = count.toLong() * elemSize
            if (bytesNeeded < 0 || bytesNeeded > buf.remaining()) return ParsedScalar(false)
            buf.position(buf.position() + bytesNeeded.toInt())
            return ParsedScalar(true)
        }

        return when (dataType) {
            DTC_INT8 -> {
                if (buf.remaining() < 1) return ParsedScalar(false)
                val v = buf.get().toInt()
                ParsedScalar(true, if (store) v else null)
            }
            DTC_UINT8 -> {
                if (buf.remaining() < 1) return ParsedScalar(false)
                val v = buf.get().toInt() and 0xFF
                ParsedScalar(true, if (store) v else null)
            }
            DTC_INT16 -> {
                if (buf.remaining() < 2) return ParsedScalar(false)
                val v = buf.short.toInt()
                ParsedScalar(true, if (store) v else null)
            }
            DTC_UINT16 -> {
                if (buf.remaining() < 2) return ParsedScalar(false)
                val v = buf.short.toInt() and 0xFFFF
                ParsedScalar(true, if (store) v else null)
            }
            DTC_INT32, DTC_UINT32 -> {
                if (buf.remaining() < 4) return ParsedScalar(false)
                val v = buf.int
                ParsedScalar(true, if (store) v else null)
            }
            DTC_INT64, DTC_UINT64 -> {
                if (buf.remaining() < 8) return ParsedScalar(false)
                buf.position(buf.position() + 8)
                ParsedScalar(true)
            }
            DTC_INT128, DTC_UINT128 -> {
                if (buf.remaining() < 16) return ParsedScalar(false)
                buf.position(buf.position() + 16)
                ParsedScalar(true)
            }
            DTC_STR -> {
                if (buf.remaining() < 1) return ParsedScalar(false)
                val charCount = buf.get().toInt() and 0xFF
                val bytesToSkip = charCount * 2
                if (buf.remaining() < bytesToSkip) return ParsedScalar(false)
                buf.position(buf.position() + bytesToSkip)
                ParsedScalar(true)
            }
            else -> ParsedScalar(false)
        }
    }

    private fun scalarSizeBytes(baseType: Int): Int? = when (baseType) {
        DTC_INT8, DTC_UINT8 -> 1
        DTC_INT16, DTC_UINT16 -> 2
        DTC_INT32, DTC_UINT32 -> 4
        DTC_INT64, DTC_UINT64 -> 8
        DTC_INT128, DTC_UINT128 -> 16
        else -> null
    }
}

internal data class PtpPacket(
    val header: PtpContainerHeader,
    val payload: ByteArray
)

/**
 * Stateful USB PTP container reader that handles fragmented header reads (e.g. `1 + 11` bytes),
 * zero-length packets (ZLPs), and coalesced DATA + RESPONSE containers in a single bulk read.
 */
internal class PtpBulkStream(
    private val maxPacketSize: Int = 512,
    private val readBulk: (ByteArray) -> Int
) {
    private var pending = ByteArray(0)

    fun clear() {
        pending = ByteArray(0)
    }

    fun readNextContainer(expectedOpcode: Int? = null): PtpPacket {
        val accum = ByteArrayOutputStream()
        if (pending.isNotEmpty()) {
            accum.write(pending)
            pending = ByteArray(0)
        }

        val scratch = ByteArray(maxOf(maxPacketSize, 64 * 1024))
        var zeroReads = 0

        // 1. Accumulate at least the 12-byte PTP container header across any split USB reads.
        while (accum.size() < 12) {
            val n = readBulk(scratch)
            if (n == 0) {
                zeroReads++
                check(zeroReads <= 6) {
                    "USB bulk IN timed out with ZLP for opcode 0x${(expectedOpcode ?: 0).toString(16)}"
                }
                continue
            }
            check(n > 0) {
                val previewHex = accum.toByteArray().joinToString(" ") { "%02X".format(it) }
                "USB bulk IN truncated (read=${accum.size()}, last=$n, bytes=[$previewHex]) for opcode 0x${(expectedOpcode ?: 0).toString(16)}"
            }
            zeroReads = 0
            accum.write(scratch, 0, n)
        }

        var raw = accum.toByteArray()
        var header = UsbPtpProtocol.parseContainerHeader(raw, raw.size)
            ?: error("Invalid PTP container header")

        // Resync if stray leading bytes (e.g. 1-byte noise) preceded a valid PTP container header.
        if (!isPlausibleHeader(header)) {
            if (raw.size < 24) {
                val extra = readBulk(scratch)
                if (extra > 0) {
                    accum.write(scratch, 0, extra)
                    raw = accum.toByteArray()
                }
            }
            val resyncOffset = findPlausibleHeaderOffset(raw, expectedOpcode)
            if (resyncOffset > 0) {
                raw = raw.copyOfRange(resyncOffset, raw.size)
                accum.reset()
                accum.write(raw)
                while (accum.size() < 12) {
                    val n = readBulk(scratch)
                    check(n > 0) {
                        "USB bulk IN truncated after resync for opcode 0x${(expectedOpcode ?: 0).toString(16)}"
                    }
                    accum.write(scratch, 0, n)
                }
                raw = accum.toByteArray()
                header = UsbPtpProtocol.parseContainerHeader(raw, raw.size)
                    ?: error("Invalid PTP header after resync")
            }
        }

        check(isPlausibleHeader(header)) {
            val hex = raw.take(16).joinToString(" ") { "%02X".format(it) }
            "Invalid PTP header (len=${header.length}, type=${header.type}, bytes=[$hex]) for opcode 0x${(expectedOpcode ?: 0).toString(16)}"
        }

        val initialExisting = accum.toByteArray()
        val payloadStream = ByteArrayOutputStream(
            if (header.length > 12) (header.length - 12).coerceAtMost(32 * 1024 * 1024) else 1024
        )
        val firstPartEnd = if (header.length == -1) initialExisting.size else header.length.coerceAtMost(initialExisting.size)
        if (firstPartEnd > 12) {
            payloadStream.write(initialExisting, 12, firstPartEnd - 12)
        }
        if (header.length != -1 && initialExisting.size > firstPartEnd) {
            pending = initialExisting.copyOfRange(firstPartEnd, initialExisting.size)
            return PtpPacket(header = header, payload = payloadStream.toByteArray())
        }

        // 2. Read remaining payload bytes when header specifies length != -1 (0xFFFFFFFF unbounded).
        if (header.length == -1) {
            val pktSize = maxPacketSize.coerceAtLeast(64)
            while (true) {
                val n = readBulk(scratch)
                if (n <= 0) break
                payloadStream.write(scratch, 0, n)
                if (n < pktSize) break
            }
            val payload = payloadStream.toByteArray()
            return PtpPacket(
                header = header.copy(length = 12 + payload.size),
                payload = payload
            )
        }

        var remaining = header.length - initialExisting.size
        while (remaining > 0) {
            val n = readBulk(scratch)
            if (n == 0) {
                zeroReads++
                if (zeroReads > 6) break
                continue
            }
            if (n < 0) break
            zeroReads = 0
            val toWrite = n.coerceAtMost(remaining)
            payloadStream.write(scratch, 0, toWrite)
            if (n > toWrite) {
                pending = scratch.copyOfRange(toWrite, n)
            }
            remaining -= toWrite
        }

        return PtpPacket(header = header, payload = payloadStream.toByteArray())
    }

    private fun isPlausibleHeader(h: PtpContainerHeader): Boolean {
        val lenOk = h.length == -1 || h.length >= 12
        val typeOk = h.type == UsbPtpProtocol.CONTAINER_DATA ||
            h.type == UsbPtpProtocol.CONTAINER_RESPONSE ||
            h.type == UsbPtpProtocol.CONTAINER_EVENT
        return lenOk && typeOk
    }

    private fun findPlausibleHeaderOffset(buf: ByteArray, expectedOpcode: Int?): Int {
        for (start in 1..(buf.size - 12)) {
            val h = ByteBuffer.wrap(buf, start, 12).order(ByteOrder.LITTLE_ENDIAN)
            val len = h.int
            val type = h.short.toInt() and 0xFFFF
            val code = h.short.toInt() and 0xFFFF
            val lenOk = len in 12..16_777_216
            val typeOk = type == UsbPtpProtocol.CONTAINER_DATA || type == UsbPtpProtocol.CONTAINER_RESPONSE
            val codeOk = when {
                type == UsbPtpProtocol.CONTAINER_DATA && expectedOpcode != null -> code == expectedOpcode
                type == UsbPtpProtocol.CONTAINER_RESPONSE -> code in 0x2000..0xFFFF
                else -> false
            }
            if (lenOk && typeOk && codeOk) return start
        }
        return -1
    }
}
