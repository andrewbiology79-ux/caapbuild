package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.entity.TypeCqQuestionTypesEntity
import com.questionbank.app.domain.question.CqLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterCqQuestionTypeCatalogTest {
    private fun row(label: CqLabel, name: String = label.typeLabel, active: Long = 1, order: Long = label.sortOrder.toLong()) =
        TypeCqQuestionTypesEntity(label.typeId, label.typeCode, name, order, active)

    @Test fun emptyCatalogFallsBackToFixedLabels() {
        val merged = ChapterCqQuestionTypeCatalog.merge(emptyList())
        assertEquals(CqLabel.entries.map { it.typeId }, merged.map { it.id })
        assertEquals(CqLabel.entries.map { it.typeLabel }, merged.map { it.label })
        assertEquals(ChapterCqQuestionTypeCatalog.fixedOptions(), merged)
    }

    @Test fun renamedCatalogRowWins() {
        val renamed = ChapterCqQuestionTypeCatalog.merge(CqLabel.entries.map { if (it == CqLabel.KA) row(it, "নতুন নাম") else row(it) })
        assertEquals("নতুন নাম", renamed.first { it.id == CqLabel.KA.typeId }.label)
        assertEquals(CqLabel.KHA.typeLabel, renamed.first { it.id == CqLabel.KHA.typeId }.label)
    }

    @Test fun inactiveOrBlankRowFallsBackToFixedName() {
        val merged = ChapterCqQuestionTypeCatalog.merge(
            listOf(row(CqLabel.KA, "লুকানো", active = 0), row(CqLabel.KHA, "  "), row(CqLabel.GA, "প্রয়োগ নতুন")),
        )
        assertEquals(CqLabel.KA.typeLabel, merged.first { it.id == CqLabel.KA.typeId }.label)
        assertEquals(CqLabel.KHA.typeLabel, merged.first { it.id == CqLabel.KHA.typeId }.label)
        assertEquals("প্রয়োগ নতুন", merged.first { it.id == CqLabel.GA.typeId }.label)
        assertEquals(CqLabel.GHA.typeLabel, merged.first { it.id == CqLabel.GHA.typeId }.label)
        assertEquals(true, merged.all { it.active })
    }

    @Test fun extraTypesAddedInTypeCqNeverAppearInChapter() {
        val extra = TypeCqQuestionTypesEntity("qtype_custom", "CUSTOM", "কাস্টম", 9, 1)
        val merged = ChapterCqQuestionTypeCatalog.merge(CqLabel.entries.map { row(it) } + extra)
        assertEquals(4, merged.size)
        assertEquals(false, merged.any { it.id == "qtype_custom" })
    }

    @Test fun orderFollowsCatalogSortOrder() {
        val merged = ChapterCqQuestionTypeCatalog.merge(
            listOf(row(CqLabel.KA, order = 4), row(CqLabel.KHA, order = 3), row(CqLabel.GA, order = 2), row(CqLabel.GHA, order = 1)),
        )
        assertEquals(listOf(CqLabel.GHA, CqLabel.GA, CqLabel.KHA, CqLabel.KA).map { it.typeId }, merged.map { it.id })
    }
}
