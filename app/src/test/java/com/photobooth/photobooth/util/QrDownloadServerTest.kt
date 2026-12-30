package com.photobooth.photobooth.util

import org.junit.Assert.assertEquals
import org.junit.Test

class QrDownloadServerTest {

    @Test
    fun `stripQueryString removes query parameters while preserving route path`() {
        assertEquals(
            "/download/abc123",
            QrDownloadServer.stripQueryString("/download/abc123?utm_source=qr&fbclid=xyz")
        )
        assertEquals(
            "/foto/abc123.jpg",
            QrDownloadServer.stripQueryString("/foto/abc123.jpg?t=12345")
        )
        assertEquals(
            "/",
            QrDownloadServer.stripQueryString("?only=query")
        )
        assertEquals(
            "/download/abc123",
            QrDownloadServer.stripQueryString("/download/abc123")
        )
    }
}
