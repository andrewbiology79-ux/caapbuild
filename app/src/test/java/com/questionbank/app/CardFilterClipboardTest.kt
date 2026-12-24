package com.questionbank.app

import com.questionbank.app.ui.question.clipboardEntries
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.search.FilterScope
import org.junit.Assert.assertEquals
import org.junit.Test

/** Filter_Tab_Plan F5: copy / cut takes one scope only and keeps each card's own topic or chapter. */
class CardFilterClipboardTest {
    private fun card(scope: FilterScope, container: String, key: String) = FilterCard(
        scope = scope, groupKey = key, containerId = container, subjectId = "", chapterId = "",
        subjectName = "", chapterName = "", containerName = "", rating = 3, totalMarks = 1.0,
    )

    @Test
    fun entriesOfOneScopeKeepTheirContainers() {
        val cards = listOf(
            card(FilterScope.TYPE_CQ, "t1", "s-a"),
            card(FilterScope.CHAPTER_CQ, "c1", "q-b"),
            card(FilterScope.TYPE_CQ, "t2", "q-c"),
        )
        val type = clipboardEntries(cards, FilterScope.TYPE_CQ)
        assertEquals(listOf("type_cq/t1/s-a", "type_cq/t2/q-c"), type.map { "${it.scope}/${it.containerId}/${it.groupKey}" })
        assertEquals(listOf("chapter_cq"), clipboardEntries(cards, FilterScope.CHAPTER_CQ).map { it.scope })
    }
}
