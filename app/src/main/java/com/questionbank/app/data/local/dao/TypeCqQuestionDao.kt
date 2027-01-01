package com.questionbank.app.data.local.dao

import com.questionbank.app.domain.question.CardOrderRow
import com.questionbank.app.domain.question.CardOrderRules
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.FtsIdAllocator
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.data.local.entity.TypeCqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionsEntity
import com.questionbank.app.data.local.entity.TypeCqStimuliEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqSolutionPartsEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusImagesEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Keep every dynamic IN-list comfortably below SQLite's bind-parameter limit. */
private const val SQLITE_BIND_ID_CHUNK_SIZE = 400
private fun sqlIdChunks(ids: List<String>): List<List<String>> =
    ids.distinct().chunked(SQLITE_BIND_ID_CHUNK_SIZE)

/** Legacy paper title metadata for a Chapter CQ source question. */
data class QuestionPaperUsageDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "paper_id") val paperId: String,
    @ColumnInfo(name = "short_name") val shortName: String,
    @ColumnInfo(name = "title") val title: String,
)

/** Type CQ card metadata: the paper category and when this question was linked to that category's paper. */
data class TypeCqPaperCategoryUsageDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "paper_id") val paperId: String,
    @ColumnInfo(name = "short_name") val shortName: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "linked_at") val linkedAt: Long,
)

/** Stimulus image metadata for all cards in one topic; dimensions are read before decoding to prevent layout jumps. */
data class TypeCqStimulusImageWithSizeDb(
    @ColumnInfo(name = "stimulus_id") val stimulusId: String,
    @ColumnInfo(name = "image_id") val imageId: String,
    @ColumnInfo(name = "position") val position: Long,
    @ColumnInfo(name = "placement") val placement: String,
    @ColumnInfo(name = "width") val width: Long,
    @ColumnInfo(name = "height") val height: Long,
)

/** One question row joined with its stimulus text (null when the question has no stimulus). */
data class QuestionRowDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "stimulus_text") val stimulusText: String?,
    @ColumnInfo(name = "subquestion_label") val label: String,
    @ColumnInfo(name = "marks") val marks: Double,
    @ColumnInfo(name = "question_text") val questionText: String,
    @ColumnInfo(name = "short_answer") val shortAnswer: String,
    @ColumnInfo(name = "rating") val rating: Int?,
    @ColumnInfo(name = "stimulus_rating") val stimulusRating: Int?,
    @ColumnInfo(name = "question_type_id") val questionTypeId: String = "",
    @ColumnInfo(name = "reference_text") val referenceText: String? = null,
)

/** A stimulus of one topic with its text, for the plain-text part of the search. */
data class StimulusTextDb(
    @ColumnInfo(name = "stimulus_id") val stimulusId: String,
    @ColumnInfo(name = "stimulus_text") val stimulusText: String,
)

data class StoredTextDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "question_text") val questionText: String,
    @ColumnInfo(name = "short_answer") val shortAnswer: String,
    @ColumnInfo(name = "rating") val rating: Int?,
    @ColumnInfo(name = "question_type_id") val questionTypeId: String = "",
    @ColumnInfo(name = "marks") val marks: Double = 0.0,
)

/** Values for one question to insert; ids and the fts_id are decided inside the transaction. */
data class NewQuestionRow(
    val id: String,
    val typeId: String,
    val label: String,
    val marks: Double,
    val text: String,
    val answer: String,
    /** v0.2.30: 1-5 or null (the table has a CHECK for the range). */
    val rating: Int? = null,
    /** v0.2.30c: board tags of this question, stored in the same transaction (the ids are decided by the caller). */
    val tags: List<NewTagRow> = emptyList(),
    val solutionParts: List<String> = emptyList(),
    val categoryIds: List<String> = emptyList(),
    /** Complete mixed TEXT/IMAGE sequence. Empty means use the legacy text-only list above. */
    val orderedSolutionParts: List<NewSolutionPartRow> = emptyList(),
)

data class NewSolutionPartRow(
    val partId: String,
    val partType: String,
    val position: Long,
    val textContent: String?,
    val imageId: String?,
)

data class NewStimulusImageRow(val imageId: String, val placement: String, val position: Long)
data class QuestionSolutionPartsDb(val questionId: String, val parts: List<NewSolutionPartRow>)

/** One board tag to store (v0.2.30c). The position in the list becomes `sort_order`. */
data class NewTagRow(val id: String, val boardCode: String, val year: Int)

/** The wanted full tag list of one stored question (v0.2.30c); an empty list clears. */
data class QuestionBoardsDb(val questionId: String, val tags: List<NewTagRow>)

/** One stored board tag of a stimulus or a question ([ownerId] is the stimulus_id or the question_id). */
data class BoardRowDb(
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "board_code") val boardCode: String,
    @ColumnInfo(name = "year") val year: Int,
)

/** Values for one stored question whose rating changes (v0.2.30); [rating] null clears it. */
data class QuestionRatingDb(val questionId: String, val rating: Int?)

/** Values for one stored question whose text and short answer change (v0.2.28). */
data class QuestionTextUpdate(val questionId: String, val text: String, val answer: String)
data class QuestionMetadataUpdate(val questionId: String, val typeId: String, val marks: Double)
data class QuestionSolutionUpdate(val questionId: String, val parts: List<String>)
data class QuestionCategoriesDb(val questionId: String, val categoryIds: List<String>)

private const val QUESTION_SELECT_SQL =
    "SELECT q.question_id AS question_id, q.stimulus_id AS stimulus_id, s.stimulus_text AS stimulus_text, " +
        "q.subquestion_label AS subquestion_label, q.marks AS marks, q.question_text AS question_text, " +
        "q.short_answer AS short_answer, q.rating AS rating, s.rating AS stimulus_rating, " +
        "q.question_type_id AS question_type_id, s.reference_text AS reference_text " +
        "FROM type_cq_questions q LEFT JOIN type_cq_stimuli s ON s.stimulus_id = q.stimulus_id "

/** Question rows of one topic in creation order. The first (minimum sort_order) row fixes each card's list position. */
private const val QUESTION_ROWS_SQL = QUESTION_SELECT_SQL + "WHERE q.topic_id = :topicId ORDER BY q.sort_order ASC, q.question_id"

/** The rows of ONE card: all questions of a stimulus (v0.2.28). */
private const val GROUP_BY_STIMULUS_SQL =
    QUESTION_SELECT_SQL + "WHERE q.topic_id = :topicId AND q.stimulus_id = :stimulusId ORDER BY q.sort_order DESC, q.question_id"

/** The row of ONE single question without a stimulus (v0.2.28). */
private const val GROUP_BY_SINGLE_SQL =
    QUESTION_SELECT_SQL + "WHERE q.topic_id = :topicId AND q.question_id = :questionId AND q.stimulus_id IS NULL"

private const val STIMULUS_BOARDS_SELECT =
    "SELECT sb.stimulus_id AS owner_id, sb.board_code AS board_code, sb.year AS year FROM type_cq_stimulus_boards sb "
private const val QUESTION_BOARDS_SELECT =
    "SELECT qb.question_id AS owner_id, qb.board_code AS board_code, qb.year AS year FROM type_cq_question_boards qb "

private suspend fun TypeCqQuestionDao.writeStimulusTags(stimulusId: String, tags: List<NewTagRow>) {
    tags.forEachIndexed { index, tag ->
        insertStimulusBoard(TypeCqStimulusBoardsEntity(tag.id, stimulusId, tag.boardCode, tag.year.toLong(), index.toLong()))
    }
}

private suspend fun TypeCqQuestionDao.writeQuestionTags(questionId: String, tags: List<NewTagRow>) {
    tags.forEachIndexed { index, tag ->
        insertQuestionBoard(TypeCqQuestionBoardsEntity(tag.id, questionId, tag.boardCode, tag.year.toLong(), index.toLong()))
    }
}

/** Read-back helper used from inside the write transaction, before the corresponding draft is removed. */
private suspend fun TypeCqQuestionDao.boardTagsMatch(
    wantedStimulus: Pair<String, List<NewTagRow>>?,
    wantedQuestions: Map<String, List<NewTagRow>>,
): Boolean {
    fun same(actual: List<BoardRowDb>, expected: List<NewTagRow>): Boolean =
        actual.map { it.boardCode to it.year } == expected.map { it.boardCode to it.year }

    if (wantedStimulus != null) {
        val actual = stimulusBoardsIn(listOf(wantedStimulus.first))
            .filter { it.ownerId == wantedStimulus.first }
        if (!same(actual, wantedStimulus.second)) return false
    }
    if (wantedQuestions.isNotEmpty()) {
        val actual = questionBoardsIn(wantedQuestions.keys.toList()).groupBy { it.ownerId }
        if (!wantedQuestions.all { (id, expected) -> same(actual[id].orEmpty(), expected) }) return false
    }
    return true
}

/**
 * Abstract class (not an interface) because [insertGroup] is a @Transaction method with a body.
 * Room runs the whole body in one transaction: any exception rolls back the stimulus, every question, their FTS rows
 * (written by the canonical triggers) and the draft removal together.
 */
@Dao
abstract class TypeCqQuestionDao {
    @Query("SELECT name FROM type_cq_topics WHERE topic_id = :topicId")
    abstract fun observeTopicName(topicId: String): Flow<String?>


