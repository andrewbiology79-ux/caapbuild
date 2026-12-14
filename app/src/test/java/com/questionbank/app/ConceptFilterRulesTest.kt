package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptCategoryChoice
import com.questionbank.app.domain.concept.ConceptFilter
import com.questionbank.app.domain.concept.ConceptFilterMemory
import com.questionbank.app.domain.concept.ConceptFilterOption
import com.questionbank.app.domain.concept.ConceptFilterOptions
import com.questionbank.app.domain.concept.ConceptFilterRules
import com.questionbank.app.domain.concept.ConceptFilterScope
import com.questionbank.app.domain.concept.ConceptPageCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Step C5-ক: the rules of the Profile concept window's filter, and the memory that keeps its last choice. */
class ConceptFilterRulesTest {
    private fun opt(id: String) = ConceptFilterOption(id, "নাম-$id")

    private fun card(key: String, number: Int, categoryId: String?) = ConceptPageCard(
        groupKey = key,
        number = number,
        conceptId = "c-$key",
        categoryId = categoryId,
        categoryName = categoryId?.let { "ক্যাট-$it" },
        color = categoryId?.let { "#1565C0" },
        headings = emptyList(),
        parts = emptyList(),
    )

    private val typeFilter = ConceptFilter(
        scope = ConceptFilterScope.TYPE_CQ,
        subjectId = "s1",
        chapterId = "c1",
        topicId = "t1",
        category = ConceptCategoryChoice.Specific("k1"),
    )

    private val fullOptions = ConceptFilterOptions(
        subjects = listOf(opt("s1"), opt("s2")),
        chapters = listOf(opt("c1"), opt("c2")),
        topics = listOf(opt("t1"), opt("t2")),
        categories = listOf(opt("k1"), opt("k2")),
    )

    // ---- the starting value and the container ---------------------------------------------------------------------

    @Test
    fun startsOnChapterCqWithNothingChosen() {
        val filter = ConceptFilter()
        assertEquals(ConceptFilterScope.CHAPTER_CQ, filter.scope)
        assertNull(filter.subjectId)
        assertNull(filter.chapterId)
        assertNull(filter.topicId)
        assertEquals(ConceptCategoryChoice.All, filter.category)
        assertNull(filter.containerId)
    }

    @Test
    fun theContainerIsTheTopicForTypeAndTheChapterForChapter() {
        assertEquals("t1", typeFilter.containerId)
        assertEquals("c1", typeFilter.copy(scope = ConceptFilterScope.CHAPTER_CQ).containerId)
        // Type CQ without a topic has no container, even when a chapter is chosen.
        assertNull(typeFilter.copy(topicId = null).containerId)
    }

    // ---- choosing --------------------------------------------------------------------------------------------------

    @Test
    fun changingTheSideStartsAgainAndKeepsNothing() {
        val changed = ConceptFilterRules.withScope(typeFilter, ConceptFilterScope.CHAPTER_CQ)
        assertEquals(ConceptFilter(scope = ConceptFilterScope.CHAPTER_CQ), changed)
    }

    @Test
    fun choosingTheSameSideKeepsEverything() {
        assertSame(typeFilter, ConceptFilterRules.withScope(typeFilter, ConceptFilterScope.TYPE_CQ))
    }

    @Test
    fun aDifferentSubjectClearsChapterAndTopic() {
        val changed = ConceptFilterRules.withSubject(typeFilter, "s2")
        assertEquals("s2", changed.subjectId)
        assertNull(changed.chapterId)
        assertNull(changed.topicId)
    }

    @Test
    fun theSameSubjectAgainChangesNothing() {
        assertSame(typeFilter, ConceptFilterRules.withSubject(typeFilter, "s1"))
    }

    @Test
    fun aDifferentChapterClearsTheTopicOnly() {
        val changed = ConceptFilterRules.withChapter(typeFilter, "c2")
        assertEquals("s1", changed.subjectId)
        assertEquals("c2", changed.chapterId)
        assertNull(changed.topicId)
    }

