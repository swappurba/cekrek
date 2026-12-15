package com.photobooth.photobooth.util

import android.content.Context
import android.os.StatFs

class StorageHelper(private val context: Context) {

    fun getAvailableBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun getAvailableMegabytes(): Long {
        return getAvailableBytes() / (1024L * 1024L)
    }

    fun isStorageCriticallyLow(): Boolean {
        return getAvailableBytes() < MIN_REQUIRED_BYTES
    }

    companion object {
        const val MIN_REQUIRED_MB = 100L
        const val MIN_REQUIRED_BYTES = MIN_REQUIRED_MB * 1024L * 1024L
    }
}
