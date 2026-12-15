package com.photobooth.photobooth.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateJsonParser
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class TemplateRepository(private val context: Context) {

    private val importedTemplatesRoot: File
        get() = File(context.filesDir, TEMPLATES_DIR).apply { mkdirs() }

    suspend fun loadAllTemplates(): List<Template> = withContext(Dispatchers.IO) {
        loadImportedTemplates() + loadBundledTemplates()
    }

    suspend fun loadBundledTemplates(): List<Template> = withContext(Dispatchers.IO) {
        val assetManager = context.assets
        val templateDirs = runCatching {
            assetManager.list(TEMPLATES_DIR)?.toList().orEmpty()
        }.getOrElse { error ->
            Log.e(TAG, "Failed to list bundled template directory", error)
            emptyList()
        }

        templateDirs.mapNotNull { dirName ->
            val assetDir = "$TEMPLATES_DIR/$dirName"
            runCatching {
                val jsonText = assetManager.open("$assetDir/template.json")
                    .bufferedReader()
                    .use { it.readText() }
                val template = TemplateJsonParser.parse(jsonText, assetDir, isBundled = true)
                assetManager.open("${template.assetPath}/${template.overlayFile}").use { }
                template
            }.onFailure { error ->
                Log.w(TAG, "Skipping invalid bundled template at $assetDir", error)
            }.getOrNull()
        }
    }

    suspend fun loadImportedTemplates(): List<Template> = withContext(Dispatchers.IO) {
        val dirs = importedTemplatesRoot.listFiles()?.filter { it.isDirectory }.orEmpty()
        dirs.sortedByDescending { it.lastModified() }.mapNotNull { dir ->
            runCatching {
                val jsonFile = File(dir, "template.json")
                require(jsonFile.exists()) { "Missing template.json" }
                val template = TemplateJsonParser.parse(
                    jsonString = jsonFile.readText(),
                    assetPath = dir.absolutePath,
                    isBundled = false
                )
                val overlayFile = File(dir, template.overlayFile)
                require(overlayFile.exists() && overlayFile.length() > 0) {
                    "Missing overlay file ${template.overlayFile}"
                }
                template
            }.onFailure { error ->
                Log.w(TAG, "Skipping invalid imported template at ${dir.absolutePath}", error)
            }.getOrNull()
        }
    }

    suspend fun getTemplatesForMode(mode: CaptureMode): List<Template> {
        val all = loadAllTemplates()
        return when (mode) {
            CaptureMode.SINGLE,
            CaptureMode.GIF -> all.filter { it.slots.size == 1 }
            CaptureMode.STRIP -> all.filter { it.slots.size >= 2 }
                .sortedBy { it.slots.size }
        }
    }

    suspend fun importPngTemplate(
        name: String,
        pngUri: Uri
    ): Result<Template> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty()) { "Nama template wajib diisi" }

            val bytes = context.contentResolver.openInputStream(pngUri)?.use { it.readBytes() }
                ?: error("Gagal membaca file PNG")
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("File yang dipilih bukan gambar PNG valid")

            val width = decoded.width
            val height = decoded.height
            require(width > 0 && height > 0) { "Dimensi gambar tidak valid" }

            val orientation = if (height >= width) {
                TemplateOrientation.PORTRAIT
            } else {
                TemplateOrientation.LANDSCAPE
            }

            val id = "custom-${System.currentTimeMillis()}"
            val targetDir = File(importedTemplatesRoot, id).apply { mkdirs() }
            val overlayFile = File(targetDir, "overlay.png")

            // Re-encode as PNG to guarantee clean RGBA format on disk.
            try {
                FileOutputStream(overlayFile).use { fos ->
                    check(decoded.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                        "Gagal menyimpan PNG overlay"
                    }
                }
            } finally {
                decoded.recycle()
            }

            val defaultSlot = TemplateSlot(
                x = (width * 0.08f).toInt(),
                y = (height * 0.08f).toInt(),
                width = (width * 0.84f).toInt().coerceAtLeast(1),
                height = (height * 0.78f).toInt().coerceAtLeast(1)
            )
            val template = Template(
                id = id,
                name = trimmedName,
                orientation = orientation,
                canvasWidth = width,
                canvasHeight = height,
                overlayFile = "overlay.png",
                slots = listOf(defaultSlot),
                assetPath = targetDir.absolutePath,
                isBundled = false
            )

            File(targetDir, "template.json").writeText(TemplateJsonParser.toJsonString(template))
            template
        }
    }

    suspend fun updateImportedTemplate(
        template: Template,
        newName: String,
        newOrientation: TemplateOrientation,
        newSlots: List<TemplateSlot>
    ): Result<Template> = withContext(Dispatchers.IO) {
        runCatching {
            require(!template.isBundled) { "Template bawaan tidak dapat diubah" }
            require(newName.trim().isNotEmpty()) { "Nama template tidak boleh kosong" }
            require(newSlots.isNotEmpty()) { "Minimal harus ada 1 slot foto" }
            require(newSlots.all { it.width > 0 && it.height > 0 }) {
                "Lebar dan tinggi slot harus lebih dari 0"
            }

            val updated = template.copy(
                name = newName.trim(),
                orientation = newOrientation,
                slots = newSlots
            )
            File(template.assetPath, "template.json").writeText(
                TemplateJsonParser.toJsonString(updated)
            )
            updated
        }
    }

    suspend fun deleteImportedTemplate(template: Template): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(!template.isBundled) { "Template bawaan tidak dapat dihapus" }
            File(template.assetPath).deleteRecursively()
            Unit
        }
    }

    fun openOverlayStream(template: Template): InputStream {
        return if (template.isBundled) {
            context.assets.open("${template.assetPath}/${template.overlayFile}")
        } else {
            File(template.assetPath, template.overlayFile).inputStream()
        }
    }

    private companion object {
        const val TAG = "TemplateRepository"
        const val TEMPLATES_DIR = "templates"
    }
}
