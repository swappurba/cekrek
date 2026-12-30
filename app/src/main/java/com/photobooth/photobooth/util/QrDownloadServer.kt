package com.photobooth.photobooth.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

/**
 * Lightweight local HTTP server so guests on the same Wi-Fi/Hotspot can scan
 * a QR code and download their photobooth photo directly in their mobile browser.
 */
class QrDownloadServer {

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var token: String = ""
    private var targetFile: File? = null

    fun start(
        file: File,
        scope: CoroutineScope,
        pageTitle: String,
        downloadButtonLabel: String
    ): String? {
        stop()
        if (!file.exists()) return null

        val localIp = findLocalIpv4Address() ?: return null
        return runCatching {
            val socket = ServerSocket(0)
            serverSocket = socket
            targetFile = file
            token = UUID.randomUUID().toString().replace("-", "").take(12)

            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) {
                        handleClient(client, pageTitle, downloadButtonLabel)
                    }
                }
            }
            "http://$localIp:${socket.localPort}/download/$token"
        }.getOrNull()
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        targetFile = null
    }

    private fun handleClient(
        client: Socket,
        pageTitle: String,
        downloadButtonLabel: String
    ) {
        client.use { socket ->
            runCatching { socket.soTimeout = CLIENT_SOCKET_TIMEOUT_MS }
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val requestLine = runCatching { reader.readLine() }.getOrNull() ?: return
            val path = stripQueryString(requestLine.split(" ").getOrNull(1) ?: "/")
            val out = socket.getOutputStream()

            val file = targetFile
            val isGif = file?.extension.equals("gif", ignoreCase = true)
            val ext = if (isGif) "gif" else "jpg"
            when {
                file != null && file.exists() && path == "/foto/$token.$ext" -> {
                    serveImage(out, file, isGif)
                }

                file != null && file.exists() && path == "/download/$token" -> {
                    serveHtmlPage(out, pageTitle, downloadButtonLabel, ext)
                }

                else -> {
                    val body = "Not Found".toByteArray(Charsets.UTF_8)
                    val header = buildString {
                        append("HTTP/1.1 404 Not Found\r\n")
                        append("Content-Length: ${body.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(header.toByteArray(Charsets.UTF_8))
                    out.write(body)
                    out.flush()
                }
            }
        }
    }

    private fun serveImage(out: OutputStream, file: File, isGif: Boolean) {
        val mimeType = if (isGif) "image/gif" else "image/jpeg"
        val downloadName = if (isGif) "photobooth.gif" else "photobooth.jpg"
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mimeType\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Content-Disposition: attachment; filename=\"$downloadName\"\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            input.copyTo(out)
        }
        out.flush()
    }

    private fun serveHtmlPage(
        out: OutputStream,
        pageTitle: String,
        downloadButtonLabel: String,
        ext: String
    ) {
        val downloadName = "photobooth.$ext"
        val html = """
            <!DOCTYPE html>
            <html lang="id">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$pageTitle</title>
              <style>
                body { margin:0; padding:24px; background:#0F1118; color:#F8F5EE; font-family:sans-serif; text-align:center; }
                img { max-width:100%; max-height:65vh; border-radius:16px; box-shadow:0 8px 28px rgba(0,0,0,.5); }
                .btn { display:inline-block; margin-top:20px; padding:16px 32px; background:#D9A94E; color:#0F1118; font-weight:700; font-size:18px; border-radius:14px; text-decoration:none; }
              </style>
            </head>
            <body>
              <h2>$pageTitle</h2>
              <img src="/foto/$token.$ext" alt="Photobooth" /><br/>
              <a class="btn" href="/foto/$token.$ext" download="$downloadName">$downloadButtonLabel</a>
            </body>
            </html>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${html.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(html)
        out.flush()
    }

    internal fun findLocalIpv4Address(): String? {
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull()
            ?: return null
        val candidates = mutableListOf<Inet4Address>()
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addresses = iface.inetAddresses
            while (addresses.hasMoreElements()) {
                val addr = addresses.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    candidates.add(addr)
                }
            }
        }
        return (candidates.firstOrNull { it.isSiteLocalAddress } ?: candidates.firstOrNull())
            ?.hostAddress
    }

    internal companion object {
        private const val CLIENT_SOCKET_TIMEOUT_MS = 10_000

        internal fun stripQueryString(rawPath: String): String =
            rawPath.substringBefore('?').ifEmpty { "/" }
    }
}