    @Query("""
        SELECT 'TYPE_CQ' AS scope, q.question_id AS question_id,
               sb.subject_id AS subject_id, sb.name AS subject_name,
               ch.chapter_id AS chapter_id, ch.name AS chapter_name,
               tp.topic_id AS container_id, tp.name AS container_name,
               q.stimulus_id AS stimulus_id, COALESCE(st.stimulus_text,'') AS stimulus_text,
               COALESCE(st.reference_text,'') AS reference_text,
               q.subquestion_label AS label, q.marks AS marks, q.question_text AS question_text,
               q.short_answer AS short_answer, q.rating AS rating, q.question_type_id AS question_type_id
        FROM type_cq_questions q
        JOIN type_cq_topics tp ON tp.topic_id=q.topic_id
        JOIN type_cq_chapters ch ON ch.chapter_id=tp.chapter_id
        JOIN type_cq_subjects sb ON sb.subject_id=ch.subject_id
        LEFT JOIN type_cq_stimuli st ON st.stimulus_id=q.stimulus_id
        WHERE q.question_id=:questionId LIMIT 1
    """)
    abstract suspend fun paperSource(questionId: String): PaperSourceRowDb?

    @Query(QUESTION_ROWS_SQL)
    abstract fun observeByTopic(topicId: String): Flow<List<QuestionRowDb>>

    /** Same rows as [observeByTopic], read once (used by the search). */
    @Query(QUESTION_ROWS_SQL)
    abstract suspend fun selectByTopic(topicId: String): List<QuestionRowDb>

    @Query(GROUP_BY_STIMULUS_SQL)
    abstract suspend fun selectByStimulus(topicId: String, stimulusId: String): List<QuestionRowDb>

    @Query(GROUP_BY_SINGLE_SQL)
    abstract suspend fun selectBySingle(topicId: String, questionId: String): List<QuestionRowDb>

    @Query("SELECT stimulus_id, stimulus_text FROM type_cq_stimuli WHERE topic_id = :topicId AND stimulus_text <> ''")
    abstract suspend fun stimuliOfTopic(topicId: String): List<StimulusTextDb>

