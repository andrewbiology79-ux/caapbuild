package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_short_questions", primaryKeys = ["question_id"], foreignKeys = [
        ForeignKey(entity = ChapterCqShortCardsEntity::class, parentColumns = ["card_id"], childColumns = ["card_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE)
    ], indices = [
        Index(value = ["card_id", "position"], unique = true)
    ])
data class ChapterCqShortQuestionsEntity(
    @ColumnInfo(name = "question_id")
    val questionId: String,
    @ColumnInfo(name = "card_id")
    val cardId: String,
    @ColumnInfo(name = "position")
    val position: Long,
    @ColumnInfo(name = "question_text", defaultValue = "''")
    val questionText: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
