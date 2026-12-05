package com.questionbank.app

import com.questionbank.app.ui.question.ProsePiece
import com.questionbank.app.ui.question.splitProseForFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitProseForFlowTest {
    private fun words(vararg w: String) = w.map { ProsePiece.Words(it) }

    @Test fun sentenceAfterFormulaBreaksBetweenWords() {
        assertEquals(words("-এর ", "সমান্তরাল ", "একক ", "ভেক্টর ", "নির্ণয় ", "কর।"), splitProseForFlow("-এর সমান্তরাল একক ভেক্টর নির্ণয় কর।"))
    }

    @Test fun leadingBlankStaysWithFirstWord() {
        assertEquals(words(" বেগে ", "একটি"), splitProseForFlow(" বেগে একটি"))
    }

    @Test fun onlyBlanksIsKeptAsOnePiece() {
        assertEquals(words(" "), splitProseForFlow(" "))
    }

    @Test fun emptyTextGivesNothing() {
        assertEquals(emptyList<ProsePiece>(), splitProseForFlow(""))
    }

    @Test fun newlineAndBlankLineAreKept() {
        assertEquals(
            listOf(ProsePiece.Words("a"), ProsePiece.LineBreak, ProsePiece.BlankLine, ProsePiece.LineBreak, ProsePiece.Words("b")),
            splitProseForFlow("a\n\nb"),
        )
        assertEquals(listOf(ProsePiece.Words("a"), ProsePiece.LineBreak, ProsePiece.Words("b")), splitProseForFlow("a\r\nb"))
    }

    @Test fun joinedBackTheTextIsUnchanged() {
        val text = "অংশ  দুই\tতিন ।"
        val joined = splitProseForFlow(text).joinToString("") { (it as ProsePiece.Words).text }
        assertEquals(text, joined)
    }
}
