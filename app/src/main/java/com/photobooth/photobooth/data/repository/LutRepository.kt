package com.photobooth.photobooth.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.photobooth.photobooth.domain.model.Lut3D
import com.photobooth.photobooth.domain.model.LutFilter
import com.photobooth.photobooth.domain.model.LutSourceFormat
import com.photobooth.photobooth.util.LutApplier
import com.photobooth.photobooth.util.LutParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class LutRepository(private val context: Context) {

    private val lutsRoot: File
        get() = File(context.filesDir, LUTS_DIR).apply { mkdirs() }

    private val memoryCache = ConcurrentHashMap<String, Lut3D>()

    suspend fun loadAllLuts(): List<LutFilter> = withContext(Dispatchers.IO) {
        val dirs = lutsRoot.listFiles()?.filter { it.isDirectory }.orEmpty()
        dirs.sortedByDescending { it.lastModified() }.mapNotNull { dir ->
            runCatching {
                val metaFile = File(dir, META_FILE)
                val binFile = File(dir, TABLE_FILE)
                require(metaFile.exists() && binFile.exists()) { "Incomplete LUT folder" }
                val json = JSONObject(metaFile.readText())
                val swatchesJson = json.optJSONArray("swatches")
                val swatches = buildList {
                    if (swatchesJson != null) {
                        for (i in 0 until swatchesJson.length()) {
                            add(swatchesJson.getInt(i))
                        }
                    }
                }
                LutFilter(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    sourceFormat = LutSourceFormat.valueOf(json.getString("sourceFormat")),
                    gridSize = json.getInt("gridSize"),
                    swatchColorsArgb = swatches,
                    dirPath = dir.absolutePath
                )
            }.onFailure { err ->
                Log.w(TAG, "Skipping invalid LUT at ${dir.absolutePath}", err)
            }.getOrNull()
        }
    }

    suspend fun importLut(name: String, uri: Uri): Result<LutFilter> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty()) { "Nama filter LUT wajib diisi" }

            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Gagal membaca file LUT")
            require(bytes.isNotEmpty()) { "File LUT kosong" }

            val displayName = queryDisplayName(uri).orEmpty()
            val isPng = displayName.endsWith(".png", ignoreCase = true) || isPngSignature(bytes)
            val isCube = displayName.endsWith(".cube", ignoreCase = true) || !isPng

            val (format, lut3D) = when {
                isPng -> LutSourceFormat.PNG to LutParser.parsePngBytes(bytes)
                isCube -> LutSourceFormat.CUBE to LutParser.parseCube(bytes.toString(Charsets.UTF_8))
                else -> error("Format LUT tidak dikenali. Gunakan file .cube atau .png")
            }

            val id = "lut-${System.currentTimeMillis()}"
            val targetDir = File(lutsRoot, id).apply { mkdirs() }
            try {
                writeBinaryTable(File(targetDir, TABLE_FILE), lut3D)
                val swatches = LutApplier.generateSwatchColors(lut3D)
                val metaJson = JSONObject().apply {
                    put("id", id)
                    put("name", trimmedName)
                    put("sourceFormat", format.name)
                    put("gridSize", lut3D.size)
                    put("swatches", JSONArray().apply { swatches.forEach { put(it) } })
                }
                File(targetDir, META_FILE).writeText(metaJson.toString())

                memoryCache[id] = lut3D
                LutFilter(
                    id = id,
                    name = trimmedName,
                    sourceFormat = format,
                    gridSize = lut3D.size,
                    swatchColorsArgb = swatches,
                    dirPath = targetDir.absolutePath
                )
            } catch (t: Throwable) {
                targetDir.deleteRecursively()
                throw t
            }
        }
    }

    suspend fun loadLut3D(lutId: String?): Lut3D? = withContext(Dispatchers.IO) {
        if (lutId.isNullOrBlank()) return@withContext null
        memoryCache[lutId]?.let { return@withContext it }

        val binFile = File(File(lutsRoot, lutId), TABLE_FILE)
        if (!binFile.exists()) return@withContext null
        runCatching {
            readBinaryTable(binFile).also { memoryCache[lutId] = it }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load LUT binary for $lutId", err)
        }.getOrNull()
    }

    suspend fun deleteLut(lut: LutFilter): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            memoryCache.remove(lut.id)
            File(lut.dirPath).deleteRecursively()
            Unit
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun isPngSignature(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
    }

    private fun writeBinaryTable(file: File, lut: Lut3D) {
        DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { dos ->
            dos.writeInt(BINARY_MAGIC)
            dos.writeInt(lut.size)
            for (v in lut.table) {
                dos.writeFloat(v)
            }
        }
    }

    private fun readBinaryTable(file: File): Lut3D {
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { dis ->
            val magic = dis.readInt()
            require(magic == BINARY_MAGIC) { "Invalid LUT cache header" }
            val size = dis.readInt()
            val len = size * size * size * 3
            val table = FloatArray(len)
            for (i in 0 until len) {
                table[i] = dis.readFloat()
            }
            return Lut3D(size, table)
        }
    }

    companion object {
        private const val TAG = "LutRepository"
        private const val LUTS_DIR = "luts"
        private const val META_FILE = "metadata.json"
        private const val TABLE_FILE = "lut.bin"
        private const val BINARY_MAGIC = 0x4C555431 // "LUT1"
    }
}
