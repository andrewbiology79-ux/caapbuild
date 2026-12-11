package com.questionbank.app.domain.cq

import com.questionbank.app.data.local.entity.TypeCqQuestionCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionTypesEntity

/**
 * Pure conversion from the neutral CQ models to the Type-entity shapes that the shared editor/list ViewModels
 * still take (plan P2a, G16). One place instead of hand-written copies in AppNavHost. The two audit columns
 * (createdAt, updatedAt) have no meaning for the neutral model and are 0L, exactly as before.
 */
object CqLegacyEntityBridge {
    fun questionType(option: CqQuestionTypeOption) = TypeCqQuestionTypesEntity(
        questionTypeId = option.id,
        code = option.code,
        label = option.label,
        sortOrder = option.sortOrder,
        isActive = if (option.active) 1L else 0L,
    )

    fun category(category: CqCategory) = TypeCqQuestionCategoriesEntity(
        category.id, category.name, category.description, category.color, category.icon, category.sortOrder,
        if (category.archived) 1L else 0L, 0L, 0L,
    )

    fun questionTypes(options: List<CqQuestionTypeOption>) = options.map(::questionType)
    fun categories(rows: List<CqCategory>) = rows.map(::category)
}
