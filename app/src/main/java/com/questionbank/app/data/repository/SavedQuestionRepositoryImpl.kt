package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SavedQuestionDao
import com.questionbank.app.data.local.entity.SavedQuestionEntity
import com.questionbank.app.domain.saved.SavedQuestion
import com.questionbank.app.domain.saved.SavedQuestionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SavedQuestionRepositoryImpl(
    private val dao: SavedQuestionDao,
    private val beforeWrite: suspend () -> Unit = {},
) : SavedQuestionRepository {
    /** Serializes exists→insert/delete so rapid taps cannot race into a duplicate or inverted bookmark state. */
    private val writeMutex = Mutex()
    override fun observeAll(): Flow<List<SavedQuestion>> = dao.observeAll().map { rows -> rows.map(SavedQuestionEntity::toDomain) }

    override suspend fun isSaved(bookmarkId: String): Boolean = dao.exists(bookmarkId)

    override suspend fun save(question: SavedQuestion) = writeMutex.withLock {
        validate(question)
        beforeWrite()
        dao.upsert(question.toEntity())
    }

    override suspend fun remove(bookmarkId: String): Boolean = writeMutex.withLock {
        if (bookmarkId.isBlank()) return@withLock false
        beforeWrite()
        dao.delete(bookmarkId) == 1
    }

    override suspend fun toggle(question: SavedQuestion): Boolean = writeMutex.withLock {
        validate(question)
        if (dao.exists(question.bookmarkId)) {
            beforeWrite()
            dao.delete(question.bookmarkId)
            false
        } else {
            beforeWrite()
            dao.upsert(question.toEntity())
            true
        }
    }

    override suspend fun clearAll(): Int = writeMutex.withLock {
        beforeWrite()
        dao.deleteAll()
    }

    private fun validate(question: SavedQuestion) {
        require(question.bookmarkId.isNotBlank() && question.sourceQuestionId.isNotBlank())
        require(question.sourceScope == "mcq")
        require(question.questionText.isNotBlank())
        require(question.savedAt >= 0L)
    }

}

private fun SavedQuestionEntity.toDomain() = SavedQuestion(
    bookmarkId = bookmarkId,
    sourceScope = sourceScope,
    sourceQuestionId = sourceQuestionId,
    sourceContainerId = sourceContainerId,
    sourceSubjectId = sourceSubjectId,
    groupKey = groupKey,
    partLabel = partLabel,
    questionText = questionText,
    stimulusText = stimulusText,
    subjectName = subjectName,
    chapterName = chapterName,
    typeName = typeName,
    optionA = optionA,
    optionB = optionB,
    optionC = optionC,
    optionD = optionD,
    correctOption = correctOption,
    explanation = explanation,
    savedAt = savedAt,
)

private fun SavedQuestion.toEntity() = SavedQuestionEntity(
    bookmarkId = bookmarkId,
    sourceScope = sourceScope,
    sourceQuestionId = sourceQuestionId,
    sourceContainerId = sourceContainerId,
    sourceSubjectId = sourceSubjectId,
    groupKey = groupKey,
    partLabel = partLabel,
    questionText = questionText,
    stimulusText = stimulusText,
    subjectName = subjectName,
    chapterName = chapterName,
    typeName = typeName,
    optionA = optionA,
    optionB = optionB,
    optionC = optionC,
    optionD = optionD,
    correctOption = correctOption,
    explanation = explanation,
    savedAt = savedAt,
)
