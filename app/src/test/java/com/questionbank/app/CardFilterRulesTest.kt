package com.questionbank.app

import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRules
import com.questionbank.app.domain.search.FilterChapterOption
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.domain.search.FilterTopicOption
import com.questionbank.app.domain.search.FilterRef
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.domain.search.FilterSort
import com.questionbank.app.domain.search.Presence
import org.junit.Assert.assertEquals
import org.junit.Test

class CardFilterRulesTest {
    private fun type(id: String) = FilterRef(FilterScope.TYPE_CQ, id)
    private fun chapter(id: String) = FilterRef(FilterScope.CHAPTER_CQ, id)

    @Test
    fun countsFiltersButNotTextOrSort() {
        assertEquals(0, CardFilter(query = "ক", sort = FilterSort.RATING_DESC).activeCount)
        assertEquals(3, CardFilter(ratings = setOf(1, 2), source = FilterScope.TYPE_CQ, solution = Presence.NO).activeCount)
    }

    @Test
    fun choosingASourceDropsTheOtherScope() {
        val both = CardFilter(subjects = setOf(type("a"), chapter("b")), categories = setOf(chapter("k")), topicIds = setOf("t"))
        val typeOnly = CardFilterRules.withSource(both, FilterScope.TYPE_CQ)
        assertEquals(setOf(type("a")), typeOnly.subjects)
        assertEquals(emptySet<FilterRef>(), typeOnly.categories)
        assertEquals(setOf("t"), typeOnly.topicIds)
        assertEquals(emptySet<String>(), CardFilterRules.withSource(both, FilterScope.CHAPTER_CQ).topicIds)
    }

    @Test
    fun pruningDropsChaptersAndTopicsOutsideTheSubjects() {
        val filter = CardFilter(subjects = setOf(type("s1")), chapters = setOf(type("c1"), type("c2")), topicIds = setOf("t1", "t2", "gone"))
        val pruned = CardFilterRules.pruneHierarchy(
            filter,
            subjectOfChapter = mapOf(type("c1") to type("s1"), type("c2") to type("s2")),
            chapterOfTopic = mapOf("t1" to type("c1"), "t2" to type("c2")),
        )
        assertEquals(setOf(type("c1")), pruned.chapters)
        assertEquals(setOf("t1"), pruned.topicIds)
    }

    @Test
    fun choosingChaptersDropsOtherTopicsAndDeletedChoices() {
        val options = FilterOptions(
            chapters = listOf("c1", "c2").map { FilterChapterOption(type(it), type("s"), it, "s") },
            topics = listOf(FilterTopicOption("t1", type("c1"), "t1", "c1"), FilterTopicOption("t2", type("c2"), "t2", "c2")),
            years = listOf(2024),
        )
        val filter = CardFilter(topicIds = setOf("t1", "t2"), years = setOf(2024, 1999))
        val chosen = CardFilterRules.withChapters(filter, setOf(type("c1")), options)
        assertEquals(setOf("t1"), chosen.topicIds)
        assertEquals(setOf(2024), chosen.years)
        assertEquals(emptySet<FilterRef>(), CardFilterRules.reconcile(CardFilter(chapters = setOf(type("gone"))), options).chapters)
    }

    @Test
    fun clearingKeepsTextAndSort() {
        val cleared = CardFilterRules.cleared(CardFilter(query = "ক", sort = FilterSort.MARKS_DESC, years = setOf(2024)))
        assertEquals(CardFilter(query = "ক", sort = FilterSort.MARKS_DESC), cleared)
    }
}
