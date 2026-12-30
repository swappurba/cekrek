package com.photobooth.photobooth.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.photobooth.photobooth.domain.usecase.SaveToGalleryUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class SessionSubfolderTest {

    @Test
    fun `SaveToGalleryUseCase buildRelativeSubFolder appends sanitized session subfolder`() {
        assertEquals(
            "Photobooth/Sesi_20261230_233052",
            SaveToGalleryUseCase.buildRelativeSubFolder("Photobooth", "Sesi_20261230_233052")
        )
        assertEquals(
            "Event Budi/Sesi_20261230_233052",
            SaveToGalleryUseCase.buildRelativeSubFolder("Event Budi/..", "../Sesi_20261230_233052")
        )
        assertEquals(
            "Photobooth",
            SaveToGalleryUseCase.buildRelativeSubFolder("", null)
        )
    }

    @Test
    fun `SessionStorageHelper stores results and RAW copies inside session subfolder and resolves name`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = SessionStorageHelper(context)
        val stamp = "20261230_233052"

        val resultFile = helper.createResultFile(
            isGif = false,
            fileName = "Cekrek_${stamp}_Template.jpg",
            sessionStamp = stamp
        )
        assertEquals("Sesi_$stamp", resultFile.parentFile?.name)
        assertEquals("results", resultFile.parentFile?.parentFile?.name)

        val srcPhoto = helper.createTempCaptureFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val raws = helper.saveRawCopies(stamp, listOf(srcPhoto))
        assertEquals(1, raws.size)
        assertEquals("Sesi_$stamp", raws.first().parentFile?.name)
        assertEquals("raw", raws.first().parentFile?.parentFile?.name)
        assertTrue(raws.first().exists())

        assertEquals(
            "Sesi_$stamp",
            SessionStorageHelper.resolveSessionSubfolder(resultFile, 0L)
        )

        val legacyFile = File(context.filesDir, "results/legacy.jpg")
        val fallbackMs = 1_735_574_400_000L
        val expectedFallback = "Sesi_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(fallbackMs))}"
        assertEquals(
            expectedFallback,
            SessionStorageHelper.resolveSessionSubfolder(legacyFile, fallbackMs)
        )
    }
}
