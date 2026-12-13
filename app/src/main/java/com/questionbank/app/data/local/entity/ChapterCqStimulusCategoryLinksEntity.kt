package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** Chapter_CQ stimulus-to-category links. Kept separate from per-question category links. */
@Entity(
    tableName = "chapter_cq_stimulus_category_links",
    primaryKeys = ["stimulus_id", "category_id"],
    foreignKeys = [
        ForeignKey(
            entity = ChapterCqStimuliEntity::class,
            parentColumns = ["stimulus_id"], childColumns = ["stimulus_id"],
            onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChapterCqQuestionCategoriesEntity::class,
            parentColumns = ["category_id"], childColumns = ["category_id"],
            onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["category_id", "stimulus_id"])],
)
data class ChapterCqStimulusCategoryLinksEntity(
    @ColumnInfo(name = "stimulus_id") val stimulusId: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "assigned_at") val assignedAt: Long,
)
