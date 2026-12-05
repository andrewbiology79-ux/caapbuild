package com.questionbank.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.cqimport.AiInstructionFile
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.ImportParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Step 7ক: the AI instruction file is really packaged in the installed app (assets) and is valid importer input. */
@RunWith(AndroidJUnit4::class)
class AiInstructionAssetTest {
    @Test fun theInstructionFileIsInTheAppAssetsAndParses() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val text = context.assets.open(AiInstructionFile.ASSET_NAME).use { it.readBytes().toString(Charsets.UTF_8) }
        assertTrue(text.contains("_ai_instructions"))
        val r = CqImportParser.parse(text)
        assertTrue(r is ImportParseResult.Success)
        assertEquals(2, (r as ImportParseResult.Success).document.questions.size)
    }
}
