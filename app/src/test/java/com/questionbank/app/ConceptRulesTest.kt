package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptRules
import com.questionbank.app.domain.cq.CqScopeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConceptRulesTest {
    @Test
    fun paletteHasTwelveColoursAndOneSpellingEach() {
        assertEquals(12, ConceptPalette.colors.distinct().size)
        assertEquals("#F9A825", ConceptPalette.canonical(" #f9a825 "))
        assertNull(ConceptPalette.canonical("#FFFFFF"))
    }

    @Test
    fun blankPartsAreDroppedAndBodyTextIsKeptAsTyped() {
        val clean = ConceptRules.normalizeParts(
            listOf(
                ConceptPart(ConceptPartKind.HEADING, "  এক \n দুই "),
                ConceptPart(ConceptPartKind.TEXT, " লেখা\n", imageId = "x"),
                ConceptPart(ConceptPartKind.TEXT, "   "),
                ConceptPart(ConceptPartKind.IMAGE, text = "বাদ", imageId = "img"),
                ConceptPart(ConceptPartKind.IMAGE),
            ),
        )
        assertEquals(listOf("এক দুই", " লেখা\n", null), clean.map { it.text })
        assertEquals(listOf(null, null, "img"), clean.map { it.imageId })
    }

    @Test
    fun draftKeyIsPerScopeAndCard() {
        assertEquals("draft:type_cq:concept:s-1", CqScopeSpec.TYPE.conceptDraftKey("s-1"))
        assertEquals("draft:chapter_cq:concept:q-1", CqScopeSpec.CHAPTER.conceptDraftKey("q-1"))
    }
}
