package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.editor.EditorMode as DomainMode
import com.questionbank.app.ui.concept.ConceptEditorUiRules
import com.questionbank.app.ui.concept.ConceptEditorUiRules.DraftNotice
import com.questionbank.app.ui.question.EditorMode as UiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C3-খ: the small pure decisions of the concept editor screen (no Android). */
class ConceptEditorUiRulesTest {
    private var counter = 0
    private fun key() = "k${++counter}"

    @Test
    fun modesConvertBothWaysWithoutLoss() {
        assertEquals(UiMode.MINIMUM, ConceptEditorUiRules.toUiMode(DomainMode.MINIMUM))
        assertEquals(UiMode.FULL, ConceptEditorUiRules.toUiMode(DomainMode.FULL))
        for (mode in DomainMode.values()) {
            assertEquals(mode, ConceptEditorUiRules.toDomainMode(ConceptEditorUiRules.toUiMode(mode)))
        }
        for (mode in UiMode.values()) {
            assertEquals(mode, ConceptEditorUiRules.toUiMode(ConceptEditorUiRules.toDomainMode(mode)))
        }
    }

    @Test
    fun saveNeedsALoadedEditorARealChangeAndNoSaveInProgress() {
        assertTrue(ConceptEditorUiRules.canSave(loaded = true, dirty = true, saving = false))
        assertFalse(ConceptEditorUiRules.canSave(loaded = false, dirty = true, saving = false))
        assertFalse(ConceptEditorUiRules.canSave(loaded = true, dirty = false, saving = false))
        assertFalse(ConceptEditorUiRules.canSave(loaded = true, dirty = true, saving = true))
    }

    @Test
    fun theCornerCrossShowsOnlyWithMoreThanOneBoxExceptForPictures() {
        assertFalse(ConceptEditorUiRules.canRemove(1, ConceptPartKind.TEXT))
        assertFalse(ConceptEditorUiRules.canRemove(1, ConceptPartKind.HEADING))
        assertTrue(ConceptEditorUiRules.canRemove(2, ConceptPartKind.TEXT))
        assertTrue(ConceptEditorUiRules.canRemove(2, ConceptPartKind.HEADING))
        assertTrue(ConceptEditorUiRules.canRemove(1, ConceptPartKind.IMAGE))
    }

    @Test
    fun theFormulaBarIsFullModeAndBodyTextOnly() {
        assertTrue(ConceptEditorUiRules.showMathBar(DomainMode.FULL, ConceptPartKind.TEXT))
        assertFalse(ConceptEditorUiRules.showMathBar(DomainMode.MINIMUM, ConceptPartKind.TEXT))
        assertFalse(ConceptEditorUiRules.showMathBar(DomainMode.FULL, ConceptPartKind.HEADING))
        assertFalse(ConceptEditorUiRules.showMathBar(DomainMode.FULL, ConceptPartKind.IMAGE))
    }

    @Test
    fun boxHeightsFollowTheSolutionBoxes() {
        assertEquals(88, ConceptEditorUiRules.minHeightDp(DomainMode.MINIMUM, ConceptPartKind.TEXT))
        assertEquals(112, ConceptEditorUiRules.minHeightDp(DomainMode.FULL, ConceptPartKind.TEXT))
        assertEquals(56, ConceptEditorUiRules.minHeightDp(DomainMode.MINIMUM, ConceptPartKind.HEADING))
        assertEquals(56, ConceptEditorUiRules.minHeightDp(DomainMode.FULL, ConceptPartKind.HEADING))
    }

    @Test
    fun theEyeShowsWhatASaveWouldStore() {
        val state = ConceptEditorState.open("s-st", null, ::key)
            .let { it.editText(it.parts[0].key, "  লেখা  ") }
            .addHeading(key()).let { it.editText(it.parts.last().key, "  হেডিং   এক  ") }
            .addText(key())
        val preview = ConceptEditorUiRules.previewParts(state)
        assertEquals(2, preview.size)
        assertEquals(ConceptPartKind.TEXT, preview[0].kind)
        assertEquals("  লেখা  ", preview[0].text)
        assertEquals(ConceptPartKind.HEADING, preview[1].kind)
        assertEquals("হেডিং এক", preview[1].text)
    }