    @Test
    fun theSameChapterAgainKeepsTheTopic() {
        assertSame(typeFilter, ConceptFilterRules.withChapter(typeFilter, "c1"))
    }

    @Test
    fun aChapterFilterIgnoresATopic() {
        val chapter = ConceptFilter(scope = ConceptFilterScope.CHAPTER_CQ, subjectId = "s1", chapterId = "c1")
        assertSame(chapter, ConceptFilterRules.withTopic(chapter, "t1"))
    }

    @Test
    fun aTypeFilterTakesATopic() {
        val noTopic = typeFilter.copy(topicId = null)
        assertEquals("t2", ConceptFilterRules.withTopic(noTopic, "t2").topicId)
    }

    @Test
    fun theCategoryChoiceSurvivesAMoveToAnotherContainer() {
        val moved = ConceptFilterRules.withChapter(ConceptFilterRules.withSubject(typeFilter, "s2"), "c9")
        assertEquals(ConceptCategoryChoice.Specific("k1"), moved.category)
    }

    @Test
    fun theCategoryChoiceCanBeChanged() {
        assertEquals(ConceptCategoryChoice.None, ConceptFilterRules.withCategory(typeFilter, ConceptCategoryChoice.None).category)
        assertSame(typeFilter, ConceptFilterRules.withCategory(typeFilter, ConceptCategoryChoice.Specific("k1")))
    }

    // ---- the category choice on the rows ----------------------------------------------------------------------------

    private val rows = listOf(
        card("s-a", 1, "k1"),
        card("q-b", 3, null),
        card("s-c", 4, "k2"),
        card("q-d", 7, "k1"),
        card("q-e", 8, "archived"),
    )

