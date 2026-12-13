package com.questionbank.app

import com.questionbank.app.domain.cqimport.AiNoteMatcher
import org.junit.Assert.assertEquals
import org.junit.Test

class AiNoteMatcherTest {
    private val notes = listOf(
        "q03 | formula | pdf page 2 | printed expression reads |MN| = 50",
        "q06 | formula | pdf page 3 | symbol needs renderer confirmation",
        "q01 ga: solution unreadable",
        "q10 | board_tag | blurred",
        "general note without id",
    )

    @Test fun picksOnlyThatQuestionsNotes() {
        assertEquals(listOf(notes[0]), AiNoteMatcher.notesFor("q03", notes))
        assertEquals(listOf(notes[2]), AiNoteMatcher.notesFor("q01", notes))
    }

    @Test fun idMustEndAtASeparator() {
        assertEquals(listOf(notes[3]), AiNoteMatcher.notesFor("q10", notes))
        assertEquals(emptyList<String>(), AiNoteMatcher.notesFor("q1", notes))
    }

    @Test fun ignoresCaseAndBlankId() {
        assertEquals(listOf(notes[1]), AiNoteMatcher.notesFor("Q06", notes))
        assertEquals(emptyList<String>(), AiNoteMatcher.notesFor("", notes))
    }
}
