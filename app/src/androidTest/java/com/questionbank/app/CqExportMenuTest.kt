package com.questionbank.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.ui.question.TypeCqHeaderMenu
import com.questionbank.app.ui.theme.QuestionBankTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CqExportMenuTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun theZipOptionOfTheThreeDotMenuCallsTheExport() {
        var calls = 0
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                TypeCqHeaderMenu(selectedCount = 2, onExportSelected = { calls++ })
            }
        }
        composeRule.onNodeWithContentDescription("আরও বিকল্প").performClick()
        composeRule.onNodeWithText("নির্বাচিত ZIP করুন (২টি)").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, calls) }
    }
}
