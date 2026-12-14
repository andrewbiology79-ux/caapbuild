package com.questionbank.app.domain.cq

import org.junit.Assert.assertEquals
import org.junit.Test

class CqScopeSpecTest {
    @Test
    fun `preserves Type CQ and Chapter CQ draft owner conventions`() {
        assertEquals(CqScopeSpec.TYPE_CQ, CqScopeSpec.TYPE.scopeId)
        assertEquals(CqScopeSpec.CHAPTER_CQ, CqScopeSpec.CHAPTER.scopeId)
        assertEquals(true, CqScopeSpec.TYPE.showQuestionTypeSelector)
        // P5 (G21): Chapter shows the question-type selector in the filter sheet like Type.
        assertEquals(true, CqScopeSpec.CHAPTER.showQuestionTypeSelector)
        assertEquals(true, CqScopeSpec.TYPE.hasStimulusCategories)
        assertEquals(true, CqScopeSpec.CHAPTER.hasStimulusCategories)
        assertEquals(com.questionbank.app.media.ImageScope.TYPE_CQ, CqScopeSpec.TYPE.imageScope)
        assertEquals(com.questionbank.app.media.ImageScope.CHAPTER_CQ, CqScopeSpec.CHAPTER.imageScope)
        // Plan P3 + P4: Chapter has copy, cut, paste, duplicate and folder import like Type: the same full menu.
        assertEquals(setOf("select", "delete", "duplicate", "copy", "cut", "paste", "folder_import", "concepts"), CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(CqScopeSpec.TYPE.enabledMenuActions, CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "copy" in CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "cut" in CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "paste" in CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "duplicate" in CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "folder_import" in CqScopeSpec.CHAPTER.enabledMenuActions)
        // Step C4-খ: both scopes have the "সব কনসেপ্ট দেখুন" menu option.
        assertEquals(true, "concepts" in CqScopeSpec.CHAPTER.enabledMenuActions)
        assertEquals(true, "concepts" in CqScopeSpec.TYPE.enabledMenuActions)
        // The only thing Chapter does not have is the topic level, so no multi-topic import.
        assertEquals(false, CqScopeSpec.CHAPTER.hasMultiTopicImport)
        assertEquals("topic-7", CqScopeSpec.TYPE.newDraftOwnerId("topic-7"))
        assertEquals("new:chapter-7", CqScopeSpec.CHAPTER.newDraftOwnerId("chapter-7"))
        assertEquals("edit:s-stimulus-1", CqScopeSpec.TYPE.editDraftOwnerId("s-stimulus-1"))
        assertEquals("edit:q-question-1", CqScopeSpec.CHAPTER.editDraftOwnerId("q-question-1"))
        assertEquals("draft:type_cq:editor:topic-7", CqScopeSpec.TYPE.editorDraftKey("topic-7"))
        assertEquals("draft:chapter_cq:editor:new:chapter-7", CqScopeSpec.CHAPTER.editorDraftKey("new:chapter-7"))
    }

    @Test
    fun `Type CQ keeps its full menu including duplicate (plan P2a, G15)`() {
        assertEquals(
            setOf("select", "delete", "duplicate", "copy", "cut", "paste", "folder_import", "concepts"),
            CqScopeSpec.TYPE.enabledMenuActions,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects malformed edit owner key`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("question-1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects stimulus group key without an id`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("s-")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects question group key without an id`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("q-")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects whitespace-only stimulus group id`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("s-   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects whitespace-only question group id`() {
        CqScopeSpec.CHAPTER.editDraftOwnerId("q-   ")
    }
}
