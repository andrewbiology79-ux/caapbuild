package com.questionbank.app.data.repository

import com.questionbank.app.perf.QbPerf
import com.questionbank.app.data.local.dao.ChapterCqDataDao
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.domain.repository.ChapterCqRepository
import com.questionbank.app.domain.repository.ChapterCqCardMetadata
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.hierarchy.EditResult
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.HierarchyImportResult
import com.questionbank.app.domain.hierarchy.JsonSubject
import com.questionbank.app.domain.hierarchy.JsonChapter
import com.questionbank.app.domain.hierarchy.HierarchyPlan
import com.questionbank.app.data.local.dao.DeleteOutcome
import com.questionbank.app.data.local.dao.HierarchyRowDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChapterCqRepositoryImpl(
    private val dao: ChapterCqDataDao,
    private val beforeWrite: suspend () -> Unit = {},
    private val withCascadeMediaJournal: suspend (suspend () -> List<String>, suspend () -> com.questionbank.app.data.local.dao.ChapterCqCascadeDeleted) -> Pair<com.questionbank.app.data.local.dao.ChapterCqCascadeDeleted, Int> = { _, commit -> commit() to 0 },
    private val afterContentsDeleted: suspend (List<String>) -> Unit = {},
) : ChapterCqRepository {
    override fun observeSubjects(): Flow<List<ChapterCqSubjectsEntity>> = dao.observeSubjects()
    override fun observeSubjectRows(): Flow<List<HierarchyRow>> = dao.observeSubjectRows().map { it.toHierarchyRows() }
    override fun observeChapters(subjectId: String): Flow<List<ChapterCqChaptersEntity>> = dao.observeChapters(subjectId)
    override suspend fun subjectIdForChapter(chapterId: String): String? = dao.subjectIdForChapter(chapterId)
    override fun observeChapterRows(subjectId: String): Flow<List<HierarchyRow>> = dao.observeChapterRows(subjectId).map { it.toHierarchyRows() }
    override fun observeStimuli(chapterId: String): Flow<List<ChapterCqStimuliEntity>> = dao.observeStimuli(chapterId)
    override fun observeCategories(): Flow<List<ChapterCqQuestionCategoriesEntity>> = dao.observeCategories()
    override fun observeQuestions(chapterId: String): Flow<List<ChapterCqQuestionsEntity>> = dao.observeQuestions(chapterId)
    override fun observeQuestionCards(chapterId: String) = dao.observeQuestionCards(chapterId)
    override suspend fun loadChapterCardMetadata(chapterId: String): ChapterCqCardMetadata {
        // Six bounded chapter-level queries replace per-question / per-stimulus N+1 reads in the workspace.
        val questionBoards = dao.questionBoardsForChapter(chapterId).groupBy { it.questionId }
        val solutions = dao.solutionPartsForChapter(chapterId).groupBy { it.questionId }
        val papers = dao.paperUsagesForChapter(chapterId).groupBy { it.questionId }
        val stimulusBoards = dao.stimulusBoardsForChapter(chapterId).groupBy { it.stimulusId }
        val stimulusImages = dao.stimulusImagesForChapter(chapterId).groupBy({ it.stimulusId }, { row ->
            QuestionStimulusImage(row.imageId, row.placement, row.position, row.width, row.height)
        })
        val references = dao.stimuliForChapter(chapterId).associate { it.stimulusId to it.referenceText }
        return ChapterCqCardMetadata(questionBoards, solutions, papers, stimulusBoards, stimulusImages, references)
    }
    override suspend fun loadQuestion(questionId: String): ChapterCqQuestionsEntity? = dao.question(questionId)
    override suspend fun deleteQuestion(questionId: String, chapterId: String): Boolean = try {
        beforeWrite()
        dao.deleteQuestionAndUnusedStimulus(questionId, chapterId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
    override suspend fun deleteQuestions(questionIds: List<String>, chapterId: String): Boolean = try {
        if (questionIds.isEmpty() || questionIds.distinct().size != questionIds.size) return false
        beforeWrite()
        dao.deleteQuestionBatchAndUnusedStimuli(questionIds, chapterId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    override suspend fun duplicateQuestion(questionId: String, chapterId: String): Boolean = try {
        val original = dao.question(questionId) ?: return false
        if (original.chapterId != chapterId) return false
        val now = System.currentTimeMillis()
        val newQuestionId = "ccq_${java.util.UUID.randomUUID()}"
        val originalStimulus = original.stimulusId?.let { dao.stimulus(it) }
        val newStimulusId = originalStimulus?.let { "ccs_${java.util.UUID.randomUUID()}" }
        val clonedStimulus = originalStimulus?.copy(stimulusId = newStimulusId!!, createdAt = now, updatedAt = now)
        val questionCopy = original.copy(questionId = newQuestionId, ftsId = 0L, stimulusId = newStimulusId, createdAt = now, updatedAt = now)
        val parts = dao.solutionParts(questionId).map { it.copy(partId = "ccsp_${java.util.UUID.randomUUID()}", questionId = newQuestionId, createdAt = now) }
        val boards = dao.questionBoards(questionId).map { it.copy(id = "ccqb_${java.util.UUID.randomUUID()}", questionId = newQuestionId) }
        val categories = dao.questionCategories(questionId).map { it.copy(questionId = newQuestionId, assignedAt = now) }
        com.questionbank.app.media.MediaSnapshotCoordinator.withMutation {
            beforeWrite()
            dao.saveQuestionWithStimulusBundle(
                question = questionCopy, stimulusRow = clonedStimulus, parts = parts, boards = boards, categories = categories,
                mustUpdateExisting = false, draftKey = "draft:chapter_cq:duplicate:$newQuestionId",
                sourceStimulusIdForClone = originalStimulus?.stimulusId,
                allowArchivedQuestionCategoryIds = categories.map { it.categoryId }.toSet(),
            )
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
    override suspend fun loadStimulus(stimulusId: String): ChapterCqStimuliEntity? = dao.stimulus(stimulusId)
    override suspend fun loadStimulusImages(stimulusId: String): List<ChapterCqStimulusImagesEntity> = dao.stimulusImages(stimulusId)
    override suspend fun loadStimulusBoards(stimulusId: String): List<ChapterCqStimulusBoardsEntity> = dao.stimulusBoards(stimulusId)
    override suspend fun loadSolutionParts(questionId: String): List<ChapterCqSolutionPartsEntity> = dao.solutionParts(questionId)
    override suspend fun loadQuestionBoards(questionId: String): List<ChapterCqQuestionBoardsEntity> = dao.questionBoards(questionId)
    override suspend fun loadQuestionCategories(questionId: String): List<ChapterCqQuestionCategoryLinksEntity> = dao.questionCategories(questionId)
    override suspend fun loadQuestionPaperUsages(questionId: String) = dao.paperUsagesForQuestion(questionId)
    override suspend fun addSubject(name: String): Boolean {
        val value = name.trim(); if (value.isBlank()) return false
        val now = System.currentTimeMillis(); beforeWrite()
        return try { dao.insertSubject(ChapterCqSubjectsEntity("cqs_${java.util.UUID.randomUUID()}", value, 999, now, now)); true } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
    }
    override suspend fun addChapter(subjectId: String, name: String): Boolean {
        val value = name.trim(); if (value.isBlank()) return false
        val now = System.currentTimeMillis(); beforeWrite()
        return try { dao.insertChapter(ChapterCqChaptersEntity("cqc_${java.util.UUID.randomUUID()}", subjectId, value, 999, now, now)); true } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
    }
    override suspend fun renameSubject(subjectId: String, name: String): Boolean {
        val value = name.trim(); if (value.isBlank()) return false
        beforeWrite(); return try { dao.renameSubject(subjectId, value, System.currentTimeMillis()) > 0 } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
    }
    override suspend fun renameChapter(chapterId: String, name: String): Boolean {
        val value = name.trim(); if (value.isBlank()) return false
        beforeWrite(); return try { dao.renameChapter(chapterId, value, System.currentTimeMillis()) > 0 } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
    }

    override suspend fun addSubjectItem(name: String): AddResult = checkedAdd(name) { value ->
        if (dao.countSubjectName(value) > 0) return@checkedAdd AddResult.Duplicate
        val now = System.currentTimeMillis()
        val id = "cqs_${java.util.UUID.randomUUID()}"
        beforeWrite()
        dao.insertSubject(ChapterCqSubjectsEntity(id, value, 999, now, now))
        AddResult.Added(id)
    }

    override suspend fun addChapterItem(subjectId: String, name: String): AddResult = checkedAdd(name) { value ->
        if (dao.countSubject(subjectId) == 0) return@checkedAdd AddResult.ParentMissing
        if (dao.countChapterName(subjectId, value) > 0) return@checkedAdd AddResult.Duplicate
        val now = System.currentTimeMillis()
        val id = "cqc_${java.util.UUID.randomUUID()}"
        beforeWrite()
        dao.insertChapter(ChapterCqChaptersEntity(id, subjectId, value, 999, now, now))
        AddResult.Added(id)
    }

    override suspend fun renameSubjectItem(subjectId: String, name: String): EditResult = checkedEdit(name) { value ->
        if (dao.countSubject(subjectId) == 0) return@checkedEdit EditResult.NotFound
        if (dao.countSubjectNameExcept(value, subjectId) > 0) return@checkedEdit EditResult.Duplicate
        beforeWrite()
        if (dao.renameSubject(subjectId, value, System.currentTimeMillis()) > 0) EditResult.Done else EditResult.NotFound
    }

    override suspend fun renameChapterItem(chapterId: String, name: String): EditResult = checkedEdit(name) { value ->
        val subjectId = dao.subjectIdForChapter(chapterId) ?: return@checkedEdit EditResult.NotFound
        if (dao.countChapterName(subjectId, value) > 0 && dao.countChapterNameExcept(subjectId, value, chapterId) > 0) return@checkedEdit EditResult.Duplicate
        beforeWrite()
        if (dao.renameChapter(chapterId, value, System.currentTimeMillis()) > 0) EditResult.Done else EditResult.NotFound
    }

    override suspend fun deleteSubjectItem(subjectId: String): EditResult = guardedDelete { dao.deleteSubjectIfEmpty(subjectId) }
    override suspend fun deleteChapterItem(chapterId: String): EditResult = try {
        beforeWrite()
        var outcome: DeleteOutcome? = null
        withCascadeMediaJournal(
            { dao.editorDraftJsonForChapter(chapterId).flatMap(::draftImageIds) + dao.stimulusImagesForChapter(chapterId).map { it.imageId } },
            {
                outcome = dao.deleteChapterIfEmpty(chapterId)
                val deleted = outcome == DeleteOutcome.Deleted
                com.questionbank.app.data.local.dao.ChapterCqCascadeDeleted(
                    counts = DeleteCounts(subjects = 0, chapters = if (deleted) 1 else 0, topics = 0, questions = 0),
                    imageIds = emptyList(),
                )
            },
        )
        when (val value = outcome ?: DeleteOutcome.NotFound) {
            DeleteOutcome.Deleted -> {
                try {
                    afterContentsDeleted(listOf(chapterId))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The database deletion is already committed; cleanup is best-effort and
                    // must not turn a successful delete into a false failure.
                }
                EditResult.Done
            }
            DeleteOutcome.NotFound -> EditResult.NotFound
            is DeleteOutcome.NotEmpty -> EditResult.NotEmpty(value.childCount, value.questionCount)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        EditResult.Failed(error.message ?: error.javaClass.simpleName)
    }
    override suspend fun reorderSubjectItems(orderedIds: List<String>): EditResult = guardedReorder { dao.reorderSubjects(orderedIds, System.currentTimeMillis()) }
    override suspend fun reorderChapterItems(subjectId: String, orderedIds: List<String>): EditResult = guardedReorder { dao.reorderChapters(subjectId, orderedIds, System.currentTimeMillis()) }

    override suspend fun importSubjectsFromJson(items: List<JsonSubject>): HierarchyImportResult {
        if (items.isEmpty()) return HierarchyImportResult.Failed("যোগ করার মতো বিষয় নেই।")
        val omittedTopics = items.sumOf { subject -> subject.chapters.sumOf { it.topics.size } }
        val chapterOnly = items.map { subject -> JsonSubject(subject.name, subject.chapters.map { chapter -> JsonChapter(chapter.name, emptyList()) }) }
        return try {
            beforeWrite()
            val plan = dao.importSubjects(chapterOnly, System.currentTimeMillis())
            val warnings = if (omittedTopics == 0) emptyList() else listOf(
                "টপিক Chapter CQ-তে নেই; JSON থেকে ${omittedTopics}টি টপিক বাদ দিয়ে শুধু বিষয় ও অধ্যায় যোগ করা হয়েছে।",
            )
            HierarchyImportResult.Done(plan, warnings)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            HierarchyImportResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    override suspend fun countSubjectContents(subjectIds: List<String>): DeleteCounts =
        if (subjectIds.isEmpty()) DeleteCounts(0, 0, 0, 0) else dao.countSubjectContents(subjectIds)

    override suspend fun deleteSubjectsWithContents(subjectIds: List<String>): CascadeDeleteResult {
        val ids = subjectIds.distinct()
        if (ids.isEmpty() || ids.any(String::isBlank)) return CascadeDeleteResult.NotFound
        val (deleted, removed) = try {
            beforeWrite()
            withCascadeMediaJournal(
                {
                    ids.chunked(com.questionbank.app.data.local.dao.CHAPTER_CQ_SUBJECT_CASCADE_CHUNK_SIZE).flatMap { chunk ->
                        dao.imageIdsInSubjects(chunk) + dao.editorDraftJsonInSubjects(chunk).flatMap(::draftImageIds)
                    }.distinct()
                },
                { dao.deleteSubjectsWithContents(ids) },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return CascadeDeleteResult.Failed(error.message ?: error.javaClass.simpleName)
        }
        if (deleted.counts.subjects == 0) return CascadeDeleteResult.NotFound
        try { afterContentsDeleted(deleted.deletedChapterIds) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* selection is pruned again when the list resumes */ }
        return CascadeDeleteResult.Done(deleted.counts, removed)
    }

    private fun draftImageIds(raw: String): List<String> {
        val draft = runCatching {
            com.questionbank.app.domain.editor.EditorSessionDraftCodec.decode(raw)
        }.getOrNull()?.takeIf {
            it.scope == com.questionbank.app.domain.editor.EditorScope.CHAPTER_CQ
        } ?: return emptyList()
        return buildList {
            draft.stimulus.images.forEach { image -> image.imageId.takeIf(String::isNotBlank)?.let(::add) }
            draft.questionBlocks.flatMap { it.solutionParts }.forEach { part ->
                part.imageId?.takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private fun List<HierarchyRowDb>.toHierarchyRows(): List<HierarchyRow> = map {
        HierarchyRow(it.id, it.name, it.childCount, it.questionCount)
    }

    private suspend fun checkedAdd(raw: String, block: suspend (String) -> AddResult): AddResult {
        val name = HierarchyName.clean(raw)
        if (name.isEmpty()) return AddResult.Blank
        if (name.length > HierarchyName.MAX_LENGTH) return AddResult.TooLong
        return try { block(name) } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) {
            AddResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    private suspend fun checkedEdit(raw: String, block: suspend (String) -> EditResult): EditResult {
        val name = HierarchyName.clean(raw)
        if (name.isEmpty()) return EditResult.Blank
        if (name.length > HierarchyName.MAX_LENGTH) return EditResult.TooLong
        return try { block(name) } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) {
            EditResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    private suspend fun guardedDelete(block: suspend () -> DeleteOutcome): EditResult = try {
        beforeWrite()
        when (val value = block()) {
            DeleteOutcome.Deleted -> EditResult.Done
            DeleteOutcome.NotFound -> EditResult.NotFound
            is DeleteOutcome.NotEmpty -> EditResult.NotEmpty(value.childCount, value.questionCount)
        }
    } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) {
        EditResult.Failed(error.message ?: error.javaClass.simpleName)
    }

    private suspend fun guardedReorder(block: suspend () -> Boolean): EditResult = try {
        beforeWrite()
        if (block()) EditResult.Done else EditResult.NotFound
    } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) {
        EditResult.Failed(error.message ?: error.javaClass.simpleName)
    }
    override suspend fun saveQuestionWithStimulus(
        question: ChapterCqQuestionsEntity, stimulus: ChapterCqStimuliEntity?, solutionParts: List<ChapterCqSolutionPartsEntity>,
        boards: List<ChapterCqQuestionBoardsEntity>, categories: List<ChapterCqQuestionCategoryLinksEntity>,
        stimulusImages: List<ChapterCqStimulusImagesEntity>?, mustUpdateExisting: Boolean, draftOwnerId: String,
    ): Boolean {
        // The DAO owns the whole Room transaction, including all validation and read-back checks.
        // Do not perform a second post-commit read-back here: a late mismatch could otherwise report
        // failure after the write had already committed and could not be rolled back.
        return try {
            val command = com.questionbank.app.domain.editor.EditorSaveCommand.chapterCqBundle(
                question, stimulus, solutionParts, boards, categories, stimulusImages, mustUpdateExisting, draftOwnerId,
            )
            com.questionbank.app.media.MediaSnapshotCoordinator.withMutation {
                beforeWrite()
                dao.saveQuestionWithStimulusBundle(
                    command.question, command.stimulus, command.solutionParts, command.boards, command.categories,
                    mustUpdateExisting = command.mustUpdateExisting,
                    draftKey = "draft:chapter_cq:editor:${command.draftOwnerId}",
                    stimulusImageRows = command.stimulusImages,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }
    override suspend fun saveQuestion(
        question: ChapterCqQuestionsEntity,
        solutionParts: List<ChapterCqSolutionPartsEntity>,
        boards: List<ChapterCqQuestionBoardsEntity>,
        categories: List<ChapterCqQuestionCategoryLinksEntity>,
    ): Boolean {
        return com.questionbank.app.media.MediaSnapshotCoordinator.withMutation {
            beforeWrite()
            dao.saveQuestionBundle(question, solutionParts, boards, categories)
        }
    }
    override suspend fun isDuplicate(chapterId: String, questionText: String, excludeQuestionId: String?): Boolean =
        if (excludeQuestionId == null) dao.countDuplicateQuestion(chapterId, questionText.trim()) > 0
        else dao.countDuplicateQuestionExcept(chapterId, questionText.trim(), excludeQuestionId) > 0
    override suspend fun replaceBoards(questionId: String, rows: List<ChapterCqQuestionBoardsEntity>) { beforeWrite(); dao.replaceQuestionBoards(questionId, rows) }
    override suspend fun replaceCategories(questionId: String, rows: List<ChapterCqQuestionCategoryLinksEntity>) { beforeWrite(); dao.replaceQuestionCategories(questionId, rows) }
    override suspend fun replaceSolutionParts(questionId: String, rows: List<ChapterCqSolutionPartsEntity>) {
        // Replacing IMAGE solution blocks changes the set of persisted image references.
        // Serialize with ImagePipeline delete/import/draft operations so a concurrent cleanup
        // cannot remove an image between the reference update and metadata verification.
        com.questionbank.app.media.MediaSnapshotCoordinator.withMutation {
            beforeWrite()
            dao.replaceSolutionParts(questionId, rows)
        }
    }
}