    @Test
    fun allKeepsEveryRow() {
        assertSame(rows, ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.All))
    }

    @Test
    fun aCategoryKeepsOnlyItsRowsAndTheirNumbers() {
        val result = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.Specific("k1"))
        assertEquals(listOf("s-a", "q-d"), result.map { it.groupKey })
        // "প্রশ্ন N" is the number of the card in its list, so hiding other rows must not renumber these.
        assertEquals(listOf(1, 7), result.map { it.number })
    }

    @Test
    fun noneKeepsOnlyConceptsWithoutACategory() {
        val result = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.None)
        assertEquals(listOf("q-b"), result.map { it.groupKey })
    }

    @Test
    fun aConceptOfAnArchivedCategoryIsOnlyInAll() {
        val all = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.All)
        val none = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.None)
        val k1 = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.Specific("k1"))
        val k2 = ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.Specific("k2"))
        assertEquals(true, all.any { it.groupKey == "q-e" })
        assertEquals(false, (none + k1 + k2).any { it.groupKey == "q-e" })
    }

    @Test
    fun aCategoryWithNoRowsGivesAnEmptyList() {
        assertEquals(emptyList<ConceptPageCard>(), ConceptFilterRules.applyCategory(rows, ConceptCategoryChoice.Specific("nobody")))
    }

    // ---- reconcile: what was remembered may be gone ----------------------------------------------------------------

    @Test
    fun aFilterThatIsStillValidComesBackUnchanged() {
        assertSame(typeFilter, ConceptFilterRules.reconcile(typeFilter, fullOptions))
    }

    @Test
    fun aDeletedSubjectClearsEverythingBelowIt() {
        val result = ConceptFilterRules.reconcile(typeFilter, fullOptions.copy(subjects = listOf(opt("s2"))))
        assertNull(result.subjectId)
        assertNull(result.chapterId)
        assertNull(result.topicId)
        assertEquals(ConceptFilterScope.TYPE_CQ, result.scope)
        // The category belongs to the side, so it stays.
        assertEquals(ConceptCategoryChoice.Specific("k1"), result.category)
    }

    @Test
    fun aDeletedChapterClearsItsTopicButKeepsTheSubject() {
        val result = ConceptFilterRules.reconcile(typeFilter, fullOptions.copy(chapters = listOf(opt("c2"))))
        assertEquals("s1", result.subjectId)
        assertNull(result.chapterId)
        assertNull(result.topicId)
    }

    @Test
    fun aDeletedTopicClearsOnlyTheTopic() {
        val result = ConceptFilterRules.reconcile(typeFilter, fullOptions.copy(topics = listOf(opt("t2"))))
        assertEquals("c1", result.chapterId)
        assertNull(result.topicId)
        assertNull(result.containerId)
    }

    @Test
    fun aChapterFilterNeverKeepsATopic() {
        val odd = typeFilter.copy(scope = ConceptFilterScope.CHAPTER_CQ)
        val result = ConceptFilterRules.reconcile(odd, fullOptions)
        assertNull(result.topicId)
        assertEquals("c1", result.containerId)
    }

    @Test
    fun aLevelWithoutItsParentIsCleared() {
        val orphan = ConceptFilter(scope = ConceptFilterScope.TYPE_CQ, subjectId = null, chapterId = "c1", topicId = "t1")
        val result = ConceptFilterRules.reconcile(orphan, fullOptions)
        assertNull(result.chapterId)
        assertNull(result.topicId)
        val noChapter = ConceptFilter(scope = ConceptFilterScope.TYPE_CQ, subjectId = "s1", chapterId = null, topicId = "t1")
        assertNull(ConceptFilterRules.reconcile(noChapter, fullOptions).topicId)
    }

    @Test
    fun aRememberedCategoryThatIsGoneOrArchivedBecomesAll() {
        // Archived categories are not offered, so they are missing from the options exactly like deleted ones.
        val result = ConceptFilterRules.reconcile(typeFilter, fullOptions.copy(categories = listOf(opt("k2"))))
        assertEquals(ConceptCategoryChoice.All, result.category)
        assertEquals("t1", result.topicId)
    }

    @Test
    fun noneAndAllNeedNoCategoryInTheOptions() {
        val none = typeFilter.copy(category = ConceptCategoryChoice.None)
        assertSame(none, ConceptFilterRules.reconcile(none, fullOptions.copy(categories = emptyList())))
    }

    @Test
    fun reconcileIsIdempotent() {
        val once = ConceptFilterRules.reconcile(typeFilter, ConceptFilterOptions())
        assertEquals(ConceptFilter(scope = ConceptFilterScope.TYPE_CQ), once)
        assertSame(once, ConceptFilterRules.reconcile(once, ConceptFilterOptions()))
    }

    // ---- the memory -------------------------------------------------------------------------------------------------

    @Test
    fun theMemoryStartsOnTheDefault() {
        assertEquals(ConceptFilter(), ConceptFilterMemory().current())
    }

    @Test
    fun theMemoryKeepsTheLastChoiceAndReturnsTheStoredValue() {
        val memory = ConceptFilterMemory()
        val stored = memory.update { ConceptFilterRules.withScope(it, ConceptFilterScope.TYPE_CQ) }
        assertEquals(ConceptFilterScope.TYPE_CQ, stored.scope)
        assertEquals(stored, memory.current())
        assertEquals(stored, memory.state.value)
        val next = memory.update { ConceptFilterRules.withSubject(it, "s1") }
        assertEquals("s1", next.subjectId)
        assertEquals(ConceptFilterScope.TYPE_CQ, next.scope)
    }

    @Test
    fun resetGoesBackToTheDefault() {
        val memory = ConceptFilterMemory(typeFilter)
        memory.reset()
        assertEquals(ConceptFilter(), memory.current())
    }

    @Test
    fun aCleanedFilterCanBeStoredBack() {
        val memory = ConceptFilterMemory(typeFilter)
        val cleaned = ConceptFilterRules.reconcile(memory.current(), fullOptions.copy(topics = emptyList()))
        memory.update { cleaned }
        assertNull(memory.current().topicId)
        assertEquals("c1", memory.current().chapterId)
    }
}
