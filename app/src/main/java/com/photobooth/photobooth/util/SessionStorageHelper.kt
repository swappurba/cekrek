package com.photobooth.photobooth.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SessionStorageHelper(private val context: Context) {

    private val tempCaptureDir: File
        get() = File(context.cacheDir, "active_session").apply { mkdirs() }

    private val resultsDir: File
        get() = File(context.filesDir, "results").apply { mkdirs() }

    private val rawDir: File
        get() = File(context.filesDir, "raw").apply { mkdirs() }

    private val brandingDir: File
        get() = File(context.filesDir, "branding").apply { mkdirs() }

    fun createSessionStamp(): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return formatter.format(Date())
    }

    fun createTempCaptureFile(): File {
        return File(tempCaptureDir, "capture_${UUID.randomUUID()}.jpg")
    }

    fun createResultFile(isGif: Boolean = false, fileName: String? = null): File {
        val ext = if (isGif) "gif" else "jpg"
        val resolvedName = fileName ?: "photobooth_${System.currentTimeMillis()}.$ext"
        return File(resultsDir, resolvedName)
    }

    fun saveHomeBannerFile(bytes: ByteArray): File {
        val dest = File(brandingDir, "home_banner.jpg")
        dest.writeBytes(bytes)
        return dest
    }

    fun clearHomeBannerFile() {
        File(brandingDir, "home_banner.jpg").delete()
    }

    suspend fun saveRawCopies(
        sessionStamp: String,
        sourceFiles: List<File>
    ): List<File> = withContext(Dispatchers.IO) {
        val sessionRawDir = File(rawDir, sessionStamp).apply { mkdirs() }
        sourceFiles.mapIndexedNotNull { index, src ->
            if (!src.exists()) return@mapIndexedNotNull null
            val dest = File(sessionRawDir, "Cekrek_${sessionStamp}_RAW_${index + 1}.jpg")
            runCatching {
                src.copyTo(dest, overwrite = true)
                dest
            }.getOrNull()
        }
    }

    /**
     * Discards unfinished capture temp files (e.g. after app crash/close mid-session
     * or when the user taps "Selesai" / "Ulangi").
     */
    suspend fun cleanupActiveSession() = withContext(Dispatchers.IO) {
        tempCaptureDir.listFiles()?.forEach { file ->
            file.delete()
        }
    }
}
