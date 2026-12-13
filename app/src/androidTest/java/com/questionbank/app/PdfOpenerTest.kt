package com.questionbank.app

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.ui.paper.PdfOpener
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The "খুলুন" button's plumbing: the FileProvider is declared and serves a file of the shared storage; a missing file is reported. */
@RunWith(AndroidJUnit4::class)
class PdfOpenerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theProviderTurnsAFileOfTheSharedStorageIntoAContentUri() {
        val dir = context.getExternalFilesDir(null) ?: return
        val file = File(dir, "open-check.pdf").apply { writeText("%PDF-1.4") }
        try {
            val uri = FileProvider.getUriForFile(context, PdfOpener.authority(context), file)
            assertEquals("content", uri.scheme)
            assertEquals(context.packageName + ".fileprovider", uri.authority)
            assertTrue(uri.toString().endsWith("open-check.pdf"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun aMissingFileIsReportedAndNothingIsStarted() {
        val missing = File(context.cacheDir, "no-such-file.pdf")
        assertEquals(PdfOpener.Result.MISSING, PdfOpener.open(context, missing))
    }
}
