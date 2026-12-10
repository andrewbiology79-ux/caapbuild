package com.questionbank.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CardClipboardTest {
    @Test fun removesDeletedChapterEntriesButPreservesOtherScopesAndContainers() {
        val clipboard = CardClipboard()
        clipboard.put(
            listOf(
                CardClipboard.Entry("chapter_cq", "chapter-deleted", "s-one"),
                CardClipboard.Entry("chapter_cq", "chapter-kept", "s-two"),
                CardClipboard.Entry("type_cq", "topic-kept", "q-three"),
            ),
            cut = false,
        )

        clipboard.removeContainers("chapter_cq", setOf("chapter-deleted"))

        val remaining = clipboard.content.value
        assertNotNull(remaining)
        assertEquals(
            listOf("chapter-kept" to "s-two", "topic-kept" to "q-three"),
            remaining!!.entries.map { it.containerId to it.groupKey },
        )
    }


    @Test fun removesDeletedGroupsOnlyFromMatchingChapterAndPreservesOtherEntries() {
        val clipboard = CardClipboard()
        clipboard.put(
            listOf(
                CardClipboard.Entry("chapter_cq", "chapter-1", "s-deleted"),
                CardClipboard.Entry("chapter_cq", "chapter-1", "q-deleted"),
                CardClipboard.Entry("chapter_cq", "chapter-1", "s-kept"),
                CardClipboard.Entry("chapter_cq", "chapter-2", "s-same-key"),
                CardClipboard.Entry("type_cq", "topic-1", "s-deleted"),
            ),
            cut = true,
        )

        clipboard.removeGroups("chapter_cq", "chapter-1", setOf("s-deleted", "q-deleted"))

        val remaining = clipboard.content.value
        assertNotNull(remaining)
        assertEquals(true, remaining!!.cut)
        assertEquals(
            listOf(
                CardClipboard.Entry("chapter_cq", "chapter-1", "s-kept"),
                CardClipboard.Entry("chapter_cq", "chapter-2", "s-same-key"),
                CardClipboard.Entry("type_cq", "topic-1", "s-deleted"),
            ),
            remaining.entries,
        )
    }

    @Test fun contentScopeValidationRequiresOneNonEmptyScope() {
        val typeOnly = CardClipboard.Content(listOf(CardClipboard.Entry("type_cq", "topic", "q1")), cut = true)
        val chapterOnly = CardClipboard.Content(listOf(CardClipboard.Entry("chapter_cq", "chapter", "q2")), cut = true)
        val mixed = CardClipboard.Content(
            listOf(
                CardClipboard.Entry("type_cq", "topic", "q1"),
                CardClipboard.Entry("chapter_cq", "chapter", "q2"),
            ),
            cut = true,
        )
        val empty = CardClipboard.Content(emptyList(), cut = false)

        assertEquals(true, typeOnly.isExclusiveTo("type_cq"))
        assertEquals(false, chapterOnly.isExclusiveTo("type_cq"))
        assertEquals(false, mixed.isExclusiveTo("type_cq"))
        assertEquals(false, empty.isExclusiveTo("type_cq"))
    }

    @Test fun clearsClipboardWhenAllEntriesBelongToDeletedChapter() {
        val clipboard = CardClipboard()
        clipboard.put(listOf(CardClipboard.Entry("chapter_cq", "chapter-deleted", "q-one")), cut = true)

        clipboard.removeContainers("chapter_cq", setOf("chapter-deleted"))

        assertNull(clipboard.content.value)
    }
}
