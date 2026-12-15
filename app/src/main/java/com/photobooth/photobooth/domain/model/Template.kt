package com.photobooth.photobooth.domain.model

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class TemplateOrientation {
    PORTRAIT,
    LANDSCAPE
}

data class TemplateSlot(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

data class Template(
    val id: String,
    val name: String,
    val orientation: TemplateOrientation,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val overlayFile: String,
    val slots: List<TemplateSlot>,
    val assetPath: String,
    val isBundled: Boolean = true
) {
    fun overlayCoilModel(): Any {
        return if (isBundled) {
            "file:///android_asset/$assetPath/$overlayFile"
        } else {
            File(assetPath, overlayFile)
        }
    }
}

object TemplateJsonParser {

    /**
     * Parses template.json safely. Throws IllegalArgumentException if required fields
     * or dimensions are invalid so callers can log and skip corrupted templates.
     */
    fun parse(
        jsonString: String,
        assetPath: String,
        isBundled: Boolean = true
    ): Template {
        val root = JSONObject(jsonString)
        val id = root.getString("id").trim()
        val name = root.getString("name").trim()
        require(id.isNotEmpty()) { "Template id cannot be empty" }
        require(name.isNotEmpty()) { "Template name cannot be empty" }

        val orientation = TemplateOrientation.valueOf(
            root.getString("orientation").trim().uppercase()
        )
        val canvas = root.getJSONObject("canvas")
        val canvasWidth = canvas.getInt("width")
        val canvasHeight = canvas.getInt("height")
        require(canvasWidth > 0 && canvasHeight > 0) {
            "Canvas dimensions must be positive"
        }

        val overlayFile = root.getString("overlay").trim()
        require(overlayFile.isNotEmpty()) { "Overlay file cannot be empty" }

        val slotsJson = root.getJSONArray("slots")
        val slots = buildList {
            for (i in 0 until slotsJson.length()) {
                val slotObj = slotsJson.getJSONObject(i)
                val slot = TemplateSlot(
                    x = slotObj.getInt("x"),
                    y = slotObj.getInt("y"),
                    width = slotObj.getInt("width"),
                    height = slotObj.getInt("height")
                )
                require(slot.width > 0 && slot.height > 0) {
                    "Slot $i dimensions must be positive"
                }
                add(slot)
            }
        }
        require(slots.isNotEmpty()) { "Template must contain at least one slot" }

        return Template(
            id = id,
            name = name,
            orientation = orientation,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            overlayFile = overlayFile,
            slots = slots,
            assetPath = assetPath,
            isBundled = isBundled
        )
    }

    fun toJsonString(template: Template): String {
        val canvasJson = JSONObject().apply {
            put("width", template.canvasWidth)
            put("height", template.canvasHeight)
        }
        val slotsJson = JSONArray().apply {
            template.slots.forEach { slot ->
                put(
                    JSONObject().apply {
                        put("x", slot.x)
                        put("y", slot.y)
                        put("width", slot.width)
                        put("height", slot.height)
                    }
                )
            }
        }
        return JSONObject().apply {
            put("id", template.id)
            put("name", template.name)
            put("orientation", template.orientation.name)
            put("canvas", canvasJson)
            put("overlay", template.overlayFile)
            put("slots", slotsJson)
        }.toString(2)
    }
}
