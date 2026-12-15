package com.photobooth.photobooth.print

import android.content.Context
import android.graphics.BitmapFactory
import android.print.PrintManager
import androidx.print.PrintHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Prints the composed photobooth JPEG using the Android Print Framework.
 */
class PhotoboothPrintHelper(private val context: Context) {

    suspend fun printPhoto(
        file: File,
        printerNameHint: String = ""
    ): Result<Unit> = runCatching {
        check(PrintHelper.systemSupportsPrint()) {
            "Printing is not supported on this device"
        }
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("PrintManager service unavailable")

        require(file.exists()) { "Result file does not exist" }

        val bitmap = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(file.absolutePath)
        } ?: error("Unable to decode image for printing")

        val jobLabel = if (printerNameHint.isNotBlank()) {
            "Photobooth ($printerNameHint)"
        } else {
            "Photobooth_${System.currentTimeMillis()}"
        }

        val helper = PrintHelper(context).apply {
            scaleMode = PrintHelper.SCALE_MODE_FIT
            orientation = if (bitmap.width > bitmap.height) {
                PrintHelper.ORIENTATION_LANDSCAPE
            } else {
                PrintHelper.ORIENTATION_PORTRAIT
            }
        }

        helper.printBitmap(jobLabel, bitmap) {
            bitmap.recycle()
        }

        // Confirm at least the print manager accepted the request without throwing.
        printManager.printJobs
    }
}
