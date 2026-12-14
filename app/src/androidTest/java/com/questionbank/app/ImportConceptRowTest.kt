package com.questionbank.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.PreviewConcept
import com.questionbank.app.ui.question.ImportConceptRow
import com.questionbank.app.ui.theme.QuestionBankTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Plan ফ৩: the concept line of the import preview. */
@RunWith(AndroidJUnit4::class)
class ImportConceptRowTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(concept: PreviewConcept, canAdd: Boolean = true) {
        composeRule.setContent { QuestionBankTheme(darkTheme = false, textSize = 16) { ImportConceptRow(concept, canAdd) { } } }
    }

    @Test fun theRowOpensAndCloses() {
        show(PreviewConcept.Ready(listOf(ImportConceptPart.Heading("শিরোনাম"), ImportConceptPart.Text("লেখা"))))
        composeRule.onNodeWithTag("import-concept-body").assertDoesNotExist()
        composeRule.onNodeWithTag("import-concept-toggle").performClick()
        composeRule.onNodeWithTag("import-concept-body").assertExists()
        composeRule.onNodeWithTag("import-concept-toggle").performClick()
        composeRule.onNodeWithTag("import-concept-body").assertDoesNotExist()
    }

    @Test fun noConceptIsSaidPlainly() {
        show(PreviewConcept.None)
        composeRule.onNodeWithText("কনসেপ্ট নেই").assertExists()
    }

    @Test fun aDroppedConceptSaysTheQuestionGoesWithoutIt() {
        show(PreviewConcept.Dropped)
        composeRule.onNodeWithText("কনসেপ্ট ছাড়া যোগ হবে").assertExists()
    }
}
