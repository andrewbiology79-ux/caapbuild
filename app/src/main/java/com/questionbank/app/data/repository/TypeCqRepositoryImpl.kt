package com.questionbank.app.data.repository

import kotlinx.coroutines.flow.first
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.data.local.dao.TypeCqReferenceDao
import com.questionbank.app.data.local.entity.*
import java.util.UUID
import com.questionbank.app.domain.repository.TypeCqRepository
import com.questionbank.app.domain.repository.BoardEditResult
import kotlinx.coroutines.flow.Flow

class TypeCqRepositoryImpl(private val dao: TypeCqReferenceDao, private val categoryDao: com.questionbank.app.data.local.dao.CategoryDataDao, private val sharedDao: com.questionbank.app.data.local.dao.SharedDataDao, private val beforeWrite: suspend () -> Unit = {}) : TypeCqRepository {
    override fun observeQuestionTypes(): Flow<List<TypeCqQuestionTypesEntity>> = dao.observeQuestionTypes()
    override fun observeAllQuestionTypes(): Flow<List<TypeCqQuestionTypesEntity>> = dao.observeAllQuestionTypes()
    override fun observeBoards(): Flow<List<BoardCatalogEntity>> = sharedDao.observeBoards()
    override suspend fun addQuestionType(code: String, label: String): Boolean {
        val c = code.trim().uppercase(); val n = label.trim()
        if (c.isBlank() || n.isBlank() || dao.questionTypeCodeExists(c) > 0) return false
        beforeWrite()
        return try { dao.insertQuestionType(TypeCqQuestionTypesEntity("qtype_${UUID.randomUUID()}", c, n, dao.questionTypes().size.toLong() + 1, 1)); true } catch (_: Exception) { false }
    }
    override suspend fun renameQuestionType(id: String, label: String): Boolean { if(label.trim().isBlank()) return false; beforeWrite(); return dao.renameQuestionType(id, label.trim()) > 0 }
    override suspend fun setQuestionTypeActive(id: String, active: Boolean): Boolean { beforeWrite(); return dao.setQuestionTypeActive(id, if (active) 1 else 0) > 0 }
    override suspend fun addBoard(code: String, label: String): Boolean {
        val c = BoardRules.cleanCode(code) ?: return false; val n = BoardRules.cleanName(label) ?: return false
        if (sharedDao.observeBoards().first().any { it.code.equals(c, ignoreCase = true) }) return false
        beforeWrite()
        val now = System.currentTimeMillis()
        return try { sharedDao.insertBoard(BoardCatalogEntity("brd_custom_${UUID.randomUUID()}", c, n, "CUSTOM", 0, 999, now, now)); true } catch (_: Exception) { false }
    }
    override suspend fun renameBoard(id: String, label: String): Boolean { if(label.trim().isBlank()) return false; beforeWrite(); return sharedDao.renameBoard(id, label.trim(), System.currentTimeMillis()) > 0 }
    override suspend fun setBoardArchived(id: String, archived: Boolean): Boolean { beforeWrite(); return sharedDao.setBoardArchived(id, if (archived) 1 else 0, System.currentTimeMillis()) > 0 }
    override suspend fun updateBoard(id: String, code: String, name: String): BoardEditResult {
        val c = BoardRules.cleanCode(code) ?: return BoardEditResult.EMPTY
        val n = BoardRules.cleanName(name) ?: return BoardEditResult.EMPTY
        val boards = sharedDao.observeBoards().first()
        val current = boards.firstOrNull { it.boardId == id } ?: return BoardEditResult.FAILED
        val others = boards.filter { it.boardId != id }
        // Only a changed value is checked, so an older clash never blocks the other field.
        if (c != current.code && others.any { it.code.equals(c, ignoreCase = true) }) return BoardEditResult.CODE_EXISTS
        if (n != current.displayName) {
            val key = BoardRules.boardMatchKey(n)
            if (others.any { BoardRules.boardMatchKey(it.displayName) == key || BoardRules.boardMatchKey(it.code) == key }) return BoardEditResult.NAME_EXISTS
        }
        beforeWrite()
        return if (safeWrite { sharedDao.updateBoard(id, c, n, System.currentTimeMillis()) > 0 }) BoardEditResult.SAVED else BoardEditResult.FAILED
    }
    override suspend fun deleteBoard(id: String): Boolean { beforeWrite(); return safeWrite { sharedDao.deleteCustomBoardWithTags(id) } }
    override fun observeStimuli(topicId: String): Flow<List<TypeCqStimuliEntity>> = dao.observeStimuli(topicId)
    override fun observeQuestions(topicId: String): Flow<List<TypeCqQuestionsEntity>> = dao.observeQuestions(topicId)
    override fun observeCategories(): Flow<List<TypeCqQuestionCategoriesEntity>> = dao.observeCategories()
    override suspend fun addCategory(name: String, color: String): Boolean { val n=name.trim(); if(n.isBlank()) return false; val c=com.questionbank.app.domain.cq.CategoryPalette.canonical(color) ?: return false; val now=System.currentTimeMillis(); beforeWrite(); return try { categoryDao.insertTypeCategory(TypeCqQuestionCategoriesEntity("tcat_${UUID.randomUUID()}",n,"",c,"",999,0,now,now)); true } catch (_: Exception) { false } }
    override suspend fun renameCategory(id: String, name: String): Boolean { val n=name.trim(); if(n.isBlank()) return false; beforeWrite(); return safeWrite { categoryDao.renameTypeCategory(id,n,System.currentTimeMillis())>0 } }
    override suspend fun setCategoryArchived(id: String, archived: Boolean): Boolean { beforeWrite(); return if (archived) categoryDao.archiveTypeIfUnused(id,System.currentTimeMillis()) else categoryDao.setTypeCategoryArchived(id,0,System.currentTimeMillis())>0 }
    override suspend fun isDuplicate(topicId: String, questionText: String): Boolean =
        dao.countDuplicateQuestion(topicId, questionText.trim()) > 0
    override suspend fun replaceBoards(questionId: String, rows: List<TypeCqQuestionBoardsEntity>) =
        dao.replaceQuestionBoards(questionId, rows)
    override suspend fun replaceCategories(questionId: String, rows: List<TypeCqQuestionCategoryLinksEntity>) =
        dao.replaceQuestionCategories(questionId, rows)
    override suspend fun replaceSolutionParts(questionId: String, rows: List<TypeCqSolutionPartsEntity>) =
        dao.replaceSolutionParts(questionId, rows)
    override suspend fun replaceStimulusImages(stimulusId: String, rows: List<TypeCqStimulusImagesEntity>) =
        dao.replaceStimulusImages(stimulusId, rows)
}
