package com.questionbank.app

import com.questionbank.app.domain.paper.EditorCard
import com.questionbank.app.domain.paper.EditorInfo
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.PaperEditor
import com.questionbank.app.domain.paper.PaperUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperEditorRulesTest {
    private fun card(id: String, marks: Double, section: String? = "s1") = EditorCard(id, section, marks)

    private val info = EditorInfo("মডেল টেস্ট", "রসায়ন", "২ ঘণ্টা", "নোট", "৫০")

    @Test fun cardMarksAcceptBengaliLatinAndDecimal() {
        assertEquals(10.0, PaperEditor.parseCardMarks("১০")!!, 0.0)
        assertEquals(2.5, PaperEditor.parseCardMarks("2.5")!!, 0.0)
        assertEquals(2.5, PaperEditor.parseCardMarks("২,৫")!!, 0.0)
        assertEquals(0.0, PaperEditor.parseCardMarks("0")!!, 0.0)
    }

    @Test fun cardMarksRejectBadText() {
        assertNull(PaperEditor.parseCardMarks(""))
        assertNull(PaperEditor.parseCardMarks("abc"))
        assertNull(PaperEditor.parseCardMarks("-3"))
        assertNull(PaperEditor.parseCardMarks("1.2.3"))
        assertNull(PaperEditor.parseCardMarks("1001"))
    }

    @Test fun totalIsTheSumOfTheCardsThatStay() {
        val cards = listOf(card("a", 10.0), card("b", 12.5))
        assertEquals(22.5, PaperEditor.totalOf(cards), 0.0)
        assertEquals(12.5, PaperEditor.totalOf(PaperEditor.remove(cards, "a")), 0.0)
        assertEquals(0.0, PaperEditor.totalOf(emptyList()), 0.0)
    }

    @Test fun marksWarningOnlyWhenTotalIsDeclaredAndDiffers() {
        val cards = listOf(card("a", 10.0), card("b", 40.0))
        assertNull(PaperEditor.marksWarning(cards, null))
        assertNull(PaperEditor.marksWarning(cards, 50.0))
        assertNull(PaperEditor.marksWarning(cards, 50.005))
        assertEquals("প্রশ্নগুলোর নম্বরের যোগফল ৫০, কিন্তু পূর্ণমান ৬০", PaperEditor.marksWarning(cards, 60.0))
        assertEquals("প্রশ্নগুলোর নম্বরের যোগফল ৫০, কিন্তু পূর্ণমান ২৫.৫", PaperEditor.marksWarning(cards, 25.5))
    }

    @Test fun moveUpAndDownKeepEveryCard() {
        val cards = listOf(card("a", 1.0), card("b", 2.0), card("c", 3.0))
        assertEquals(listOf("b", "a", "c"), PaperEditor.move(cards, "b", -1).map { it.itemId })
        assertEquals(listOf("a", "c", "b"), PaperEditor.move(cards, "b", 1).map { it.itemId })
    }

    @Test fun moveAtTheEdgeOrWithBadInputChangesNothing() {
        val cards = listOf(card("a", 1.0), card("b", 2.0))
        assertEquals(cards, PaperEditor.move(cards, "a", -1))
        assertEquals(cards, PaperEditor.move(cards, "b", 1))
        assertEquals(cards, PaperEditor.move(cards, "zzz", 1))
        assertEquals(cards, PaperEditor.move(cards, "a", 0))
        assertEquals(cards, PaperEditor.move(cards, "a", 2))
        assertNull(PaperEditor.moveTarget(cards, "a", -1))
        assertEquals(1, PaperEditor.moveTarget(cards, "a", 1))
    }

    @Test fun aCardDoesNotMoveIntoAnotherSection() {
        val cards = listOf(card("a", 1.0, "s1"), card("b", 2.0, "s2"))
        assertNull(PaperEditor.moveTarget(cards, "a", 1))
        assertEquals(cards, PaperEditor.move(cards, "b", -1))
    }

    @Test fun removeDropsOnlyThatCard() {
        val cards = listOf(card("a", 1.0), card("b", 2.0), card("c", 3.0))
        assertEquals(listOf("a", "c"), PaperEditor.remove(cards, "b").map { it.itemId })
        assertEquals(cards, PaperEditor.remove(cards, "nope"))
    }

    private fun dirty(
        savedOrder: List<String> = listOf("a", "b"),
        draftOrder: List<String> = listOf("a", "b"),
        savedMarks: Map<String, Double> = mapOf("a" to 1.0, "b" to 2.0),
        draftMarks: Map<String, Double> = mapOf("a" to 1.0, "b" to 2.0),
        overrides: Map<String, EditorOverride> = emptyMap(),
        draftInfo: EditorInfo = info,
    ) = PaperEditor.isDirty(savedOrder, draftOrder, savedMarks, draftMarks, overrides, info, draftInfo)

    @Test fun nothingChangedIsNotDirty() {
        assertFalse(dirty())
    }

    @Test fun orderRemovalMarksOverrideAndInfoMakeItDirty() {
        assertTrue(dirty(draftOrder = listOf("b", "a")))
        assertTrue(dirty(draftOrder = listOf("a")))
        assertTrue(dirty(draftMarks = mapOf("a" to 5.0, "b" to 2.0)))
        assertTrue(dirty(overrides = mapOf("a" to EditorOverride("নতুন", null, null, null))))
        assertTrue(dirty(draftInfo = info.copy(title = "অন্য নাম")))
        assertTrue(dirty(draftInfo = info.copy(marksText = "৬০")))
    }

    @Test fun spacesAroundInfoTextAreNotAChange() {
        assertFalse(dirty(draftInfo = info.copy(title = "  মডেল টেস্ট ", noteText = "নোট  ")))
    }

    @Test fun titleAndDeclaredTotalBlockTheSave() {
        assertNull(PaperEditor.blockingError(info))
        assertEquals(PaperEditor.ERR_TITLE, PaperEditor.blockingError(info.copy(title = "   ")))
        assertEquals(PaperEditor.ERR_TOTAL, PaperEditor.blockingError(info.copy(marksText = "পঞ্চাশ")))
        assertNull(PaperEditor.blockingError(info.copy(marksText = "")))
    }

    @Test fun aMarksMismatchNeverBlocksTheSave() {
        val cards = listOf(card("a", 10.0))
        assertNotNull(PaperEditor.marksWarning(cards, 50.0))
        assertNotNull(PaperEditor.toRequest(info, cards, emptySet(), mapOf("a" to 10.0), emptyMap()))
    }

    @Test fun overrideChecks() {
        val ok: (String) -> Boolean = { it.startsWith("{") || it.startsWith("[") }
        assertNull(PaperEditor.overrideError(EditorOverride("প্রশ্ন", "উদ্দীপক", "উত্তর", null), ok))
        assertNull(PaperEditor.overrideError(EditorOverride("প্রশ্ন", null, null, "  "), ok))
        assertNull(PaperEditor.overrideError(EditorOverride("প্রশ্ন", null, null, "[]"), ok))
        assertEquals(PaperEditor.ERR_QUESTION_BLANK, PaperEditor.overrideError(EditorOverride("  ", null, null, null), ok))
        assertEquals(PaperEditor.ERR_OVERRIDE_JSON, PaperEditor.overrideError(EditorOverride("প্রশ্ন", null, null, "not json"), ok))
        assertNull(PaperEditor.overrideError(EditorOverride(null, null, null, null), ok))
    }

    @Test fun requestKeepsOrderListsRemovedAndWritesOnlyChangedMarks() {
        val cards = listOf(card("b", 2.0), card("a", 7.0))
        val request = PaperEditor.toRequest(
            info.copy(title = "  নাম  ", marksText = "৫০"),
            cards, setOf("c"), mapOf("a" to 1.0, "b" to 2.0, "c" to 3.0), emptyMap(),
        )!!
        assertEquals("নাম", request.title)
        assertEquals(50.0, request.totalMarks!!, 0.0)
        assertEquals(listOf("b", "a"), request.keptItemIds)
        assertEquals(setOf("c"), request.removedItemIds)
        assertEquals(mapOf<String, Double?>("a" to 7.0), request.marksByItem)
    }

    @Test fun emptyTotalBoxMeansNoDeclaredTotal() {
        val request = PaperEditor.toRequest(info.copy(marksText = ""), listOf(card("a", 1.0)), emptySet(), mapOf("a" to 1.0), emptyMap())!!
        assertNull(request.totalMarks)
    }

    @Test fun requestIsNullWhileTheTitleIsBlank() {
        assertNull(PaperEditor.toRequest(info.copy(title = ""), listOf(card("a", 1.0)), emptySet(), mapOf("a" to 1.0), emptyMap()))
    }

    @Test fun overridesOfRemovedCardsAreDropped() {
        val edit = EditorOverride("নতুন", null, null, null)
        val request = PaperEditor.toRequest(
            info, listOf(card("a", 1.0)), setOf("b"), mapOf("a" to 1.0, "b" to 2.0),
            mapOf("a" to edit, "b" to edit),
        )!!
        assertEquals(setOf("a"), request.overridesByItem.keys)
    }

    @Test fun usedBeforeIgnoresTheCurrentPaperAndDuplicates() {
        val uses = listOf(PaperUse("p1", "মডেল টেস্ট-১", "ক"), PaperUse("p2", "", "বার্ষিক"), PaperUse("p2", "", "বার্ষিক"), PaperUse("me", "এটি-১", "এটি"))
        assertEquals("এই প্রশ্ন আগে ব্যবহৃত: মডেল টেস্ট-১, বার্ষিক", PaperEditor.usedBeforeText(uses, "me"))
        assertNull(PaperEditor.usedBeforeText(uses.filter { it.paperId == "me" }, "me"))
        assertNull(PaperEditor.usedBeforeText(emptyList(), "me"))
    }

    @Test fun usedBeforeShortensALongList() {
        val uses = (1..5).map { PaperUse("p$it", "নাম-$it", "শিরোনাম") }
        assertEquals("এই প্রশ্ন আগে ব্যবহৃত: নাম-1, নাম-2, নাম-3 ও আরও ২টি", PaperEditor.usedBeforeText(uses, "me"))
    }
}
