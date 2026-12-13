package com.questionbank.app.ui.paper

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.questionbank.app.domain.paper.PdfBatchRules
import com.questionbank.app.domain.paper.PdfBatchTexts
import java.io.File

/**
 * Opens a saved PDF in another app, for looking only (ACTION_VIEW with a read-only grant; nothing is written, nothing is shared
 * as an edit). The file lives in the Download folder, so it is handed over through the app's FileProvider
 * (`<applicationId>.fileprovider`, paths in `res/xml/file_paths.xml`).
 */
object PdfOpener {
    /** The result of one try to open a file. */
    enum class Result { OPENED, MISSING, NO_APP, FAILED }

    fun authority(context: Context): String = context.packageName + ".fileprovider"

    fun open(context: Context, file: File): Result {
        if (!file.isFile) return Result.MISSING
        return try {
            val uri = FileProvider.getUriForFile(context, authority(context), file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, PdfBatchRules.PDF_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Result.OPENED
        } catch (e: ActivityNotFoundException) {
            Result.NO_APP
        } catch (e: Exception) {
            Result.FAILED
        }
    }

    /** Opens [path] and, when it cannot be opened, tells the owner why in a Toast (Bengali). */
    fun openWithMessage(context: Context, path: String) {
        val message = when (open(context, File(path))) {
            Result.OPENED -> null
            Result.MISSING -> PdfBatchTexts.OPEN_MISSING
            Result.NO_APP -> PdfBatchTexts.OPEN_NO_APP
            Result.FAILED -> PdfBatchTexts.OPEN_FAILED
        }
        if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
