package com.photobooth.photobooth.domain.usecase

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Copies composed JPEG/GIF and RAW files into the device's public Pictures/<saveFolder>
 * gallery folder via MediaStore on Dispatchers.IO.
 */
class SaveToGalleryUseCase(private val context: Context) {

    suspend fun save(
        sourceFile: File,
        saveFolder: String = PhotoboothSettings.DEFAULT_SAVE_FOLDER,
        preserveFileName: Boolean = false
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists()) { "Result file does not exist" }
            val safeFolder = saveFolder
                .replace(Regex("[^A-Za-z0-9 _-]"), "")
                .trim()
                .ifEmpty { PhotoboothSettings.DEFAULT_SAVE_FOLDER }
            val isGif = sourceFile.extension.equals("gif", ignoreCase = true)
            val mimeType = if (isGif) "image/gif" else "image/jpeg"
            val ext = if (isGif) "gif" else "jpg"
            val fileName = if (preserveFileName && sourceFile.name.isNotBlank()) {
                sourceFile.name
            } else {
                "Photobooth_${System.currentTimeMillis()}.$ext"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$safeFolder"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create MediaStore entry")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("Failed to open MediaStore output stream")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    safeFolder
                ).apply { mkdirs() }
                val destFile = File(picturesDir, fileName)
                sourceFile.inputStream().use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Uri.fromFile(destFile)
            }
        }
    }

    suspend fun saveBundle(
        sourceFiles: List<File>,
        saveFolder: String = PhotoboothSettings.DEFAULT_SAVE_FOLDER
    ): Result<List<Uri>> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = sourceFiles.filter { it.exists() }
            require(existing.isNotEmpty()) { "No files available to save" }
            existing.map { file ->
                save(
                    sourceFile = file,
                    saveFolder = saveFolder,
                    preserveFileName = true
                ).getOrThrow()
            }
        }
    }
}
