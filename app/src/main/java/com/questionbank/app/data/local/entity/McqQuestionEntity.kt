package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A standalone single-answer MCQ. Its subject/chapter labels do not mutate either CQ hierarchy. */
@Entity(
    tableName = "mcq_questions",
    indices = [
        Index(value = ["subject", "chapter"], name = "index_mcq_questions_subject_chapter"),
        Index(value = ["updated_at"], name = "index_mcq_questions_updated_at"),
        Index(value = ["subject", "question_type"], name = "index_mcq_questions_subject_type"),
    ],
)
data class McqQuestionEntity(
    @PrimaryKey
    @ColumnInfo(name = "question_id")
    val questionId: String,
    @ColumnInfo(name = "subject")
    val subject: String,
    @ColumnInfo(name = "chapter", defaultValue = "''")
    val chapter: String = "",
    @ColumnInfo(name = "question_text")
    val questionText: String,
    @ColumnInfo(name = "option_a")
    val optionA: String,
    @ColumnInfo(name = "option_b")
    val optionB: String,
    @ColumnInfo(name = "option_c")
    val optionC: String,
    @ColumnInfo(name = "option_d")
    val optionD: String,
    @ColumnInfo(name = "correct_option")
    val correctOption: Int,
    @ColumnInfo(name = "explanation", defaultValue = "''")
    val explanation: String = "",
    @ColumnInfo(name = "is_archived", defaultValue = "0")
    val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "question_type", defaultValue = "''")
    val questionType: String = "",
)
