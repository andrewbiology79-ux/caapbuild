package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_short_cards", primaryKeys = ["card_id"], foreignKeys = [
        ForeignKey(entity = ChapterCqChaptersEntity::class, parentColumns = ["chapter_id"], childColumns = ["chapter_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.RESTRICT)
    ], indices = [
        Index(value = ["chapter_id", "kind", "sort_order"], unique = false)
    ])
data class ChapterCqShortCardsEntity(
    @ColumnInfo(name = "card_id")
    val cardId: String,
    @ColumnInfo(name = "chapter_id")
    val chapterId: String,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "rating")
    val rating: Long?,
    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
