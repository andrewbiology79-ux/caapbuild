package com.questionbank.app.domain.cq

import org.junit.Assert.assertEquals
import org.junit.Test

class CqScopeSpecTest {
    @Test
    fun `preserves Type CQ and Chapter CQ draft owner conventions`() {
        assertEquals(CqScopeSpec.TYPE_CQ, CqScopeSpec.TYPE.scopeId)
        assertEquals(CqScopeSpec.CHAPTER_CQ, CqScopeSpec.CHAPTER.scopeId)
        assertEquals(true, CqScopeSpec.TYPE.showQuestionTypeSelector)
        assertEquals(false, CqScopeSpec.CHAPTER.showQuestionTypeSelector)
        assertEquals(true, CqScopeSpec.TYPE.hasStimulusCategories)
        assertEquals(false, CqScopeSpec.CHAPTER.hasStimulusCategories)
        assertEquals("topic-7", CqScopeSpec.TYPE.newDraftOwnerId("topic-7"))
        assertEquals("new:chapter-7", CqScopeSpec.CHAPTER.newDraftOwnerId("chapter-7"))
        assertEquals("edit:s-stimulus-1", CqScopeSpec.TYPE.editDraftOwnerId("s-stimulus-1"))
        assertEquals("edit:q-question-1", CqScopeSpec.CHAPTER.editDraftOwnerId("q-question-1"))
        assertEquals("draft:type_cq:editor:topic-7", CqScopeSpec.TYPE.editorDraftKey("topic-7"))
        assertEquals("draft:chapter_cq:editor:new:chapter-7", CqScopeSpec.CHAPTER.editorDraftKey("new:chapter-7"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects malformed edit owner key`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("question-1")
    }
}
