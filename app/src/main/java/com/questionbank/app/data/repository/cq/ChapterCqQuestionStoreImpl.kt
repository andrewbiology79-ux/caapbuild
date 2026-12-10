package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.dao.ChapterCqDataDao
import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqQuestionStore
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Chapter-only read/delete implementation for the shared CqQuestionStore port. */
class ChapterCqQuestionStoreImpl(
    private val dao: ChapterCqDataDao,
    private val sharedDao: SharedDataDao,
    private val beforeWrite: suspend () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) : CqQuestionStore {

    override fun observeGroups(containerId: String): Flow<List<SavedGroup>> {
        require(containerId.isNotBlank())
        val content = combine(
            dao.observeQuestionCards(containerId),
            dao.observeSolutionPartsForChapter(containerId),
            dao.observeStimulusImagesForChapter(containerId),
        ) { cards, parts, images ->
            ContentRows(cards, parts, images.groupBy({ it.stimulusId }, { row ->
                QuestionStimulusImage(row.imageId, row.placement, row.position, row.width, row.height)
            }))
        }
        val questionMeta = combine(
            dao.observeQuestionBoardsForChapter(containerId),
            dao.observeQuestionCategoriesForChapter(containerId),
            dao.observePaperCategoryUsagesForChapter(containerId),
        ) { boards, categories, papers ->
            QuestionMeta(
                questionBoards = boards.groupBy { it.questionId },
                questionCategories = categories.groupBy { it.questionId },
                paperUsages = papers.groupBy { it.questionId },
            )
        }
        val stimulusMeta = combine(
            dao.observeStimulusBoardsForChapter(containerId),
            dao.observeStimuli(containerId),
        ) { boards, stimuli ->
            StimulusMeta(
                boards = boards.groupBy { it.stimulusId },
                references = stimuli.associate { it.stimulusId to it.referenceText },
            )
        }
        return combine(content, questionMeta, stimulusMeta) { rows, question, stimulus ->
            ChapterCqGroupMapper.map(
                rows = rows.cards,
                questionBoards = question.questionBoards,
                questionCategories = question.questionCategories,
                solutionParts = rows.solutionParts.groupBy { it.questionId },
                paperUsages = question.paperUsages,
                stimulusBoards = stimulus.boards,
                stimulusImages = rows.stimulusImages,
                stimulusReferences = stimulus.references,
            )
        }.flowOn(Dispatchers.Default)
    }

    override fun observeBoards(): Flow<List<BoardItem>> = sharedDao.observeBoards().map { rows -> rows.map(::toBoardItem) }

    override fun observeCategories(): Flow<List<CqCategory>> = dao.observeCategories().map { rows ->
        rows.map { CqCategory(it.categoryId, it.name, it.isArchived != 0L, it.description, it.color, it.icon, it.sortOrder) }
    }

    override fun observeQuestionTypes(): Flow<List<CqQuestionTypeOption>> = kotlinx.coroutines.flow.flowOf(
        CqLabel.entries.map { CqQuestionTypeOption(it.typeId, it.typeLabel, true, it.typeCode, it.sortOrder.toLong()) },
    )

    override suspend fun loadGroup(containerId: String, groupKey: String): SavedGroup? {
        if (containerId.isBlank()) return null
        val parsed = QuestionGroupKey.parse(groupKey) ?: return null
        val rows = when (parsed) {
            is QuestionGroupKey.Parsed.Single -> {
                val row = dao.questionCardForChapter(containerId, parsed.id) ?: return null
                if (row.stimulusId != null) return null
                listOf(row)
            }
            is QuestionGroupKey.Parsed.Stimulus -> {
                val grouped = dao.questionCardsForStimulusInChapter(containerId, parsed.id)
                if (grouped.isEmpty() || grouped.any { it.stimulusId != parsed.id }) return null
                grouped
            }
        }
        val questionIds = rows.map { it.questionId }
        val stimulusIds = rows.mapNotNull { it.stimulusId }.distinct()
        val questionBoards = dao.questionBoardsForQuestionIds(containerId, questionIds).groupBy { it.questionId }
        val questionCategories = dao.questionCategoriesForQuestionIds(containerId, questionIds).groupBy { it.questionId }
        val paperUsages = dao.paperCategoryUsagesForQuestionIds(containerId, questionIds).groupBy { it.questionId }
        val solutionParts = dao.solutionPartsForQuestionIds(containerId, questionIds).groupBy { it.questionId }
        val stimulusRows = if (stimulusIds.isEmpty()) emptyList() else dao.stimuliForIds(containerId, stimulusIds)
        if (stimulusRows.size != stimulusIds.size) return null
        val stimulusBoards = if (stimulusIds.isEmpty()) emptyMap() else dao.stimulusBoardsForIds(containerId, stimulusIds).groupBy { it.stimulusId }
        val stimulusImages = if (stimulusIds.isEmpty()) emptyMap() else dao.stimulusImagesForIds(containerId, stimulusIds).groupBy(
            { it.stimulusId },
            { QuestionStimulusImage(it.imageId, it.placement, it.position, it.width, it.height) },
        )
        val stimulusReferences = stimulusRows.associate { it.stimulusId to it.referenceText }
        return ChapterCqGroupMapper.map(
            rows = rows,
            questionBoards = questionBoards,
            questionCategories = questionCategories,
            solutionParts = solutionParts,
            paperUsages = paperUsages,
            stimulusBoards = stimulusBoards,
            stimulusImages = stimulusImages,
            stimulusReferences = stimulusReferences,
        ).firstOrNull()
    }

    override suspend fun deleteGroup(containerId: String, groupKey: String): Boolean {
        val ids = questionIdsForGroup(containerId, groupKey) ?: return false
        return deleteIds(containerId, ids)
    }

    override suspend fun deleteGroups(containerId: String, groupKeys: List<String>): Boolean {
        if (containerId.isBlank() || groupKeys.isEmpty() || groupKeys.distinct().size != groupKeys.size) return false
        val ids = ArrayList<String>()
        for (key in groupKeys) {
            val groupIds = questionIdsForGroup(containerId, key) ?: return false
            ids += groupIds
        }
        if (ids.isEmpty() || ids.distinct().size != ids.size) return false
        return deleteIds(containerId, ids)
    }

    private suspend fun questionIdsForGroup(chapterId: String, groupKey: String): List<String>? {
        if (chapterId.isBlank()) return null
        return when (val parsed = QuestionGroupKey.parse(groupKey) ?: return null) {
            is QuestionGroupKey.Parsed.Single -> {
                val row = dao.question(parsed.id) ?: return null
                if (row.chapterId != chapterId || row.stimulusId != null) null else listOf(row.questionId)
            }
            is QuestionGroupKey.Parsed.Stimulus -> {
                val ids = dao.questionIdsOfStimulusInChapter(parsed.id, chapterId)
                ids.takeIf { it.isNotEmpty() }
            }
        }
    }

    private suspend fun deleteIds(chapterId: String, ids: List<String>): Boolean = try {
        beforeWrite()
        dao.deleteQuestionBatchAndUnusedStimuli(ids, chapterId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    override suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult {
        val code = BoardRules.cleanCode(rawCode) ?: return AddBoardResult.BadCode
        val name = BoardRules.cleanName(rawName) ?: return AddBoardResult.BadName
        return addBoardChecked(code, name, compareByName = false)
    }

    override suspend fun addBoardByName(rawName: String): AddBoardResult {
        val name = BoardRules.customBoardName(rawName) ?: return AddBoardResult.BadName
        val code = BoardRules.customBoardCode(name) ?: return AddBoardResult.BadName
        return addBoardChecked(code, name, compareByName = true)
    }

    private suspend fun addBoardChecked(code: String, name: String, compareByName: Boolean): AddBoardResult {
        return try {
            val existing = sharedDao.observeBoards().first()
            when {
                existing.any { it.code.equals(code, ignoreCase = true) } -> AddBoardResult.CodeExists
                existing.any {
                    if (compareByName) BoardRules.boardMatchKey(it.displayName) == BoardRules.boardMatchKey(name) ||
                        BoardRules.boardMatchKey(it.code) == BoardRules.boardMatchKey(name)
                    else it.displayName.trim().equals(name, ignoreCase = true)
                } -> AddBoardResult.NameExists
                else -> {
                    beforeWrite()
                    val now = clock()
                    sharedDao.insertBoard(
                        BoardCatalogEntity(
                            boardId = "brd_${UUID.randomUUID()}", code = code, displayName = name, boardKind = "CUSTOM",
                            isArchived = 0L, sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0L) + 1L,
                            createdAt = now, updatedAt = now,
                        ),
                    )
                    val stored = sharedDao.observeBoards().first().firstOrNull { it.code == code }
                    if (stored != null && stored.displayName == name && stored.boardKind == "CUSTOM") {
                        AddBoardResult.Added(toBoardItem(stored))
                    } else {
                        AddBoardResult.Failed("read-back mismatch")
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AddBoardResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    private fun toBoardItem(row: BoardCatalogEntity) =
        BoardItem(row.code, row.displayName, row.boardKind == "CUSTOM", row.isArchived == 1L)

    private data class ContentRows(
        val cards: List<com.questionbank.app.data.local.dao.ChapterCqQuestionCardDb>,
        val solutionParts: List<com.questionbank.app.data.local.entity.ChapterCqSolutionPartsEntity>,
        val stimulusImages: Map<String, List<QuestionStimulusImage>>,
    )
    private data class QuestionMeta(
        val questionBoards: Map<String, List<com.questionbank.app.data.local.entity.ChapterCqQuestionBoardsEntity>>,
        val questionCategories: Map<String, List<com.questionbank.app.data.local.entity.ChapterCqQuestionCategoryLinksEntity>>,
        val paperUsages: Map<String, List<com.questionbank.app.data.local.dao.ChapterCqPaperCategoryUsageDb>>,
    )
    private data class StimulusMeta(
        val boards: Map<String, List<com.questionbank.app.data.local.entity.ChapterCqStimulusBoardsEntity>>,
        val references: Map<String, String>,
    )
}
