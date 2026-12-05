package com.questionbank.app

import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestionTexts
import com.questionbank.app.domain.paper.SelectedQuestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-30, step D: the global question selection (pure Kotlin). */
class SelectedQuestionRulesTest {
    private val t1 = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-1")
    private val t2 = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-2")
    private val c1 = SelectedQuestionRef(SelectedQuestions.SCOPE_CHAPTER_CQ, "s-1")

    @Test
    fun groupKeyPrefersTheStimulus() {
        assertEquals("s-st", SelectedQuestions.groupKey("st", "q1"))
        assertEquals("q-q1", SelectedQuestions.groupKey(null, "q1"))
        assertEquals("q-q1", SelectedQuestions.groupKey("", "q1"))
        assertNull(SelectedQuestions.groupKey(null, null))
        assertNull(SelectedQuestions.groupKey(" ", ""))
    }

    @Test
    fun toggleAddsAtTheEndAndRemoves() {
        val one = SelectedQuestions.toggle(emptyList(), t1)
        val two = SelectedQuestions.toggle(one, t2)
        assertEquals(listOf(t1, t2), two)
        assertEquals(listOf(t2), SelectedQuestions.toggle(two, t1))
    }

    @Test
    fun theSameKeyInTwoScopesIsTwoSelections() {
        val both = SelectedQuestions.toggle(SelectedQuestions.toggle(emptyList(), t1), c1)
        assertEquals(2, both.size)
        assertEquals(setOf("s-1"), SelectedQuestions.keysOf(both, SelectedQuestions.SCOPE_TYPE_CQ))
        assertEquals(setOf("s-1"), SelectedQuestions.keysOf(both, SelectedQuestions.SCOPE_CHAPTER_CQ))
        // removing the Type CQ one leaves the Chapter CQ one
        assertEquals(listOf(c1), SelectedQuestions.toggle(both, t1))
    }

    @Test
    fun setIsIdempotent() {
        assertEquals(listOf(t1), SelectedQuestions.set(listOf(t1), t1, true))
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestions.set(emptyList(), t1, false))
        assertEquals(listOf(t1, t2), SelectedQuestions.set(listOf(t1), t2, true))
    }

    @Test
    fun addAllKeepsEarlierOrderAndDropsRepeats() {
        assertEquals(listOf(t2, t1, c1), SelectedQuestions.addAll(listOf(t2), listOf(t1, t2, c1)))
        assertEquals(listOf(t2), SelectedQuestions.removeAll(listOf(t1, t2, c1), listOf(t1, c1)))
    }

    @Test
    fun allSelectedNeedsAtLeastOneRef() {
        assertFalse(SelectedQuestions.allSelected(listOf(t1), emptyList()))
        assertTrue(SelectedQuestions.allSelected(listOf(t1, t2), listOf(t2, t1)))
        assertFalse(SelectedQuestions.allSelected(listOf(t1), listOf(t1, t2)))
    }

    @Test
    fun pruneDropsOnlyWhatWasCheckedAndFoundMissing() {
        val list = listOf(t1, t2, c1)
        val alive = mapOf(SelectedQuestions.SCOPE_TYPE_CQ to setOf("q-2"))
        // Type CQ s-1 is gone; Chapter CQ was not checked, so it stays.
        assertEquals(listOf(t2, c1), SelectedQuestions.prune(list, alive))
        // nothing checked: nothing dropped
        assertEquals(list, SelectedQuestions.prune(list, emptyMap()))
        // a scope checked with an empty answer drops all of it
        assertEquals(listOf(c1), SelectedQuestions.prune(list, mapOf(SelectedQuestions.SCOPE_TYPE_CQ to emptySet())))
    }

    @Test
    fun mergePutsTheSavedOnesFirstWithoutRepeats() {
        assertEquals(listOf(t1, t2, c1), SelectedQuestions.merge(listOf(t1, t2), listOf(t2, c1)))
    }

    @Test
    fun encodeDecodeRoundTripKeepsOrder() {
        val list = listOf(c1, t2, t1)
        assertEquals(list, SelectedQuestions.decode(SelectedQuestions.encode(list)))
        assertEquals("", SelectedQuestions.encode(emptyList()))
    }

    @Test
    fun decodeSkipsBadLinesAndRepeats() {
        val text = "TYPE_CQ|s-1\n\nNOPE|s-1\nTYPE_CQ|x-1\nTYPE_CQ|s-\nnoseparator\nTYPE_CQ|s-1\n  CHAPTER_CQ|q-9  \n"
        assertEquals(
            listOf(t1, SelectedQuestionRef(SelectedQuestions.SCOPE_CHAPTER_CQ, "q-9")),
            SelectedQuestions.decode(text),
        )
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestions.decode(null))
        assertEquals(emptyList<SelectedQuestionRef>(), SelectedQuestions.decode("   "))
    }

    @Test
    fun bannerTextsUseBengaliDigits() {
        assertEquals("কোনো প্রশ্ন নির্বাচন করা হয়নি", SelectedQuestionTexts.title(0))
        assertEquals("কালেকশন ট্যাবে গিয়ে প্রশ্ন নির্বাচন করুন", SelectedQuestionTexts.hint(0))
        assertEquals("৫ টি প্রশ্ন নির্বাচিত আছে", SelectedQuestionTexts.title(5))
        assertEquals("১২ টি প্রশ্ন নির্বাচিত আছে", SelectedQuestionTexts.title(12))
        assertEquals("আরও প্রশ্ন বাছতে কালেকশন ট্যাবে যান", SelectedQuestionTexts.hint(3))
    }
}
