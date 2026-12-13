package com.questionbank.app

import com.questionbank.app.domain.paper.EditorInfo
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.PaperEditor
import com.questionbank.app.domain.paper.PaperEditorDraft
import com.questionbank.app.domain.paper.PaperEditorTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step F part 2: the editor's draft (pure Kotlin) - every change of the screen goes through it. */
class PaperEditorDraftTest {
    private val info = PaperEditorDraft.infoOf("মডেল টেস্ট", "রসায়ন", "২ ঘণ্টা", "নোট", 30.0)

    /** Three cards in one section: a=10, b=12, c=8 (sum 30). */
    private fun open(infoBoxes: EditorInfo = info) = PaperEditorDraft.open(
        "p1",
        infoBoxes,
        listOf(Triple("a", "s1", 10.0), Triple("b", "s1", 12.0), Triple("c", "s1", 8.0)),
    )

    private val edit = EditorOverride("নতুন প্রশ্ন", "নতুন উদ্দীপক", "উত্তর", null)

    @Test fun anOpenedDraftIsNotDirtyAndShowsTheSavedValues() {
        val draft = open()
        assertFalse(draft.isDirty())
        assertEquals(listOf("a", "b", "c"), draft.cards.map { it.itemId })
        assertEquals(listOf("১০", "১২", "৮"), draft.cards.map { it.marksText })
        assertEquals(30.0, draft.total(), 0.0)
        assertNull(draft.marksWarning())
        assertNull(draft.blockingError())
    }

    @Test fun infoBoxesAreFilledFromTheSavedPaper() {
        assertEquals("৩০", info.marksText)
        assertEquals("", PaperEditorDraft.infoOf("t", "", "", "", null).marksText)
        assertEquals("২৫.৫", PaperEditorDraft.infoOf("t", "", "", "", 25.5).marksText)
        assertEquals(30.0, open().declaredTotal()!!, 0.0)
        assertNull(open(PaperEditorDraft.infoOf("t", "", "", "", null)).declaredTotal())
    }

    @Test fun typingTheSameNumberInAnotherDigitStyleIsNotAChange() {
        assertFalse(open().withMarksText("a", "10").isDirty())
        assertFalse(open().withMarksText("a", "১০.০").isDirty())
        assertFalse(open().withInfo(info.copy(title = "  মডেল টেস্ট  ")).isDirty())
    }

    @Test fun changingMarksChangesTheTotalAndTheWarning() {
        val draft = open().withMarksText("a", "15")
        assertTrue(draft.isDirty())
        assertEquals(35.0, draft.total(), 0.0)
        assertEquals("প্রশ্নগুলোর নম্বরের যোগফল ৩৫, কিন্তু পূর্ণমান ৩০", draft.marksWarning())
        // a warning never blocks the save
        assertNull(draft.blockingError())
        assertNotNull(draft.toRequest())
    }

    @Test fun noWarningWhenNoTotalIsDeclared() {
        val draft = open(PaperEditorDraft.infoOf("t", "", "", "", null)).withMarksText("a", "99")
        assertNull(draft.marksWarning())
    }

    @Test fun aBadMarksBoxBlocksTheSaveAndCountsAsAChange() {
        val draft = open().withMarksText("b", "abc")
        assertEquals(setOf("b"), draft.invalidMarksIds())
        assertEquals(PaperEditor.ERR_CARD_MARKS, draft.blockingError())
        assertNull(draft.toRequest())
        assertTrue(draft.isDirty())
        // until it is fixed the card counts with its saved marks
        assertEquals(30.0, draft.total(), 0.0)
        // fixing it back leaves nothing unsaved
        assertFalse(draft.withMarksText("b", "১২").isDirty())
        assertTrue(draft.withMarksText("b", "").invalidMarksIds().contains("b"))
    }

    @Test fun aBlankTitleOrBadTotalBlocksTheSave() {
        assertEquals(PaperEditor.ERR_TITLE, open().withInfo(info.copy(title = "  ")).blockingError())
        assertEquals(PaperEditor.ERR_TOTAL, open().withInfo(info.copy(marksText = "পঞ্চাশ")).blockingError())
        assertNull(open().withInfo(info.copy(marksText = "")).blockingError())
        assertNull(open().withInfo(info.copy(title = "  ")).toRequest())
    }

    @Test fun movingUpAndDownKeepsTheCardsAndStopsAtTheEdges() {
        val draft = open()
        assertFalse(draft.canMove("a", -1))
        assertTrue(draft.canMove("a", 1))
        assertTrue(draft.canMove("c", -1))
        assertFalse(draft.canMove("c", 1))
        val moved = draft.moved("c", -1)
        assertEquals(listOf("a", "c", "b"), moved.cards.map { it.itemId })
        assertTrue(moved.isDirty())
        // moving back is no change at all
        assertFalse(moved.moved("c", 1).isDirty())
        // at the edge nothing happens
        assertEquals(draft, draft.moved("a", -1))
        assertEquals(draft, draft.moved("c", 1))
        assertEquals(draft, draft.moved("zzz", 1))
    }

    @Test fun aCardNeverMovesIntoAnotherSection() {
        val draft = PaperEditorDraft.open(
            "p1", info,
            listOf(Triple("a", "s1", 10.0), Triple("b", "s1", 12.0), Triple("c", "s2", 8.0)),
        )
        assertFalse(draft.canMove("b", 1))
        assertFalse(draft.canMove("c", -1))
        assertEquals(draft, draft.moved("b", 1))
        assertTrue(draft.canMove("a", 1))
    }

