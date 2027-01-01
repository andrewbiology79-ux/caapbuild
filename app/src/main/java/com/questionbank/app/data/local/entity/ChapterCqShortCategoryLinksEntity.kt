package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_short_category_links", primaryKeys = ["card_id", "category_id"], foreignKeys = [
        ForeignKey(entity = ChapterCqShortCardsEntity::class, parentColumns = ["card_id"], childColumns = ["card_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ChapterCqQuestionCategoriesEntity::class, parentColumns = ["category_id"], childColumns = ["category_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.RESTRICT)
    ], indices = [
        Index(value = ["category_id", "card_id"], unique = false)
    ])
data class ChapterCqShortCategoryLinksEntity(
    @ColumnInfo(name = "card_id")
    val cardId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "assigned_at")
    val assignedAt: Long
)
