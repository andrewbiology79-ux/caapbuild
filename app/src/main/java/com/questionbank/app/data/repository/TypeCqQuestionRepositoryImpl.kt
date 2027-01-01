package com.questionbank.app.data.repository

import com.questionbank.app.perf.QbPerf
import com.questionbank.app.data.local.dao.BoardRowDb
import com.questionbank.app.data.local.dao.NewConceptCopy
import com.questionbank.app.data.local.dao.NewConceptPartCopy
import com.questionbank.app.data.local.dao.GroupInsertResult
import com.questionbank.app.data.local.dao.NewQuestionRow
import com.questionbank.app.data.local.dao.NewTagRow
import com.questionbank.app.data.local.dao.QuestionBoardsDb
import com.questionbank.app.data.local.dao.QuestionCategoriesDb
import com.questionbank.app.data.local.dao.QuestionRatingDb
import com.questionbank.app.data.local.dao.QuestionRowDb
import com.questionbank.app.data.local.dao.QuestionTextUpdate
import com.questionbank.app.data.local.dao.QuestionMetadataUpdate as DbQuestionMetadataUpdate
import com.questionbank.app.data.local.dao.QuestionSolutionUpdate as DbQuestionSolutionUpdate
import com.questionbank.app.data.local.dao.NewSolutionPartRow
import com.questionbank.app.data.local.dao.NewStimulusImageRow
import com.questionbank.app.data.local.dao.QuestionSolutionPartsDb
import com.questionbank.app.data.local.dao.TypeCqQuestionDao
import com.questionbank.app.data.local.dao.TypeCqPaperCategoryUsageDb
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionEditRules
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.ConceptSaveOutcome
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.ImportConceptDraft
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.UpdateResult
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.RatingsInput
import com.questionbank.app.domain.question.BoardsInput
import com.questionbank.app.domain.question.QuestionSolutionPart
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.PaperUsage
import com.questionbank.app.domain.question.latestPaperCategoryUsages
import com.questionbank.app.domain.question.QuestionCategoryUpdate
import com.questionbank.app.domain.question.QuestionRules
import com.questionbank.app.domain.question.RatingRules
import com.questionbank.app.domain.question.QuestionSearchRules
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * [beforeWrite] runs before every question save; the app uses it to force `PRAGMA synchronous=FULL` on the writer
 * connection (every commit is flushed to storage). Ids and the clock can be replaced in tests.
 *
 * [ftsMatch] runs the FTS5 query of the search: (topicId, MATCH string) -> ids of the matching questions in that topic. It is a
 * function because Room cannot check a query on an FTS virtual table at compile time; the app wires `QuestionBankDatabase.typeCqFtsMatch`.
 * The default throws on purpose: a repository that was not wired for search must fail loudly, not return "nothing found".
 */