    @Query("SELECT COUNT(*) FROM type_cq_topics WHERE topic_id = :topicId")
    abstract suspend fun countTopic(topicId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_question_types WHERE question_type_id = :typeId AND is_active = 1")
    abstract suspend fun activeQuestionTypeExists(typeId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_question_categories WHERE category_id = :categoryId AND is_archived = 0")
    abstract suspend fun activeCategory(categoryId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_question_category_links WHERE question_id = :questionId AND category_id = :categoryId")
    abstract suspend fun categoryAlreadyLinked(questionId: String, categoryId: String): Int

    @Query("SELECT * FROM type_cq_question_category_links WHERE question_id IN (:ids) ORDER BY question_id, assigned_at, category_id")
    abstract suspend fun categoryLinksInChunk(ids: List<String>): List<TypeCqQuestionCategoryLinksEntity>

    open suspend fun categoryLinksIn(ids: List<String>): List<TypeCqQuestionCategoryLinksEntity> {
        val rows = ArrayList<TypeCqQuestionCategoryLinksEntity>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(categoryLinksInChunk(chunk))
        return rows
    }

    @Query("SELECT * FROM type_cq_question_category_links WHERE question_id IN (SELECT question_id FROM type_cq_questions WHERE topic_id = :topicId) ORDER BY question_id, assigned_at, category_id")
    abstract suspend fun categoryLinksOfTopic(topicId: String): List<TypeCqQuestionCategoryLinksEntity>

    @Query("SELECT COUNT(*) FROM type_cq_question_categories WHERE category_id = :categoryId")
    abstract suspend fun categoryExists(categoryId: String): Int

    @Query("SELECT * FROM type_cq_stimulus_category_links WHERE stimulus_id IN (:ids) ORDER BY stimulus_id, assigned_at, category_id")
    abstract suspend fun stimulusCategoryLinksInChunk(ids: List<String>): List<TypeCqStimulusCategoryLinksEntity>

    open suspend fun stimulusCategoryLinksIn(ids: List<String>): List<TypeCqStimulusCategoryLinksEntity> {
        val rows = ArrayList<TypeCqStimulusCategoryLinksEntity>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(stimulusCategoryLinksInChunk(chunk))
        return rows
    }

    @Query("SELECT * FROM type_cq_stimulus_category_links WHERE stimulus_id IN (SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id = :topicId) ORDER BY stimulus_id, assigned_at, category_id")
    abstract suspend fun stimulusCategoryLinksOfTopic(topicId: String): List<TypeCqStimulusCategoryLinksEntity>

    /** Review fix P1 (option B): live versions of the two topic-level link queries, so observeGroups reloads when only a link table changes. */
    @Query("SELECT * FROM type_cq_question_category_links WHERE question_id IN (SELECT question_id FROM type_cq_questions WHERE topic_id = :topicId) ORDER BY question_id, assigned_at, category_id")
    abstract fun observeCategoryLinksOfTopic(topicId: String): Flow<List<TypeCqQuestionCategoryLinksEntity>>

    @Query("SELECT * FROM type_cq_stimulus_category_links WHERE stimulus_id IN (SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id = :topicId) ORDER BY stimulus_id, assigned_at, category_id")
    abstract fun observeStimulusCategoryLinksOfTopic(topicId: String): Flow<List<TypeCqStimulusCategoryLinksEntity>>

    @Query(STIMULUS_BOARDS_SELECT + "JOIN type_cq_stimuli s ON s.stimulus_id = sb.stimulus_id WHERE s.topic_id = :topicId ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract fun observeStimulusBoardsOfTopic(topicId: String): Flow<List<BoardRowDb>>

    @Query(QUESTION_BOARDS_SELECT + "JOIN type_cq_questions q ON q.question_id = qb.question_id WHERE q.topic_id = :topicId ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract fun observeQuestionBoardsOfTopic(topicId: String): Flow<List<BoardRowDb>>

    @Query("SELECT category_id FROM type_cq_stimulus_category_links WHERE stimulus_id = :stimulusId ORDER BY assigned_at, category_id")
    abstract suspend fun stimulusCategoryIdsFor(stimulusId: String): List<String>

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id = :questionId AND topic_id = :topicId AND stimulus_id IS NULL")
    abstract suspend fun countSingleQuestion(questionId: String, topicId: String): Int

    @Insert
    abstract suspend fun insertStimulusCategoryLink(row: TypeCqStimulusCategoryLinksEntity)

    @Query("DELETE FROM type_cq_stimulus_category_links WHERE stimulus_id = :stimulusId")
    abstract suspend fun deleteStimulusCategories(stimulusId: String)

    @Query("SELECT category_id FROM type_cq_question_category_links WHERE question_id = :questionId ORDER BY assigned_at, category_id")
    abstract suspend fun questionCategoryIdsFor(questionId: String): List<String>

    @Insert
    abstract suspend fun insertCategoryLink(row: TypeCqQuestionCategoryLinksEntity)

    @Query("DELETE FROM type_cq_question_category_links WHERE question_id = :questionId")
    abstract suspend fun deleteQuestionCategories(questionId: String)

    @Query("UPDATE type_cq_stimuli SET rating = :rating, updated_at = :now WHERE stimulus_id = :id AND topic_id = :owner")
    abstract suspend fun setStimulusCardRating(owner: String, id: String, rating: Int, now: Long): Int

    @Query("UPDATE type_cq_questions SET rating = :rating, updated_at = :now WHERE question_id = :id AND topic_id = :owner")
    abstract suspend fun setQuestionCardRating(owner: String, id: String, rating: Int, now: Long): Int

    /** Replaces the category links of a stimulus card, or the sole question of a stimulus-less card, atomically. */
    @Transaction
    open suspend fun replaceCardCategories(
        topicId: String,
        stimulusId: String?,
        singleQuestionId: String?,
        categoryIds: List<String>,
        now: Long,
    ): Boolean {
        if (topicId.isBlank() || categoryIds.any(String::isBlank) || categoryIds.distinct().size != categoryIds.size) return false
        if (stimulusId != null) {
            if (singleQuestionId != null || countStimulus(stimulusId, topicId) != 1) return false
            val previous = stimulusCategoryIdsFor(stimulusId).toSet()
            if (categoryIds.any { categoryExists(it) == 0 || (activeCategory(it) == 0 && it !in previous) }) return false
            deleteStimulusCategories(stimulusId)
            categoryIds.forEachIndexed { index, categoryId ->
                insertStimulusCategoryLink(TypeCqStimulusCategoryLinksEntity(stimulusId, categoryId, now + index))
            }
            check(stimulusCategoryIdsFor(stimulusId).toSet() == categoryIds.toSet()) {
                "Stimulus category links failed read-back"
            }
            check(touchStimulus(stimulusId, now) == 1) { "Stimulus row was not touched after category update" }
            return true
        }

        val questionId = singleQuestionId?.takeIf(String::isNotBlank) ?: return false
        if (countSingleQuestion(questionId, topicId) != 1) return false
        val previous = questionCategoryIdsFor(questionId).toSet()
        if (categoryIds.any { categoryExists(it) == 0 || (activeCategory(it) == 0 && it !in previous) }) return false
        deleteQuestionCategories(questionId)
        categoryIds.forEachIndexed { index, categoryId ->
            insertCategoryLink(TypeCqQuestionCategoryLinksEntity(questionId, categoryId, now + index))
        }
        check(questionCategoryIdsFor(questionId).toSet() == categoryIds.toSet()) {
            "Single-question category links failed read-back"
        }
        check(touchQuestion(questionId, now) == 1) { "Question row was not touched after category update" }
        return true
    }

    @Query("SELECT question_type_id FROM type_cq_questions WHERE question_id = :questionId LIMIT 1")
    abstract suspend fun questionTypeOf(questionId: String): String?

    @Query("SELECT COALESCE(MAX(fts_id), 0) FROM type_cq_questions")
    abstract suspend fun maxFtsId(): Long

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM type_cq_questions WHERE topic_id = :topicId")
    abstract suspend fun maxSortOrder(topicId: String): Long

    @Query("SELECT COUNT(*) FROM type_cq_stimuli WHERE stimulus_id = :stimulusId AND topic_id = :topicId")
    abstract suspend fun countStimulus(stimulusId: String, topicId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id IN (:ids) AND topic_id = :topicId")
    abstract suspend fun countQuestionsInChunk(ids: List<String>, topicId: String): Int

    open suspend fun countQuestionsIn(ids: List<String>, topicId: String): Int {
        var count = 0
        for (chunk in sqlIdChunks(ids)) count += countQuestionsInChunk(chunk, topicId)
        return count
    }

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id IN (:ids) AND topic_id = :topicId AND stimulus_id IS :stimulusId")
    abstract suspend fun countQuestionsInGroupChunk(ids: List<String>, topicId: String, stimulusId: String?): Int

    open suspend fun countQuestionsInGroup(ids: List<String>, topicId: String, stimulusId: String?): Int {
        var count = 0
        for (chunk in sqlIdChunks(ids)) count += countQuestionsInGroupChunk(chunk, topicId, stimulusId)
        return count
    }

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE topic_id = :topicId AND stimulus_id IS :stimulusId")
    abstract suspend fun countQuestionsInTargetGroup(topicId: String, stimulusId: String?): Int

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id IN (:ids)")
    abstract suspend fun countQuestionIdsChunk(ids: List<String>): Int

    open suspend fun countQuestionIds(ids: List<String>): Int {
        var count = 0
        for (chunk in sqlIdChunks(ids)) count += countQuestionIdsChunk(chunk)
        return count
    }

    @Query("DELETE FROM type_cq_questions WHERE question_id IN (:ids) AND topic_id = :topicId AND stimulus_id IS :stimulusId")
    abstract suspend fun deleteQuestionsInGroupChunk(ids: List<String>, topicId: String, stimulusId: String?): Int

    open suspend fun deleteQuestionsInGroup(ids: List<String>, topicId: String, stimulusId: String?): Int {
        var deleted = 0
        for (chunk in sqlIdChunks(ids)) deleted += deleteQuestionsInGroupChunk(chunk, topicId, stimulusId)
        return deleted
    }

    @Query("DELETE FROM type_cq_stimuli WHERE stimulus_id = :stimulusId AND topic_id = :topicId AND NOT EXISTS (SELECT 1 FROM type_cq_questions WHERE stimulus_id = :stimulusId)")
    abstract suspend fun deleteStimulusIfUnused(stimulusId: String, topicId: String): Int


    @Query("SELECT DISTINCT stimulus_id FROM type_cq_questions WHERE question_id IN (:ids) AND topic_id = :topicId AND stimulus_id IS NOT NULL")
    abstract suspend fun stimulusIdsForQuestionsChunk(ids: List<String>, topicId: String): List<String>

    open suspend fun stimulusIdsForQuestions(ids: List<String>, topicId: String): List<String> {
        val stimulusIds = LinkedHashSet<String>()
        for (chunk in sqlIdChunks(ids)) stimulusIds.addAll(stimulusIdsForQuestionsChunk(chunk, topicId))
        return stimulusIds.toList()
    }

    @Query("DELETE FROM type_cq_questions WHERE question_id IN (:ids) AND topic_id = :topicId")
    abstract suspend fun deleteQuestionRowsByIdsChunk(ids: List<String>, topicId: String): Int

    open suspend fun deleteQuestionRowsByIds(ids: List<String>, topicId: String): Int {
        var deleted = 0
        for (chunk in sqlIdChunks(ids)) deleted += deleteQuestionRowsByIdsChunk(chunk, topicId)
        return deleted
    }

    /** Deletes all selected complete card contents atomically. A foreign-key restriction rolls the complete selection back. */
    @Transaction
    open suspend fun deleteQuestionGroups(topicId: String, questionIds: List<String>): Boolean {
        if (topicId.isBlank() || questionIds.isEmpty() || questionIds.any(String::isBlank) || questionIds.distinct().size != questionIds.size) return false
        if (countQuestionsIn(questionIds, topicId) != questionIds.size) return false
        val stimulusIds = stimulusIdsForQuestions(questionIds, topicId).distinct()
        val deleted = deleteQuestionRowsByIds(questionIds, topicId)
        if (deleted != questionIds.size || countQuestionIds(questionIds) != 0) error("Bulk question delete read-back failed")
        stimulusIds.forEach { deleteStimulusIfUnused(it, topicId) }
        // Concept drafts of the removed cards (a stimulus card only when the stimulus itself is gone now).
        questionIds.forEach { deleteConceptDraft("q-$it") }
        stimulusIds.forEach { if (countStimulus(it, topicId) == 0) deleteConceptDraft("s-$it") }
        return true
    }

    /** Card-level delete: all question rows and their cascade-owned children are removed atomically. */
    @Transaction
    open suspend fun deleteGroup(topicId: String, stimulusId: String?, questionIds: List<String>): Boolean {
        if (topicId.isBlank() || questionIds.isEmpty() || questionIds.distinct().size != questionIds.size) return false
        if (countQuestionsInGroup(questionIds, topicId, stimulusId) != questionIds.size) return false
        val deleted = deleteQuestionsInGroup(questionIds, topicId, stimulusId)
        if (deleted != questionIds.size || countQuestionIds(questionIds) != 0) error("Question group delete read-back failed")
        if (stimulusId != null) deleteStimulusIfUnused(stimulusId, topicId)
        // The concept rows went with the card (ON DELETE CASCADE); an unsaved concept draft of the card must go too.
        if (stimulusId != null) deleteConceptDraft("s-$stimulusId") else questionIds.forEach { deleteConceptDraft("q-$it") }
        return true
    }

    /** Removes the unsaved concept-editor draft of one card (group key s-<stimulusId> or q-<questionId>), in the caller's transaction. */
    open suspend fun deleteConceptDraft(groupKey: String) {
        deleteMeta(com.questionbank.app.domain.cq.CqScopeSpec.TYPE.conceptDraftKey(groupKey))
    }

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM type_cq_questions WHERE stimulus_id = :stimulusId")
    abstract suspend fun maxSortOrderOfStimulus(stimulusId: String): Long

    @Query("UPDATE type_cq_stimuli SET stimulus_text = :text, updated_at = :now WHERE stimulus_id = :stimulusId")
    abstract suspend fun updateStimulusText(stimulusId: String, text: String, now: Long): Int

    @Query("UPDATE type_cq_stimuli SET reference_text = :text, updated_at = :now WHERE stimulus_id = :stimulusId")
    abstract suspend fun updateStimulusReference(stimulusId: String, text: String, now: Long): Int

    @Query("UPDATE type_cq_questions SET question_type_id = :typeId, marks = :marks, updated_at = :now WHERE question_id = :questionId")
    abstract suspend fun updateQuestionMetadata(questionId: String, typeId: String, marks: Double, now: Long): Int

    @Query("SELECT * FROM type_cq_solution_parts WHERE question_id = :questionId ORDER BY position, part_id")
    abstract suspend fun solutionParts(questionId: String): List<TypeCqSolutionPartsEntity>

    /** Every question (ক/খ/গ/ঘ part) of one card, for copying the whole card into a paper (step E). */
    @Query("SELECT question_id FROM type_cq_questions WHERE stimulus_id = :stimulusId ORDER BY sort_order, question_id")
    abstract suspend fun questionIdsOfStimulus(stimulusId: String): List<String>

    /** Diagnostic only (activity log): which question already owns this solution part id. */
    @Query("SELECT question_id FROM type_cq_solution_parts WHERE part_id = :partId LIMIT 1")
    abstract suspend fun ownerOfPart(partId: String): String?

    /** One-shot topic lookup for standalone search callers; no unbounded question-id IN list. */
    @Query("""
        SELECT pq.type_cq_question_id AS question_id, p.paper_id AS paper_id,
               p.short_name AS short_name, p.title AS title,
               pc.paper_category_id AS category_id, pc.name AS category_name,
               MAX(pq.created_at) AS linked_at
        FROM paper_question_items pq
        JOIN type_cq_questions q ON q.question_id = pq.type_cq_question_id
        JOIN papers p ON p.paper_id = pq.paper_id
        JOIN paper_categories pc ON pc.paper_category_id = p.paper_category_id
        WHERE q.topic_id = :topicId
        GROUP BY pq.type_cq_question_id, p.paper_id, p.short_name, p.title,
                 pc.paper_category_id, pc.name
        ORDER BY linked_at DESC, pc.paper_category_id, p.paper_id
    """)
    abstract suspend fun paperUsagesForTopic(topicId: String): List<TypeCqPaperCategoryUsageDb>

    /** Type CQ paper-category metadata for every question in one topic; Room invalidates it on all joined-table changes. */
    @Query("""
        SELECT pq.type_cq_question_id AS question_id, p.paper_id AS paper_id,
               p.short_name AS short_name, p.title AS title,
               pc.paper_category_id AS category_id, pc.name AS category_name,
               MAX(pq.created_at) AS linked_at
        FROM paper_question_items pq
        JOIN type_cq_questions q ON q.question_id = pq.type_cq_question_id
        JOIN papers p ON p.paper_id = pq.paper_id
        JOIN paper_categories pc ON pc.paper_category_id = p.paper_category_id
        WHERE q.topic_id = :topicId
        GROUP BY pq.type_cq_question_id, p.paper_id, p.short_name, p.title,
                 pc.paper_category_id, pc.name
        ORDER BY linked_at DESC, pc.paper_category_id, p.paper_id
    """)
    abstract fun observePaperUsagesForTopic(topicId: String): Flow<List<TypeCqPaperCategoryUsageDb>>

    @Query("SELECT * FROM type_cq_solution_parts WHERE question_id IN (:ids) ORDER BY question_id, position, part_id")
    abstract suspend fun solutionPartsInChunk(ids: List<String>): List<TypeCqSolutionPartsEntity>

    open suspend fun solutionPartsIn(ids: List<String>): List<TypeCqSolutionPartsEntity> {
        val rows = ArrayList<TypeCqSolutionPartsEntity>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(solutionPartsInChunk(chunk))
        return rows
    }

    /** Topic-scoped solution rows avoid expanding a large topic into thousands of SQLite bind parameters. */
    @Query("SELECT sp.* FROM type_cq_solution_parts sp JOIN type_cq_questions q ON q.question_id = sp.question_id WHERE q.topic_id = :topicId ORDER BY sp.question_id, sp.position, sp.part_id")
    abstract suspend fun solutionPartsForTopic(topicId: String): List<TypeCqSolutionPartsEntity>

    /** Reactive counterpart: solution-only edits refresh cards without relying on question-row invalidation. */
    @Query("SELECT sp.* FROM type_cq_solution_parts sp JOIN type_cq_questions q ON q.question_id = sp.question_id WHERE q.topic_id = :topicId ORDER BY sp.question_id, sp.position, sp.part_id")
    abstract fun observeSolutionPartsForTopic(topicId: String): Flow<List<TypeCqSolutionPartsEntity>>

    @Query("SELECT * FROM type_cq_stimulus_images WHERE stimulus_id = :stimulusId ORDER BY position, image_id")
    abstract suspend fun stimulusImagesFor(stimulusId: String): List<TypeCqStimulusImagesEntity>

    /** One topic-scoped batch query (image dimensions are stored with the image row). */
    @Query("""
        SELECT si.stimulus_id AS stimulus_id, si.image_id AS image_id, si.position AS position,
               si.placement AS placement, COALESCE(im.width, 0) AS width, COALESCE(im.height, 0) AS height
        FROM type_cq_stimulus_images si
        JOIN type_cq_stimuli st ON st.stimulus_id = si.stimulus_id
        LEFT JOIN type_cq_images im ON im.image_id = si.image_id
        WHERE st.topic_id = :topicId
        ORDER BY si.stimulus_id, si.position, si.image_id
    """)
    abstract suspend fun stimulusImagesOfTopic(topicId: String): List<TypeCqStimulusImageWithSizeDb>

    /** Reacts to image-link and image-dimension changes independently of question-row updates. */
    @Query("""
        SELECT si.stimulus_id AS stimulus_id, si.image_id AS image_id, si.position AS position,
               si.placement AS placement, COALESCE(im.width, 0) AS width, COALESCE(im.height, 0) AS height
        FROM type_cq_stimulus_images si
        JOIN type_cq_stimuli st ON st.stimulus_id = si.stimulus_id
        LEFT JOIN type_cq_images im ON im.image_id = si.image_id
        WHERE st.topic_id = :topicId
        ORDER BY si.stimulus_id, si.position, si.image_id
    """)
    abstract fun observeStimulusImagesOfTopic(topicId: String): Flow<List<TypeCqStimulusImageWithSizeDb>>

    @Query("SELECT COUNT(*) FROM type_cq_images WHERE image_id = :imageId")
    abstract suspend fun imageExistsForQuestion(imageId: String): Int

    @Insert
    abstract suspend fun insertStimulusImageLink(row: TypeCqStimulusImagesEntity)

    @Query("DELETE FROM type_cq_stimulus_images WHERE stimulus_id = :stimulusId")
    abstract suspend fun clearStimulusImages(stimulusId: String)

    @Query("DELETE FROM type_cq_solution_parts WHERE question_id = :questionId")
    abstract suspend fun deleteSolutionParts(questionId: String)

    @Insert
    abstract suspend fun insertSolutionPart(row: TypeCqSolutionPartsEntity)

    /**
     * part_id is a table-wide PRIMARY KEY, but the editors build ids that are only unique per draft. If another question
     * already owns [wanted] (callers delete the question's own parts first), store the part under a fresh id instead of
     * failing the whole save with "UNIQUE constraint failed: type_cq_solution_parts.part_id". Content is unchanged.
     */
    /** Editor audit: one named read-back check as PASS / FAIL; the detail (expected vs stored) is built only when it failed. */
    private suspend fun logCheck(name: String, ok: Boolean, detail: suspend () -> String = { "" }) {
        if (ok) {
            com.questionbank.app.EditorLog.verify(name, true)
        } else {
            val text = runCatching { detail() }.getOrElse { "(detail failed: ${it.message})" }
            com.questionbank.app.EditorLog.verify(name, false) { text }
        }
    }

    private fun describeParts(parts: List<TypeCqSolutionPartsEntity>): String =
        parts.sortedBy { it.position }.joinToString(" | ") {
            com.questionbank.app.EditorLog.LogPart(it.partId, it.partType, it.position, it.textContent, it.imageId).line()
        }

    private suspend fun safePartId(wanted: String): String {
        if (ownerOfPart(wanted) == null) return wanted
        val fresh = UUID.randomUUID().toString()
        com.questionbank.app.ActivityLog.event("DB-FIX", "part_id $wanted already belongs to another question; stored as $fresh")
        return fresh
    }

    // Called only from updateGroup(), whose enclosing Room transaction owns this write.
    private suspend fun replaceTextSolutionPartsWithinUpdate(questionId: String, texts: List<String>, now: Long) {
        val existing = solutionParts(questionId).sortedWith(compareBy<TypeCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
        val cleanTexts = texts.map { it.trim() }.filter { it.isNotEmpty() }
        var textIndex = 0
        val maxOldPosition = existing.maxOfOrNull { it.position } ?: -1L
        val retained = existing.mapNotNull { part ->
            if (part.partType == "TEXT") {
                val value = cleanTexts.getOrNull(textIndex++)
                value?.let { TypeCqSolutionPartsEntity(UUID.randomUUID().toString(), questionId, part.position, "TEXT", it, null, now) }
            } else {
                // A text-only edit must not move or otherwise rewrite a pre-existing image/media part.
                part
            }
        }
        val appended = cleanTexts.drop(textIndex).mapIndexed { index, value ->
            TypeCqSolutionPartsEntity(UUID.randomUUID().toString(), questionId, maxOldPosition + index + 1L, "TEXT", value, null, now)
        }
        deleteSolutionParts(questionId)
        (retained + appended).sortedBy { it.position }.forEach { insertSolutionPart(it) }
        val storedNonText = solutionParts(questionId).filter { it.partType != "TEXT" }
        check(storedNonText == existing.filter { it.partType != "TEXT" }) {
            "Non-text solution parts changed during text-only edit"
        }
    }

    @Query("UPDATE type_cq_questions SET question_text = :text, short_answer = :answer, updated_at = :now WHERE question_id = :questionId")
    abstract suspend fun updateQuestionText(questionId: String, text: String, answer: String, now: Long): Int

    @Query("UPDATE type_cq_questions SET rating = :rating, updated_at = :now WHERE question_id = :questionId")
    abstract suspend fun updateQuestionRating(questionId: String, rating: Int?, now: Long): Int

    @Query("UPDATE type_cq_stimuli SET rating = :rating, updated_at = :now WHERE stimulus_id = :stimulusId")
    abstract suspend fun updateStimulusRating(stimulusId: String, rating: Int?, now: Long): Int

    @Query("UPDATE type_cq_stimuli SET updated_at = :now WHERE stimulus_id = :stimulusId")
    abstract suspend fun touchStimulus(stimulusId: String, now: Long): Int

    @Query("UPDATE type_cq_questions SET updated_at = :now WHERE question_id = :questionId")
    abstract suspend fun touchQuestion(questionId: String, now: Long): Int

    // ---- boards and years (v0.2.30c) ----

    @Query("SELECT * FROM board_catalog ORDER BY is_archived, sort_order, display_name")
    abstract fun observeBoards(): Flow<List<BoardCatalogEntity>>

    @Query("SELECT * FROM board_catalog ORDER BY is_archived, sort_order, display_name")
    abstract suspend fun boardsOnce(): List<BoardCatalogEntity>

    @Query("SELECT code FROM board_catalog")
    abstract suspend fun boardCodes(): List<String>

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM board_catalog")
    abstract suspend fun maxBoardSortOrder(): Long

    @Insert
    abstract suspend fun insertBoard(row: BoardCatalogEntity)

    @Insert
    abstract suspend fun insertStimulusBoard(row: TypeCqStimulusBoardsEntity)

    @Insert
    abstract suspend fun insertQuestionBoard(row: TypeCqQuestionBoardsEntity)

    @Query("DELETE FROM type_cq_stimulus_boards WHERE stimulus_id = :stimulusId")
    abstract suspend fun deleteStimulusBoards(stimulusId: String)

    @Query("DELETE FROM type_cq_question_boards WHERE question_id = :questionId")
    abstract suspend fun deleteQuestionBoards(questionId: String)

    /** Tags of every stimulus of one topic, in the order they were chosen. */
    @Query(STIMULUS_BOARDS_SELECT + "JOIN type_cq_stimuli s ON s.stimulus_id = sb.stimulus_id WHERE s.topic_id = :topicId ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract suspend fun stimulusBoardsOfTopic(topicId: String): List<BoardRowDb>

    /** Tags of every question of one topic, in the order they were chosen. */
    @Query(QUESTION_BOARDS_SELECT + "JOIN type_cq_questions q ON q.question_id = qb.question_id WHERE q.topic_id = :topicId ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract suspend fun questionBoardsOfTopic(topicId: String): List<BoardRowDb>

    /** For a few stimuli only (one card, the read-back): never call it with a topic-sized list. */
    @Query(STIMULUS_BOARDS_SELECT + "WHERE sb.stimulus_id IN (:ids) ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract suspend fun stimulusBoardsInChunk(ids: List<String>): List<BoardRowDb>

    open suspend fun stimulusBoardsIn(ids: List<String>): List<BoardRowDb> {
        val rows = ArrayList<BoardRowDb>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(stimulusBoardsInChunk(chunk))
        return rows
    }

    /** For read-back paths; large ID lists are split before Room binds them. */
    @Query(QUESTION_BOARDS_SELECT + "WHERE qb.question_id IN (:ids) ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract suspend fun questionBoardsInChunk(ids: List<String>): List<BoardRowDb>

    open suspend fun questionBoardsIn(ids: List<String>): List<BoardRowDb> {
        val rows = ArrayList<BoardRowDb>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(questionBoardsInChunk(chunk))
        return rows
    }

    @Insert
    abstract suspend fun insertStimulus(row: TypeCqStimuliEntity)

    @Insert
    abstract suspend fun insertQuestion(row: TypeCqQuestionsEntity)

    @Query("SELECT question_id, question_text, short_answer, rating, question_type_id, marks FROM type_cq_questions WHERE question_id IN (:ids)")
    abstract suspend fun readBackChunk(ids: List<String>): List<StoredTextDb>

    open suspend fun readBack(ids: List<String>): List<StoredTextDb> {
        val rows = ArrayList<StoredTextDb>()
        for (chunk in sqlIdChunks(ids)) rows.addAll(readBackChunk(chunk))
        return rows
    }

    @Query("SELECT stimulus_text FROM type_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun readStimulusText(stimulusId: String): String?

    @Query("SELECT reference_text FROM type_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun readStimulusReference(stimulusId: String): String?

    /** The stored stimulus rating (null when none, and also null when the stimulus does not exist: the callers check existence first). */
    @Query("SELECT rating FROM type_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun readStimulusRating(stimulusId: String): Int?

    @Query("SELECT value_json FROM app_metadata WHERE \"key\" = :key")
    abstract suspend fun getMeta(key: String): String?

    @Query("INSERT OR REPLACE INTO app_metadata(\"key\", value_json, updated_at) VALUES(:key, :json, :now)")
    abstract suspend fun putMeta(key: String, json: String, now: Long)

    @Query("DELETE FROM app_metadata WHERE \"key\" = :key")
    abstract suspend fun deleteMeta(key: String)

    // ---- concept travelling with a copied card (plan C1-গ) -------------------------------------------------

    @Query("SELECT * FROM type_cq_concepts WHERE stimulus_id = :stimulusId")
    abstract suspend fun conceptOfStimulus(stimulusId: String): TypeCqConceptsEntity?

    @Query("SELECT * FROM type_cq_concepts WHERE question_id = :questionId")
    abstract suspend fun conceptOfQuestion(questionId: String): TypeCqConceptsEntity?

    @Query("SELECT * FROM type_cq_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun conceptPartsOf(conceptId: String): List<TypeCqConceptPartsEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCopiedConcept(row: TypeCqConceptsEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCopiedConceptParts(rows: List<TypeCqConceptPartsEntity>)

    @Query("SELECT COUNT(*) FROM type_cq_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun conceptPartCount(conceptId: String): Int

    /** Returns false (and writes nothing) when the topic no longer exists. The concept of a card copy is strict: an unacceptable one throws and rolls the card back. */
    @Transaction
    open suspend fun insertGroup(
        topicId: String,
        stimulusId: String?,
        stimulusText: String,
        referenceText: String,
        stimulusRating: Int?,
        stimulusTags: List<NewTagRow>,
        items: List<NewQuestionRow>,
        now: Long,
        draftKey: String,
        editorDraftKey: String? = null,
        stimulusImageRows: List<NewStimulusImageRow> = emptyList(),
        stimulusCategoryIds: List<String> = emptyList(),
        conceptCopy: NewConceptCopy? = null,
    ): Boolean = insertGroupInternal(
        topicId, stimulusId, stimulusText, referenceText, stimulusRating, stimulusTags, items, now, draftKey, editorDraftKey,
        stimulusImageRows, stimulusCategoryIds, conceptCopy, soft = false,
    ) is GroupInsertResult.Written

    /**
     * Plan ফ৪: the "soft" door for the folder import. Same card writes and read-back checks as [insertGroup]; the difference is the
     * concept: it is checked first ([ImportConceptCheck]) and an unacceptable one is left out whole, with the reason, while the card is
     * still written. A concept that passed the check but fails its read-back throws (serious database trouble): the whole card rolls back.
     */
    @Transaction
    open suspend fun insertGroupForImport(
        topicId: String,
        stimulusId: String?,
        stimulusText: String,
        referenceText: String,
        stimulusRating: Int?,
        stimulusTags: List<NewTagRow>,
        items: List<NewQuestionRow>,
        now: Long,
        draftKey: String,
        editorDraftKey: String? = null,
        stimulusImageRows: List<NewStimulusImageRow> = emptyList(),
        stimulusCategoryIds: List<String> = emptyList(),
        conceptCopy: NewConceptCopy? = null,
    ): GroupInsertResult = insertGroupInternal(
        topicId, stimulusId, stimulusText, referenceText, stimulusRating, stimulusTags, items, now, draftKey, editorDraftKey,
        stimulusImageRows, stimulusCategoryIds, conceptCopy, soft = true,
    )

    /** Not a DAO query: runs inside the transaction of the public door that called it. */
    protected open suspend fun insertGroupInternal(
        topicId: String,
        stimulusId: String?,
        stimulusText: String,
        referenceText: String,
        stimulusRating: Int?,
        stimulusTags: List<NewTagRow>,
        items: List<NewQuestionRow>,
        now: Long,
        draftKey: String,
        editorDraftKey: String? = null,
        stimulusImageRows: List<NewStimulusImageRow> = emptyList(),
        stimulusCategoryIds: List<String> = emptyList(),
        conceptCopy: NewConceptCopy? = null,
        soft: Boolean,
    ): GroupInsertResult {
        if (topicId.isBlank() || countTopic(topicId) == 0) return GroupInsertResult.NotWritten
        // Plan ফ৪: the import door judges the concept BEFORE the first write; a refused concept is left out whole and the card is still written.
        val conceptSkipped: String? = if (soft && conceptCopy != null && conceptCopy.parts.isNotEmpty()) {
            ImportConceptCheck.refusal(conceptCopy, hasOwner = stimulusId != null || items.size == 1) { imageExistsForQuestion(it) > 0 }
        } else null
        val conceptToWrite = if (conceptSkipped == null) conceptCopy?.takeIf { it.parts.isNotEmpty() } else null
        if (items.map { it.label }.distinct().size != items.size) return GroupInsertResult.NotWritten
        if (items.any { activeQuestionTypeExists(it.typeId) == 0 }) return GroupInsertResult.NotWritten
        if (items.any { item -> item.categoryIds.any(String::isBlank) || item.categoryIds.distinct().size != item.categoryIds.size || item.categoryIds.any { activeCategory(it) == 0 } }) return GroupInsertResult.NotWritten
        if (stimulusId == null && (stimulusImageRows.isNotEmpty() || stimulusCategoryIds.isNotEmpty())) return GroupInsertResult.NotWritten
        if (stimulusCategoryIds.any(String::isBlank) || stimulusCategoryIds.distinct().size != stimulusCategoryIds.size || stimulusCategoryIds.any { categoryExists(it) == 0 }) return GroupInsertResult.NotWritten
        if (stimulusImageRows.any { it.imageId.isBlank() || it.placement !in setOf("TOP", "BOTTOM") || imageExistsForQuestion(it.imageId) == 0 }) return GroupInsertResult.NotWritten
        if (items.any { item -> item.orderedSolutionParts.any { part ->
                part.partType !in setOf("TEXT", "IMAGE") ||
                    (part.partType == "TEXT" && (part.textContent == null || part.imageId != null)) ||
                    (part.partType == "IMAGE" && (part.imageId.isNullOrBlank() || part.textContent != null || (part.imageId?.let { imageExistsForQuestion(it) } ?: 0) == 0))
            } }) return GroupInsertResult.NotWritten
        if (stimulusId != null) {
            insertStimulus(TypeCqStimuliEntity(stimulusId, topicId, stimulusText, stimulusRating?.toLong(), referenceText, now, now))
            writeStimulusTags(stimulusId, stimulusTags)
            stimulusCategoryIds.forEachIndexed { index, categoryId ->
                insertStimulusCategoryLink(TypeCqStimulusCategoryLinksEntity(stimulusId, categoryId, now + index))
            }
            stimulusImageRows.sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId }).forEachIndexed { index, row ->
                insertStimulusImageLink(TypeCqStimulusImagesEntity(stimulusId, row.imageId, index.toLong(), row.placement))
            }
        }
        val ids = FtsIdAllocator(maxFtsId())
        var order = maxSortOrder(topicId)
        for (item in items) {
            order += 1
            insertQuestion(
                TypeCqQuestionsEntity(
                    questionId = item.id,
                    ftsId = ids.next(),
                    stimulusId = stimulusId,
                    topicId = topicId,
                    questionTypeId = item.typeId,
                    subquestionLabel = item.label,
                    marks = item.marks,
                    questionText = item.text,
                    shortAnswer = item.answer,
                    rating = item.rating?.toLong(),
                    sortOrder = order,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            writeQuestionTags(item.id, item.tags)
            item.categoryIds.forEachIndexed { index, categoryId -> insertCategoryLink(TypeCqQuestionCategoryLinksEntity(item.id, categoryId, now + index)) }
            if (item.orderedSolutionParts.isNotEmpty()) {
                item.orderedSolutionParts.sortedWith(compareBy<NewSolutionPartRow> { it.position }.thenBy { it.partId }).forEach { part ->
                    insertSolutionPart(TypeCqSolutionPartsEntity(safePartId(part.partId), item.id, part.position, part.partType, part.textContent, part.imageId, now))
                }
            } else {
                item.solutionParts.forEachIndexed { index, text -> insertSolutionPart(TypeCqSolutionPartsEntity(UUID.randomUUID().toString(), item.id, index.toLong(), "TEXT", text, null, now)) }
            }
        }
        val storedRows = readBack(items.map { it.id }).associateBy { it.questionId }
        val questionsMatch = items.all { item ->
            val stored = storedRows[item.id]
            stored != null && stored.questionText == item.text && stored.shortAnswer == item.answer &&
                stored.rating == item.rating && stored.questionTypeId == item.typeId && stored.marks == item.marks
        }
        val solutionsMatch = items.all { item ->
            val stored = solutionParts(item.id).sortedWith(compareBy<TypeCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
            if (item.orderedSolutionParts.isNotEmpty()) {
                stored.map { Triple(it.partType, it.textContent, it.imageId) } == item.orderedSolutionParts.sortedBy { it.position }.map { Triple(it.partType, it.textContent, it.imageId) }
            } else stored.filter { it.partType == "TEXT" }.mapNotNull { it.textContent } == item.solutionParts
        }
        val stimulusMatch = stimulusId == null || (
            readStimulusText(stimulusId) == stimulusText && readStimulusReference(stimulusId) == referenceText &&
                readStimulusRating(stimulusId) == stimulusRating
            )
        val boardsMatch = boardTagsMatch(
            if (stimulusId != null) stimulusId to stimulusTags else null,
            items.associate { it.id to it.tags },
        )
        val categoriesByQuestion = categoryLinksIn(items.map { it.id }).groupBy({ it.questionId }, { it.categoryId })
        val categoriesMatch = items.all { item -> categoriesByQuestion[item.id].orEmpty().toSet() == item.categoryIds.toSet() }
        val stimulusCategoriesMatch = stimulusId == null || stimulusCategoryIdsFor(stimulusId).toSet() == stimulusCategoryIds.toSet()
        val stimulusImagesMatch = stimulusId == null || stimulusImagesFor(stimulusId).map { Triple(it.imageId, it.placement, it.position) } ==
            stimulusImageRows.sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId }).mapIndexed { index, it -> Triple(it.imageId, it.placement, index.toLong()) }
        val insertLog = com.questionbank.app.EditorLog
        logCheck("new questions (text / answer / rating / type / marks)", questionsMatch) {
            buildString {
                for (item in items) {
                    val stored = storedRows[item.id]
                    append("q=${item.id.take(8)} text{${insertLog.describe(item.text)}} storedText{${insertLog.describe(stored?.questionText)}} ")
                    append("answer{${insertLog.describe(item.answer)}} storedAnswer{${insertLog.describe(stored?.shortAnswer)}} ; ")
                }
            }
        }
        logCheck("new solution parts", solutionsMatch) {
            buildString {
                for (item in items) append("q=${item.id.take(8)} stored=").append(describeParts(solutionParts(item.id))).append(" ; ")
            }
        }
        logCheck("stimulus text / reference / rating", stimulusMatch) {
            "expectedText{${insertLog.describe(stimulusText)}} storedText{${insertLog.describe(stimulusId?.let { readStimulusText(it) })}} " +
                "expectedReference{${insertLog.describe(referenceText)}} storedReference{${insertLog.describe(stimulusId?.let { readStimulusReference(it) })}}"
        }
        logCheck("boards", boardsMatch)
        logCheck("categories", categoriesMatch) {
            items.joinToString(" ; ") { "q=${it.id.take(8)} expected=${it.categoryIds.sorted()} stored=${categoriesByQuestion[it.id].orEmpty().sorted()}" }
        }
        logCheck("stimulus categories", stimulusCategoriesMatch) {
            "expected=${stimulusCategoryIds.sorted()} stored=${stimulusId?.let { stimulusCategoryIdsFor(it).sorted() }.orEmpty()}"
        }
        logCheck("stimulus images", stimulusImagesMatch) {
            "expected=${stimulusImageRows.sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId }).mapIndexed { i, r -> "${r.imageId.take(12)}:${r.placement}#$i" }} " +
                "stored=${stimulusId?.let { sid -> stimulusImagesFor(sid).map { "${it.imageId.take(12)}:${it.placement}#${it.position}" } }}"
        }
        check(questionsMatch && solutionsMatch && stimulusMatch && boardsMatch && categoriesMatch && stimulusCategoriesMatch && stimulusImagesMatch) {
            "Type_CQ insert read-back mismatch; transaction rolled back"
        }
        if (conceptToWrite != null) {
            // The concept belongs to the card: the stimulus, or the one stand-alone question. Any failure here throws and
            // rolls back the whole card, so a copy never exists without its concept.
            val ownerQuestionId = if (stimulusId == null) items.singleOrNull()?.id else null
            check(stimulusId != null || ownerQuestionId != null) { "Type_CQ concept copy needs a stimulus or one question" }
            insertCopiedConcept(TypeCqConceptsEntity(conceptToWrite.conceptId, stimulusId, ownerQuestionId, conceptToWrite.categoryId, now, now))
            insertCopiedConceptParts(conceptToWrite.parts.mapIndexed { index, part ->
                TypeCqConceptPartsEntity(part.partId, conceptToWrite.conceptId, index.toLong(), part.partType, part.textContent, part.imageId, now)
            })
            check(conceptPartCount(conceptToWrite.conceptId) == conceptToWrite.parts.size) { "Type_CQ concept copy read-back mismatch; transaction rolled back" }
        }
        deleteMeta(draftKey)
        editorDraftKey?.let { deleteMeta(it) }
        return GroupInsertResult.Written(conceptToWrite?.parts?.size ?: 0, conceptSkipped)
    }
    /**
     * Changes an existing group in ONE transaction (v0.2.28). Returns false, having written nothing, when the topic, the stimulus
     * or one of the questions no longer exists (everything is checked before the first write). Any exception rolls back every
     * write of this call. The `trg_type_question_fts_update` trigger keeps the FTS rows in step with the new texts.
     *
     * New rows use the group's current maximum sort_order. The Type CQ list is ordered ASC, so the group's earliest
     * (minimum) sort_order fixes its card position; adding a later label cannot move that card.
     *
     * v0.2.29: [draftKey] (the edit draft of this card) is deleted in the same transaction, after every write succeeded.
     */
    @Transaction
    open suspend fun updateGroup(
        topicId: String,
        stimulusId: String?,
        newStimulusText: String?,
        newReferenceText: String?,
        updates: List<QuestionTextUpdate>,
        metadataUpdates: List<QuestionMetadataUpdate>,
        solutionUpdates: List<QuestionSolutionUpdate>,
        adds: List<NewQuestionRow>,
        now: Long,
        draftKey: String,
        changeStimulusRating: Boolean,
        newStimulusRating: Int?,
        ratingUpdates: List<QuestionRatingDb>,
        changeStimulusBoards: Boolean,
        newStimulusBoards: List<NewTagRow>,
        boardUpdates: List<QuestionBoardsDb>,
        deletes: List<String> = emptyList(),
        categoryUpdates: List<QuestionCategoriesDb> = emptyList(),
        editorDraftKey: String? = null,
        solutionPartUpdates: List<QuestionSolutionPartsDb> = emptyList(),
        stimulusImageReplacement: List<NewStimulusImageRow>? = null,
    ): Boolean {
        if (topicId.isBlank() || countTopic(topicId) == 0) return false
        if (stimulusId != null && countStimulus(stimulusId, topicId) == 0) return false
        if (stimulusId == null && deletes.isNotEmpty()) return false
        if (deletes.distinct().size != deletes.size || deletes.any(String::isBlank)) return false
        val editedIds = (updates.map { it.questionId } + metadataUpdates.map { it.questionId } + solutionUpdates.map { it.questionId } +
            solutionPartUpdates.map { it.questionId } + ratingUpdates.map { it.questionId } + boardUpdates.map { it.questionId } + categoryUpdates.map { it.questionId }).toSet()
        if (deletes.any { it in editedIds }) return false
        val affectedIds = (editedIds + deletes).toList()
        if (affectedIds.isNotEmpty() && countQuestionsInGroup(affectedIds, topicId, stimulusId) != affectedIds.size) return false
        if (deletes.isNotEmpty() && countQuestionsInTargetGroup(topicId, stimulusId) - deletes.size + adds.size <= 0) return false
        if (updates.isNotEmpty() && countQuestionsInGroup(updates.map { it.questionId }, topicId, stimulusId) != updates.size) return false
        if (metadataUpdates.isNotEmpty() && countQuestionsInGroup(metadataUpdates.map { it.questionId }, topicId, stimulusId) != metadataUpdates.size) return false
        if (metadataUpdates.any { activeQuestionTypeExists(it.typeId) == 0 && questionTypeOf(it.questionId) != it.typeId }) return false
        if (solutionUpdates.isNotEmpty() && countQuestionsInGroup(solutionUpdates.map { it.questionId }, topicId, stimulusId) != solutionUpdates.size) return false
        if (solutionPartUpdates.isNotEmpty() && countQuestionsInGroup(solutionPartUpdates.map { it.questionId }, topicId, stimulusId) != solutionPartUpdates.size) return false
        if (solutionPartUpdates.map { it.questionId }.distinct().size != solutionPartUpdates.size) return false
        if (solutionPartUpdates.any { update -> update.parts.map { it.partId }.distinct().size != update.parts.size || update.parts.any { part ->
                part.partType !in setOf("TEXT", "IMAGE") ||
                    (part.partType == "TEXT" && (part.textContent == null || part.imageId != null)) ||
                    (part.partType == "IMAGE" && (part.imageId.isNullOrBlank() || part.textContent != null || (part.imageId?.let { imageExistsForQuestion(it) } ?: 0) == 0))
            } }) return false
        if (stimulusImageReplacement != null && (stimulusId == null || stimulusImageReplacement.any { row ->
                row.imageId.isBlank() || row.placement !in setOf("TOP", "BOTTOM") || imageExistsForQuestion(row.imageId) == 0
            })) return false
        if (ratingUpdates.isNotEmpty() && countQuestionsInGroup(ratingUpdates.map { it.questionId }, topicId, stimulusId) != ratingUpdates.size) return false
        if (changeStimulusRating && stimulusId == null) return false
        if (boardUpdates.isNotEmpty() && countQuestionsInGroup(boardUpdates.map { it.questionId }, topicId, stimulusId) != boardUpdates.size) return false
        if (categoryUpdates.isNotEmpty() && countQuestionsInGroup(categoryUpdates.map { it.questionId }, topicId, stimulusId) != categoryUpdates.size) return false
        if (adds.isNotEmpty() && stimulusId == null) return false
        if (adds.any { activeQuestionTypeExists(it.typeId) == 0 }) return false
        if (adds.any { item -> item.categoryIds.any(String::isBlank) || item.categoryIds.distinct().size != item.categoryIds.size || item.categoryIds.any { activeCategory(it) == 0 } }) return false
        if (adds.any { item -> item.orderedSolutionParts.map { it.partId }.distinct().size != item.orderedSolutionParts.size || item.orderedSolutionParts.any { part ->
                part.partType !in setOf("TEXT", "IMAGE") ||
                    (part.partType == "TEXT" && (part.textContent == null || part.imageId != null)) ||
                    (part.partType == "IMAGE" && (part.imageId.isNullOrBlank() || part.textContent != null || (part.imageId?.let { imageExistsForQuestion(it) } ?: 0) == 0))
            } }) return false
        if (categoryUpdates.any { update -> update.categoryIds.any(String::isBlank) || update.categoryIds.distinct().size != update.categoryIds.size }) return false
        if (categoryUpdates.any { update -> update.categoryIds.any { activeCategory(it) == 0 && categoryAlreadyLinked(update.questionId, it) == 0 } }) return false
        if (changeStimulusBoards && stimulusId == null) return false
        if (newStimulusText != null) {
            val sid = checkNotNull(stimulusId) { "stimulus text given for a group without a stimulus" }
            check(updateStimulusText(sid, newStimulusText, now) == 1) { "stimulus row was not updated" }
        }
        if (newReferenceText != null) {
            val sid = checkNotNull(stimulusId) { "reference text given for a group without a stimulus" }
            check(updateStimulusReference(sid, newReferenceText, now) == 1) { "stimulus reference was not updated" }
        }
        if (changeStimulusRating) {
            val sid = checkNotNull(stimulusId) { "stimulus rating given for a group without a stimulus" }
            check(updateStimulusRating(sid, newStimulusRating, now) == 1) { "stimulus rating was not updated" }
        }
        for (u in updates) {
            check(updateQuestionText(u.questionId, u.text, u.answer, now) == 1) { "question row was not updated" }
        }
        for (r in ratingUpdates) {
            check(updateQuestionRating(r.questionId, r.rating, now) == 1) { "question rating was not updated" }
        }
        for (m in metadataUpdates) {
            require(m.marks.isFinite() && m.marks > 0.0) { "marks out of range" }
            check(updateQuestionMetadata(m.questionId, m.typeId, m.marks, now) == 1) { "question metadata was not updated" }
        }
        for (u in solutionUpdates) {
            replaceTextSolutionPartsWithinUpdate(u.questionId, u.parts, now)
            check(touchQuestion(u.questionId, now) == 1) { "question solution was not updated" }
        }
        for (u in solutionPartUpdates) {
            deleteSolutionParts(u.questionId)
            u.parts.sortedWith(compareBy<NewSolutionPartRow> { it.position }.thenBy { it.partId }).forEach { part ->
                insertSolutionPart(TypeCqSolutionPartsEntity(safePartId(part.partId), u.questionId, part.position, part.partType, part.textContent, part.imageId, now))
            }
            check(touchQuestion(u.questionId, now) == 1) { "question mixed solution was not updated" }
        }
        if (stimulusImageReplacement != null) {
            val sid = checkNotNull(stimulusId) { "stimulus images supplied for a group without a stimulus" }
            clearStimulusImages(sid)
            stimulusImageReplacement.sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId }).forEachIndexed { index, row ->
                insertStimulusImageLink(TypeCqStimulusImagesEntity(sid, row.imageId, index.toLong(), row.placement))
            }
            check(touchStimulus(sid, now) == 1) { "stimulus images were not attached" }
        }
        if (changeStimulusBoards) {
            val sid = checkNotNull(stimulusId) { "stimulus boards given for a group without a stimulus" }
            deleteStimulusBoards(sid)
            writeStimulusTags(sid, newStimulusBoards)
            check(touchStimulus(sid, now) == 1) { "stimulus row was not touched" }
        }
        for (b in boardUpdates) {
            deleteQuestionBoards(b.questionId)
            writeQuestionTags(b.questionId, b.tags)
            check(touchQuestion(b.questionId, now) == 1) { "question row was not touched" }
        }
        for (categoryUpdate in categoryUpdates) {
            deleteQuestionCategories(categoryUpdate.questionId)
            categoryUpdate.categoryIds.sorted().forEach { categoryId ->
                insertCategoryLink(TypeCqQuestionCategoryLinksEntity(categoryUpdate.questionId, categoryId, now))
            }
            check(touchQuestion(categoryUpdate.questionId, now) == 1) { "question categories were not updated" }
        }
        if (adds.isNotEmpty()) {
            val sid = checkNotNull(stimulusId) { "new sub-question needs a stimulus" }
            val ids = FtsIdAllocator(maxFtsId())
            val order = maxSortOrderOfStimulus(sid)
            for (item in adds) {
                insertQuestion(
                    TypeCqQuestionsEntity(
                        questionId = item.id,
                        ftsId = ids.next(),
                        stimulusId = sid,
                        topicId = topicId,
                        questionTypeId = item.typeId,
                        subquestionLabel = item.label,
                        marks = item.marks,
                        questionText = item.text,
                        shortAnswer = item.answer,
                        rating = item.rating?.toLong(),
                        sortOrder = order,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                writeQuestionTags(item.id, item.tags)
                item.categoryIds.forEach { categoryId -> insertCategoryLink(TypeCqQuestionCategoryLinksEntity(item.id, categoryId, now)) }
                if (item.orderedSolutionParts.isNotEmpty()) {
                    item.orderedSolutionParts.sortedWith(compareBy<NewSolutionPartRow> { it.position }.thenBy { it.partId }).forEach { part ->
                        insertSolutionPart(TypeCqSolutionPartsEntity(safePartId(part.partId), item.id, part.position, part.partType, part.textContent, part.imageId, now))
                    }
                } else {
                    item.solutionParts.forEachIndexed { index, text -> insertSolutionPart(TypeCqSolutionPartsEntity(UUID.randomUUID().toString(), item.id, index.toLong(), "TEXT", text, null, now)) }
                }
            }
        }
        if (deletes.isNotEmpty()) {
            check(deleteQuestionsInGroup(deletes, topicId, stimulusId) == deletes.size) { "explicit question deletion failed" }
            check(countQuestionIds(deletes) == 0) { "deleted question is still present" }
        }
        val checkedIds = (updates.map { it.questionId } + metadataUpdates.map { it.questionId } +
            solutionUpdates.map { it.questionId } + solutionPartUpdates.map { it.questionId } + ratingUpdates.map { it.questionId } + categoryUpdates.map { it.questionId } + adds.map { it.id }).distinct()
        val storedRows = if (checkedIds.isEmpty()) emptyMap() else readBack(checkedIds).associateBy { it.questionId }
        val textMatches = updates.all { update ->
            val stored = storedRows[update.questionId]
            stored != null && stored.questionText == update.text && stored.shortAnswer == update.answer
        }
        val metadataMatches = metadataUpdates.all { update ->
            val stored = storedRows[update.questionId]
            stored != null && stored.questionTypeId == update.typeId && stored.marks == update.marks
        }
        val ratingsMatch = ratingUpdates.all { update -> storedRows[update.questionId]?.rating == update.rating }
        val addedRowsMatch = adds.all { item ->
            val stored = storedRows[item.id]
            stored != null && stored.questionText == item.text && stored.shortAnswer == item.answer &&
                stored.rating == item.rating && stored.questionTypeId == item.typeId && stored.marks == item.marks
        }
        val solutionTextOnlyMatch = solutionUpdates.all { update ->
            solutionParts(update.questionId).filter { it.partType == "TEXT" }.mapNotNull { it.textContent } == update.parts
        }
        val solutionOrderedMatch = solutionPartUpdates.all { update ->
            solutionParts(update.questionId).sortedBy { it.position }.map { Triple(it.partType, it.textContent, it.imageId) } ==
                update.parts.sortedBy { it.position }.map { Triple(it.partType, it.textContent, it.imageId) }
        }
        val solutionAddedMatch = adds.all { item ->
            val stored = solutionParts(item.id).sortedBy { it.position }
            if (item.orderedSolutionParts.isNotEmpty()) stored.map { Triple(it.partType, it.textContent, it.imageId) } ==
                item.orderedSolutionParts.sortedBy { it.position }.map { Triple(it.partType, it.textContent, it.imageId) }
            else stored.filter { it.partType == "TEXT" }.mapNotNull { it.textContent } == item.solutionParts
        }
        val solutionsMatch = solutionTextOnlyMatch && solutionOrderedMatch && solutionAddedMatch
        val stimulusMatch = stimulusId == null || (
            (newStimulusText == null || readStimulusText(stimulusId) == newStimulusText) &&
                (newReferenceText == null || readStimulusReference(stimulusId) == newReferenceText) &&
                (!changeStimulusRating || readStimulusRating(stimulusId) == newStimulusRating)
            )
        val categoryRows = if (checkedIds.isEmpty()) emptyList() else categoryLinksIn(checkedIds)
        val storedCategories = categoryRows.groupBy({ it.questionId }, { it.categoryId })
        val categoriesMatch = categoryUpdates.all { storedCategories[it.questionId].orEmpty().toSet() == it.categoryIds.toSet() } &&
            adds.all { storedCategories[it.id].orEmpty().toSet() == it.categoryIds.toSet() }
        val wantedQuestionBoards = boardUpdates.associate { it.questionId to it.tags } + adds.associate { it.id to it.tags }
        val boardsMatch = boardTagsMatch(
            if (changeStimulusBoards && stimulusId != null) stimulusId to newStimulusBoards else null,
            wantedQuestionBoards,
        )
        val stimulusImagesMatch = stimulusImageReplacement == null || stimulusId?.let { sid ->
            stimulusImagesFor(sid).map { Triple(it.imageId, it.placement, it.position) } == stimulusImageReplacement
                .sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId })
                .mapIndexed { index, it -> Triple(it.imageId, it.placement, index.toLong()) }
        } == true
        val log = com.questionbank.app.EditorLog
        logCheck("question text / short answer", textMatches) {
            updates.filterNot { u -> storedRows[u.questionId]?.let { it.questionText == u.text && it.shortAnswer == u.answer } == true }
                .joinToString(" ; ") { u ->
                    "q=${u.questionId.take(8)} expectedText{${log.describe(u.text)}} storedText{${log.describe(storedRows[u.questionId]?.questionText)}} " +
                        "expectedAnswer{${log.describe(u.answer)}} storedAnswer{${log.describe(storedRows[u.questionId]?.shortAnswer)}}"
                }
        }
        logCheck("question type / marks", metadataMatches) {
            metadataUpdates.joinToString(" ; ") { "q=${it.questionId.take(8)} expected type=${it.typeId} marks=${it.marks} stored type=${storedRows[it.questionId]?.questionTypeId} marks=${storedRows[it.questionId]?.marks}" }
        }
        logCheck("ratings", ratingsMatch) {
            ratingUpdates.joinToString(" ; ") { "q=${it.questionId.take(8)} expected=${it.rating} stored=${storedRows[it.questionId]?.rating}" }
        }
        logCheck("added sub-questions", addedRowsMatch) {
            adds.joinToString(" ; ") { "q=${it.id.take(8)} text{${log.describe(it.text)}} storedText{${log.describe(storedRows[it.id]?.questionText)}}" }
        }
        logCheck("solution (text-only path)", solutionTextOnlyMatch) {
            buildString {
                for (u in solutionUpdates) {
                    append("q=${u.questionId.take(8)} expectedTexts=")
                    append(u.parts.withIndex().joinToString(",") { (i, t) -> "[$i]{${log.describe(t)}}" })
                    append(" storedParts=").append(describeParts(solutionParts(u.questionId))).append(" ; ")
                }
            }
        }
        logCheck("solution (ordered text+image path)", solutionOrderedMatch) {
            buildString {
                for (u in solutionPartUpdates) {
                    append("q=${u.questionId.take(8)} expected=")
                    append(u.parts.sortedBy { it.position }.joinToString(" | ") {
                        com.questionbank.app.EditorLog.LogPart(it.partId, it.partType, it.position, it.textContent, it.imageId).line()
                    })
                    append(" stored=").append(describeParts(solutionParts(u.questionId))).append(" ; ")
                }
            }
        }
        logCheck("solution (added sub-questions)", solutionAddedMatch) {
            buildString {
                for (item in adds) append("q=${item.id.take(8)} stored=").append(describeParts(solutionParts(item.id))).append(" ; ")
            }
        }
        logCheck("stimulus text / reference / rating", stimulusMatch) {
            "expectedText{${log.describe(newStimulusText)}} storedText{${log.describe(stimulusId?.let { readStimulusText(it) })}} " +
                "expectedReference{${log.describe(newReferenceText)}} storedReference{${log.describe(stimulusId?.let { readStimulusReference(it) })}} " +
                "expectedRating=$newStimulusRating storedRating=${stimulusId?.let { readStimulusRating(it) }}"
        }
        logCheck("boards", boardsMatch) { "boardUpdates=${boardUpdates.size} adds=${adds.size} stimulusBoardsChanged=$changeStimulusBoards" }
        logCheck("categories", categoriesMatch) {
            categoryUpdates.joinToString(" ; ") { "q=${it.questionId.take(8)} expected=${it.categoryIds.sorted()} stored=${storedCategories[it.questionId].orEmpty().sorted()}" }
        }
        logCheck("stimulus images", stimulusImagesMatch) {
            "expected=${stimulusImageReplacement?.sortedWith(compareBy<NewStimulusImageRow> { it.position }.thenBy { it.imageId })?.mapIndexed { i, r -> "${r.imageId.take(12)}:${r.placement}#$i" }} " +
                "stored=${stimulusId?.let { sid -> stimulusImagesFor(sid).map { "${it.imageId.take(12)}:${it.placement}#${it.position}" } }}"
        }
        check(textMatches && metadataMatches && ratingsMatch && addedRowsMatch && solutionsMatch && stimulusMatch && boardsMatch && categoriesMatch && stimulusImagesMatch) {
            "Type_CQ update read-back mismatch; transaction rolled back"
        }
        // Draft deletion occurs only after every read-back check passed, in the same transaction.
        deleteMeta(draftKey)
        editorDraftKey?.let { deleteMeta(it) }
        return true
    }

    @Query("SELECT question_id AS questionId, stimulus_id AS stimulusId FROM type_cq_questions WHERE topic_id = :containerId ORDER BY sort_order, question_id")
    abstract suspend fun cardOrderRows(containerId: String): List<CardOrderRow>

    @Query("UPDATE type_cq_questions SET sort_order = :sortOrder WHERE question_id = :questionId AND topic_id = :containerId")
    abstract suspend fun setQuestionSortOrder(containerId: String, questionId: String, sortOrder: Long): Int

    /** "এর আগে / পরে পেস্ট": renumbers the whole list in one transaction. False = nothing was written. */
    @Transaction
    open suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean {
        val ids = CardOrderRules.place(cardOrderRows(containerId), movedKeys, anchorKey, after) ?: return false
        ids.forEachIndexed { index, id -> check(setQuestionSortOrder(containerId, id, index + 1L) == 1) }
        return true
    }
}
