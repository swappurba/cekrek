package com.photobooth.photobooth.data.db

import androidx.room.TypeConverter
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.UploadStatus
import org.json.JSONArray

class Converters {

    @TypeConverter
    fun fromStringList(value: List<String>): String {
        val array = JSONArray()
        value.forEach { array.put(it) }
        return array.toString()
    }

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        val array = JSONArray(value)
        return buildList {
            for (i in 0 until array.length()) {
                add(array.getString(i))
            }
        }
    }

    @TypeConverter
    fun fromCaptureMode(mode: CaptureMode): String = mode.name

    @TypeConverter
    fun toCaptureMode(raw: String): CaptureMode {
        return runCatching { CaptureMode.valueOf(raw) }.getOrDefault(CaptureMode.SINGLE)
    }

    @TypeConverter
    fun fromUploadStatus(status: UploadStatus): String = status.name

    @TypeConverter
    fun toUploadStatus(raw: String): UploadStatus {
        return runCatching { UploadStatus.valueOf(raw) }.getOrDefault(UploadStatus.NONE)
    }
}
