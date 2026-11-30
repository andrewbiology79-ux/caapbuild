package com.questionbank.app

import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestionRules
import com.questionbank.app.domain.paper.SelectedQuestionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step D: a selected CQ is keyed by both its source scope and its group/question id. */
class SelectedQuestionRulesTest {
    private val type = SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "s-shared-id")
    private val chapter = SelectedQuestionRef(SelectedQuestionScope.CHAPTER_CQ, "s-shared-id")

    @Test
    fun sameRawIdInDifferentScopesRemainsTwoSelections() {
        val selected = SelectedQuestionRules.setSelected(emptyList(), listOf(type, chapter), true)
        assertEquals(listOf(type, chapter), selected)
        assertEquals(listOf(chapter), SelectedQuestionRules.remove(selected, type))
    }

    @Test
    fun toggleAndSetSelectedAreIdempotentAndKeepOrder() {
        val selected = SelectedQuestionRules.toggle(emptyList(), type)
        assertEquals(listOf(type, chapter), SelectedQuestionRules.setSelected(selected, listOf(chapter, type), true))
        assertEquals(listOf(type), SelectedQuestionRules.toggle(listOf(type, chapter), chapter))
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestionRules.toggle(selected, type))
    }

    @Test
    fun persistedJsonRoundTripsAndDropsDuplicatesOrMalformedValues() {
        val raw = SelectedQuestionRules.encode(listOf(type, chapter, type))
        assertTrue(raw.startsWith("[\"TYPE_CQ:s-shared-id\""))
        assertEquals(listOf(type, chapter), SelectedQuestionRules.decode(raw))
        assertEquals(listOf(type), SelectedQuestionRules.decode("[\"TYPE_CQ:s-shared-id\",\"UNKNOWN:x\",\"CHAPTER_CQ:bad id\"]"))
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestionRules.decode(null))
    }

    @Test
    fun invalidIdsCannotEnterSelectionOrPersistence() {
        val invalid = SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "bad id\n\"value")
        assertFalse(SelectedQuestionRules.isValid(invalid))
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestionRules.toggle(emptyList(), invalid))
        assertEquals("[]", SelectedQuestionRules.encode(listOf(invalid)))
    }
}
