package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "chapter_cq_mcq_options", primaryKeys = ["question_id", "position"], foreignKeys = [
        ForeignKey(entity = ChapterCqMcqQuestionsEntity::class, parentColumns = ["question_id"], childColumns = ["question_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ChapterCqImagesEntity::class, parentColumns = ["image_id"], childColumns = ["image_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.RESTRICT)
    ], indices = [
        Index(value = ["image_id"], unique = false)
    ])
data class ChapterCqMcqOptionsEntity(
    @ColumnInfo(name = "question_id")
    val questionId: String,
    @ColumnInfo(name = "position")
    val position: Long,
    @ColumnInfo(name = "option_text")
    val optionText: String?,
    @ColumnInfo(name = "image_id")
    val imageId: String?
)
