package com.photobooth.photobooth.data.settings

import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateVisibilitySettingsTest {

    private val bundledTemplate = Template(
        id = "classic-single",
        name = "Klasik Tunggal",
        orientation = TemplateOrientation.PORTRAIT,
        canvasWidth = 1200,
        canvasHeight = 1800,
        overlayFile = "overlay.png",
        slots = listOf(TemplateSlot(100, 140, 1000, 1380)),
        assetPath = "templates/classic-single",
        isBundled = true
    )

    private val customTemplate = Template(
        id = "custom-1234",
        name = "Acara Wedding",
        orientation = TemplateOrientation.PORTRAIT,
        canvasWidth = 1200,
        canvasHeight = 1800,
        overlayFile = "overlay.png",
        slots = listOf(TemplateSlot(100, 140, 1000, 1380)),
        assetPath = "/tmp/custom-1234",
        isBundled = false
    )

    @Test
    fun `isTemplateEnabled hides all bundled templates when showBundledTemplates is false`() {
        val defaults = PhotoboothSettings()
        assertTrue(defaults.isTemplateEnabled(bundledTemplate))
        assertTrue(defaults.isTemplateEnabled(customTemplate))

        val customOnly = PhotoboothSettings(showBundledTemplates = false)
        assertFalse(customOnly.isTemplateEnabled(bundledTemplate))
        assertTrue(customOnly.isTemplateEnabled(customTemplate))
    }

    @Test
    fun `isTemplateEnabled respects individual disabledTemplateIds for bundled and custom templates`() {
        val partial = PhotoboothSettings(
            showBundledTemplates = true,
            disabledTemplateIds = setOf(bundledTemplate.id, customTemplate.id)
        )
        assertFalse(partial.isTemplateEnabled(bundledTemplate))
        assertFalse(partial.isTemplateEnabled(customTemplate))

        val onlyBundledDisabled = PhotoboothSettings(
            showBundledTemplates = true,
            disabledTemplateIds = setOf(bundledTemplate.id)
        )
        assertFalse(onlyBundledDisabled.isTemplateEnabled(bundledTemplate))
        assertTrue(onlyBundledDisabled.isTemplateEnabled(customTemplate))
    }
}
