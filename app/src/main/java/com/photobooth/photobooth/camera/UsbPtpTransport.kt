package com.photobooth.photobooth.camera

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

internal data class PtpTransactionResult(
    val responseCode: Int,
    val data: ByteArray? = null
)

internal data class PtpInterruptEvent(
    val code: Int,
    val param1: Int
)

/**
 * Low-level USB Still Image Class (PTP) bulk & interrupt transport over an
 * already-claimed [UsbDeviceConnection].
 */
internal class UsbPtpTransport(
    val device: UsbDevice,
    val connection: UsbDeviceConnection,
    val usbInterface: UsbInterface,
    private val bulkOut: UsbEndpoint,
    private val bulkIn: UsbEndpoint,
    private val intrIn: UsbEndpoint?
) {
    private val txIdCounter = AtomicInteger(1)
    private var activeTimeoutMs = DEFAULT_TIMEOUT_MS
    private val rxStream = PtpBulkStream(maxPacketSize = bulkIn.maxPacketSize.coerceAtLeast(512)) { buf ->
        connection.bulkTransfer(bulkIn, buf, buf.size, activeTimeoutMs)
    }

    fun clearPendingAndResetEndpoints() {
        rxStream.clear()
        clearEndpointHalt(bulkOut)
        clearEndpointHalt(bulkIn)
    }

    private fun clearEndpointHalt(endpoint: UsbEndpoint) {
        runCatching {
            connection.controlTransfer(
                0x02, // USB_DIR_OUT | USB_TYPE_STANDARD | USB_RECIP_ENDPOINT
                0x01, // USB_REQ_CLEAR_FEATURE
                0x00, // ENDPOINT_HALT
                endpoint.address,
                null,
                0,
                1000
            )
        }
    }

    private fun bulkOutWithRetry(packet: ByteArray, timeoutMs: Int): Int {
        var sent = connection.bulkTransfer(bulkOut, packet, packet.size, timeoutMs)
        repeat(2) {
            if (sent == packet.size) return sent
            clearEndpointHalt(bulkOut)
            clearEndpointHalt(bulkIn)
            rxStream.clear()
            runCatching { Thread.sleep(60) }
            sent = connection.bulkTransfer(bulkOut, packet, packet.size, timeoutMs)
        }
        return sent
    }

    fun resetSessionAndOpen(): PtpDeviceInfo {
        var lastError: Throwable? = null
        repeat(3) { attempt ->
            try {
                rxStream.clear()
                txIdCounter.set(1)
                val openRes = getData(UsbPtpProtocol.OC_OPEN_SESSION, 1)
                if (openRes.responseCode == UsbPtpProtocol.RC_SESSION_ALREADY_OPEN) {
                    getData(UsbPtpProtocol.OC_CLOSE_SESSION)
                    txIdCounter.set(1)
                    val reopen = getData(UsbPtpProtocol.OC_OPEN_SESSION, 1)
                    check(reopen.responseCode == UsbPtpProtocol.RC_OK) {
                        "OpenSession failed: 0x${reopen.responseCode.toString(16)}"
                    }
                    return queryDeviceInfo()
                } else if (openRes.responseCode == UsbPtpProtocol.RC_OK) {
                    return queryDeviceInfo()
                } else if (openRes.responseCode != UsbPtpProtocol.RC_DEVICE_BUSY || attempt == 2) {
                    error("OpenSession failed: 0x${openRes.responseCode.toString(16)}")
                }
            } catch (t: Throwable) {
                lastError = t
                if (attempt == 2) throw t
            }
            Thread.sleep(250)
        }
        throw (lastError ?: IllegalStateException("OpenSession failed"))
    }

    fun queryDeviceInfo(): PtpDeviceInfo {
        val res = runCatching { getData(UsbPtpProtocol.OC_GET_DEVICE_INFO) }.getOrNull()
        val blob = res?.data ?: return PtpDeviceInfo(0, "", "", emptySet())
        return UsbPtpProtocol.parseDeviceInfo(blob)
    }

    fun closeSession() {
        runCatching { getData(UsbPtpProtocol.OC_CLOSE_SESSION, timeoutMs = 800) }
        runCatching { connection.releaseInterface(usbInterface) }
        runCatching { connection.close() }
    }

    fun getObjectHandles(): List<Int> {
        val res = getData(
            UsbPtpProtocol.OC_GET_OBJECT_HANDLES,
            UsbPtpProtocol.SPECIAL_STORAGE_ALL,
            0,
            0,
            timeoutMs = 3000
        )
        if (res.responseCode != UsbPtpProtocol.RC_OK || res.data == null) return emptyList()
        return UsbPtpProtocol.parseObjectHandles(res.data)
    }

    fun isJpegObject(handle: Int): Boolean {
        val infoRes = runCatching {
            getData(UsbPtpProtocol.OC_GET_OBJECT_INFO, handle, timeoutMs = 1500)
        }.getOrNull()
        val blob = infoRes?.data ?: return true
        val format = UsbPtpProtocol.parseObjectInfoFormat(blob)
        return format == 0 ||
            format == UsbPtpProtocol.OFC_EXIF_JPEG ||
            format == UsbPtpProtocol.OFC_JFIF
    }

    fun isFolderObject(handle: Int): Boolean {
        val infoRes = runCatching {
            getData(UsbPtpProtocol.OC_GET_OBJECT_INFO, handle, timeoutMs = 1500)
        }.getOrNull()
        val blob = infoRes?.data ?: return false
        return UsbPtpProtocol.parseObjectInfoFormat(blob) == UsbPtpProtocol.OFC_ASSOCIATION
    }

    /**
     * Downloads an object using standard `GetObject` (`0x1009`), or 1 MB chunks
     * via `GetPartialObject` (`0x101B` / `0x9107`) when streaming large Canon EOS R buffers.
     */
    fun downloadObject(
        handle: Int,
        partialOpcode: Int? = null,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): ByteArray {
        if (partialOpcode != null) {
            val stream = ByteArrayOutputStream()
            var offset = 0
            while (true) {
                val res = getData(
                    partialOpcode,
                    handle,
                    offset,
                    PARTIAL_CHUNK_BYTES,
                    timeoutMs = timeoutMs
                )
                if (res.responseCode != UsbPtpProtocol.RC_OK) break
                val chunk = res.data ?: break
                if (chunk.isEmpty()) break
                stream.write(chunk)
                offset += chunk.size
                if (chunk.size < PARTIAL_CHUNK_BYTES) break
            }
            if (stream.size() > 0) {
                return stream.toByteArray()
            }
        }

        val fullRes = getData(UsbPtpProtocol.OC_GET_OBJECT, handle, timeoutMs = timeoutMs)
        check(fullRes.responseCode == UsbPtpProtocol.RC_OK && fullRes.data != null) {
            "GetObject(0x${handle.toString(16)}) failed: 0x${fullRes.responseCode.toString(16)}"
        }
        return fullRes.data
    }

    fun getData(
        opcode: Int,
        vararg params: Int,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): PtpTransactionResult {
        val txId = txIdCounter.getAndIncrement()
        val cmd = UsbPtpProtocol.buildCommandContainer(opcode, txId, *params)
        val sent = bulkOutWithRetry(cmd, timeoutMs)
        check(sent == cmd.size) {
            "USB bulk OUT failed for opcode 0x${opcode.toString(16)} (sent=$sent)"
        }

        activeTimeoutMs = timeoutMs
        val dataPayload = ByteArrayOutputStream()
        var responseCode = 0

        try {
            while (true) {
                val packet = rxStream.readNextContainer(expectedOpcode = opcode)
                when (packet.header.type) {
                    UsbPtpProtocol.CONTAINER_DATA -> {
                        if (packet.payload.isNotEmpty()) {
                            dataPayload.write(packet.payload)
                        }
                    }

                    UsbPtpProtocol.CONTAINER_RESPONSE -> {
                        responseCode = packet.header.code
                        break
                    }

                    else -> break
                }
            }
        } catch (t: Throwable) {
            rxStream.clear()
            clearEndpointHalt(bulkIn)
            throw t
        }

        val dataBytes = dataPayload.toByteArray().takeIf { it.isNotEmpty() }
        return PtpTransactionResult(responseCode = responseCode, data = dataBytes)
    }

    fun sendData(
        opcode: Int,
        payload: ByteArray,
        vararg params: Int,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): Int {
        val txId = txIdCounter.getAndIncrement()
        val cmd = UsbPtpProtocol.buildCommandContainer(opcode, txId, *params)
        val cmdSent = bulkOutWithRetry(cmd, timeoutMs)
        check(cmdSent == cmd.size) {
            "USB bulk OUT command failed for 0x${opcode.toString(16)} (sent=$cmdSent)"
        }

        val dataPacket = UsbPtpProtocol.buildDataContainer(opcode, txId, payload)
        val dataSent = bulkOutWithRetry(dataPacket, timeoutMs)
        check(dataSent == dataPacket.size) {
            "USB bulk OUT data failed for 0x${opcode.toString(16)} (sent=$dataSent)"
        }
        val maxOut = bulkOut.maxPacketSize.coerceAtLeast(64)
        if (dataPacket.size % maxOut == 0) {
            connection.bulkTransfer(bulkOut, ByteArray(0), 0, timeoutMs)
        }

        activeTimeoutMs = timeoutMs
        return try {
            val resp = rxStream.readNextContainer(expectedOpcode = opcode)
            if (resp.header.type == UsbPtpProtocol.CONTAINER_RESPONSE) resp.header.code else 0
        } catch (t: Throwable) {
            rxStream.clear()
            clearEndpointHalt(bulkIn)
            throw t
        }
    }

    fun pollInterruptEvent(timeoutMs: Int = 30): PtpInterruptEvent? {
        val intr = intrIn ?: return null
        val buf = ByteArray(max(intr.maxPacketSize, 32))
        val read = connection.bulkTransfer(intr, buf, buf.size, timeoutMs)
        if (read < 16) return null
        val hdr = UsbPtpProtocol.parseContainerHeader(buf, read) ?: return null
        if (hdr.type != UsbPtpProtocol.CONTAINER_EVENT) return null
        val param1 = ByteBuffer.wrap(buf, 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return PtpInterruptEvent(code = hdr.code, param1 = param1)
    }

    companion object {
        private const val PARTIAL_CHUNK_BYTES = 1024 * 1024
        const val DEFAULT_TIMEOUT_MS = 5_000
    }
}
