package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The one concept of a chapter. Deleting the chapter deletes it; deleting the category only clears [categoryId]. */
@Entity(
    tableName = "chapter_cq_chapter_concepts",
    primaryKeys = ["concept_id"],
    foreignKeys = [
        ForeignKey(entity = ChapterCqChaptersEntity::class, parentColumns = ["chapter_id"], childColumns = ["chapter_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ChapterCqConceptCategoriesEntity::class, parentColumns = ["category_id"], childColumns = ["category_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index(value = ["chapter_id"], unique = true), Index(value = ["category_id"])],
)
data class ChapterCqChapterConceptsEntity(
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "chapter_id") val chapterId: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
