package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

/**
 * Concept category (name + colour), Chapter CQ scope. Kept in its OWN table, completely separate from
 * chapter_cq_question_categories (plan v4 §1.8): no foreign key or shared row between the two kinds.
 * [color] is a "#RRGGBB" value from the fixed 12-colour palette; a value outside it renders grey.
 */
@Entity(
    tableName = "chapter_cq_concept_categories",
    primaryKeys = ["category_id"],
    indices = [Index(value = ["name"], unique = true)],
)
data class ChapterCqConceptCategoriesEntity(
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "color", defaultValue = "''") val color: String,
    @ColumnInfo(name = "sort_order", defaultValue = "0") val sortOrder: Long,
    @ColumnInfo(name = "is_archived", defaultValue = "0") val isArchived: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
