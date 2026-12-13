package com.questionbank.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.ImportGuide
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.ui.question.AiInstructionAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** "AI Instruction" and "Sample Json": both files are really packaged in the installed app, and the sample is valid importer input. */
@RunWith(AndroidJUnit4::class)
class ImportGuideAssetTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun bothFilesAreInTheAppAssets() {
        ImportGuide.entries.forEach { guide ->
            val text = AiInstructionAccess.loadAsset(context, guide.assetName)
            assertTrue("${guide.assetName} is missing or empty", !text.isNullOrBlank())
        }
    }

    @Test fun theSampleJsonParsesWithoutErrors() {
        val text = AiInstructionAccess.loadAsset(context, ImportGuide.SAMPLE_JSON.assetName)!!
        val r = CqImportParser.parse(text)
        assertTrue(r is ImportParseResult.Success)
        assertEquals(0, (r as ImportParseResult.Success).document.errorCount)
    }

    @Test fun saveGuideToDownloadsAnswersWithTheFileNameOrThePermissionProblem() {
        // Without the "all files" access the write fails with a sentence; with it the file is written. Either way the sentence is not empty.
        ImportGuide.entries.forEach { guide ->
            val (ok, message) = AiInstructionAccess.saveGuideToDownloads(context, guide)
            assertTrue(message.isNotBlank())
            if (ok) assertTrue(message.contains(guide.fileName))
        }
    }
}