class TypeCqQuestionRepositoryImpl(
    private val dao: TypeCqQuestionDao,
    private val beforeWrite: suspend () -> Unit = {},
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val ftsMatch: suspend (topicId: String, match: String) -> List<String> =
        { _, _ -> throw IllegalStateException("ftsMatch is not wired") },
) : TypeCqQuestionRepository, CqImportConceptSaver {

    override fun observeTopicName(topicId: String): Flow<String?> = dao.observeTopicName(topicId)

    override fun observeGroups(topicId: String): Flow<List<SavedGroup>> {
        val contentFlow = combine(
            dao.observeByTopic(topicId).distinctUntilChanged(),
            dao.observeSolutionPartsForTopic(topicId).distinctUntilChanged(),
            dao.observeStimulusImagesOfTopic(topicId).distinctUntilChanged(),
        ) { rows, solutionRows, imageRows ->
            val started = android.os.SystemClock.elapsedRealtime()
            val base = if (rows.isEmpty()) emptyList() else {
                enrichGroups(group(rows, Tags(emptyMap(), emptyMap())), solutionRows, imageRows)
            }
            QbPerf.eventLazy("type_cq_content_enrich", android.os.SystemClock.elapsedRealtime() - started) {
                "contentSourceFlows=3 groups=${base.size} questions=${base.sumOf { it.subQuestions.size }}"
            }
            base
        }

        // Board/category links are a separate stream. Updating a chip must not reload every solution and image in the topic.
        val tagsFlow = combine(
            dao.observeCategoryLinksOfTopic(topicId).distinctUntilChanged(),
            dao.observeStimulusCategoryLinksOfTopic(topicId).distinctUntilChanged(),
            dao.observeStimulusBoardsOfTopic(topicId).distinctUntilChanged(),
            dao.observeQuestionBoardsOfTopic(topicId).distinctUntilChanged(),
        ) { questionCategories, stimulusCategories, stimulusBoards, questionBoards ->
            Tags(
                stimulus = toTags(stimulusBoards),
                question = toTags(questionBoards),
                categories = questionCategories.groupBy({ it.questionId }, { it.categoryId }),
                stimulusCategories = stimulusCategories.groupBy({ it.stimulusId }, { it.categoryId }),
            )
        }

        return combine(
            contentFlow,
            tagsFlow,
            dao.observePaperUsagesForTopic(topicId).distinctUntilChanged(),
        ) { content, tags, paperRows ->
            val tagged = content.map { saved ->
                saved.copy(
                    stimulusBoards = saved.stimulusId?.let { tags.stimulus[it] }.orEmpty(),
                    stimulusCategoryIds = saved.stimulusId?.let { tags.stimulusCategories[it] }.orEmpty(),
                    subQuestions = saved.subQuestions.map { question ->
                        question.copy(
                            boards = tags.question[question.id].orEmpty(),
                            categoryIds = tags.categories[question.id].orEmpty(),
                        )
                    },
                )
            }
            attachPaperCategoryUsages(tagged, paperRows.groupBy { it.questionId })
        }.flowOn(Dispatchers.Default) // grouping/enriching a large topic must not run on the Main thread
    }

    /** Attach ordered solution text/images and stimulus image placement for normal and searched card results. */
    private fun enrichGroups(
        groups: List<SavedGroup>,
        solutionRows: List<com.questionbank.app.data.local.entity.TypeCqSolutionPartsEntity>,
        imageRows: List<com.questionbank.app.data.local.dao.TypeCqStimulusImageWithSizeDb>,
    ): List<SavedGroup> {
        if (groups.isEmpty()) return emptyList()
        val solutionsByQuestion = solutionRows.groupBy { it.questionId }
        val imagesByStimulus = imageRows.groupBy { it.stimulusId }
        return groups.map { saved ->
            saved.copy(
                stimulusImages = imagesByStimulus[saved.stimulusId].orEmpty().map {
                    QuestionStimulusImage(it.imageId, it.placement, it.position, it.width, it.height)
                },
                subQuestions = saved.subQuestions.map { question ->
                    val parts = solutionsByQuestion[question.id].orEmpty().map { part ->
                        QuestionSolutionPart(part.partId, part.partType, part.position, part.textContent, part.imageId)
                    }
                    question.copy(
                        solutionParts = parts.filter { it.partType == "TEXT" }.mapNotNull { it.textContent },
                        orderedSolutionParts = parts,
                    )
                },
            )
        }
    }

    /** Update category chips independently; metadata-only changes must not reload solutions or stimulus images. */
    private fun attachPaperCategoryUsages(
        groups: List<SavedGroup>,
        paperRows: Map<String, List<TypeCqPaperCategoryUsageDb>>,
    ): List<SavedGroup> = groups.map { saved ->
        saved.copy(
            paperUsages = latestPaperCategoryUsages(
                saved.subQuestions.flatMap { question ->
                    paperRows[question.id].orEmpty().map { usage ->
                        PaperUsage(
                            paperId = usage.paperId,
                            shortName = usage.shortName,
                            title = usage.title,
                            categoryId = usage.categoryId,
                            categoryName = usage.categoryName,
                            linkedAt = usage.linkedAt,
                        )
                    }
                },
            ),
        )
    }


    // ---- Editor audit (EditorLog): what the editor handed over, what is stored now, and what the rules decided.

    private fun logParts(title: String, parts: List<com.questionbank.app.domain.question.QuestionSolutionPart>) =
        com.questionbank.app.EditorLog.parts(
            title,
            parts.sortedBy { it.position }.map {
                com.questionbank.app.EditorLog.LogPart(it.partId, it.partType, it.position, it.textContent, it.imageId)
            },
        )

    private fun auditEditInput(input: GroupEditInput, original: SavedGroup) {
        val log = com.questionbank.app.EditorLog
        log.event("INPUT", "EDIT topic=${input.topicId} group=${input.groupKey}")
        log.event("INPUT", "stimulus ${log.describe(input.stimulusText)}")
        log.event("INPUT", "reference ${log.describe(input.referenceText)}")
        log.event("INPUT", "stimulusImages sent=${input.stimulusImages?.joinToString { "${it.imageId.take(12)}:${it.placement}#${it.position}" } ?: "unchanged"} stored=${original.stimulusImages.joinToString { "${it.imageId.take(12)}:${it.placement}#${it.position}" }}")
        input.subQuestions.forEach { q ->
            log.event("INPUT", "question ${q.label.letter} text{${log.describe(q.text)}} answer{${log.describe(q.shortAnswer)}} type=${q.questionTypeId} marks=${q.marks}")
        }
        input.solutionsByLabel.forEach { (label, texts) ->
            log.event("INPUT", "solutionTexts ${label.letter}: " + texts.withIndex().joinToString(" ; ") { (i, t) -> "[$i]{${log.describe(t)}}" })
        }
        input.solutionPartsByLabel?.forEach { (label, parts) -> logParts("SENT ${label.letter}", parts) }
        original.subQuestions.forEach { q -> logParts("STORED ${q.label?.letter ?: "?"} (question ${q.id.take(8)})", q.orderedSolutionParts) }
    }

    private fun auditCreateInput(input: QuestionGroupInput) {
        val log = com.questionbank.app.EditorLog
        log.event("INPUT", "CREATE topic=${input.topicId}")
        log.event("INPUT", "stimulus ${log.describe(input.stimulusText)}")
        log.event("INPUT", "reference ${log.describe(input.referenceText)}")
        log.event("INPUT", "stimulusImages=${input.stimulusImages.joinToString { "${it.imageId.take(12)}:${it.placement}#${it.position}" }}")
        input.subQuestions.forEach { q ->
            log.event("INPUT", "question ${q.label.letter} text{${log.describe(q.text)}} answer{${log.describe(q.shortAnswer)}} solutionTexts=${q.solutionParts.size}")
        }
        input.solutionPartsByLabel.forEach { (label, parts) -> logParts("SENT ${label.letter}", parts) }
    }

    private fun describeEditRules(checked: QuestionEditRules.Checked): String =
        if (checked is QuestionEditRules.Checked.Ok) {
            "Ok | textUpdates=${checked.updates.size} adds=${checked.adds.size} deletes=${checked.deletes.size} " +
                "ratingUpdates=${checked.ratingUpdates.size} boardUpdates=${checked.boardUpdates.size} metadataUpdates=${checked.metadataUpdates.size} " +
                "categoryUpdates=${checked.categoryUpdates.size} solutionUpdates(text-only)=${checked.solutionUpdates.size} " +
                "stimulusTextChanged=${checked.stimulusText != null} referenceChanged=${checked.referenceText != null}"
        } else {
            checked::class.simpleName ?: checked.toString()
        }

    override suspend fun saveGroup(input: QuestionGroupInput): SaveResult = saveGroupWithConcept(input, null)

    /** Plan ফ৪-ক: what the soft import door of the DAO answered, so [saveWithConcept] can tell the concept's fate. */
    private class ImportTrace { var written: GroupInsertResult.Written? = null }

    /**
     * Plan ফ৪-ক: the folder import's door. The card and its concept are written by ONE Room transaction; a concept that is not
     * acceptable is dropped whole ([ConceptWrite.Skipped]) and the card is still stored. [SaveResult.Failed] = nothing was written
     * (every exception inside the DAO rolls the whole card back, and no step after the DAO call can throw).
     */
    override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome {
        val copy = concept?.takeIf { it.parts.isNotEmpty() }?.let { draft ->
            NewConceptCopy(
                conceptId = "${CqScopeSpec.TYPE_CQ}_concept_${UUID.randomUUID()}",
                categoryId = null,
                parts = draft.parts.map { part ->
                    NewConceptPartCopy(
                        partId = "${CqScopeSpec.TYPE_CQ}_conceptp_${UUID.randomUUID()}",
                        partType = when (part.kind) {
                            ConceptPartKind.TEXT -> "TEXT"
                            ConceptPartKind.HEADING -> "HEADING"
                            ConceptPartKind.IMAGE -> "IMAGE"
                        },
                        textContent = if (part.kind == ConceptPartKind.IMAGE) null else part.text,
                        imageId = if (part.kind == ConceptPartKind.IMAGE) part.imageId else null,
                    )
                },
            )
        }
        val trace = ImportTrace()
        val result = saveGroupWithConcept(input, copy, trace)
        if (result !is SaveResult.Saved) return ConceptSaveOutcome(result, ConceptWrite.None)
        val written = trace.written
        val fate = when {
            concept == null || concept.parts.isEmpty() -> ConceptWrite.None
            written == null -> ConceptWrite.Skipped("কনসেপ্ট লেখার ফল জানা যায়নি")
            written.conceptSkipped != null -> ConceptWrite.Skipped(written.conceptSkipped)
            else -> ConceptWrite.Written(written.conceptParts, concept.imageCount)
        }
        return ConceptSaveOutcome(result, fate)
    }

    /**
     * [conceptCopy] is given by a card copy (duplicate, paste, cut: strict, [trace] = null) or by the folder import
     * ([saveWithConcept]: soft, [trace] given). Either way it is written by the same transaction as the card.
     */
    private suspend fun saveGroupWithConcept(input: QuestionGroupInput, conceptCopy: NewConceptCopy?, trace: ImportTrace? = null): SaveResult {
        val snapshot = try {
            com.questionbank.app.domain.editor.EditorSaveCommand.typeCqCreate(input).input
        } catch (e: Exception) {
            return SaveResult.Failed(e.message ?: "Invalid Type_CQ save scope")
        }
        auditCreateInput(snapshot)
        val ok = when (val checked = QuestionRules.check(snapshot)) {
            QuestionRules.Checked.Empty -> return SaveResult.Empty
            is QuestionRules.Checked.MissingText -> return SaveResult.MissingQuestionText(checked.label)
            is QuestionRules.Checked.TooLong -> return SaveResult.TooLong(checked.field)
            QuestionRules.Checked.BadRating -> return SaveResult.Failed("রেটিং ১ থেকে ৫-এর মধ্যে হতে হবে")
            QuestionRules.Checked.BadBoard -> return SaveResult.Failed(BAD_BOARD_MESSAGE)
            QuestionRules.Checked.BadCategories -> return SaveResult.Failed("ক্যাটাগরি আইডি সঠিক নয়")
            is QuestionRules.Checked.Ok -> checked
        }
        val partsForLog = mutableListOf<Triple<String, String, String>>()
        return try {
            val unknownBoard = unknownBoardCode(ok.stimulusBoards + ok.boards.values.flatten())
            if (unknownBoard != null) return SaveResult.Failed("অজানা বোর্ড: $unknownBoard")
            beforeWrite()
            val stimulusId = if (ok.stimulusText.isNotEmpty() || ok.referenceText.isNotEmpty() || snapshot.stimulusImages.isNotEmpty()) newId() else null
            val rows = ok.items.map {
                NewQuestionRow(
                    newId(), it.questionTypeId, it.label.letter, it.marks, it.text, it.shortAnswer, ok.ratings[it.label],
                    tagRows(ok.boards[it.label].orEmpty()), it.solutionParts, ok.categories[it.label].orEmpty(),
                    snapshot.solutionPartsByLabel[it.label].orEmpty().map { part ->
                        NewSolutionPartRow(part.partId, part.partType, part.position, part.textContent, part.imageId)
                    },
                )
            }
            rows.forEach { row -> row.orderedSolutionParts.forEach { partsForLog += Triple(row.id, it.partId, "${it.partType}#${it.position}") } }
            com.questionbank.app.ActivityLog.event(
                "DB-WRITE",
                "saveGroup(create) topic=${snapshot.topicId} questions=${rows.size} parts=" +
                    partsForLog.joinToString { "[q=${it.first.take(8)} ${it.second} ${it.third}]" },
            )
            val stimulusRating = if (stimulusId != null) ok.stimulusRating else null
            val stimulusTags = if (stimulusId != null) tagRows(ok.stimulusBoards) else emptyList()
            val stimulusImageRows = snapshot.stimulusImages.map { NewStimulusImageRow(it.imageId, it.placement, it.position) }
            val written: Boolean = if (trace == null) {
                dao.insertGroup(
                    snapshot.topicId, stimulusId, ok.stimulusText, ok.referenceText, stimulusRating, stimulusTags,
                    rows, clock(), draftKey(snapshot.topicId), snapshot.editorDraftKey,
                    stimulusImageRows, snapshot.stimulusCategoryIds, conceptCopy,
                )
            } else {
                val outcome = dao.insertGroupForImport(
                    snapshot.topicId, stimulusId, ok.stimulusText, ok.referenceText, stimulusRating, stimulusTags,
                    rows, clock(), draftKey(snapshot.topicId), snapshot.editorDraftKey,
                    stimulusImageRows, snapshot.stimulusCategoryIds, conceptCopy,
                )
                trace.written = outcome as? GroupInsertResult.Written
                trace.written != null
            }
            if (!written) return explainCreateRefusal(snapshot.topicId, rows, snapshot.stimulusImages)
            // The DAO performs all read-back checks before removing the draft, inside the same Room transaction.
            SaveResult.Saved(stimulusId, rows.map { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logSaveFailure("saveGroup(create)", e, partsForLog)
            SaveResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * The DAO answers `false` for every refusal before it writes anything. Saying "the topic is gone" for all of them hid
     * the real cause (a missing image row, an inactive question type, a removed category). Nothing was written, so it is
     * safe to look again and name the first thing that is wrong.
     */
    private suspend fun explainCreateRefusal(
        topicId: String,
        rows: List<NewQuestionRow>,
        stimulusImages: List<QuestionStimulusImage>,
    ): SaveResult = try {
        when {
            topicId.isBlank() || dao.countTopic(topicId) == 0 -> SaveResult.TopicMissing
            rows.any { dao.activeQuestionTypeExists(it.typeId) == 0 } ->
                SaveResult.Failed("প্রশ্নের ধরন ডাটাবেজে সক্রিয় নেই")
            rows.any { row -> row.categoryIds.any { dao.activeCategory(it) == 0 } } ->
                SaveResult.Failed("বাছাই করা কোনো ক্যাটাগরি মুছে গেছে বা আর্কাইভ করা হয়েছে")
            stimulusImages.any { dao.imageExistsForQuestion(it.imageId) == 0 } ->
                SaveResult.Failed("উদ্দীপকের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            rows.any { row -> row.orderedSolutionParts.any { part -> part.partType == "IMAGE" && missingImageRow(part.imageId) } } ->
                SaveResult.Failed("সমাধানের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            else -> SaveResult.Failed("লেখার আগের যাচাইয়ে কোনো মান অবৈধ পাওয়া গেছে (যেমন পুনরাবৃত্ত ক্রম বা অবস্থান)")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        SaveResult.Failed("সংরক্ষণ প্রত্যাখ্যাত হয়েছে, কিন্তু কারণ যাচাই করা যায়নি")
    }

    private suspend fun explainUpdateRefusal(
        topicId: String,
        stimulusId: String?,
        stimulusImageIds: List<String>,
        solutionImageIds: List<String?>,
        questionTypeIds: List<String>,
    ): UpdateResult = try {
        when {
            topicId.isBlank() || dao.countTopic(topicId) == 0 -> UpdateResult.GroupMissing
            stimulusId != null && dao.countStimulus(stimulusId, topicId) == 0 -> UpdateResult.GroupMissing
            questionTypeIds.any { dao.activeQuestionTypeExists(it) == 0 } ->
                UpdateResult.Failed("প্রশ্নের ধরন ডাটাবেজে সক্রিয় নেই")
            stimulusImageIds.any { dao.imageExistsForQuestion(it) == 0 } ->
                UpdateResult.Failed("উদ্দীপকের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            solutionImageIds.any { missingImageRow(it) } ->
                UpdateResult.Failed("সমাধানের কোনো ছবির তথ্য ডাটাবেজে নেই (ছবির ফাইল মুছে যাওয়ায় এমন হতে পারে)। ছবিটি সরিয়ে আবার যোগ করুন")
            else -> UpdateResult.Failed("লেখার আগের যাচাইয়ে কোনো পরিবর্তন অবৈধ পাওয়া গেছে (যেমন গ্রুপে না থাকা প্রশ্ন, ক্যাটাগরি বা পুনরাবৃত্ত মান)")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        UpdateResult.Failed("সংরক্ষণ প্রত্যাখ্যাত হয়েছে, কিন্তু কারণ যাচাই করা যায়নি")
    }

    private suspend fun missingImageRow(imageId: String?): Boolean =
        imageId.isNullOrBlank() || dao.imageExistsForQuestion(imageId) == 0


    override suspend fun search(
        topicId: String,
        rawQuery: String,
        filter: BoardFilter?,
        sourceGroups: List<SavedGroup>?,
    ): SearchOutcome {
        val f = filter?.takeIf { !it.isEmpty }
        val tokens = QuestionSearchRules.tokens(rawQuery)
        // Text that was typed but has no usable word is NoTerms (also with a filter); no text and no filter is NoTerms too.
        if (tokens.isEmpty() && (rawQuery.isNotBlank() || f == null)) return SearchOutcome.NoTerms
        // null when every word is a hashtag word (or there is no word): then nothing is asked from FTS5 (v0.2.29).
        val match = QuestionSearchRules.ftsQuery(tokens)
        return try {
            // The screen passes the already enriched StateFlow snapshot. Standalone callers use topic-scoped queries
            // rather than expanding a potentially very large topic into an SQLite IN (:questionIds) parameter list.
            val groups = sourceGroups ?: run {
                val base = group(dao.selectByTopic(topicId), tagsOfTopic(topicId))
                val enriched = enrichGroups(base, dao.solutionPartsForTopic(topicId), dao.stimulusImagesOfTopic(topicId))
                attachPaperCategoryUsages(enriched, dao.paperUsagesForTopic(topicId).groupBy { it.questionId })
            }
            val found = if (tokens.isEmpty()) {
                // No text, only the board / year filter (v0.2.30c-3).
                QuestionSearchRules.filterByBoards(groups, null, emptySet(), f!!)
            } else {
                val ftsIds = if (match == null) null else ftsMatch(topicId, match).toSet()
                val matchedQuestions = groups.asSequence()
                    .flatMap { it.subQuestions.asSequence() }
                    .filter { (ftsIds == null || it.id in ftsIds) && QuestionSearchRules.hashWordsMatch(it.text, it.shortAnswer, tokens) }
                    .map { it.id }
                    .toSet()
                val matchedStimuli = groups.asSequence()
                    .filter { it.stimulusId != null && QuestionSearchRules.containsAll(it.stimulusText, tokens) }
                    .mapNotNull { it.stimulusId }
                    .toSet()
                if (f == null) {
                    QuestionSearchRules.filter(groups, matchedQuestions, matchedStimuli)
                } else {
                    QuestionSearchRules.filterByBoards(groups, matchedQuestions, matchedStimuli, f)
                }
            }
            SearchOutcome.Found(found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchOutcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    override suspend fun loadGroup(topicId: String, groupKey: String): SavedGroup? = try {
        loadOriginal(topicId, groupKey)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override suspend fun setCardRating(topicId: String, stimulusId: String?, singleQuestionId: String?, rating: Int): Boolean = try {
        beforeWrite()
        if (stimulusId != null) dao.setStimulusCardRating(topicId, stimulusId, rating, clock()) == 1
        else singleQuestionId != null && dao.setQuestionCardRating(topicId, singleQuestionId, rating, clock()) == 1
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun setStimulusCategories(
        topicId: String,
        stimulusId: String?,
        singleQuestionId: String?,
        categoryIds: List<String>,
    ): Boolean = try {
        if (topicId.isBlank()) return false
        beforeWrite()
        dao.replaceCardCategories(topicId, stimulusId, singleQuestionId, categoryIds, clock())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun deleteGroup(topicId: String, groupKey: String): Boolean = try {
        val current = loadOriginal(topicId, groupKey) ?: return false
        val ids = current.subQuestions.map { it.id }
        if (ids.isEmpty()) return false
        beforeWrite()
        dao.deleteGroup(topicId, current.stimulusId, ids)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun deleteGroups(topicId: String, groupKeys: List<String>): Boolean = try {
        if (groupKeys.isEmpty() || groupKeys.distinct().size != groupKeys.size) return false
        val targets = groupKeys.map { key -> loadOriginal(topicId, key) ?: return false }
        val ids = targets.flatMap { it.subQuestions.map(SavedSubQuestion::id) }
        if (ids.isEmpty() || ids.distinct().size != ids.size) return false
        beforeWrite()
        dao.deleteQuestionGroups(topicId, ids)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean = try {
        beforeWrite()
        dao.placeCards(containerId, movedKeys, anchorKey, after)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override suspend fun duplicateGroup(topicId: String, groupKey: String): SaveResult = copyGroupToTopic(topicId, groupKey, topicId)

    override suspend fun copyGroupToTopic(sourceTopicId: String, groupKey: String, targetTopicId: String): SaveResult {
        val topicId = targetTopicId
        if (sourceTopicId != targetTopicId && dao.countTopic(targetTopicId) == 0) return SaveResult.Failed("গন্তব্য টপিক পাওয়া যায়নি")
        val original = loadOriginal(sourceTopicId, groupKey) ?: return SaveResult.Failed("প্রশ্ন কার্ডটি আর পাওয়া যাচ্ছে না")
        val subQuestions = original.subQuestions.mapNotNull { question ->
            val label = question.label ?: return@mapNotNull null
            com.questionbank.app.domain.question.SubQuestionInput(
                label = label, text = question.text, shortAnswer = question.shortAnswer,
                questionTypeId = question.questionTypeId, marks = question.marks, solutionParts = question.solutionParts,
            )
        }
        if (subQuestions.isEmpty()) return SaveResult.Failed("নকল করার মতো প্রশ্ন পাওয়া যায়নি")
        val input = QuestionGroupInput(
            topicId = topicId, stimulusText = original.stimulusText, subQuestions = subQuestions,
            ratings = RatingsInput(original.stimulusRating, original.subQuestions.mapNotNull { q -> q.label?.let { it to q.rating } }.toMap()),
            boards = BoardsInput(original.stimulusBoards, original.subQuestions.mapNotNull { q -> q.label?.let { it to q.boards } }.toMap()),
            referenceText = original.referenceText,
            categoriesByLabel = original.subQuestions.mapNotNull { q -> q.label?.let { it to q.categoryIds } }.toMap(),
            stimulusImages = original.stimulusImages,
            stimulusCategoryIds = original.stimulusCategoryIds,
            solutionPartsByLabel = original.subQuestions.mapNotNull { q -> q.label?.let { it to q.orderedSolutionParts.map { part -> part.copy(partId = newId()) } } }.toMap(),
        )
        return saveGroupWithConcept(input, conceptCopyOf(groupKey))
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
            conceptId = "${CqScopeSpec.TYPE_CQ}_concept_${UUID.randomUUID()}",
            categoryId = row.categoryId,
            parts = parts.map { NewConceptPartCopy("${CqScopeSpec.TYPE_CQ}_conceptp_${UUID.randomUUID()}", it.partType, it.textContent, it.imageId) },
        )
    }

    private suspend fun loadOriginal(topicId: String, groupKey: String): SavedGroup? {
        val rows = when (val key = QuestionGroupKey.parse(groupKey)) {
            null -> return null
            is QuestionGroupKey.Parsed.Stimulus -> dao.selectByStimulus(topicId, key.id)
            is QuestionGroupKey.Parsed.Single -> dao.selectBySingle(topicId, key.id)
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> return null
        }
        val stimulusIds = rows.mapNotNull { it.stimulusId }.distinct()
        val questionIds = rows.map { it.questionId }.distinct()
        // A single stimulus can contain more questions than SQLite permits in one IN-list.
        // DAO read-back helpers split large ID lists into safe chunks; reuse each result once.
        val questionCategoryRows = if (questionIds.isEmpty()) emptyList() else dao.categoryLinksIn(questionIds)
        val stimulusCategoryRows = if (stimulusIds.isEmpty()) emptyList() else dao.stimulusCategoryLinksIn(stimulusIds)
        val solutionRows = if (questionIds.isEmpty()) emptyList() else dao.solutionPartsIn(questionIds)
        val tags = Tags(
            stimulus = if (stimulusIds.isEmpty()) emptyMap() else toTags(dao.stimulusBoardsIn(stimulusIds)),
            question = if (questionIds.isEmpty()) emptyMap() else toTags(dao.questionBoardsIn(questionIds)),
            categories = questionCategoryRows.groupBy({ it.questionId }, { it.categoryId }),
            stimulusCategories = stimulusCategoryRows.groupBy({ it.stimulusId }, { it.categoryId }),
        )
        val solutions = solutionRows.filter { it.partType == "TEXT" && it.textContent != null }
            .groupBy({ it.questionId }, { it.textContent.orEmpty() })
        val base = group(rows, tags, solutions).firstOrNull() ?: return null
        val stimulusImageRows = stimulusIds.firstOrNull()?.let { dao.stimulusImagesFor(it) }.orEmpty()
            .map { com.questionbank.app.domain.question.QuestionStimulusImage(it.imageId, it.placement, it.position) }
        val orderedParts = solutionRows.groupBy({ it.questionId }, { part ->
            com.questionbank.app.domain.question.QuestionSolutionPart(part.partId, part.partType, part.position, part.textContent, part.imageId)
        })
        return base.copy(
            stimulusImages = stimulusImageRows,
            subQuestions = base.subQuestions.map { sub -> sub.copy(orderedSolutionParts = orderedParts[sub.id].orEmpty()) },
        )
    }

    /** Diagnostic (activity log): full stack trace and, for a UNIQUE failure, which question already owns each part id. */
    private suspend fun logSaveFailure(where: String, e: Exception, parts: List<Triple<String, String, String>>) {
        com.questionbank.app.ActivityLog.error("DB-FAIL", "$where failed: ${e.javaClass.simpleName}: ${e.message}", e)
        if (e.message?.contains("UNIQUE") == true || e.message?.contains("part_id") == true) {
            parts.forEach { (questionId, partId, desc) ->
                val owner = runCatching { dao.ownerOfPart(partId) }.getOrNull()
                val verdict = when {
                    owner == null -> "free (no owner now)"
                    owner == questionId -> "owned by the SAME question (ok)"
                    else -> "ALREADY OWNED BY ANOTHER QUESTION $owner  <== COLLISION"
                }
                com.questionbank.app.ActivityLog.event("DB-DIAG", "part_id=$partId ($desc) of question $questionId: $verdict")
            }
        }
    }

    override suspend fun updateGroup(input: GroupEditInput): UpdateResult {
        val partsForLog = mutableListOf<Triple<String, String, String>>()
        return try {
            val snapshot = com.questionbank.app.domain.editor.EditorSaveCommand.typeCqEdit(input).input
            val original = loadOriginal(snapshot.topicId, snapshot.groupKey) ?: return UpdateResult.GroupMissing
            snapshot.solutionPartsByLabel.orEmpty().forEach { (label, parts) ->
                val qid = original.subQuestions.firstOrNull { it.label == label }?.id.orEmpty()
                parts.forEach { partsForLog += Triple(qid, it.partId, "${it.partType}#${it.position}") }
            }
            com.questionbank.app.ActivityLog.event(
                "DB-WRITE",
                "updateGroup(edit) topic=${snapshot.topicId} group=${snapshot.groupKey} parts=" +
                    partsForLog.joinToString { "[q=${it.first.take(8)} ${it.second} ${it.third}]" },
            )
            auditEditInput(snapshot, original)
            val rulesChecked = QuestionEditRules.check(original, snapshot)
            com.questionbank.app.EditorLog.event("RULES", describeEditRules(rulesChecked))
            val ok = when (val checked = rulesChecked) {
                QuestionEditRules.Checked.NoChange -> return UpdateResult.NoChange
                QuestionEditRules.Checked.BlankedStimulus -> return UpdateResult.BlankedStimulus
                is QuestionEditRules.Checked.BlankedQuestion -> return UpdateResult.BlankedQuestion(checked.label)
                is QuestionEditRules.Checked.MissingText -> return UpdateResult.MissingQuestionText(checked.label)
                is QuestionEditRules.Checked.TooLong -> return UpdateResult.TooLong(checked.field)
                QuestionEditRules.Checked.BadRating -> return UpdateResult.Failed("রেটিং ১ থেকে ৫-এর মধ্যে হতে হবে")
                QuestionEditRules.Checked.BadBoard -> return UpdateResult.Failed(BAD_BOARD_MESSAGE)
                QuestionEditRules.Checked.BadCategories -> return UpdateResult.Failed("ক্যাটাগরি আইডি সঠিক নয়")
                QuestionEditRules.Checked.BadDeletion -> return UpdateResult.Failed("যে প্রশ্নটি মুছতে বলা হয়েছে সেটি এই গ্রুপে নেই অথবা গ্রুপ খালি হয়ে যাবে")
                is QuestionEditRules.Checked.Ok -> checked
            }
            val wantedTags = (ok.stimulusBoards?.tags.orEmpty()) + ok.boardUpdates.flatMap { it.change.tags } + ok.addBoards.values.flatten()
            val unknownBoard = unknownBoardCode(wantedTags)
            if (unknownBoard != null) return UpdateResult.Failed("অজানা বোর্ড: $unknownBoard")
            beforeWrite()
            val rows = ok.adds.map {
                NewQuestionRow(
                    newId(), it.questionTypeId, it.label.letter, it.marks, it.text, it.shortAnswer, ok.addRatings[it.label],
                    tagRows(ok.addBoards[it.label].orEmpty()), it.solutionParts, ok.addCategories[it.label].orEmpty(),
                    snapshot.solutionPartsByLabel?.get(it.label).orEmpty().map { part ->
                        NewSolutionPartRow(part.partId, part.partType, part.position, part.textContent, part.imageId)
                    },
                )
            }
            val categoryUpdates = ok.categoryUpdates.map { QuestionCategoriesDb(it.questionId, it.categoryIds) }
            // The ordered-parts path (text AND image blocks, blanks kept as stored) is authoritative for every question it
            // covers. The text-only path filters blank text blocks, so running both on one question made the DAO read-back
            // disagree (stored "" block vs filtered list) and roll back the whole save.
            val orderedSolutionUpdates = snapshot.solutionPartsByLabel.orEmpty().mapNotNull { (label, parts) ->
                val questionId = original.subQuestions.firstOrNull { it.label == label }?.id
                questionId?.let { id -> QuestionSolutionPartsDb(id, parts.map { part ->
                    NewSolutionPartRow(part.partId, part.partType, part.position, part.textContent, part.imageId)
                }) }
            }
            val orderedSolutionIds = orderedSolutionUpdates.map { it.questionId }.toSet()
            val written = dao.updateGroup(
                topicId = snapshot.topicId,
                stimulusId = original.stimulusId,
                newStimulusText = ok.stimulusText,
                newReferenceText = ok.referenceText,
                updates = ok.updates.map { QuestionTextUpdate(it.questionId, it.text, it.answer) },
                metadataUpdates = ok.metadataUpdates.map { DbQuestionMetadataUpdate(it.questionId, it.questionTypeId, it.marks) },
                solutionUpdates = ok.solutionUpdates.filter { it.questionId !in orderedSolutionIds }.map { DbQuestionSolutionUpdate(it.questionId, it.parts) },
                adds = rows,
                now = clock(),
                draftKey = editDraftKey(snapshot.groupKey),
                changeStimulusRating = ok.stimulusRating != null,
                newStimulusRating = ok.stimulusRating?.value,
                ratingUpdates = ok.ratingUpdates.map { QuestionRatingDb(it.questionId, it.change.value) },
                changeStimulusBoards = ok.stimulusBoards != null,
                newStimulusBoards = ok.stimulusBoards?.let { tagRows(it.tags) } ?: emptyList(),
                boardUpdates = ok.boardUpdates.map { QuestionBoardsDb(it.questionId, tagRows(it.change.tags)) },
                deletes = ok.deletes,
                categoryUpdates = categoryUpdates,
                editorDraftKey = snapshot.editorDraftKey,
                solutionPartUpdates = orderedSolutionUpdates,
                stimulusImageReplacement = snapshot.stimulusImages?.map { NewStimulusImageRow(it.imageId, it.placement, it.position) },
            )
            if (!written) return explainUpdateRefusal(
                topicId = snapshot.topicId,
                stimulusId = original.stimulusId,
                stimulusImageIds = snapshot.stimulusImages.orEmpty().map { it.imageId },
                solutionImageIds = snapshot.solutionPartsByLabel.orEmpty().values.flatten().filter { it.partType == "IMAGE" }.map { it.imageId },
                questionTypeIds = rows.map { it.typeId },
            )
            // The DAO verifies the updated question/metadata/solution/stimulus/board rows before deleting the draft,
            // all inside the same Room transaction. No post-commit check can now report failure after a committed save.
            UpdateResult.Updated
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logSaveFailure("updateGroup(edit)", e, partsForLog)
            UpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    override suspend fun loadEditDraft(groupKey: String): DraftText? = try {
        dao.getMeta(editDraftKey(groupKey))?.let { decode(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override suspend fun saveEditDraft(groupKey: String, draft: DraftText) {
        try {
            dao.putMeta(editDraftKey(groupKey), encode(draft), clock())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A draft must never break typing.
        }
    }

    override suspend fun discardEditDraft(groupKey: String) {
        try {
            dao.deleteMeta(editDraftKey(groupKey))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing to do: a leftover draft only offers the typed text again.
        }
    }

    override fun observeBoards(): Flow<List<BoardItem>> = dao.observeBoards().map { list -> list.map { toItem(it) } }

    override suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult {
        val code = BoardRules.cleanCode(rawCode) ?: return AddBoardResult.BadCode
        val name = BoardRules.cleanName(rawName) ?: return AddBoardResult.BadName
        return try {
            val existing = dao.boardsOnce()
            if (existing.any { it.code.equals(code, ignoreCase = true) }) return AddBoardResult.CodeExists
            if (existing.any { it.displayName.trim().lowercase() == name.lowercase() }) return AddBoardResult.NameExists
            writeCustomBoard(code, name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AddBoardResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    override suspend fun addBoardByName(rawName: String): AddBoardResult {
        val name = BoardRules.customBoardName(rawName) ?: return AddBoardResult.BadName
        val code = BoardRules.customBoardCode(name) ?: return AddBoardResult.BadName
        return try {
            val existing = dao.boardsOnce()
            if (existing.any { it.code.equals(code, ignoreCase = true) }) return AddBoardResult.CodeExists
            val key = BoardRules.boardMatchKey(name)
            if (existing.any { BoardRules.boardMatchKey(it.displayName) == key || BoardRules.boardMatchKey(it.code) == key }) {
                return AddBoardResult.NameExists
            }
            writeCustomBoard(code, name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AddBoardResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** The insert and the read-back shared by both ways of adding a custom board. The caller has checked that code and name are free. */
    private suspend fun writeCustomBoard(code: String, name: String): AddBoardResult {
        beforeWrite()
        val now = clock()
        val row = BoardCatalogEntity(
            boardId = "brd_" + newId(),
            code = code,
            displayName = name,
            boardKind = "CUSTOM",
            isArchived = 0L,
            sortOrder = dao.maxBoardSortOrder() + 1,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertBoard(row)
        // Read-back: "added" is reported only when the catalog really holds the board.
        val stored = dao.boardsOnce().firstOrNull { it.code == code }
        return if (stored != null && stored.displayName == name && stored.boardKind == "CUSTOM") {
            AddBoardResult.Added(toItem(stored))
        } else {
            AddBoardResult.Failed("read-back mismatch")
        }
    }

    override suspend fun loadDraft(topicId: String): DraftText? = try {
        dao.getMeta(draftKey(topicId))?.let { decode(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override suspend fun saveDraft(topicId: String, draft: DraftText) {
        try {
            if (draft.isBlank) dao.deleteMeta(draftKey(topicId)) else dao.putMeta(draftKey(topicId), encode(draft), clock())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A draft must never break typing.
        }
    }

    private class Tags(
        val stimulus: Map<String, List<BoardTag>>,
        val question: Map<String, List<BoardTag>>,
        val categories: Map<String, List<String>> = emptyMap(),
        val stimulusCategories: Map<String, List<String>> = emptyMap(),
    )

    private fun toTags(rows: List<BoardRowDb>): Map<String, List<BoardTag>> =
        rows.groupBy({ it.ownerId }, { BoardTag(it.boardCode, it.year) })

    private suspend fun tagsOfTopic(topicId: String): Tags {
        val categories = dao.categoryLinksOfTopic(topicId).groupBy({ it.questionId }, { it.categoryId })
        val stimulusCategories = dao.stimulusCategoryLinksOfTopic(topicId).groupBy({ it.stimulusId }, { it.categoryId })
        return Tags(
            stimulus = toTags(dao.stimulusBoardsOfTopic(topicId)),
            question = toTags(dao.questionBoardsOfTopic(topicId)),
            categories = categories,
            stimulusCategories = stimulusCategories,
        )
    }

    private fun tagRows(tags: List<BoardTag>): List<NewTagRow> = tags.map { NewTagRow(newId(), it.boardCode, it.year) }

    /** The first board code that is not in the catalog, or null. Checked before the write so the person gets a clear message, not a foreign-key error. */
    private suspend fun unknownBoardCode(tags: List<BoardTag>): String? {
        if (tags.isEmpty()) return null
        val known = dao.boardCodes().toSet()
        return tags.firstOrNull { it.boardCode !in known }?.boardCode
    }

    private fun toItem(e: BoardCatalogEntity) = BoardItem(e.code, e.displayName, e.boardKind == "CUSTOM", e.isArchived == 1L)

    private fun group(
        rows: List<QuestionRowDb>,
        tags: Tags,
        solutions: Map<String, List<String>> = emptyMap(),
        categories: Map<String, List<String>> = tags.categories,
    ): List<SavedGroup> {
        val buckets = LinkedHashMap<String, MutableList<QuestionRowDb>>()
        for (row in rows) {
            val key = row.stimulusId ?: ("single:" + row.questionId)
            buckets.getOrPut(key) { ArrayList() }.add(row)
        }
        return buckets.values.map { list ->
            val first = list.first()
            SavedGroup(
                stimulusId = first.stimulusId,
                stimulusText = first.stimulusText.orEmpty(),
                stimulusRating = first.stimulusRating,
                subQuestions = list
                    .sortedBy { CqLabel.fromLetter(it.label)?.sortOrder ?: 9 }
                    .map {
                        SavedSubQuestion(
                            it.questionId, CqLabel.fromLetter(it.label), it.marks, it.questionText, it.shortAnswer, it.rating,
                            tags.question[it.questionId].orEmpty(), it.questionTypeId, solutions[it.questionId].orEmpty(), categories[it.questionId].orEmpty(),
                        )
                    },
                stimulusBoards = first.stimulusId?.let { tags.stimulus[it] }.orEmpty(),
                stimulusCategoryIds = first.stimulusId?.let { tags.stimulusCategories[it] }.orEmpty(),
                referenceText = first.referenceText.orEmpty(),
                unfilteredFallbackRating = list.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }
                    ?.let { kotlin.math.round(it.average()).toInt() },
            )
        }
    }

    companion object {
        private const val BAD_BOARD_MESSAGE = "বোর্ড বা সাল ঠিক নেই (সাল ১৯০০ থেকে ২২০০-এর মধ্যে হতে হবে)"

        fun draftKey(topicId: String) = "draft:type_cq:$topicId"

        /** v0.2.29: one edit draft per card. [groupKey] is "s-<stimulusId>" or "q-<questionId>" (see QuestionGroupKey). */
        fun editDraftKey(groupKey: String) = "draft:type_cq:edit:$groupKey"

        internal fun encode(d: DraftText): String = JSONObject()
            .put("v", 2)
            .put("stimulus", d.stimulus)
            .put("referenceText", d.referenceText)
            .put("questionTypeIds", JSONArray(d.questionTypeIds))
            .put("marks", JSONArray(d.marks))
            .put("solutionTexts", JSONArray(d.solutionTexts.map { JSONArray(it) }))
            .put("texts", JSONArray(d.texts))
            .put("answers", JSONArray(d.answers))
            .put("stimulusRating", d.stimulusRating ?: 0) // 0 = no rating (a rating is 1-5)
            .put("ratings", JSONArray(d.ratings.map { it ?: 0 }))
            .put("stimulusBoards", tagsToJson(d.stimulusBoards))
            .put("boards", JSONArray(d.boards.map { tagsToJson(it) }))
            .put("categoryIdsByLabel", d.categoryIdsByLabel?.let { rows -> JSONArray(rows.map { JSONArray(it) }) } ?: JSONObject.NULL)
            .toString()

        /** One tag list as `[{"b":"DHA","y":2019}, ...]` (v0.2.30c-2). */
        private fun tagsToJson(tags: List<BoardTag>): JSONArray =
            JSONArray(tags.map { JSONObject().put("b", it.boardCode).put("y", it.year) })

        /** Bad entries are skipped; a missing array (a draft from before v0.2.30c-2) is an empty list. */
        private fun tagsFromJson(a: JSONArray?): List<BoardTag> {
            if (a == null) return emptyList()
            val out = ArrayList<BoardTag>()
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val code = o.optString("b", "")
                val year = o.optInt("y", 0)
                if (code.isNotBlank() && BoardRules.isValidYear(year)) out.add(BoardTag(code, year))
            }
            return BoardRules.normalizeTags(out).take(BoardRules.MAX_TAGS_PER_BLOCK)
        }

        internal fun decode(json: String): DraftText? = try {
            val o = JSONObject(json)
            val t = o.getJSONArray("texts")
            val a = o.getJSONArray("answers")
            // Drafts written before v0.2.30 have no rating fields: they decode as "no rating".
            val r = o.optJSONArray("ratings")
            DraftText(
                stimulus = o.optString("stimulus", ""),
                texts = List(4) { t.optString(it, "") },
                answers = List(4) { a.optString(it, "") },
                stimulusRating = o.optInt("stimulusRating", 0).takeIf { it in RatingRules.MIN..RatingRules.MAX },
                ratings = List(4) { i -> r?.optInt(i, 0)?.takeIf { it in RatingRules.MIN..RatingRules.MAX } },
                stimulusBoards = tagsFromJson(o.optJSONArray("stimulusBoards")),
                boards = o.optJSONArray("boards").let { b -> List(4) { i -> tagsFromJson(b?.optJSONArray(i)) } },
                referenceText = o.optString("referenceText", ""),
                questionTypeIds = o.optJSONArray("questionTypeIds").let { a -> List(4) { i -> a?.optString(i, CqLabel.entries[i].typeId)?.takeIf { it.isNotBlank() } ?: CqLabel.entries[i].typeId } },
                marks = o.optJSONArray("marks").let { a -> List(4) { i -> a?.optDouble(i, CqLabel.entries[i].marks) ?: CqLabel.entries[i].marks } },
                solutionTexts = o.optJSONArray("solutionTexts").let { a -> List(4) { i -> a?.optJSONArray(i).let { row -> List(row?.length() ?: 0) { j -> row?.optString(j, "").orEmpty() } } } },
                categoryIdsByLabel = o.optJSONArray("categoryIdsByLabel")?.let { rows -> List(4) { i -> rows.optJSONArray(i).let { row -> List(row?.length() ?: 0) { j -> row?.optString(j, "").orEmpty() }.filter { it.isNotBlank() } } } },
            )
        } catch (e: Exception) {
            null
        }
    }
}
