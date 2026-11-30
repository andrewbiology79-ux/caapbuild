package com.questionbank.app

import com.questionbank.app.domain.paper.CreateActionTexts
import com.questionbank.app.domain.paper.PaperClipboard
import com.questionbank.app.domain.paper.PaperClipboardMode
import com.questionbank.app.domain.paper.PaperSelectionRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-30, step C: selection rules and message texts of the Create list. Pure JVM. */
class PaperSelectionRulesTest {
    @Test
    fun toggleAddsAtTheEndAndRemoves() {
        assertEquals(listOf("a", "b"), PaperSelectionRules.toggle(listOf("a"), "b"))
        assertEquals(listOf("a"), PaperSelectionRules.toggle(listOf("a", "b"), "b"))
        assertEquals(emptyList<String>(), PaperSelectionRules.toggle(listOf("a"), "a"))
    }

    @Test
    fun selectAllKeepsEarlierSelectionAndNeverDuplicates() {
        assertEquals(listOf("x", "a", "b"), PaperSelectionRules.selectAll(listOf("x", "a"), listOf("a", "b")))
        assertTrue(PaperSelectionRules.allSelected(listOf("a", "b", "c"), listOf("a", "b")))
        assertFalse(PaperSelectionRules.allSelected(listOf("a"), listOf("a", "b")))
        assertFalse(PaperSelectionRules.allSelected(listOf("a"), emptyList()))
    }

    @Test
    fun pruneDropsMissingPapers() {
        assertEquals(listOf("a"), PaperSelectionRules.prune(listOf("a", "gone"), setOf("a", "b")))
    }

    @Test
    fun idsToMoveSkipsPapersAlreadyThereAndUnknownOnes() {
        val categoryOf = mapOf("p1" to "c1", "p2" to "c2")
        assertEquals(listOf("p1"), PaperSelectionRules.idsToMove(listOf("p1", "p2", "ghost"), categoryOf, "c2"))
        assertEquals(emptyList<String>(), PaperSelectionRules.idsToMove(listOf("p2"), categoryOf, "c2"))
    }

    @Test
    fun textsUseBengaliDigits() {
        assertEquals("২ টি নির্বাচিত", CreateActionTexts.selectedTitle(2))
        assertEquals("১২ টি প্রশ্ন নির্বাচিত আছে", CreateActionTexts.selectedQuestions(12))
        assertEquals("২টি প্রশ্নপত্র কপি করা আছে", CreateActionTexts.clipboardBanner(PaperClipboard(PaperClipboardMode.COPY, listOf("a", "b"))))
        assertEquals("১টি প্রশ্নপত্র কাট করা আছে", CreateActionTexts.clipboardBanner(PaperClipboard(PaperClipboardMode.CUT, listOf("a"))))
        assertEquals("৩টি প্রশ্নপত্র সরানো হয়েছে", CreateActionTexts.pasted(PaperClipboardMode.CUT, 3))
        assertEquals("৩টি প্রশ্নপত্র পেস্ট করা হয়েছে", CreateActionTexts.pasted(PaperClipboardMode.COPY, 3))
        assertEquals("১২টি প্রশ্নপত্র মুছবেন?", CreateActionTexts.deleteTitle(12))
        assertEquals("কাজটি করা যায়নি", CreateActionTexts.failed(null))
        assertEquals("কাজটি করা যায়নি: ভুল", CreateActionTexts.failed("ভুল"))
    }
}
