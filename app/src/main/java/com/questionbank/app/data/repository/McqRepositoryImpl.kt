package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.McqDao
import com.questionbank.app.data.local.entity.McqAttemptEntity
import com.questionbank.app.data.local.entity.McqQuestionEntity
import com.questionbank.app.domain.mcq.McqAttempt
import com.questionbank.app.domain.mcq.McqQuestion
import com.questionbank.app.domain.mcq.McqRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

class McqRepositoryImpl(
    private val dao: McqDao,
    private val beforeWrite: suspend () -> Unit = {},
) : McqRepository {
    override fun observeQuestions(): Flow<List<McqQuestion>> = dao.observeQuestions().map { rows -> rows.map(McqQuestionEntity::toDomain) }

    override fun observeAttempts(): Flow<List<McqAttempt>> = dao.observeAttempts().map { rows -> rows.map(McqAttemptEntity::toDomain) }

    override fun observeQuestionCount(): Flow<Int> = dao.observeQuestionCount()

    override fun observeSubjectCount(): Flow<Int> = dao.observeSubjectCount()

    override suspend fun randomQuestions(limit: Int): List<McqQuestion> =
        (if (limit <= 0) dao.allRandomQuestions() else dao.randomQuestions(limit))
            .map(McqQuestionEntity::toDomain)

    override suspend fun saveQuestion(question: McqQuestion) {
        require(McqQuestionRulesBridge.valid(question)) { "Invalid MCQ question" }
        beforeWrite()
        dao.saveQuestion(question.toEntity())
    }

    override suspend fun deleteQuestion(questionId: String): Boolean {
        beforeWrite()
        return dao.deleteQuestion(questionId) == 1
    }

    override suspend fun saveAttempt(attempt: McqAttempt) {
        require(attempt.id.isNotBlank())
        require(attempt.totalQuestions > 0)
        require(attempt.correctAnswers >= 0 && attempt.wrongAnswers >= 0 && attempt.skippedQuestions >= 0)
        require(attempt.correctAnswers + attempt.wrongAnswers + attempt.skippedQuestions == attempt.totalQuestions)
        require(attempt.percentage.isFinite() && attempt.percentage in 0.0..100.0)
        val expectedPercentage = (attempt.correctAnswers * 100.0 / attempt.totalQuestions).roundToInt().toDouble()
        require(attempt.percentage == expectedPercentage)
        require(attempt.elapsedSeconds >= 0L)
        require(attempt.completedAt >= 0L)
        beforeWrite()
        dao.insertAttempt(attempt.toEntity())
    }
}

/** Keep the data layer defensive even if a future caller bypasses the editor. */
private object McqQuestionRulesBridge {
    fun valid(question: McqQuestion): Boolean =
        question.id.isNotBlank() && question.subject.isNotBlank() && question.text.isNotBlank() &&
            question.options.size == 4 && question.options.all { it.isNotBlank() } &&
            question.options.map { it.trim().lowercase() }.distinct().size == 4 && question.correctOption in 0..3
}

private fun McqQuestionEntity.toDomain() = McqQuestion(
    id = questionId,
    subject = subject,
    chapter = chapter,
    text = questionText,
    options = listOf(optionA, optionB, optionC, optionD),
    correctOption = correctOption,
    explanation = explanation,
    createdAt = createdAt,
    updatedAt = updatedAt,
    questionType = questionType,
)

private fun McqQuestion.toEntity() = McqQuestionEntity(
    questionId = id,
    subject = subject.trim(),
    chapter = chapter.trim(),
    questionText = text.trim(),
    optionA = options[0].trim(),
    optionB = options[1].trim(),
    optionC = options[2].trim(),
    optionD = options[3].trim(),
    correctOption = correctOption,
    explanation = explanation.trim(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    questionType = questionType.trim(),
)

private fun McqAttemptEntity.toDomain() = McqAttempt(
    id = attemptId,
    totalQuestions = totalQuestions,
    correctAnswers = correctAnswers,
    wrongAnswers = wrongAnswers,
    skippedQuestions = skippedQuestions,
    percentage = percentage,
    elapsedSeconds = elapsedSeconds,
    completedAt = completedAt,
)

private fun McqAttempt.toEntity() = McqAttemptEntity(
    attemptId = id,
    totalQuestions = totalQuestions,
    correctAnswers = correctAnswers,
    wrongAnswers = wrongAnswers,
    skippedQuestions = skippedQuestions,
    percentage = percentage,
    elapsedSeconds = elapsedSeconds,
    completedAt = completedAt,
)
