package com.photobooth.photobooth.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.StickerOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class StickerRepository(private val context: Context) {

    private val customStickersRoot: File
        get() = File(context.filesDir, STICKERS_DIR).apply { mkdirs() }

    suspend fun loadAllStickers(
        bundledLabelResolver: (StickerAsset) -> String
    ): List<StickerOption> = withContext(Dispatchers.IO) {
        val custom = loadCustomStickers()
        val bundled = StickerAsset.entries.map { asset ->
            StickerOption(
                id = "bundled-${asset.name}",
                label = bundledLabelResolver(asset),
                sourceUri = "asset:${asset.assetPath}",
                coilModel = asset.coilModel,
                isBundled = true
            )
        }
        custom + bundled
    }

    suspend fun loadCustomStickers(): List<StickerOption> = withContext(Dispatchers.IO) {
        val dirs = customStickersRoot.listFiles()?.filter { it.isDirectory }.orEmpty()
        dirs.sortedByDescending { it.lastModified() }.mapNotNull { dir ->
            runCatching {
                val metaFile = File(dir, META_FILE)
                val pngFile = File(dir, PNG_FILE)
                require(metaFile.exists() && pngFile.exists()) { "Incomplete sticker directory" }
                val json = JSONObject(metaFile.readText())
                val id = json.getString("id")
                val label = json.getString("label")
                StickerOption(
                    id = id,
                    label = label,
                    sourceUri = pngFile.absolutePath,
                    coilModel = pngFile,
                    isBundled = false,
                    dirPath = dir.absolutePath
                )
            }.onFailure { err ->
                Log.w(TAG, "Skipping invalid custom sticker at ${dir.absolutePath}", err)
            }.getOrNull()
        }
    }

    suspend fun importCustomSticker(
        label: String,
        pngUri: Uri
    ): Result<StickerOption> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = label.trim()
            require(trimmed.isNotEmpty()) { "Nama stiker wajib diisi" }

            val bytes = context.contentResolver.openInputStream(pngUri)?.use { it.readBytes() }
                ?: error("Gagal membaca file PNG stiker")
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("File bukan gambar PNG valid")

            val id = "sticker-${System.currentTimeMillis()}"
            val targetDir = File(customStickersRoot, id).apply { mkdirs() }
            val pngFile = File(targetDir, PNG_FILE)

            try {
                val maxDim = 512
                val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
                    val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * ratio).toInt().coerceAtLeast(1),
                        (decoded.height * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    decoded
                }
                try {
                    FileOutputStream(pngFile).use { fos ->
                        check(scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                            "Gagal menyimpan PNG stiker"
                        }
                    }
                } finally {
                    if (scaled !== decoded) scaled.recycle()
                }
            } catch (t: Throwable) {
                targetDir.deleteRecursively()
                throw t
            } finally {
                decoded.recycle()
            }

            val meta = JSONObject().apply {
                put("id", id)
                put("label", trimmed)
            }
            File(targetDir, META_FILE).writeText(meta.toString())

            StickerOption(
                id = id,
                label = trimmed,
                sourceUri = pngFile.absolutePath,
                coilModel = pngFile,
                isBundled = false,
                dirPath = targetDir.absolutePath
            )
        }
    }

    suspend fun deleteCustomSticker(option: StickerOption): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(!option.isBundled && option.dirPath.isNotBlank()) { "Stiker bawaan tidak dapat dihapus" }
            File(option.dirPath).deleteRecursively()
            Unit
        }
    }

    fun openStickerStream(sourceUri: String): InputStream {
        return if (sourceUri.startsWith("asset:")) {
            context.assets.open(sourceUri.removePrefix("asset:"))
        } else {
            File(sourceUri).inputStream()
        }
    }

    companion object {
        private const val TAG = "StickerRepository"
        private const val STICKERS_DIR = "custom_stickers"
        private const val META_FILE = "metadata.json"
        private const val PNG_FILE = "sticker.png"
    }
}
