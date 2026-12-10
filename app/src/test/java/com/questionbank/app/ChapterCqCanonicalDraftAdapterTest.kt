package com.questionbank.app

import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.editor.TypeCqDraftAdapter
import com.questionbank.app.domain.question.DraftText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterCqCanonicalDraftAdapterTest {
    @Test
    fun chapterNewAndEditDraftOwnersRemainInChapterNamespace() {
        val newOwner = CqScopeSpec.CHAPTER.newDraftOwnerId("chapter-7")
        val editOwner = CqScopeSpec.CHAPTER.editDraftOwnerId("q-question-9")
        assertEquals("new:chapter-7", newOwner)
        assertEquals("edit:q-question-9", editOwner)
        assertEquals("draft:chapter_cq:editor:new:chapter-7", CqScopeSpec.CHAPTER.editorDraftKey(newOwner))
        assertEquals("draft:chapter_cq:editor:edit:q-question-9", CqScopeSpec.CHAPTER.editorDraftKey(editOwner))
    }

    @Test
    fun canonicalDraftAdapterPreservesChapterScopeAndHierarchy() {
        val draft = TypeCqDraftAdapter.fromLegacy(
            ownerId = "new:chapter-7",
            draft = DraftText(texts = listOf("ক প্রশ্ন", "", "গ প্রশ্ন", "")),
            scope = CqScopeSpec.CHAPTER.editorScope,
            parentId = "chapter-7",
            hierarchyIds = listOf("subject-2", "chapter-7"),
        )
        assertEquals(CqScopeSpec.CHAPTER.editorScope, draft.scope)
        assertEquals("new:chapter-7", draft.ownerId)
        assertEquals("chapter-7", draft.parentId)
        assertEquals(listOf("subject-2", "chapter-7"), draft.hierarchyIds)
        assertTrue(draft.questionBlocks.all { it.blockId.startsWith("chapter_cq:") })
    }
}
