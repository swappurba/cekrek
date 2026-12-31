package com.photobooth.photobooth.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UsbPtpProtocolTest {

    @Test
    fun `detectBrand resolves USB vendor IDs and falls back to VendorExtensionID`() {
        assertEquals(CameraPtpBrand.SONY, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_SONY))
        assertEquals(CameraPtpBrand.CANON, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_CANON))
        assertEquals(CameraPtpBrand.NIKON, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_NIKON))
        assertEquals(CameraPtpBrand.FUJIFILM, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_FUJIFILM))
        assertEquals(CameraPtpBrand.PANASONIC, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_PANASONIC))
        assertEquals(CameraPtpBrand.OLYMPUS, UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_OLYMPUS))
        assertEquals(
            CameraPtpBrand.NIKON,
            UsbPtpProtocol.detectBrand(0x9999, UsbPtpProtocol.VENDOR_EXT_NIKON)
        )
        assertEquals(
            CameraPtpBrand.GENERIC_PTP,
            UsbPtpProtocol.detectBrand(UsbPtpProtocol.VID_PENTAX, UsbPtpProtocol.VENDOR_EXT_PENTAX)
        )
    }

    @Test
    fun `buildCommandContainer encodes PTP command header and params in little endian`() {
        val bytes = UsbPtpProtocol.buildCommandContainer(
            opcode = UsbPtpProtocol.OC_SONY_SDIO_CONNECT,
            transactionId = 42,
            1,
            0,
            0
        )

        assertEquals(24, bytes.size)
        val hdr = UsbPtpProtocol.parseContainerHeader(bytes)!!
        assertEquals(24, hdr.length)
        assertEquals(UsbPtpProtocol.CONTAINER_COMMAND, hdr.type)
        assertEquals(UsbPtpProtocol.OC_SONY_SDIO_CONNECT, hdr.code)
        assertEquals(42, hdr.transactionId)

        val buf = ByteBuffer.wrap(bytes, 12, 12).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, buf.int)
        assertEquals(0, buf.int)
        assertEquals(0, buf.int)
    }

    @Test
    fun `extractJpegFromPayload handles Sony offset prefix, direct JPEG, and Nikon LV wrapper`() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())

        // 1. Offset-prefixed payload (Sony 0xFFFFC002 live view style)
        val prefixed = ByteBuffer.allocate(16 + fakeJpeg.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(16)
            .put(ByteArray(12))
            .put(fakeJpeg)
            .array()
        assertArrayEquals(fakeJpeg, UsbPtpProtocol.extractJpegFromPayload(prefixed))

        // 2. Direct JPEG payload
        assertArrayEquals(fakeJpeg, UsbPtpProtocol.extractJpegFromPayload(fakeJpeg))

        // 3. Embedded preview inside 128-byte Nikon LiveView header wrapper
        val nikonWrapper = ByteArray(128) + fakeJpeg
        assertArrayEquals(fakeJpeg, UsbPtpProtocol.extractJpegFromPayload(nikonWrapper))

        // 4. Invalid payload without JPEG SOI returns null
        assertNull(UsbPtpProtocol.extractJpegFromPayload(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
    }

    @Test
    fun `parseSonyPropMap parses 0x9209 property blob and extracts ObjectInMemory and FocusMode`() {
        val blob = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        blob.putInt(3)
        blob.putInt(0)

        // Entry 1: 0x500A FocusMode (UINT16, enum [1, 2]) = 1
        blob.putShort(UsbPtpProtocol.DPC_FOCUS_MODE.toShort())
        blob.putShort(0x0004)
        blob.put(0x01)
        blob.put(0x01)
        blob.putShort(1)
        blob.putShort(1)
        blob.put(0x02)
        blob.putShort(2)
        blob.putShort(1)
        blob.putShort(2)

        // Entry 2: 0xD213 FocusFound (UINT8, range 1..3 step 1) = 2
        blob.putShort(UsbPtpProtocol.DPC_SONY_FOCUS_FOUND.toShort())
        blob.putShort(0x0002)
        blob.put(0x00)
        blob.put(0x01)
        blob.put(1)
        blob.put(2)
        blob.put(0x01)
        blob.put(1)
        blob.put(3)
        blob.put(1)

        // Entry 3: 0xD215 ObjectInMemory (UINT16, none) = 0x8001
        blob.putShort(UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY.toShort())
        blob.putShort(0x0004)
        blob.put(0x00)
        blob.put(0x01)
        blob.putShort(0)
        blob.putShort(0x8001.toShort())
        blob.put(0x00)

        val parsed = UsbPtpProtocol.parseSonyPropMap(blob.array().copyOf(blob.position()))

        assertEquals(1, parsed[UsbPtpProtocol.DPC_FOCUS_MODE])
        assertEquals(2, parsed[UsbPtpProtocol.DPC_SONY_FOCUS_FOUND])
        assertEquals(0x8001, parsed[UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY])
    }

    @Test
    fun `extractCanonEosViewFinderJpeg skips metadata segments and returns type 1 JPEG`() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte())
        val blob = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
        // Segment 1: type 5 (zoom position), 12 bytes
        blob.putInt(12)
        blob.putInt(5)
        blob.putInt(100)
        // Segment 2: type 1 (JPEG frame), 8 + fakeJpeg.size bytes
        blob.putInt(8 + fakeJpeg.size)
        blob.putInt(1)
        blob.put(fakeJpeg)

        val extracted = UsbPtpProtocol.extractCanonEosViewFinderJpeg(blob.array().copyOf(blob.position()))
        assertArrayEquals(fakeJpeg, extracted)

        val propPayload = UsbPtpProtocol.buildCanonEosSetPropPayload(UsbPtpProtocol.DPC_CANON_EOS_EVF_MODE, 1)
        val propBuf = ByteBuffer.wrap(propPayload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(12, propBuf.int)
        assertEquals(UsbPtpProtocol.DPC_CANON_EOS_EVF_MODE, propBuf.int)
        assertEquals(1, propBuf.int)
    }

    @Test
    fun `parseCanonEosEvents unpacks transfer requests and added objects cleanly`() {
        val buf = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        // Record 1: 0xC186 RequestObjectTransfer (size 24, handle 0x20001001, OFC 0x3801 JPEG)
        buf.putInt(24)
        buf.putInt(UsbPtpProtocol.EC_CANON_EOS_REQUEST_OBJECT_TRANSFER)
        buf.putInt(0x20001001)
        buf.putShort(UsbPtpProtocol.OFC_EXIF_JPEG.toShort())
        buf.putShort(0)
        buf.putInt(102400)
        buf.putInt(0)

        // Record 2: 0xC181 ObjectAddedEx (size 44, handle 0x20002002, storage 0x10001, OFC 0x3801)
        buf.putInt(44)
        buf.putInt(UsbPtpProtocol.EC_CANON_EOS_OBJECT_ADDED_EX)
        buf.putInt(0x20002002)
        buf.putInt(0x00010001)
        buf.putShort(UsbPtpProtocol.OFC_EXIF_JPEG.toShort())
        buf.putShort(0)
        buf.put(ByteArray(24))

        // Record 3: compact 12-byte 0xC186 without format field
        buf.putInt(12)
        buf.putInt(UsbPtpProtocol.EC_CANON_EOS_REQUEST_OBJECT_TRANSFER)
        buf.putInt(0x20003003)

        // Record 4: end sentinel (size 8, code 0)
        buf.putInt(8)
        buf.putInt(0)

        val events = UsbPtpProtocol.parseCanonEosEvents(buf.array().copyOf(buf.position()))
        assertEquals(3, events.size)
        assertEquals(0x20001001, events[0].handle)
        assertTrue(events[0].isTransferRequest)
        assertEquals(UsbPtpProtocol.OFC_EXIF_JPEG, events[0].objectFormat)
        assertEquals(0x20002002, events[1].handle)
        assertEquals(false, events[1].isTransferRequest)
        assertEquals(0x20003003, events[2].handle)
        assertTrue(events[2].isTransferRequest)
        assertNull(events[2].objectFormat)
    }

    @Test
    fun `parseNikonEvents and findNewHandles extract SDRAM and card handles`() {
        val buf = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(2)
        buf.putShort(UsbPtpProtocol.EC_NIKON_OBJECT_ADDED_IN_SDRAM.toShort())
        buf.putInt(UsbPtpProtocol.NIKON_HANDLE_SDRAM_FALLBACK)
        buf.putShort(UsbPtpProtocol.EC_OBJECT_ADDED.toShort())
        buf.putInt(0x00001234)

        val nikonEvents = UsbPtpProtocol.parseNikonEvents(buf.array().copyOf(buf.position()))
        assertEquals(2, nikonEvents.size)
        assertEquals(UsbPtpProtocol.EC_NIKON_OBJECT_ADDED_IN_SDRAM, nikonEvents[0].code)
        assertEquals(UsbPtpProtocol.NIKON_HANDLE_SDRAM_FALLBACK, nikonEvents[0].param1)
        assertEquals(UsbPtpProtocol.EC_OBJECT_ADDED, nikonEvents[1].code)
        assertEquals(0x00001234, nikonEvents[1].param1)

        val before = listOf(10, 11, 12)
        val after = listOf(10, 11, 12, 13, 14)
        assertEquals(listOf(14, 13), UsbPtpProtocol.findNewHandles(before, after))
    }

    @Test
    fun `parseDeviceInfo and parseObjectInfoFormat read supported opcodes and JPEG format`() {
        val dev = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        dev.putShort(100) // StandardVersion
        dev.putInt(UsbPtpProtocol.VENDOR_EXT_CANON)
        dev.putShort(100) // VendorExtensionVersion
        dev.put(0) // VendorExtensionDesc empty PTP string
        dev.putShort(0) // FunctionalMode
        // OperationsSupported array: count = 2, [0x1002, 0x9153]
        dev.putInt(2)
        dev.putShort(UsbPtpProtocol.OC_OPEN_SESSION.toShort())
        dev.putShort(UsbPtpProtocol.OC_CANON_EOS_GET_VIEWFINDER_DATA.toShort())
        dev.putInt(0) // EventsSupported
        dev.putInt(0) // DevicePropertiesSupported
        dev.putInt(0) // CaptureFormats
        dev.putInt(0) // ImageFormats
        dev.put(6) // "Canon\0" -> 6 UTF-16LE chars
        for (ch in "Canon\u0000") dev.putShort(ch.code.toShort())
        dev.put(4) // "EOS\0" -> 4 UTF-16LE chars
        for (ch in "EOS\u0000") dev.putShort(ch.code.toShort())

        val parsedInfo = UsbPtpProtocol.parseDeviceInfo(dev.array().copyOf(dev.position()))
        assertEquals(UsbPtpProtocol.VENDOR_EXT_CANON, parsedInfo.vendorExtensionId)
        assertEquals("Canon", parsedInfo.manufacturer)
        assertEquals("EOS", parsedInfo.model)
        assertTrue(UsbPtpProtocol.OC_CANON_EOS_GET_VIEWFINDER_DATA in parsedInfo.supportedOps)

        val oi = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x00010001)
            .putShort(UsbPtpProtocol.OFC_EXIF_JPEG.toShort())
            .array()
        assertEquals(UsbPtpProtocol.OFC_EXIF_JPEG, UsbPtpProtocol.parseObjectInfoFormat(oi))
    }

    @Test
    fun `PtpBulkStream reassembles 1-byte split headers, skips ZLPs, and preserves coalesced response`() {
        val payload = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val dataPacket = UsbPtpProtocol.buildDataContainer(UsbPtpProtocol.OC_GET_OBJECT_INFO, 7, payload)
        val respPacket = UsbPtpProtocol.buildCommandContainer(UsbPtpProtocol.RC_OK, 7).also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(12)
                .putShort(UsbPtpProtocol.CONTAINER_RESPONSE.toShort())
                .putShort(UsbPtpProtocol.RC_OK.toShort())
                .putInt(7)
        }

        // Simulate ZLP + 1-byte split header + remaining DATA + coalesced RESPONSE in one queue.
        val combined = dataPacket + respPacket
        val chunks = ArrayDeque<ByteArray>().apply {
            addLast(ByteArray(0)) // ZLP
            addLast(combined.copyOfRange(0, 1)) // read=1 split!
            addLast(combined.copyOfRange(1, combined.size)) // remaining DATA + coalesced RESPONSE!
        }

        val stream = PtpBulkStream(maxPacketSize = 512) { buf ->
            val next = chunks.removeFirstOrNull() ?: return@PtpBulkStream -1
            next.copyInto(buf)
            next.size
        }

        val p1 = stream.readNextContainer(UsbPtpProtocol.OC_GET_OBJECT_INFO)
        assertEquals(UsbPtpProtocol.CONTAINER_DATA, p1.header.type)
        assertArrayEquals(payload, p1.payload)

        val p2 = stream.readNextContainer(UsbPtpProtocol.OC_GET_OBJECT_INFO)
        assertEquals(UsbPtpProtocol.CONTAINER_RESPONSE, p2.header.type)
        assertEquals(UsbPtpProtocol.RC_OK, p2.header.code)
    }

    @Test
    fun `PtpBulkStream resyncs when a stray leading byte precedes a valid PTP response`() {
        val respPacket = ByteArray(12).also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(12)
                .putShort(UsbPtpProtocol.CONTAINER_RESPONSE.toShort())
                .putShort(UsbPtpProtocol.RC_OK.toShort())
                .putInt(9)
        }
        val chunks = ArrayDeque<ByteArray>().apply {
            addLast(byteArrayOf(0x01))
            addLast(respPacket)
        }
        val stream = PtpBulkStream(maxPacketSize = 512) { buf ->
            val next = chunks.removeFirstOrNull() ?: return@PtpBulkStream -1
            next.copyInto(buf)
            next.size
        }

        val p = stream.readNextContainer(UsbPtpProtocol.OC_GET_OBJECT_INFO)
        assertEquals(UsbPtpProtocol.CONTAINER_RESPONSE, p.header.type)
        assertEquals(UsbPtpProtocol.RC_OK, p.header.code)
    }

    @Test
    fun `parseSonyExtDeviceInfo and isSonyUsbLiveViewUnsupported classify Sony Mark I vs II bodies`() {
        val extBlob = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(200) // protocol version 2.00
            .putInt(2) // props count
            .putShort(UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY.toShort())
            .putShort(UsbPtpProtocol.DPC_SONY_FOCUS_FOUND.toShort())
            .putInt(2) // controls count
            .putShort(UsbPtpProtocol.DPC_SONY_SHUTTER_HALF.toShort())
            .putShort(UsbPtpProtocol.DPC_SONY_SHUTTER_FULL.toShort())
        val parsed = UsbPtpProtocol.parseSonyExtDeviceInfo(extBlob.array().copyOf(extBlob.position()))
        assertEquals(200, parsed.version)
        assertTrue(UsbPtpProtocol.DPC_SONY_OBJECT_IN_MEMORY in parsed.extCodes)
        assertTrue(UsbPtpProtocol.DPC_SONY_SHUTTER_FULL in parsed.extCodes)
        assertEquals(false, UsbPtpProtocol.DPC_SONY_PRIORITY_MODE in parsed.extCodes)

        assertTrue(UsbPtpProtocol.isSonyUsbLiveViewUnsupported(0x094D, "ILCE-7R"))
        assertTrue(UsbPtpProtocol.isSonyUsbLiveViewUnsupported(0x094E, "ILCE-6000"))
        assertEquals(false, UsbPtpProtocol.isSonyUsbLiveViewUnsupported(0x0A6B, "ILCE-7RM2"))
    }
}
