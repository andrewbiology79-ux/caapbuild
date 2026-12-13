package com.questionbank.app

import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.ui.hierarchy.SUBJECT_MENU_DELETE_INDEX
import com.questionbank.app.ui.hierarchy.SUBJECT_MENU_REORDER_INDEX
import com.questionbank.app.ui.hierarchy.SUBJECT_MENU_SELECT_INDEX
import com.questionbank.app.ui.hierarchy.DELETE_NAMES_SHOWN
import com.questionbank.app.ui.hierarchy.allSelected
import com.questionbank.app.ui.hierarchy.deleteConfirmText
import com.questionbank.app.ui.hierarchy.deleteCountsText
import com.questionbank.app.ui.hierarchy.deleteDoneText
import com.questionbank.app.ui.hierarchy.selectedNames
import com.questionbank.app.ui.hierarchy.blockedDeleteText
import com.questionbank.app.ui.hierarchy.countLine
import com.questionbank.app.ui.hierarchy.moved
import com.questionbank.app.ui.hierarchy.pruneSelection
import com.questionbank.app.ui.hierarchy.selectAllLabel
import com.questionbank.app.ui.hierarchy.selectionTitle
import com.questionbank.app.ui.hierarchy.subjectDeleteMenuLabel
import com.questionbank.app.ui.hierarchy.subjectHeaderMenuLabels
import com.questionbank.app.ui.hierarchy.toggleSelectAll
import com.questionbank.app.ui.hierarchy.toggleSelected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure helpers of the hierarchy list screens (v0.2.26): reorder arrows, count line, text of the refused delete. */
class HierarchyListLogicTest {
    private fun row(name: String, children: Int, questions: Int) = HierarchyRow("id-$name", name, children, questions)