    @Test fun removingACardTakesItsMarksAndItsEditOut() {
        val draft = open().withOverride("b", edit).withRemoved("b")
        assertEquals(listOf("a", "c"), draft.cards.map { it.itemId })
        assertEquals(setOf("b"), draft.removed)
        assertTrue(draft.overrides.isEmpty())
        assertEquals(18.0, draft.total(), 0.0)
        assertEquals("প্রশ্নগুলোর নম্বরের যোগফল ১৮, কিন্তু পূর্ণমান ৩০", draft.marksWarning())
        assertTrue(draft.isDirty())
        // removing something that is not there changes nothing
        assertEquals(draft, draft.withRemoved("b"))
        assertEquals(draft, draft.withRemoved("zzz"))
    }

    @Test fun aPaperOnlyEditMakesTheDraftDirtyAndGoesIntoTheRequest() {
        val draft = open().withOverride("a", edit)
        assertTrue(draft.isDirty())
        val request = draft.toRequest()!!
        assertEquals(setOf("a"), request.overridesByItem.keys)
        assertEquals("নতুন প্রশ্ন", request.overridesByItem.getValue("a").questionText)
        // an edit for a card that is not in the draft is ignored
        assertEquals(open(), open().withOverride("zzz", edit))
    }

    @Test fun theRequestHasTheNewOrderTheRemovedCardsAndOnlyTheChangedMarks() {
        val draft = open().withMarksText("a", "11").moved("c", -1).withRemoved("b")
            .withInfo(info.copy(title = "  নতুন নাম  ", marksText = ""))
        val request = draft.toRequest()!!
        assertEquals("নতুন নাম", request.title)
        assertNull(request.totalMarks)
        assertEquals(listOf("a", "c"), request.keptItemIds)
        assertEquals(setOf("b"), request.removedItemIds)
        assertEquals(mapOf<String, Double?>("a" to 11.0), request.marksByItem)
        assertTrue(request.overridesByItem.isEmpty())
        // kept + removed = every card the editor started with
        assertEquals(setOf("a", "b", "c"), request.keptItemIds.toSet() + request.removedItemIds)
    }

    @Test fun cardsAddedFromTheCollectionCountAsSavedSoAddingAloneIsNotAChange() {
        val added = listOf(PaperEditorDraft.cardOf("d", "s1", 5.0), PaperEditorDraft.cardOf("e", "s1", 7.0))
        val draft = open().withAddedCards(added, mapOf("d" to 5.0, "e" to 7.0))
        assertEquals(listOf("a", "b", "c", "d", "e"), draft.cards.map { it.itemId })
        assertFalse(draft.isDirty())
        assertEquals(42.0, draft.total(), 0.0)
        assertEquals("প্রশ্নগুলোর নম্বরের যোগফল ৪২, কিন্তু পূর্ণমান ৩০", draft.marksWarning())
        // the new cards take part in later changes: marks typed for one of them are a change and go into the request
        val changed = draft.withMarksText("d", "6")
        assertTrue(changed.isDirty())
        assertEquals(mapOf<String, Double?>("d" to 6.0), changed.toRequest()!!.marksByItem)
        // and they are part of "kept + removed", which the repository checks against the paper's cards
        assertEquals(setOf("a", "b", "c", "d", "e"), draft.toRequest()!!.keptItemIds.toSet())
    }

    @Test fun aCardAddedAndThenRemovedStillCountsInTheRemovedSet() {
        val added = listOf(PaperEditorDraft.cardOf("d", "s1", 5.0))
        val draft = open().withAddedCards(added, mapOf("d" to 5.0)).withRemoved("d")
        assertEquals(listOf("a", "b", "c"), draft.cards.map { it.itemId })
        val request = draft.toRequest()!!
        assertEquals(setOf("d"), request.removedItemIds)
        assertTrue(draft.isDirty())
    }

    @Test fun anEmptyPaperCanBeEditedAndSaved() {
        val draft = PaperEditorDraft.open("p1", info, emptyList())
        assertEquals(0.0, draft.total(), 0.0)
        assertFalse(draft.isDirty())
        val renamed = draft.withInfo(info.copy(title = "অন্য নাম"))
        assertTrue(renamed.isDirty())
        val request = renamed.toRequest()!!
        assertTrue(request.keptItemIds.isEmpty())
        assertTrue(request.removedItemIds.isEmpty())
    }

    @Test fun theEditorTextsAreInBengali() {
        assertEquals("১.", PaperEditorTexts.cardNumber(0))
        assertEquals("১২.", PaperEditorTexts.cardNumber(11))
        assertEquals("+ ৩ টি নির্বাচিত প্রশ্ন যোগ করো", PaperEditorTexts.addButton(3))
        assertEquals("২ টি প্রশ্ন যোগ হয়েছে", PaperEditorTexts.added(2))
        assertEquals("প্রশ্ন: ৪ টি · মোট নম্বর: ৩০", PaperEditorTexts.summary(4, PaperEditor.bn(30.0)))
        assertEquals("সংরক্ষণ করা যায়নি", PaperEditorTexts.failed(null))
        assertEquals("সংরক্ষণ করা যায়নি: সমস্যা", PaperEditorTexts.failed("সমস্যা"))
        assertEquals("প্রশ্ন যোগ করা যায়নি: সমস্যা", PaperEditorTexts.addFailed("সমস্যা"))
        assertEquals("প্রশ্ন যোগ করা যায়নি", PaperEditorTexts.addFailed(""))
    }
}
