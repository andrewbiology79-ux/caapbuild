package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.questionbank.app.data.local.entity.McqAttemptEntity
import com.questionbank.app.data.local.entity.McqQuestionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface McqDao {
    @Query("SELECT * FROM mcq_questions WHERE is_archived = 0 ORDER BY updated_at DESC, question_id")
    fun observeQuestions(): Flow<List<McqQuestionEntity>>

    @Query("SELECT * FROM mcq_questions WHERE is_archived = 0 ORDER BY RANDOM() LIMIT :limit")
    suspend fun randomQuestions(limit: Int): List<McqQuestionEntity>

    /** Unbounded random practice query; used when the owner selects "all questions". */
    @Query("SELECT * FROM mcq_questions WHERE is_archived = 0 ORDER BY RANDOM()")
    suspend fun allRandomQuestions(): List<McqQuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveQuestion(question: McqQuestionEntity)

    @Query("DELETE FROM mcq_questions WHERE question_id = :questionId")
    suspend fun deleteQuestion(questionId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: McqAttemptEntity)

    @Query("SELECT * FROM mcq_attempts ORDER BY completed_at DESC, attempt_id DESC LIMIT 50")
    fun observeAttempts(): Flow<List<McqAttemptEntity>>

    @Query("SELECT COUNT(*) FROM mcq_questions WHERE is_archived = 0")
    fun observeQuestionCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT subject) FROM mcq_questions WHERE is_archived = 0")
    fun observeSubjectCount(): Flow<Int>
}
