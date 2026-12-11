package com.questionbank.app.domain.cq

import org.junit.Assert.assertEquals
import org.junit.Test

/** T2-1: the neutral -> Type entity conversion keeps every field; the audit columns stay 0. */
class CqLegacyEntityBridgeTest {
    @Test fun questionTypeKeepsAllFieldsAndActiveFlag() {
        val active = CqLegacyEntityBridge.questionType(CqQuestionTypeOption("qt_1", "নাম", true, "CODE", 3))
        assertEquals("qt_1", active.questionTypeId); assertEquals("CODE", active.code); assertEquals("নাম", active.label)
        assertEquals(3L, active.sortOrder); assertEquals(1L, active.isActive)
        assertEquals(0L, CqLegacyEntityBridge.questionType(CqQuestionTypeOption("qt_2", "x", false)).isActive)
    }

    @Test fun categoryKeepsAllFieldsAndArchivedFlag() {
        val row = CqLegacyEntityBridge.category(CqCategory("c1", "ক্যাটাগরি", true, "বর্ণনা", "#112233", "book", 5))
        assertEquals("c1", row.categoryId); assertEquals("ক্যাটাগরি", row.name); assertEquals("বর্ণনা", row.description)
        assertEquals("#112233", row.color); assertEquals("book", row.icon); assertEquals(5L, row.sortOrder)
        assertEquals(1L, row.isArchived)
        assertEquals(0L, CqLegacyEntityBridge.category(CqCategory("c2", "n", false)).isArchived)
    }

    @Test fun listsKeepOrder() {
        val rows = CqLegacyEntityBridge.categories(listOf(CqCategory("b", "B", false), CqCategory("a", "A", false)))
        assertEquals(listOf("b", "a"), rows.map { it.categoryId })
    }
}
