package com.questionbank.app

import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.CardSort
import com.questionbank.app.domain.question.CardSortRules
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionSearchRules
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.ui.question.cardSortLabel
import com.questionbank.app.ui.question.typeCqHeaderMenuLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ReviewFix10: the "উদ্দীপকের ক্যাটাগরি" filter, the card sort order, the filter badge count and the menu texts. Pure JVM. */
class CardSortAndFilterTest {
    private fun sub(
        id: String,
        marks: Double = 1.0,
        rating: Int? = null,
        typeId: String = "t1",
        categoryIds: List<String> = emptyList(),
    ) = SavedSubQuestion(
        id = id, label = CqLabel.KA, marks = marks, text = "text $id", shortAnswer = "",
        rating = rating, questionTypeId = typeId, categoryIds = categoryIds,
    )

    private fun group(
        stimulusId: String?,
        vararg subs: SavedSubQuestion,
        stimulusRating: Int? = null,
        stimulusCategoryIds: List<String> = emptyList(),
    ) = SavedGroup(stimulusId, "", subs.toList(), stimulusRating = stimulusRating, stimulusCategoryIds = stimulusCategoryIds)

    private fun ids(groups: List<SavedGroup>) = groups.map { it.stimulusId ?: it.subQuestions.first().id }

    @Test
    fun activeCountCountsEveryFilterFieldAndIsEmptyFollowsIt() {
        assertEquals(0, BoardFilter().activeCount)
        assertTrue(BoardFilter().isEmpty)
        assertEquals(3, BoardFilter(boardCode = "DHA", year = 2025, stimulusCategoryId = "c1").activeCount)
        assertEquals(6, BoardFilter("DHA", 2025, "c1", 3, "t1", "c2").activeCount)
        val onlyStimulusCategory = BoardFilter(stimulusCategoryId = "c1")
        assertFalse(onlyStimulusCategory.isEmpty)
        assertEquals(1, onlyStimulusCategory.activeCount)
    }

    @Test
    fun stimulusCategoryFilterUsesTheStimulusLinksOrTheSingleQuestionsOwnLinks() {
        val withC1 = group("s1", sub("q1"), stimulusCategoryIds = listOf("c1"))
        val withC2 = group("s2", sub("q2"), stimulusCategoryIds = listOf("c2"))
        // The question's own link must not satisfy the stimulus filter of a card that has a stimulus.
        val questionOnlyC1 = group("s3", sub("q3", categoryIds = listOf("c1")), stimulusCategoryIds = listOf("c2"))
        val singleC1 = group(null, sub("q4", categoryIds = listOf("c1")))
        val singleNone = group(null, sub("q5"))
        val all = listOf(withC1, withC2, questionOnlyC1, singleC1, singleNone)

        val c1 = QuestionSearchRules.filterByBoards(all, null, emptySet(), BoardFilter(stimulusCategoryId = "c1"))
        assertEquals(listOf("s1", "q4"), ids(c1))
        val c2 = QuestionSearchRules.filterByBoards(all, null, emptySet(), BoardFilter(stimulusCategoryId = "c2"))
        assertEquals(listOf("s2", "s3"), ids(c2))
    }

    @Test
    fun stimulusCategoryFilterCombinesWithTheTextPart() {
        val a = group("s1", sub("q1"), stimulusCategoryIds = listOf("c1"))
        val b = group("s2", sub("q2"), stimulusCategoryIds = listOf("c1"))
        val found = QuestionSearchRules.filterByBoards(listOf(a, b), setOf("q2"), emptySet(), BoardFilter(stimulusCategoryId = "c1"))
        assertEquals(listOf("s2"), ids(found))
    }

    @Test
    fun defaultSortKeepsTheGivenOrder() {
        val list = listOf(group("s1", sub("q1")), group("s2", sub("q2")))
        assertEquals(listOf("s1", "s2"), ids(CardSortRules.sort(list, CardSort.DEFAULT, emptyList())))
    }

