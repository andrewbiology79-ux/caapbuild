package com.questionbank.app

import com.questionbank.app.ui.question.shouldShowAiNoteInfoButton
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiNoteHeaderRulesTest {
    @Test fun importModeShowsInfoOnlyWhenNotesExist() {
        assertFalse(shouldShowAiNoteInfoButton(importMode = true, aiNotes = emptyList()))
        assertTrue(shouldShowAiNoteInfoButton(importMode = true, aiNotes = listOf("Review this formula")))
        assertFalse(shouldShowAiNoteInfoButton(importMode = false, aiNotes = listOf("Review this formula")))
    }
}
