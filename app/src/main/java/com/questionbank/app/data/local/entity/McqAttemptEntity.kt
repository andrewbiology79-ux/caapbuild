package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Completed practice sessions only; unfinished sessions are deliberately not counted as attempts. */
@Entity(
    tableName = "mcq_attempts",
    indices = [Index(value = ["completed_at"], name = "index_mcq_attempts_completed_at")],
)
data class McqAttemptEntity(
    @PrimaryKey
    @ColumnInfo(name = "attempt_id")
    val attemptId: String,
    @ColumnInfo(name = "total_questions")
    val totalQuestions: Int,
    @ColumnInfo(name = "correct_answers")
    val correctAnswers: Int,
    @ColumnInfo(name = "wrong_answers")
    val wrongAnswers: Int,
    @ColumnInfo(name = "skipped_questions")
    val skippedQuestions: Int,
    @ColumnInfo(name = "percentage")
    val percentage: Double,
    @ColumnInfo(name = "elapsed_seconds")
    val elapsedSeconds: Long,
    @ColumnInfo(name = "completed_at")
    val completedAt: Long,
)
