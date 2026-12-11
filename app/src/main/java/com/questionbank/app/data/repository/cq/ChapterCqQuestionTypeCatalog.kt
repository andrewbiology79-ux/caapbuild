package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.entity.TypeCqQuestionTypesEntity
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.CqLabel

/**
 * Plan S6 (P1). Chapter CQ stores no question_type_id; the four fixed labels carry the type
 * (CqLabel.typeId). The display name, code and order of those four types are read from the shared
 * type_cq_question_types catalog, so renaming a type on the reference page renames it in Chapter CQ too.
 * A type that is missing from the catalog, or is inactive, falls back to the fixed CqLabel values, so a
 * damaged seed or a restore problem can never leave Chapter CQ without type names.
 * Pure Kotlin: no database access here.
 */
object ChapterCqQuestionTypeCatalog {
    fun fixedOptions(): List<CqQuestionTypeOption> =
        CqLabel.entries.map { CqQuestionTypeOption(it.typeId, it.typeLabel, true, it.typeCode, it.sortOrder.toLong()) }

    fun merge(catalog: List<TypeCqQuestionTypesEntity>): List<CqQuestionTypeOption> {
        val byId = catalog.associateBy { it.questionTypeId }
        return CqLabel.entries.map { label ->
            val row = byId[label.typeId]
            if (row != null && row.isActive != 0L && row.label.isNotBlank()) {
                CqQuestionTypeOption(row.questionTypeId, row.label, true, row.code, row.sortOrder)
            } else {
                CqQuestionTypeOption(label.typeId, label.typeLabel, true, label.typeCode, label.sortOrder.toLong())
            }
        }.sortedWith(compareBy<CqQuestionTypeOption> { it.sortOrder }.thenBy { it.id })
    }
}
