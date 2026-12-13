package com.questionbank.app

import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateCategoryChip
import com.questionbank.app.domain.paper.CreateListRules
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Plan 2026-11-30, step B: the rules of the Create list. Pure JVM. */
class CreateListRulesTest {
    private val model = CreateCategory("c_model", "মডেল টেস্ট", isSystem = false)
    private val classTest = CreateCategory("c_class", "ক্লাস টেস্ট", isSystem = false)
    private val none = CreateCategory("system_uncategorized", "অশ্রেণিবদ্ধ", isSystem = true)

    private fun card(id: String, categoryId: String) =
        PaperCardSummary(id, categoryId, "ট-১", "শিরোনাম $id", "", 50.0, 3, 1_000L)

    @Test
    fun chipsStartWithAllAndCountEveryCategory() {
        val cards = listOf(card("p1", "c_model"), card("p2", "c_model"), card("p3", "c_class"))
        val chips = CreateListRules.chips(listOf(model, classTest, none), cards)
        assertEquals(
            listOf(
                CreateCategoryChip(null, "সব", 3),
                CreateCategoryChip("c_model", "মডেল টেস্ট", 2),
                CreateCategoryChip("c_class", "ক্লাস টেস্ট", 1),
            ),
            chips,
        )
    }

    @Test
    fun emptyOrdinaryCategoryStaysButEmptySystemCategoryIsHidden() {
        val chips = CreateListRules.chips(listOf(model, none), emptyList())
        assertEquals(listOf(null, "c_model"), chips.map { it.categoryId })
        assertEquals(0, chips[1].count)
    }

    @Test
    fun systemCategoryShowsWhenItHoldsPapers() {
        val chips = CreateListRules.chips(listOf(model, none), listOf(card("p1", "system_uncategorized")))
        assertEquals(listOf(null, "c_model", "system_uncategorized"), chips.map { it.categoryId })
    }

    @Test
    fun selectionFallsBackToAllWhenTheChipIsGone() {
        val chips = CreateListRules.chips(listOf(model), emptyList())
        assertEquals("c_model", CreateListRules.effectiveSelection("c_model", chips))
        assertNull(CreateListRules.effectiveSelection("c_deleted", chips))
        assertNull(CreateListRules.effectiveSelection(null, chips))
    }

    @Test
    fun visibleCardsFilterByCategoryAndKeepOrder() {
        val cards = listOf(card("p1", "c_model"), card("p2", "c_class"), card("p3", "c_model"))
        assertEquals(listOf("p1", "p3"), CreateListRules.visibleCards(cards, "c_model").map { it.paperId })
        assertEquals(listOf("p1", "p2", "p3"), CreateListRules.visibleCards(cards, null).map { it.paperId })
        assertEquals(emptyList<PaperCardSummary>(), CreateListRules.visibleCards(cards, "c_none"))
    }

    @Test
    fun labelsUseBengaliDigits() {
        assertEquals("সব (৩)", CreateListRules.chipLabel(CreateCategoryChip(null, "সব", 3)))
        assertEquals("মডেল টেস্ট (১২)", CreateListRules.chipLabel(CreateCategoryChip("c", "মডেল টেস্ট", 12)))
        assertEquals("তৈরি প্রশ্নপত্রের তালিকা (০টি)", CreateListRules.listTitle(0))
        assertEquals("তৈরি প্রশ্নপত্রের তালিকা (১০টি)", CreateListRules.listTitle(10))
        assertEquals("৭", CreateListRules.questionCountText(7))
    }

    @Test
    fun marksTextHidesDecimalPointForWholeNumbers() {
        assertEquals("৫০", CreateListRules.marksText(50.0))
        assertEquals("২৫.৫", CreateListRules.marksText(25.5))
        assertNull(CreateListRules.marksText(null))
        assertNull(CreateListRules.marksText(Double.NaN))
    }

    @Test
    fun dateTextIsDayMonthNameYearInBengali() {
        val utc = TimeZone.getTimeZone("UTC")
        fun millis(year: Int, month: Int, day: Int, hour: Int): Long =
            Calendar.getInstance(utc).apply { clear(); set(year, month, day, hour, 0, 0) }.timeInMillis
        assertEquals("২৯ নভেম্বর ২০২৬", CreateListRules.dateText(millis(2026, Calendar.NOVEMBER, 29, 12), utc))
        assertEquals("১ জানুয়ারি ২০২৭", CreateListRules.dateText(millis(2027, Calendar.JANUARY, 1, 0), utc))
        // the same moment is the next day in Dhaka (UTC+6)
        val dhaka = TimeZone.getTimeZone("Asia/Dhaka")
        assertEquals("৩০ নভেম্বর ২০২৬", CreateListRules.dateText(millis(2026, Calendar.NOVEMBER, 29, 20), dhaka))
    }
}
