package com.questionbank.app.domain.mcq

import kotlinx.coroutines.flow.Flow

interface McqRepository {
    fun observeQuestions(): Flow<List<McqQuestion>>
    fun observeAttempts(): Flow<List<McqAttempt>>
    fun observeQuestionCount(): Flow<Int>
    fun observeSubjectCount(): Flow<Int>
    /** A non-positive limit means all available questions, in randomized order. */
    suspend fun randomQuestions(limit: Int): List<McqQuestion>
    suspend fun saveQuestion(question: McqQuestion)
    suspend fun deleteQuestion(questionId: String): Boolean
    suspend fun saveAttempt(attempt: McqAttempt)
}
