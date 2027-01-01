package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_short_answer_parts", primaryKeys = ["part_id"], foreignKeys = [
        ForeignKey(entity = ChapterCqShortQuestionsEntity::class, parentColumns = ["question_id"], childColumns = ["question_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ChapterCqImagesEntity::class, parentColumns = ["image_id"], childColumns = ["image_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.RESTRICT)
    ], indices = [
        Index(value = ["question_id", "position"], unique = true),
        Index(value = ["image_id"], unique = false)
    ])
data class ChapterCqShortAnswerPartsEntity(
    @ColumnInfo(name = "part_id")
    val partId: String,
    @ColumnInfo(name = "question_id")
    val questionId: String,
    @ColumnInfo(name = "position")
    val position: Long,
    @ColumnInfo(name = "part_type")
    val partType: String,
    @ColumnInfo(name = "text_content")
    val textContent: String?,
    @ColumnInfo(name = "image_id")
    val imageId: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
