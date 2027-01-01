package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.dao.ChapterCqDataDao
import com.questionbank.app.data.local.dao.NewConceptCopy
import com.questionbank.app.data.local.dao.NewConceptPartCopy
import com.questionbank.app.data.local.dao.GroupInsertResult
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.ConceptSaveOutcome
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.ImportConceptDraft
import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqQuestionSearchStore
import com.questionbank.app.domain.cq.CqQuestionEditorStore
import com.questionbank.app.domain.cq.CqStimulusCategoryStore
import com.questionbank.app.domain.cq.CqQuestionClipboardStore
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardsInput
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionRules
import com.questionbank.app.domain.question.QuestionEditRules
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.UpdateResult
import com.questionbank.app.domain.question.RatingsInput
import com.questionbank.app.domain.question.QuestionSolutionPart
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.data.local.dao.ChapterCqQuestionWriteBundle
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.QuestionSearchRules
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Chapter-only read/delete implementation for the shared CqQuestionStore port. */
class ChapterCqQuestionStoreImpl(
    private val dao: ChapterCqDataDao,
    private val sharedDao: SharedDataDao,
    private val ftsMatch: suspend (chapterId: String, match: String) -> List<String>,
    private val beforeWrite: suspend () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val withImageCleanup: suspend (suspend () -> List<String>, suspend () -> Boolean) -> Pair<Boolean, Int> = { collect, commit -> collect(); commit() to 0 },
) : CqQuestionSearchStore, CqStimulusCategoryStore, CqQuestionEditorStore, CqQuestionClipboardStore, CqImportConceptSaver {

    private class ImportTrace { var written: GroupInsertResult.Written? = null }

    /** Plan ফ৪-খ: the folder import's door (card + concept in one transaction). [SaveResult.Failed] = nothing was written. */
    override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome {
        val copy = concept?.takeIf { it.parts.isNotEmpty() }?.let { draft ->
            NewConceptCopy(
                conceptId = newId("${CqScopeSpec.CHAPTER_CQ}_concept"),
                categoryId = null,
                parts = draft.parts.map { part ->
                    val image = part.kind == ConceptPartKind.IMAGE
                    NewConceptPartCopy(
                        newId("${CqScopeSpec.CHAPTER_CQ}_conceptp"), part.kind.name,
                        if (image) null else part.text, if (image) part.imageId else null,
                    )
                },
            )
        }
        val trace = ImportTrace()
        val result = loggedWrite("saveWithConcept(import)", "chapter=${input.topicId} questions=${input.subQuestions.size}") {
            saveGroupInternal(input.topicId, input, emptySet(), emptySet(), copy, trace)
        }
        val written = trace.written
        val fate = when {
            result !is SaveResult.Saved || concept == null || copy == null -> ConceptWrite.None
            written == null -> ConceptWrite.Skipped("কনসেপ্ট লেখার ফল জানা যায়নি")
            written.conceptSkipped != null -> ConceptWrite.Skipped(written.conceptSkipped)
            else -> ConceptWrite.Written(written.conceptParts, concept.imageCount)
        }
        return ConceptSaveOutcome(result, fate)
    }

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
            dao.observeStimulusCategoriesForChapter(containerId),
        ) { boards, stimuli, categories ->
            StimulusMeta(
                boards = boards.groupBy { it.stimulusId },
                references = stimuli.associate { it.stimulusId to it.referenceText },
                categories = categories.groupBy({ it.stimulusId }, { it.categoryId }),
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
                stimulusCategories = stimulus.categories,
            )
        }.flowOn(Dispatchers.Default)
    }

    override fun observeBoards(): Flow<List<BoardItem>> = sharedDao.observeBoards().map { rows -> rows.map(::toBoardItem) }

    override fun observeCategories(): Flow<List<CqCategory>> = dao.observeCategories().map { rows ->
        rows.map { CqCategory(it.categoryId, it.name, it.isArchived != 0L, it.description, it.color, it.icon, it.sortOrder) }
    }

    override fun observeQuestionTypes(): Flow<List<CqQuestionTypeOption>> = sharedDao.observeQuestionTypeCatalog()
        .map { rows -> ChapterCqQuestionTypeCatalog.merge(rows) }
        .catch { error ->
            if (error is CancellationException) throw error
            com.questionbank.app.ActivityLog.error("DB-FAIL", "chapter observeQuestionTypes failed, using fixed names: ${error.javaClass.simpleName}", error)
            emit(ChapterCqQuestionTypeCatalog.fixedOptions())
        }

    override suspend fun loadGroup(containerId: String, groupKey: String): SavedGroup? {
        if (containerId.isBlank()) return null
        val parsed = QuestionGroupKey.parse(groupKey) ?: return null
        val rows = when (parsed) {
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> return null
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
        if (stimulusIds.isNotEmpty() && !dao.stimulusGroupsBelongToChapter(containerId, stimulusIds)) return null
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
        val stimulusCategories = if (stimulusIds.isEmpty()) emptyMap() else
            dao.stimulusCategoryLinksForIds(stimulusIds).groupBy({ it.stimulusId }, { it.categoryId })
        return ChapterCqGroupMapper.map(
            rows = rows,
            questionBoards = questionBoards,
            questionCategories = questionCategories,
            solutionParts = solutionParts,
            paperUsages = paperUsages,
            stimulusBoards = stimulusBoards,
            stimulusImages = stimulusImages,
            stimulusReferences = stimulusReferences,
            stimulusCategories = stimulusCategories,
        ).firstOrNull()
    }

    override suspend fun search(
        containerId: String,
        rawQuery: String,
        filter: BoardFilter?,
        sourceGroups: List<SavedGroup>?,
    ): SearchOutcome {
        if (containerId.isBlank()) return SearchOutcome.Failed("Chapter ID is required")
        val activeFilter = filter?.takeIf { !it.isEmpty }
        val tokens = QuestionSearchRules.tokens(rawQuery)
        if (tokens.isEmpty() && (rawQuery.isNotBlank() || activeFilter == null)) return SearchOutcome.NoTerms
        return try {
            val groups = sourceGroups ?: observeGroups(containerId).first()
            val found = if (tokens.isEmpty()) {
                QuestionSearchRules.filterByBoards(groups, null, emptySet(), activeFilter!!)
            } else {
                val match = QuestionSearchRules.ftsQuery(tokens)
                val ftsIds = match?.let { ftsMatch(containerId, it).toSet() }
                val matchedQuestions = groups.asSequence()
                    .flatMap { it.subQuestions.asSequence() }
                    .filter { (ftsIds == null || it.id in ftsIds) && QuestionSearchRules.hashWordsMatch(it.text, it.shortAnswer, tokens) }
                    .map { it.id }
                    .toSet()
                val matchedStimuli = groups.asSequence()
                    .filter { it.stimulusId != null && QuestionSearchRules.containsAll(it.stimulusText, tokens) }
                    .mapNotNull { it.stimulusId }
                    .toSet()
                if (activeFilter == null) QuestionSearchRules.filter(groups, matchedQuestions, matchedStimuli)
                else QuestionSearchRules.filterByBoards(groups, matchedQuestions, matchedStimuli, activeFilter)
            }
            SearchOutcome.Found(found)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            SearchOutcome.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    override suspend fun saveGroup(containerId: String, input: QuestionGroupInput): SaveResult =
        loggedWrite("saveGroup(create)", "chapter=$containerId questions=${input.subQuestions.size}") {
            // Ordinary editor/import saves cannot opt into archived-category preservation.
            saveGroupInternal(containerId, input, emptySet(), emptySet())
        }

    /** Only copyGroupToContainer may provide allowlists, derived from the persisted source card. */
    private suspend fun saveGroupInternal(
        containerId: String,
        input: QuestionGroupInput,
        allowArchivedQuestionCategoryIds: Set<String>,
        allowArchivedStimulusCategoryIds: Set<String>,
        conceptCopy: NewConceptCopy? = null,
        trace: ImportTrace? = null,
    ): SaveResult {
        if (containerId.isBlank() || dao.chapterExists(containerId) != 1) return SaveResult.TopicMissing
        val snapshot = input.copy(topicId = containerId)
        val checked = when (val value = QuestionRules.check(snapshot)) {
            QuestionRules.Checked.Empty -> return SaveResult.Empty
            is QuestionRules.Checked.MissingText -> return SaveResult.MissingQuestionText(value.label)
            is QuestionRules.Checked.TooLong -> return SaveResult.TooLong(value.field)
            QuestionRules.Checked.BadRating -> return SaveResult.Failed("রেটিং ১ থেকে ৫-এর মধ্যে হতে হবে")
            QuestionRules.Checked.BadBoard -> return SaveResult.Failed("বোর্ড বা সাল ঠিক নেই")
            QuestionRules.Checked.BadCategories -> return SaveResult.Failed("ক্যাটাগরি আইডি সঠিক নয়")
            is QuestionRules.Checked.Ok -> value
        }
        if (checked.items.map { it.label }.distinct().size != checked.items.size) return SaveResult.Failed("একই label একাধিকবার দেওয়া হয়েছে")
        val hasStimulus = checked.stimulusText.isNotBlank() || checked.referenceText.isNotBlank() || snapshot.stimulusImages.isNotEmpty()
        if (!hasStimulus && (snapshot.stimulusCategoryIds.isNotEmpty() || checked.stimulusBoards.isNotEmpty())) {
            return SaveResult.Failed("উদ্দীপক ছাড়া উদ্দীপকের বোর্ড/ক্যাটাগরি রাখা যাবে না")
        }
        val boardCatalog = sharedDao.observeBoards().first().associateBy { it.code }
        val preservedArchived = snapshot.allowArchivedBoardCodes
        val allTags = checked.stimulusBoards + checked.boards.values.flatten()
        val invalidBoard = allTags.firstOrNull { tag ->
            val board = boardCatalog[tag.boardCode]
            board == null || (board.isArchived != 0L && tag.boardCode !in preservedArchived)
        }
        if (invalidBoard != null) return SaveResult.Failed("অজানা বা নিষ্ক্রিয় বোর্ড: ${invalidBoard.boardCode}")
        if (snapshot.stimulusCategoryIds.any {
                dao.activeChapterCategory(it) != 1 &&
                    (it !in allowArchivedStimulusCategoryIds || dao.chapterCategoryExists(it) != 1)
            }) return SaveResult.Failed("উদ্দীপকের কোনো ক্যাটাগরি আর সক্রিয় নেই")
        if (checked.categories.values.flatten().any {
                dao.activeChapterCategory(it) != 1 &&
                    (it !in allowArchivedQuestionCategoryIds || dao.chapterCategoryExists(it) != 1)
            }) return SaveResult.Failed("প্রশ্নের কোনো ক্যাটাগরি আর সক্রিয় নেই")
        val allImageIds = snapshot.stimulusImages.map { it.imageId } + snapshot.solutionPartsByLabel.values.flatten().filter { it.partType == "IMAGE" }.mapNotNull { it.imageId }
        if (allImageIds.any { it.isBlank() || dao.imageExists(it) != 1 }) return SaveResult.Failed("ছবির তথ্য পাওয়া যায়নি; ছবিটি আবার যোগ করুন")
        return try {
            val now = clock()
            val stimulusId = if (hasStimulus) newId("ccs") else null
            val stimulusRow = stimulusId?.let {
                ChapterCqStimuliEntity(it, containerId, checked.stimulusText, checked.stimulusRating?.toLong(), checked.referenceText, now, now)
            }
            val stimulusBoardRows = checked.stimulusBoards.mapIndexed { index, tag ->
                ChapterCqStimulusBoardsEntity(newId("ccsb"), stimulusId!!, tag.boardCode, tag.year.toLong(), index.toLong())
            }
            val stimulusImageRows = snapshot.stimulusImages.mapIndexed { index, row ->
                ChapterCqStimulusImagesEntity(stimulusId!!, row.imageId, index.toLong(), row.placement)
            }
            val stimulusCategoryIds = if (stimulusId == null) emptyList() else snapshot.stimulusCategoryIds.distinct()
            // Row IDs and sort order are assigned by saveChapterGroup inside its transaction.
            // Reading the next order here would race with another concurrent save.
            val bundles = checked.items.map { item ->
                val questionId = newId("ccq")
                val rating = checked.ratings[item.label]?.toLong()
                val question = ChapterCqQuestionsEntity(
                    questionId = questionId,
                    // The DAO allocates FTS ids inside saveChapterGroup's Room transaction.
                    ftsId = 0L,
                    stimulusId = stimulusId,
                    chapterId = containerId,
                    subquestionLabel = item.label.letter,
                    marks = item.marks,
                    questionText = item.text,
                    shortAnswer = item.shortAnswer,
                    rating = rating,
                    sortOrder = 0L,
                    createdAt = now,
                    updatedAt = now,
                )
                val orderedParts = snapshot.solutionPartsByLabel[item.label]
                    ?: item.solutionParts.mapIndexed { index, text -> QuestionSolutionPart(newId("ccsp"), "TEXT", index.toLong(), textContent = text) }
                if (orderedParts.map { it.position }.distinct().size != orderedParts.size || orderedParts.any { it.partType !in setOf("TEXT", "IMAGE") }) {
                    return SaveResult.Failed("সমাধানের ক্রম বা ধরন সঠিক নয়")
                }
                // The folder import names its parts "import:<n>:<label>:<position>", the same for every file, so a second import would
                // hit the primary key. Like the Type CQ door, a blank or already used id is replaced by a fresh one (plan ফ৬).
                val parts = orderedParts.sortedBy { it.position }.mapIndexed { index, part ->
                    val partId = if (part.partId.isBlank() || dao.ownerOfPart(part.partId) != null) newId("ccsp") else part.partId
                    ChapterCqSolutionPartsEntity(partId, questionId, index.toLong(), part.partType,
                        part.textContent, part.imageId, now)
                }
                val boardRows = checked.boards[item.label].orEmpty().mapIndexed { index, tag ->
                    ChapterCqQuestionBoardsEntity(newId("ccqb"), questionId, tag.boardCode, tag.year.toLong(), index.toLong())
                }
                val categoryRows = checked.categories[item.label].orEmpty().distinct().mapIndexed { index, id ->
                    ChapterCqQuestionCategoryLinksEntity(questionId, id, now + index)
                }
                ChapterCqQuestionWriteBundle(question, parts, boardRows, categoryRows)
            }
            val draftKey = snapshot.editorDraftKey
            val (saved, _) = withImageCleanup(
                { if (draftKey == null) emptyList() else draftImageIds(sharedDao.metadata(draftKey)).toList() },
                {
                    beforeWrite()
                    if (trace != null) {
                        // The import never carries an editor draft or archived allowlists.
                        val outcome = dao.saveChapterGroupForImport(
                            containerId, stimulusRow, stimulusBoardRows, stimulusImageRows, stimulusCategoryIds, bundles, draftKey, conceptCopy,
                        )
                        trace.written = outcome as? GroupInsertResult.Written
                        trace.written != null
                    } else dao.saveChapterGroup(
                        chapterId = containerId,
                        stimulusRow = stimulusRow,
                        stimulusBoards = stimulusBoardRows,
                        stimulusImages = stimulusImageRows,
                        stimulusCategoryIds = stimulusCategoryIds,
                        questionRows = bundles,
                        draftKey = draftKey,
                        allowArchivedBoardCodes = preservedArchived,
                        allowArchivedQuestionCategoryIds = allowArchivedQuestionCategoryIds,
                        allowArchivedStimulusCategoryIds = allowArchivedStimulusCategoryIds,
                        conceptCopy = conceptCopy,
                    )
                },
            )
            if (saved) SaveResult.Saved(stimulusId, bundles.map { it.question.questionId })
            else SaveResult.Failed("Chapter Wise CQ কার্ড সংরক্ষণ যাচাইয়ে ব্যর্থ হয়েছে")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            SaveResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    override suspend fun updateGroup(containerId: String, input: GroupEditInput): UpdateResult =
        loggedWrite("updateGroup(edit)", "chapter=$containerId group=${input.groupKey}") { updateGroupInternal(containerId, input) }

    private suspend fun updateGroupInternal(containerId: String, input: GroupEditInput): UpdateResult {
        if (containerId.isBlank() || dao.chapterExists(containerId) != 1) return UpdateResult.GroupMissing
        val snapshot = input.copy(topicId = containerId)
        val original = loadGroup(containerId, snapshot.groupKey) ?: return UpdateResult.GroupMissing
        val checked = when (val value = QuestionEditRules.check(original, snapshot)) {
            QuestionEditRules.Checked.NoChange -> return UpdateResult.NoChange
            QuestionEditRules.Checked.BlankedStimulus -> return UpdateResult.BlankedStimulus
            is QuestionEditRules.Checked.BlankedQuestion -> return UpdateResult.BlankedQuestion(value.label)
            is QuestionEditRules.Checked.MissingText -> return UpdateResult.MissingQuestionText(value.label)
            is QuestionEditRules.Checked.TooLong -> return UpdateResult.TooLong(value.field)
            QuestionEditRules.Checked.BadRating -> return UpdateResult.Failed("রেটিং ১ থেকে ৫-এর মধ্যে হতে হবে")
            QuestionEditRules.Checked.BadBoard -> return UpdateResult.Failed("বোর্ড বা সাল ঠিক নেই")
            QuestionEditRules.Checked.BadCategories -> return UpdateResult.Failed("ক্যাটাগরি আইডি সঠিক নয়")
            QuestionEditRules.Checked.BadDeletion -> return UpdateResult.Failed("মুছে ফেলা প্রশ্নটি এই কার্ডের অংশ নয় অথবা কার্ড খালি হয়ে যাবে")
            is QuestionEditRules.Checked.Ok -> value
        }
        return try {
            if (QuestionGroupKey.parse(snapshot.groupKey) == null) return UpdateResult.GroupMissing
            val wantedTags = checked.stimulusBoards?.tags.orEmpty() +
                checked.boardUpdates.flatMap { it.change.tags } + checked.addBoards.values.flatten()
            val unknownBoard = wantedTags.firstOrNull { sharedDao.boardCodeExists(it.boardCode) == 0 }
            if (unknownBoard != null) return UpdateResult.Failed("অজানা বোর্ড: ${unknownBoard.boardCode}")
            val expectedIds = original.subQuestions.map { it.id }
            val existingRows = expectedIds.associateWith { dao.question(it) ?: return UpdateResult.GroupMissing }
            val now = clock()
            val textChanges = checked.updates.associateBy { it.questionId }
            val ratingChanges = checked.ratingUpdates.associate { it.questionId to it.change.value }
            val boardChanges = checked.boardUpdates.associate { it.questionId to it.change.tags }
            val metaChanges = checked.metadataUpdates.associateBy { it.questionId }
            val solutionChanges = checked.solutionUpdates.associate { it.questionId to it.parts }
            val categoryChanges = checked.categoryUpdates.associate { it.questionId to it.categoryIds }
            val addByLabel = checked.adds.associateBy { it.label }
            val bundles = ArrayList<ChapterCqQuestionWriteBundle>()
            for (sub in original.subQuestions) {
                if (sub.id in checked.deletes) continue
                val old = existingRows.getValue(sub.id)
                val textUpdate = textChanges[sub.id]
                val meta = metaChanges[sub.id]
                val label = sub.label ?: return UpdateResult.Failed("অজানা প্রশ্ন label সম্পাদনা করা যাবে না")
                val row = old.copy(
                    questionText = textUpdate?.text ?: old.questionText,
                    shortAnswer = textUpdate?.answer ?: old.shortAnswer,
                    marks = meta?.marks ?: old.marks,
                    rating = if (sub.id in ratingChanges) ratingChanges[sub.id]?.toLong() else old.rating,
                    updatedAt = now,
                )
                val oldParts = dao.solutionParts(sub.id)
                val ordered = snapshot.solutionPartsByLabel?.get(label)
                val textOnly = solutionChanges[sub.id]
                val parts = when {
                    ordered != null -> ordered.sortedBy { it.position }.mapIndexed { index, part ->
                        ChapterCqSolutionPartsEntity(part.partId, sub.id, index.toLong(), part.partType, part.textContent, part.imageId, now)
                    }
                    textOnly != null -> textOnly.mapIndexed { index, text ->
                        ChapterCqSolutionPartsEntity(newId("ccsp"), sub.id, index.toLong(), "TEXT", text, null, now)
                    }
                    else -> oldParts
                }
                val boards = (boardChanges[sub.id]?.mapIndexed { index, tag ->
                    ChapterCqQuestionBoardsEntity(newId("ccqb"), sub.id, tag.boardCode, tag.year.toLong(), index.toLong())
                } ?: dao.questionBoards(sub.id))
                val categories = (categoryChanges[sub.id]?.map { ChapterCqQuestionCategoryLinksEntity(sub.id, it, now) }
                    ?: dao.questionCategories(sub.id))
                bundles += ChapterCqQuestionWriteBundle(row, parts, boards, categories)
            }
            for ((label, add) in addByLabel) {
                val qid = newId("ccq")
                val groupSortOrder = original.subQuestions.minOfOrNull { existingRows.getValue(it.id).sortOrder } ?: 0L
                val row = ChapterCqQuestionsEntity(qid, 0L, original.stimulusId, containerId, label.letter,
                    add.marks, add.text, add.shortAnswer, checked.addRatings[label]?.toLong(), groupSortOrder, now, now)
                val ordered = snapshot.solutionPartsByLabel?.get(label)
                    ?: add.solutionParts.mapIndexed { index, text -> QuestionSolutionPart(newId("ccsp"), "TEXT", index.toLong(), textContent = text) }
                val parts = ordered.sortedBy { it.position }.mapIndexed { index, part ->
                    ChapterCqSolutionPartsEntity(part.partId, qid, index.toLong(), part.partType, part.textContent, part.imageId, now)
                }
                val boards = (checked.addBoards[label].orEmpty()).mapIndexed { index, tag ->
                    ChapterCqQuestionBoardsEntity(newId("ccqb"), qid, tag.boardCode, tag.year.toLong(), index.toLong())
                }
                val categories = checked.addCategories[label].orEmpty().map { ChapterCqQuestionCategoryLinksEntity(qid, it, now) }
                bundles += ChapterCqQuestionWriteBundle(row, parts, boards, categories)
            }
            val stimulusId = original.stimulusId
            val stimulusRow = if (stimulusId == null) null else {
                val old = dao.stimulus(stimulusId) ?: return UpdateResult.GroupMissing
                old.copy(
                    stimulusText = checked.stimulusText ?: old.stimulusText,
                    referenceText = checked.referenceText ?: old.referenceText,
                    rating = if (checked.stimulusRating != null) checked.stimulusRating.value?.toLong() else old.rating,
                    updatedAt = now,
                )
            }
            val stimulusBoards = if (checked.stimulusBoards != null) checked.stimulusBoards.tags.mapIndexed { index, tag ->
                ChapterCqStimulusBoardsEntity(newId("ccsb"), stimulusId!!, tag.boardCode, tag.year.toLong(), index.toLong())
            } else null
            val stimulusImages = snapshot.stimulusImages?.mapIndexed { index, item ->
                ChapterCqStimulusImagesEntity(stimulusId ?: return UpdateResult.Failed("এই কার্ডে উদ্দীপক নেই"), item.imageId, index.toLong(), item.placement)
            }
            val ownerId = com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER.editDraftOwnerId(snapshot.groupKey)
            val draftKey = com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER.editorDraftKey(ownerId)
            val actualDraftKey = snapshot.editorDraftKey ?: draftKey
            val parsedGroup = QuestionGroupKey.parse(snapshot.groupKey) ?: return UpdateResult.GroupMissing
            val singleIds = (parsedGroup as? QuestionGroupKey.Parsed.Single)?.let { listOf(it.id) }.orEmpty()
            val stimulusIds = (parsedGroup as? QuestionGroupKey.Parsed.Stimulus)?.let { listOf(it.id) }.orEmpty()
            val (saved, _) = withImageCleanup(
                {
                    dao.imageIdsForQuestionGroupsInChapter(containerId, singleIds, stimulusIds) +
                        draftImageIds(sharedDao.metadata(actualDraftKey)).toList()
                },
                {
                    beforeWrite()
                    dao.updateChapterGroup(
                        chapterId = containerId,
                        groupKey = snapshot.groupKey,
                        expectedQuestionIds = expectedIds,
                        stimulusRow = stimulusRow,
                        stimulusBoards = stimulusBoards,
                        stimulusImages = stimulusImages,
                        stimulusCategoryIds = checked.stimulusCategoryIds,
                        questionRows = bundles,
                        deleteQuestionIds = checked.deletes,
                        draftKey = actualDraftKey,
                    )
                },
            )
            if (saved) UpdateResult.Updated
            else explainUpdateRefusal(
                chapterId = containerId,
                stimulusId = original.stimulusId,
                stimulusImageIds = snapshot.stimulusImages.orEmpty().map { it.imageId },
                solutionImageIds = snapshot.solutionPartsByLabel.orEmpty().values.flatten().filter { it.partType == "IMAGE" }.map { it.imageId },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            UpdateResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    /**
     * G23: the DAO answers only true/false. Type CQ names the reason when a write is refused; this does the same for a
     * Chapter, using read-only checks run after the refusal (nothing was written). The last branch is the old generic text.
     */
    private suspend fun explainUpdateRefusal(
        chapterId: String,
        stimulusId: String?,
        stimulusImageIds: List<String>,
        solutionImageIds: List<String?>,
    ): UpdateResult = try {
        when {
            dao.chapterExists(chapterId) != 1 -> UpdateResult.GroupMissing
            stimulusId != null && dao.stimulusBelongsToChapter(stimulusId, chapterId) != 1 -> UpdateResult.GroupMissing
            stimulusImageIds.any { dao.imageExists(it) != 1 } ->
                UpdateResult.Failed("উদ্দীপকের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            solutionImageIds.any { it.isNullOrBlank() || dao.imageExists(it) != 1 } ->
                UpdateResult.Failed("সমাধানের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            else -> UpdateResult.Failed("কার্ডের বর্তমান ডেটা বদলে গেছে বা সংরক্ষণ যাচাই ব্যর্থ হয়েছে")
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        UpdateResult.Failed("সংরক্ষণ প্রত্যাখ্যাত হয়েছে, কিন্তু কারণ যাচাই করা যায়নি")
    }

    override suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean =
        try {
            loggedWrite("placeCards", "chapter=$containerId anchor=$anchorKey after=$after moved=${movedKeys.size}") {
                beforeWrite()
                dao.placeCards(containerId, movedKeys, anchorKey, after)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    override suspend fun duplicateGroup(containerId: String, groupKey: String): SaveResult =
        copyGroupToContainer(containerId, groupKey, containerId)

    override suspend fun copyGroupToContainer(sourceContainerId: String, groupKey: String, targetContainerId: String): SaveResult =
        loggedWrite("copyGroup", "from=$sourceContainerId group=$groupKey to=$targetContainerId") {
            copyGroupToContainerInternal(sourceContainerId, groupKey, targetContainerId)
        }

    private suspend fun copyGroupToContainerInternal(sourceContainerId: String, groupKey: String, targetContainerId: String): SaveResult {
        if (sourceContainerId.isBlank() || targetContainerId.isBlank()) return SaveResult.TopicMissing
        val group = loadGroup(sourceContainerId, groupKey) ?: return SaveResult.Failed("উৎস কার্ড পাওয়া যায়নি")
        val blocks = group.subQuestions.map { sub ->
            val label = sub.label ?: return SaveResult.Failed("কার্ডে অজানা label রয়েছে")
            SubQuestionInput(
                label = label,
                text = sub.text,
                shortAnswer = sub.shortAnswer,
                questionTypeId = label.typeId,
                marks = sub.marks,
                solutionParts = sub.solutionParts,
            )
        }
        val solutionParts = group.subQuestions.associate { sub ->
            val label = sub.label ?: return SaveResult.Failed("কার্ডে অজানা label রয়েছে")
            val parts = sub.orderedSolutionParts.ifEmpty {
                sub.solutionParts.mapIndexed { index, text -> QuestionSolutionPart("", "TEXT", index.toLong(), textContent = text) }
            }
            label to parts.mapIndexed { index, part ->
                part.copy(partId = newId("ccsp"), position = index.toLong())
            }
        }
        val input = QuestionGroupInput(
            topicId = targetContainerId,
            stimulusText = group.stimulusText,
            subQuestions = blocks,
            ratings = RatingsInput(
                stimulus = group.stimulusRating,
                byLabel = group.subQuestions.mapNotNull { sub -> sub.label?.let { it to sub.rating } }.toMap(),
            ),
            boards = BoardsInput(
                stimulus = group.stimulusBoards,
                byLabel = group.subQuestions.mapNotNull { sub -> sub.label?.let { it to sub.boards } }.toMap(),
            ),
            referenceText = group.referenceText,
            categoriesByLabel = group.subQuestions.mapNotNull { sub -> sub.label?.let { it to sub.categoryIds } }.toMap(),
            stimulusImages = group.stimulusImages,
            solutionPartsByLabel = solutionParts,
            stimulusCategoryIds = group.stimulusCategoryIds,
            // Copying an existing card may preserve boards that were archived after assignment.
            // The DAO still verifies that each code exists in the shared catalog.
            allowArchivedBoardCodes = (group.stimulusBoards + group.subQuestions.flatMap { it.boards })
                .map { it.boardCode }.toSet(),
        )
        // The allowlists are private to this operation and come only from the loaded, persisted source card.
        return saveGroupInternal(
            targetContainerId,
            input,
            allowArchivedQuestionCategoryIds = group.subQuestions.flatMap { it.categoryIds }.toSet(),
            allowArchivedStimulusCategoryIds = group.stimulusCategoryIds.toSet(),
            conceptCopy = conceptCopyOf(groupKey),
        )
    }

    /** The concept of the source card as a copy with new ids (picture rows are shared), or null when the card has none. */
    private suspend fun conceptCopyOf(groupKey: String): NewConceptCopy? {
        val row = when (val key = QuestionGroupKey.parse(groupKey)) {
            null -> null
            is QuestionGroupKey.Parsed.Stimulus -> dao.conceptOfStimulus(key.id)
            is QuestionGroupKey.Parsed.Single -> dao.conceptOfQuestion(key.id)
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> null
        } ?: return null
        val parts = dao.conceptPartsOf(row.conceptId)
        if (parts.isEmpty()) return null
        return NewConceptCopy(
            conceptId = newId("${CqScopeSpec.CHAPTER_CQ}_concept"),
            categoryId = row.categoryId,
            parts = parts.map { NewConceptPartCopy(newId("${CqScopeSpec.CHAPTER_CQ}_conceptp"), it.partType, it.textContent, it.imageId) },
        )
    }

    private fun draftImageIds(raw: List<String>): List<String> = raw.flatMap(::draftImageIdsFromJson).distinct()

    private fun draftImageIds(raw: String?): Set<String> = raw?.let(::draftImageIdsFromJson)?.toSet().orEmpty()

    private fun draftImageIdsFromJson(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val draft = runCatching { com.questionbank.app.domain.editor.EditorSessionDraftCodec.decode(raw) }.getOrNull()
            ?.takeIf { it.scope == com.questionbank.app.domain.editor.EditorScope.CHAPTER_CQ }
            ?: return emptyList()
        return buildList {
            draft.stimulus.images.forEach { it.imageId.takeIf(String::isNotBlank)?.let(::add) }
            draft.questionBlocks.flatMap { it.solutionParts }.forEach { it.imageId?.takeIf(String::isNotBlank)?.let(::add) }
        }
    }

    private fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"

    override suspend fun setCardRating(containerId: String, stimulusId: String?, singleQuestionId: String?, rating: Int): Boolean = try {
        beforeWrite()
        if (stimulusId != null) dao.setStimulusCardRating(containerId, stimulusId, rating, clock()) == 1
        else singleQuestionId != null && dao.setQuestionCardRating(containerId, singleQuestionId, rating, clock()) == 1
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun setStimulusCategories(
        containerId: String,
        stimulusId: String?,
        singleQuestionId: String?,
        categoryIds: List<String>,
    ): Boolean = try {
        if (containerId.isBlank()) return false
        beforeWrite()
        dao.replaceCardCategories(containerId, stimulusId, singleQuestionId, categoryIds, clock())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    override suspend fun deleteGroup(containerId: String, groupKey: String): Boolean =
        deleteGroups(containerId, listOf(groupKey))

    override suspend fun deleteGroups(containerId: String, groupKeys: List<String>): Boolean =
        loggedWrite("deleteGroups", "chapter=$containerId groups=${groupKeys.size}") { deleteGroupsInternal(containerId, groupKeys) }

    private suspend fun deleteGroupsInternal(containerId: String, groupKeys: List<String>): Boolean {
        if (containerId.isBlank() || groupKeys.isEmpty() || groupKeys.any(String::isBlank) ||
            groupKeys.distinct().size != groupKeys.size
        ) return false

        val singleQuestionIds = ArrayList<String>()
        val stimulusIds = ArrayList<String>()
        for (key in groupKeys) {
            when (val parsed = QuestionGroupKey.parse(key) ?: return false) {
                is QuestionGroupKey.Parsed.Single -> singleQuestionIds += parsed.id
                is QuestionGroupKey.Parsed.Stimulus -> stimulusIds += parsed.id
                is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> return false
            }
        }
        if (singleQuestionIds.distinct().size != singleQuestionIds.size ||
            stimulusIds.distinct().size != stimulusIds.size
        ) return false

        return try {
            val (deleted, _) = withImageCleanup(
                {
                    dao.imageIdsForQuestionGroupsInChapter(containerId, singleQuestionIds, stimulusIds) +
                        dao.editorDraftJsonForGroups(containerId, singleQuestionIds, stimulusIds).flatMap(::draftImageIds)
                },
                {
                    beforeWrite()
                    dao.deleteQuestionGroupsInChapter(containerId, singleQuestionIds, stimulusIds)
                },
            )
            deleted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Activity-log lines for every Chapter write, like Type CQ (plan G12): DB-WRITE before, DB-WRITE with the
     * outcome after, DB-FAIL for an exception or a Failed/false outcome. Ids and counts only, never question text.
     */
    private suspend fun <T> loggedWrite(op: String, detail: String, block: suspend () -> T): T {
        com.questionbank.app.ActivityLog.event("DB-WRITE", "chapter $op $detail")
        val result = try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            com.questionbank.app.ActivityLog.error("DB-FAIL", "chapter $op failed: ${error.javaClass.simpleName}: ${error.message}", error)
            throw error
        }
        val outcome = when (result) {
            is SaveResult.Failed -> "Failed: ${result.reason}"
            is UpdateResult.Failed -> "Failed: ${result.reason}"
            is Boolean -> result.toString()
            else -> result?.let { it::class.java.simpleName } ?: "null"
        }
        val failed = result == false || result is SaveResult.Failed || result is UpdateResult.Failed
        if (failed) com.questionbank.app.ActivityLog.error("DB-FAIL", "chapter $op outcome=$outcome")
        else com.questionbank.app.ActivityLog.event("DB-WRITE", "chapter $op outcome=$outcome")
        return result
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
        val categories: Map<String, List<String>>,
    )
}