    @Test
    fun boxesAreNumberedAmongTheirOwnKind() {
        val parts = listOf(
            ConceptEditorPart("a", ConceptPartKind.HEADING),
            ConceptEditorPart("b", ConceptPartKind.TEXT),
            ConceptEditorPart("c", ConceptPartKind.HEADING),
            ConceptEditorPart("d", ConceptPartKind.TEXT),
            ConceptEditorPart("e", ConceptPartKind.TEXT),
        )
        assertEquals(listOf(1, 1, 2, 2, 3), parts.indices.map { ConceptEditorUiRules.numberAmongKind(parts, it) })
    }

    @Test
    fun theScreenScrollsDownOnlyWhenABoxWasAdded() {
        assertTrue(ConceptEditorUiRules.grew(1, 2))
        assertFalse(ConceptEditorUiRules.grew(2, 2))
        assertFalse(ConceptEditorUiRules.grew(3, 2))
    }

    @Test
    fun theDraftNoticeKeepsTheChangedElsewhereWarningWhileTyping() {
        assertEquals(DraftNotice.NONE, ConceptEditorUiRules.draftNotice(restoredFromDraft = false, draftIsStale = false))
        assertEquals(DraftNotice.RESTORED, ConceptEditorUiRules.draftNotice(restoredFromDraft = true, draftIsStale = false))
        assertEquals(DraftNotice.CONCEPT_CHANGED_ELSEWHERE, ConceptEditorUiRules.draftNotice(restoredFromDraft = true, draftIsStale = true))
        // The ViewModel clears restoredFromDraft at the first change but keeps draftIsStale: the warning stays.
        assertEquals(DraftNotice.CONCEPT_CHANGED_ELSEWHERE, ConceptEditorUiRules.draftNotice(restoredFromDraft = false, draftIsStale = true))
    }

    @Test
    fun onlyABoxAddedAtTheEndScrollsTheScreenDown() {
        assertTrue(ConceptEditorUiRules.addedAtEnd(2, 3, "b", "new"))
        assertFalse(ConceptEditorUiRules.addedAtEnd(2, 3, "b", "b")) // added in the middle: the last box is the same
        assertFalse(ConceptEditorUiRules.addedAtEnd(3, 2, "c", "b")) // removed
        assertFalse(ConceptEditorUiRules.addedAtEnd(2, 2, "b", "b"))
    }

    @Test
    fun everyButtonRowHasItsOwnTagAndTheOldTagsStayOnTheEdges() {
        assertEquals("top", ConceptEditorUiRules.slotName(0, 3, atEnd = false))
        assertEquals("at_2", ConceptEditorUiRules.slotName(2, 3, atEnd = false))
        assertEquals("bottom", ConceptEditorUiRules.slotName(3, 3, atEnd = true))
        assertEquals("concept_ed_eye_box_2", ConceptEditorUiRules.boxEyeTag(2))
        assertEquals("concept_ed_add_text", ConceptEditorUiRules.addTextTag("bottom"))
        assertEquals("concept_ed_add_text_top", ConceptEditorUiRules.addTextTag("top"))
    }

    @Test
    fun aBoxEyeShowsOnlyThatBoxAsASaveWouldStoreIt() {
        val heading = ConceptEditorPart("h", ConceptPartKind.HEADING, "  হেডিং   এক  ")
        val blank = ConceptEditorPart("t", ConceptPartKind.TEXT, "   ")
        val text = ConceptEditorPart("b", ConceptPartKind.TEXT, "লেখা", savedId = "p1")
        val shownHeading = ConceptEditorUiRules.previewOfPart(heading)
        assertEquals(1, shownHeading.size)
        assertEquals("হেডিং এক", shownHeading[0].text)
        assertTrue(ConceptEditorUiRules.previewOfPart(blank).isEmpty())
        assertEquals("লেখা", ConceptEditorUiRules.previewOfPart(text).single().text)
    }
}