    @Test
    fun ratingSortPutsHigherRatingFirstAndKeepsTiesInOrder() {
        val low = group("low", sub("a"), stimulusRating = 2)
        val highA = group("highA", sub("b"), stimulusRating = 5)
        val highB = group("highB", sub("c"), stimulusRating = 5)
        val unrated = group("unrated", sub("d")) // card rating falls back to 3
        val sorted = CardSortRules.sort(listOf(low, highA, unrated, highB), CardSort.RATING_DESC, emptyList())
        assertEquals(listOf("highA", "highB", "unrated", "low"), ids(sorted))
    }

    @Test
    fun marksSortUsesTheSumOfTheCardsSubQuestions() {
        val small = group("small", sub("a", marks = 1.0))
        val big = group("big", sub("b", marks = 3.0), sub("c", marks = 4.0))
        val mid = group("mid", sub("d", marks = 4.0))
        assertEquals(7.0, CardSortRules.totalMarks(big), 0.0)
        assertEquals(listOf("big", "mid", "small"), ids(CardSortRules.sort(listOf(small, big, mid), CardSort.MARKS_DESC, emptyList())))
    }

    @Test
    fun typeSortFollowsTheCatalogOrderAndPutsUnknownTypesLast() {
        val first = group("first", sub("a", typeId = "t1"))
        val second = group("second", sub("b", typeId = "t2"))
        val unknown = group("unknown", sub("c", typeId = "zz"))
        val sorted = CardSortRules.sort(listOf(unknown, second, first), CardSort.QUESTION_TYPE, listOf("t1", "t2"))
        assertEquals(listOf("first", "second", "unknown"), ids(sorted))
    }

    @Test
    fun sortLabelsAreDistinctAndNotBlank() {
        val labels = CardSort.entries.map { cardSortLabel(it) }
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.toSet().size)
        assertEquals("ডিফল্ট ক্রম", cardSortLabel(CardSort.DEFAULT))
    }

    @Test
    fun headerMenuListsTenOptionsWithTheSelectedCount() {
        val labels = typeCqHeaderMenuLabels(2)
        assertEquals(10, labels.size)
        assertEquals("নির্বাচিত ZIP করুন (২টি)", labels[com.questionbank.app.ui.question.EXPORT_SELECTED_MENU_INDEX])
        assertEquals("JSON পেস্ট করে প্রশ্ন যোগ", labels[0])
        assertEquals("নির্বাচিত কপি করুন (২টি)", labels[2])
        assertEquals("নির্বাচিত কাট করুন (২টি)", labels[3])
        assertEquals("নির্বাচিত ডিলিট করুন (২টি)", labels[5])
        assertEquals("ফোল্ডার থেকে প্রশ্ন তৈরি কর", labels[com.questionbank.app.ui.question.CREATE_FROM_FOLDER_MENU_INDEX])
        assertEquals("অ্যাপ থেকে ফোল্ডারে সিঙ্ক করুন", labels[7])
        // Step C4-খ: the all-concepts option is last, so every older index is unchanged.
        assertEquals("সব কনসেপ্ট দেখুন", labels[com.questionbank.app.ui.question.ALL_CONCEPTS_MENU_INDEX])
        assertEquals("নির্বাচিত কপি করুন (০টি)", typeCqHeaderMenuLabels(0)[2])
    }

    @Test
    fun selectAllOptionReadsCancelWhenEverythingShownIsSelected() {
        assertEquals("সব নির্বাচন করুন", typeCqHeaderMenuLabels(2)[com.questionbank.app.ui.question.SELECT_ALL_MENU_INDEX])
        assertEquals("সব নির্বাচন বাতিল করুন", typeCqHeaderMenuLabels(2, allSelected = true)[com.questionbank.app.ui.question.SELECT_ALL_MENU_INDEX])
        assertEquals("নির্বাচিত ডিলিট করুন (২টি)", typeCqHeaderMenuLabels(2)[com.questionbank.app.ui.question.DELETE_SELECTED_MENU_INDEX])
    }

    @Test
    fun pasteOptionShowsTheClipboardCountOnlyWhenNotEmpty() {
        assertEquals("পেস্ট করুন", typeCqHeaderMenuLabels(0)[com.questionbank.app.ui.question.PASTE_MENU_INDEX])
        assertEquals("পেস্ট করুন (৩টি)", typeCqHeaderMenuLabels(0, pasteCount = 3)[com.questionbank.app.ui.question.PASTE_MENU_INDEX])
    }
}
