package com.photobooth.photobooth.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TemplateJsonParserTest {

    @Test
    fun `parse valid template json returns expected template`() {
        val json = """
            {
              "id": "classic-single",
              "name": "Klasik Tunggal",
              "orientation": "PORTRAIT",
              "canvas": { "width": 1200, "height": 1800 },
              "overlay": "overlay.png",
              "slots": [
                { "x": 100, "y": 140, "width": 1000, "height": 1380 }
              ]
            }
        """.trimIndent()

        val template = TemplateJsonParser.parse(json, "templates/classic-single")

        assertEquals("classic-single", template.id)
        assertEquals("Klasik Tunggal", template.name)
        assertEquals(TemplateOrientation.PORTRAIT, template.orientation)
        assertEquals(1200, template.canvasWidth)
        assertEquals(1800, template.canvasHeight)
        assertEquals(1, template.slots.size)
        assertEquals(1000, template.slots[0].width)
    }

    @Test
    fun `parse invalid template with empty slots throws`() {
        val json = """
            {
              "id": "broken",
              "name": "Broken",
              "orientation": "PORTRAIT",
              "canvas": { "width": 1200, "height": 1800 },
              "overlay": "overlay.png",
              "slots": []
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            TemplateJsonParser.parse(json, "templates/broken")
        }
    }

    @Test
    fun `toJsonString round trips custom imported template`() {
        val custom = Template(
            id = "custom-123",
            name = "Acara Kustom",
            orientation = TemplateOrientation.LANDSCAPE,
            canvasWidth = 1800,
            canvasHeight = 1200,
            overlayFile = "overlay.png",
            slots = listOf(
                TemplateSlot(100, 100, 750, 1000),
                TemplateSlot(950, 100, 750, 1000)
            ),
            assetPath = "/data/user/0/com.photobooth.app/files/templates/custom-123",
            isBundled = false
        )

        val serialized = TemplateJsonParser.toJsonString(custom)
        val parsed = TemplateJsonParser.parse(serialized, custom.assetPath, isBundled = false)

        assertEquals(custom, parsed)
        assertFalse(parsed.isBundled)
    }
}
