package com.questionbank.app

import com.questionbank.app.data.local.dao.McqDao
import com.questionbank.app.data.local.entity.McqAttemptEntity
import com.questionbank.app.data.local.entity.McqQuestionEntity
import com.questionbank.app.data.repository.McqRepositoryImpl
import com.questionbank.app.domain.mcq.McqAttempt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class McqRepositoryValidationTest {
    @Test fun attemptPercentageMustMatchRoundedCorrectAnswerRatio() = runBlocking {
        val dao = RecordingMcqDao()
        val repository = McqRepositoryImpl(dao)

        val inconsistent = runCatching {
            repository.saveAttempt(McqAttempt("bad", 1, 1, 0, 0, 50.0, 4, 10))
        }
        assertTrue(inconsistent.exceptionOrNull() is IllegalArgumentException)
        assertTrue(dao.attempts.isEmpty())

        repository.saveAttempt(McqAttempt("good", 1, 1, 0, 0, 100.0, 4, 10))
        assertEquals(1, dao.attempts.size)
        assertEquals("good", dao.attempts.single().attemptId)
    }

    private class RecordingMcqDao : McqDao {
        val attempts = mutableListOf<McqAttemptEntity>()
        override fun observeQuestions(): Flow<List<McqQuestionEntity>> = emptyFlow()
        override suspend fun randomQuestions(limit: Int): List<McqQuestionEntity> = emptyList()
        override suspend fun allRandomQuestions(): List<McqQuestionEntity> = emptyList()
        override suspend fun saveQuestion(question: McqQuestionEntity) = Unit
        override suspend fun deleteQuestion(questionId: String): Int = 0
        override suspend fun insertAttempt(attempt: McqAttemptEntity) { attempts += attempt }
        override fun observeAttempts(): Flow<List<McqAttemptEntity>> = emptyFlow()
        override fun observeQuestionCount(): Flow<Int> = emptyFlow()
        override fun observeSubjectCount(): Flow<Int> = emptyFlow()
    }
}