    @Test
    fun movingUpSwapsWithThePreviousItem() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").moved(1, -1))
    }

    @Test
    fun movingDownSwapsWithTheNextItem() {
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(1, +1))
    }

    @Test
    fun movingTheFirstItemUpOrTheLastItemDownChangesNothing() {
        val list = listOf("a", "b", "c")
        assertSame(list, list.moved(0, -1))
        assertSame(list, list.moved(2, +1))
    }

    @Test
    fun anIndexOutsideTheListChangesNothing() {
        val list = listOf("a", "b")
        assertSame(list, list.moved(5, -1))
        assertSame(list, list.moved(-1, +1))
    }

    @Test
    fun movingDoesNotChangeTheOriginalList() {
        val list = listOf("a", "b", "c")
        list.moved(0, +1)
        assertEquals(listOf("a", "b", "c"), list)
    }

    @Test
    fun countLineShowsChildrenAndQuestionsInBengaliDigits() {
        assertEquals("২ টি অধ্যায় · ১৪ টি প্রশ্ন", countLine(row("পদার্থ", 2, 14), "অধ্যায়"))
    }

    @Test
    fun countLineOfATopicShowsOnlyQuestions() {
        assertEquals("৩ টি প্রশ্ন", countLine(row("গতি", 0, 3), null))
    }

    @Test
    fun blockedTextForInnerItemsOnlyTellsToDeleteThemFirst() {
        assertEquals(
            "‘পদার্থ’ খালি নয়: এতে ২ টি অধ্যায় আছে, তাই মুছে ফেলা যাবে না। আগে ভেতরের অধ্যায় মুছে ফেলুন।",
            blockedDeleteText(row("পদার্থ", 2, 0), "অধ্যায়"),
        )
    }

    @Test
    fun blockedTextForQuestionsPointsToALaterVersion() {
        assertEquals(
            "‘গতি’ খালি নয়: এতে ৫ টি প্রশ্ন আছে, তাই মুছে ফেলা যাবে না। প্রশ্ন মুছে ফেলার সুবিধা পরের সংস্করণে আসছে।",
            blockedDeleteText(row("গতি", 0, 5), null),
        )
    }

    @Test
    fun blockedTextNamesBothCountsWhenBothExist() {
        val text = blockedDeleteText(row("পদার্থ", 2, 7), "অধ্যায়")
        assertTrue(text, text.contains("এতে ২ টি অধ্যায় ও ৭ টি প্রশ্ন আছে"))
    }

    @Test
    fun aRowIsEmptyOnlyWithoutChildrenAndQuestions() {
        assertTrue(row("a", 0, 0).isEmpty)
        assertFalse(row("a", 1, 0).isEmpty)
        assertFalse(row("a", 0, 1).isEmpty)
    }

    @Test
    fun subjectHeaderMenuHasTheFourOptionsAndReorderIsTheSecond() {
        val labels = subjectHeaderMenuLabels()
        assertEquals(4, labels.size)
        assertEquals("ক্রম পরিবর্তন", labels[SUBJECT_MENU_REORDER_INDEX])
        assertEquals("JSON পেস্ট করে অধ্যায়-টপিক যোগ", labels[0])
        assertEquals("একাধিক নির্বাচন করুন", labels[2])
        assertEquals("নির্বাচিত ডিলিট করুন", labels[3])
    }

    // ---- multi-select mode (plan v6 step 4) ----

    private val rows = listOf(row("a", 0, 0), row("b", 1, 2), row("c", 0, 0))

    @Test
    fun menuIndexesPointAtTheSelectAndDeleteOptions() {
        val labels = subjectHeaderMenuLabels()
        assertEquals("একাধিক নির্বাচন করুন", labels[SUBJECT_MENU_SELECT_INDEX])
        assertEquals("নির্বাচিত ডিলিট করুন", labels[SUBJECT_MENU_DELETE_INDEX])
    }

    @Test
    fun deleteMenuLabelShowsTheCountOnlyWhenSomethingIsSelected() {
        assertEquals("নির্বাচিত ডিলিট করুন", subjectDeleteMenuLabel(0))
        assertEquals("নির্বাচিত ডিলিট করুন (৩ টি)", subjectDeleteMenuLabel(3))
    }

    @Test
    fun headerTitleCountsInBengaliDigits() {
        assertEquals("০ টি নির্বাচিত", selectionTitle(0))
        assertEquals("১২ টি নির্বাচিত", selectionTitle(12))
    }

    @Test
    fun toggleAddsThenRemoves() {
        val one = toggleSelected(emptySet(), "id-a")
        assertEquals(setOf("id-a"), one)
        assertEquals(setOf("id-a", "id-b"), toggleSelected(one, "id-b"))
        assertEquals(emptySet<String>(), toggleSelected(one, "id-a"))
    }

    @Test
    fun selectAllSelectsEveryRowThenClears() {
        val all = toggleSelectAll(setOf("id-a"), rows)
        assertEquals(setOf("id-a", "id-b", "id-c"), all)
        assertTrue(allSelected(all, rows))
        assertEquals(emptySet<String>(), toggleSelectAll(all, rows))
    }

    @Test
    fun allSelectedIsFalseForAnEmptyListOrAPartialSelection() {
        assertFalse(allSelected(emptySet(), emptyList()))
        assertFalse(allSelected(setOf("id-a"), rows))
        assertEquals("সব নির্বাচন", selectAllLabel(false))
        assertEquals("সব বাদ", selectAllLabel(true))
    }

    @Test
    fun pruneDropsIdsWhoseRowIsGone() {
        assertEquals(setOf("id-a"), pruneSelection(setOf("id-a", "id-gone"), rows))
        assertEquals(emptySet<String>(), pruneSelection(setOf("id-x"), emptyList()))
    }

    // ---- delete with contents (plan v7 step 6) ----

    private val counts = DeleteCounts(subjects = 2, chapters = 14, topics = 90, questions = 49)

    @Test
    fun countsTextNamesAllFourNumbersInBengali() {
        assertEquals("২ টি বিষয়, ১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন", deleteCountsText(counts))
    }

    @Test
    fun selectedNamesFollowTheListOrderNotTheTickOrder() {
        assertEquals(listOf("a", "c"), selectedNames(rows, setOf("id-c", "id-a")))
        assertEquals(emptyList<String>(), selectedNames(rows, emptySet()))
    }

    @Test
    fun confirmTextListsNamesNumbersAndTheBackupWarning() {
        val text = deleteConfirmText(listOf("Physics", "Chemistry"), counts)
        assertTrue(text, text.contains("• Physics\n• Chemistry"))
        assertTrue(text, text.contains("২ টি বিষয়, ১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন স্থায়ীভাবে মুছে যাবে।"))
        assertTrue(text, text.contains("ব্যাকআপ থেকে"))
        assertFalse(text, text.contains("আরও"))
    }

    @Test
    fun confirmTextShortensALongNameListAndSumsUpTheRest() {
        val names = (1..(DELETE_NAMES_SHOWN + 4)).map { "N$it" }
        val text = deleteConfirmText(names, counts)
        assertTrue(text, text.contains("• N$DELETE_NAMES_SHOWN"))
        assertFalse(text, text.contains("• N${DELETE_NAMES_SHOWN + 1}"))
        assertTrue(text, text.contains("… আরও ৪ টি"))
    }

    @Test
    fun doneTextReportsWhatWasDeleted() {
        assertEquals("২ টি বিষয় ও ভেতরের সব মুছে ফেলা হয়েছে (১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন)।", deleteDoneText(counts))
    }
    @Test
    fun chapterCqDeleteTextsOmitTheTopicLevel() {
        val chapterOnly = DeleteCounts(subjects = 1, chapters = 3, topics = 0, questions = 7)
        assertEquals("১ টি বিষয়, ৩ টি অধ্যায়, ৭ টি প্রশ্ন", deleteCountsText(chapterOnly, hasTopics = false))
        val confirm = deleteConfirmText(listOf("Physics"), chapterOnly, hasTopics = false)
        assertFalse(confirm, confirm.contains("টপিক"))
        val done = deleteDoneText(chapterOnly, hasTopics = false)
        assertEquals("১ টি বিষয় ও ভেতরের সব মুছে ফেলা হয়েছে (৩ টি অধ্যায়, ৭ টি প্রশ্ন)।", done)
        // Type CQ keeps the topic number.
        assertTrue(deleteCountsText(chapterOnly).contains("টপিক"))
    }
}
