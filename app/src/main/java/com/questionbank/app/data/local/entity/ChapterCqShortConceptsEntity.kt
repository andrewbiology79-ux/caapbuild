package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_short_concepts", primaryKeys = ["concept_id"], foreignKeys = [
        ForeignKey(entity = ChapterCqShortCardsEntity::class, parentColumns = ["card_id"], childColumns = ["card_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ChapterCqConceptCategoriesEntity::class, parentColumns = ["category_id"], childColumns = ["category_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.SET_NULL)
    ], indices = [
        Index(value = ["card_id"], unique = true),
        Index(value = ["category_id"], unique = false)
    ])
data class ChapterCqShortConceptsEntity(
    @ColumnInfo(name = "concept_id")
    val conceptId: String,
    @ColumnInfo(name = "card_id")
    val cardId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
