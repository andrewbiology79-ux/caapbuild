package com.questionbank.app.data.local.dao

import com.questionbank.app.domain.question.CardOrderRow
import com.questionbank.app.domain.question.CardOrderRules
import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.data.local.FtsIdAllocator
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.HierarchyNumbering
import com.questionbank.app.domain.hierarchy.HierarchyPlan
import com.questionbank.app.domain.hierarchy.JsonSubject
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Bound dynamic ID lists conservatively for older Android SQLite builds as well as bundled SQLite. */
private const val CHAPTER_CQ_SQL_ID_CHUNK_SIZE = 400
private fun chapterCqSqlIdChunks(ids: List<String>): List<List<String>> =
    ids.distinct().chunked(CHAPTER_CQ_SQL_ID_CHUNK_SIZE)

/**
 * Room expands a list parameter once per occurrence in the SQL text. The group draft queries repeat :stimulusIds
 * up to 7 times, :singleQuestionIds 4 times and :chapterId 11 times, so they use a much smaller chunk:
 * 11 + 7*100 = 711 variables, below the classic 999 limit.
 */
private const val CHAPTER_CQ_GROUP_DRAFT_CHUNK_SIZE = 100

/** A subject chunk repeats :ids up to 13 times in deleteDraftsInSubjects: 13*50 = 650 variables. */
internal const val CHAPTER_CQ_SUBJECT_CASCADE_CHUNK_SIZE = 50

data class ChapterCqQuestionCardDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "stimulus_text") val stimulusText: String?,
    @ColumnInfo(name = "subquestion_label") val label: String,
    @ColumnInfo(name = "marks") val marks: Double,
    @ColumnInfo(name = "question_text") val questionText: String,
    @ColumnInfo(name = "short_answer") val shortAnswer: String,
    @ColumnInfo(name = "rating") val rating: Long?,
    @ColumnInfo(name = "stimulus_rating") val stimulusRating: Long?,
)

data class ChapterCqEditorProjectionDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "chapter_id") val chapterId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "question_text") val questionText: String,
    @ColumnInfo(name = "short_answer") val shortAnswer: String,
    @ColumnInfo(name = "stimulus_text") val stimulusText: String?,
    @ColumnInfo(name = "reference_text") val referenceText: String?,
    @ColumnInfo(name = "marks") val marks: Double,
)

/** Chapter-scoped stimulus image data, including intrinsic dimensions for stable first-frame layout. */
data class ChapterCqStimulusImageWithSizeDb(
    @ColumnInfo(name = "stimulus_id") val stimulusId: String,
    @ColumnInfo(name = "image_id") val imageId: String,
    @ColumnInfo(name = "position") val position: Long,
    @ColumnInfo(name = "placement") val placement: String,
    @ColumnInfo(name = "width") val width: Long,
    @ColumnInfo(name = "height") val height: Long,
)

/** Chapter CQ paper-category usage, shaped like the shared card model and read in one chapter-scoped query. */
data class ChapterCqPaperCategoryUsageDb(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "paper_id") val paperId: String,
    @ColumnInfo(name = "short_name") val shortName: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "linked_at") val linkedAt: Long,
)

/** Complete per-question write set for an atomic Chapter_CQ card save/update. */
data class ChapterCqQuestionWriteBundle(
    val question: ChapterCqQuestionsEntity,
    val solutionParts: List<ChapterCqSolutionPartsEntity>,
    val questionBoards: List<ChapterCqQuestionBoardsEntity>,
    val questionCategories: List<ChapterCqQuestionCategoryLinksEntity>,
)

/** Counts and image ids captured inside the Chapter_CQ subject-cascade transaction. */
data class ChapterCqCascadeDeleted(
    val counts: DeleteCounts,
    val imageIds: List<String>,
    val deletedChapterIds: List<String> = emptyList(),
)


/** Chapter_CQ-only persistence. Deliberately contains no Type_CQ topic or question-type access. */
@Dao
abstract class ChapterCqDataDao {
    @Query("SELECT * FROM chapter_cq_subjects ORDER BY sort_order, name, subject_id")
    abstract fun observeSubjects(): Flow<List<ChapterCqSubjectsEntity>>

    @Query("SELECT s.subject_id AS id, s.name AS name, " +
        "(SELECT COUNT(*) FROM chapter_cq_chapters c WHERE c.subject_id = s.subject_id) AS child_count, " +
        "(SELECT COUNT(DISTINCT COALESCE(q.stimulus_id, q.question_id)) FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id " +
        "WHERE c.subject_id=s.subject_id) AS question_count " +
        "FROM chapter_cq_subjects s ORDER BY s.sort_order, s.name, s.subject_id")
    abstract fun observeSubjectRows(): Flow<List<HierarchyRowDb>>

    @Query("SELECT * FROM chapter_cq_chapters WHERE subject_id = :subjectId ORDER BY sort_order, name, chapter_id")
    abstract fun observeChapters(subjectId: String): Flow<List<ChapterCqChaptersEntity>>

    @Query("SELECT c.chapter_id AS id, c.name AS name, 0 AS child_count, " +
        "(SELECT COUNT(DISTINCT COALESCE(q.stimulus_id, q.question_id)) FROM chapter_cq_questions q WHERE q.chapter_id=c.chapter_id) AS question_count " +
        "FROM chapter_cq_chapters c WHERE c.subject_id=:subjectId " +
        "ORDER BY c.sort_order, c.name, c.chapter_id")
    abstract fun observeChapterRows(subjectId: String): Flow<List<HierarchyRowDb>>

    @Query("SELECT * FROM chapter_cq_stimuli WHERE chapter_id = :chapterId ORDER BY created_at, stimulus_id")
    abstract fun observeStimuli(chapterId: String): Flow<List<ChapterCqStimuliEntity>>

    @Query("SELECT * FROM chapter_cq_question_categories ORDER BY is_archived, sort_order, name, category_id")
    abstract fun observeCategories(): Flow<List<ChapterCqQuestionCategoriesEntity>>

    @Query("SELECT q.* FROM chapter_cq_questions q WHERE q.chapter_id = :chapterId ORDER BY q.sort_order, q.question_id")
    abstract fun observeQuestions(chapterId: String): Flow<List<ChapterCqQuestionsEntity>>

    @Query("""
        SELECT q.question_id AS question_id, q.stimulus_id AS stimulus_id,
               s.stimulus_text AS stimulus_text, q.subquestion_label AS subquestion_label,
               q.marks AS marks, q.question_text AS question_text, q.short_answer AS short_answer,
               q.rating AS rating, s.rating AS stimulus_rating
        FROM chapter_cq_questions q
        LEFT JOIN chapter_cq_stimuli s
          ON s.stimulus_id = q.stimulus_id AND s.chapter_id = q.chapter_id
        WHERE q.chapter_id = :chapterId
          AND (q.stimulus_id IS NULL OR (
              s.stimulus_id IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM chapter_cq_questions other
                  WHERE other.stimulus_id = q.stimulus_id AND other.chapter_id <> q.chapter_id
              )
          ))
        ORDER BY q.sort_order, q.question_id
    """)
    abstract fun observeQuestionCards(chapterId: String): Flow<List<ChapterCqQuestionCardDb>>

    @Query("""
        SELECT q.question_id AS question_id, q.stimulus_id AS stimulus_id,
               s.stimulus_text AS stimulus_text, q.subquestion_label AS subquestion_label,
               q.marks AS marks, q.question_text AS question_text, q.short_answer AS short_answer,
               q.rating AS rating, s.rating AS stimulus_rating
        FROM chapter_cq_questions q
        LEFT JOIN chapter_cq_stimuli s
          ON s.stimulus_id = q.stimulus_id AND s.chapter_id = q.chapter_id
        WHERE q.chapter_id = :chapterId AND q.question_id = :questionId
          AND (q.stimulus_id IS NULL OR (
              s.stimulus_id IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM chapter_cq_questions other
                  WHERE other.stimulus_id = q.stimulus_id AND other.chapter_id <> q.chapter_id
              )
          ))
        LIMIT 1
    """)
    abstract suspend fun questionCardForChapter(chapterId: String, questionId: String): ChapterCqQuestionCardDb?

    @Query("""
        SELECT q.question_id AS question_id, q.stimulus_id AS stimulus_id,
               s.stimulus_text AS stimulus_text, q.subquestion_label AS subquestion_label,
               q.marks AS marks, q.question_text AS question_text, q.short_answer AS short_answer,
               q.rating AS rating, s.rating AS stimulus_rating
        FROM chapter_cq_questions q
        JOIN chapter_cq_stimuli s
          ON s.stimulus_id = q.stimulus_id AND s.chapter_id = q.chapter_id
        WHERE q.chapter_id = :chapterId AND q.stimulus_id = :stimulusId
          AND NOT EXISTS (
              SELECT 1 FROM chapter_cq_questions other
              WHERE other.stimulus_id = q.stimulus_id AND other.chapter_id <> q.chapter_id
          )
        ORDER BY q.sort_order, q.question_id
    """)
    abstract suspend fun questionCardsForStimulusInChapter(chapterId: String, stimulusId: String): List<ChapterCqQuestionCardDb>

    @Query("SELECT sp.* FROM chapter_cq_solution_parts sp JOIN chapter_cq_questions q ON q.question_id=sp.question_id WHERE q.chapter_id=:chapterId AND sp.question_id IN (:questionIds) ORDER BY sp.question_id, sp.position, sp.part_id")
    abstract suspend fun solutionPartsForQuestionIds(chapterId: String, questionIds: List<String>): List<ChapterCqSolutionPartsEntity>

    @Query("SELECT qb.* FROM chapter_cq_question_boards qb JOIN chapter_cq_questions q ON q.question_id=qb.question_id WHERE q.chapter_id=:chapterId AND qb.question_id IN (:questionIds) ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract suspend fun questionBoardsForQuestionIds(chapterId: String, questionIds: List<String>): List<ChapterCqQuestionBoardsEntity>

    @Query("SELECT l.* FROM chapter_cq_question_category_links l JOIN chapter_cq_questions q ON q.question_id=l.question_id WHERE q.chapter_id=:chapterId AND l.question_id IN (:questionIds) ORDER BY l.question_id, l.assigned_at, l.category_id")
    abstract suspend fun questionCategoriesForQuestionIds(chapterId: String, questionIds: List<String>): List<ChapterCqQuestionCategoryLinksEntity>

    @Query("""
        SELECT pq.chapter_cq_question_id AS question_id, p.paper_id AS paper_id,
               p.short_name AS short_name, p.title AS title,
               pc.paper_category_id AS category_id, pc.name AS category_name,
               MAX(pq.created_at) AS linked_at
        FROM paper_question_items pq
        JOIN chapter_cq_questions q ON q.question_id=pq.chapter_cq_question_id
        JOIN papers p ON p.paper_id=pq.paper_id
        JOIN paper_categories pc ON pc.paper_category_id=p.paper_category_id
        WHERE q.chapter_id=:chapterId AND q.question_id IN (:questionIds)
        GROUP BY pq.chapter_cq_question_id, p.paper_id, p.short_name, p.title,
                 pc.paper_category_id, pc.name
        ORDER BY linked_at DESC, pc.paper_category_id, p.paper_id
    """)
    abstract suspend fun paperCategoryUsagesForQuestionIds(chapterId: String, questionIds: List<String>): List<ChapterCqPaperCategoryUsageDb>

    @Query("SELECT sb.* FROM chapter_cq_stimulus_boards sb JOIN chapter_cq_stimuli s ON s.stimulus_id=sb.stimulus_id WHERE s.chapter_id=:chapterId AND sb.stimulus_id IN (:stimulusIds) ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract suspend fun stimulusBoardsForIds(chapterId: String, stimulusIds: List<String>): List<ChapterCqStimulusBoardsEntity>

    @Query("SELECT si.stimulus_id AS stimulus_id, si.image_id AS image_id, si.position AS position, si.placement AS placement, COALESCE(im.width,0) AS width, COALESCE(im.height,0) AS height FROM chapter_cq_stimulus_images si JOIN chapter_cq_stimuli s ON s.stimulus_id=si.stimulus_id LEFT JOIN chapter_cq_images im ON im.image_id=si.image_id WHERE s.chapter_id=:chapterId AND si.stimulus_id IN (:stimulusIds) ORDER BY si.stimulus_id, si.position, si.image_id")
    abstract suspend fun stimulusImagesForIds(chapterId: String, stimulusIds: List<String>): List<ChapterCqStimulusImageWithSizeDb>

    @Query("SELECT * FROM chapter_cq_stimuli WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds) ORDER BY stimulus_id")
    abstract suspend fun stimuliForIds(chapterId: String, stimulusIds: List<String>): List<ChapterCqStimuliEntity>

    @Query("SELECT q.question_id AS question_id, q.chapter_id AS chapter_id, q.stimulus_id AS stimulus_id, q.question_text AS question_text, q.short_answer AS short_answer, s.stimulus_text AS stimulus_text, s.reference_text AS reference_text, q.marks AS marks FROM chapter_cq_questions q LEFT JOIN chapter_cq_stimuli s ON s.stimulus_id = q.stimulus_id WHERE q.question_id = :questionId LIMIT 1")
    abstract suspend fun editorProjection(questionId: String): ChapterCqEditorProjectionDb?

    @Query("SELECT * FROM chapter_cq_questions WHERE question_id = :questionId LIMIT 1")
    abstract suspend fun question(questionId: String): ChapterCqQuestionsEntity?

    @Query("SELECT * FROM chapter_cq_questions WHERE question_id IN (:questionIds) ORDER BY chapter_id, sort_order, question_id")
    abstract suspend fun questionRowsForIdsChunk(questionIds: List<String>): List<ChapterCqQuestionsEntity>

    open suspend fun questionRowsForIds(questionIds: List<String>): List<ChapterCqQuestionsEntity> =
        chapterCqSqlIdChunks(questionIds).flatMap { questionRowsForIdsChunk(it) }

    @Query("SELECT * FROM chapter_cq_questions WHERE stimulus_id IN (:stimulusIds) ORDER BY stimulus_id, chapter_id, sort_order, question_id")
    abstract suspend fun questionRowsForStimulusIdsChunk(stimulusIds: List<String>): List<ChapterCqQuestionsEntity>

    open suspend fun questionRowsForStimulusIds(stimulusIds: List<String>): List<ChapterCqQuestionsEntity> =
        chapterCqSqlIdChunks(stimulusIds).flatMap { questionRowsForStimulusIdsChunk(it) }

    @Query("SELECT stimulus_id FROM chapter_cq_stimuli WHERE chapter_id = :chapterId AND stimulus_id IN (:stimulusIds)")
    abstract suspend fun stimulusIdsInChapterChunk(chapterId: String, stimulusIds: List<String>): List<String>

    open suspend fun stimulusIdsInChapter(chapterId: String, stimulusIds: List<String>): List<String> =
        chapterCqSqlIdChunks(stimulusIds).flatMap { stimulusIdsInChapterChunk(chapterId, it) }

    /** Shared body for the transaction wrapper and for callers already inside a DAO transaction. */
    private suspend fun stimulusGroupsBelongToChapterBody(chapterId: String, stimulusIds: List<String>): Boolean {
        if (chapterId.isBlank() || stimulusIds.isEmpty() || stimulusIds.any(String::isBlank) ||
            stimulusIds.distinct().size != stimulusIds.size
        ) return false
        if (stimulusIdsInChapter(chapterId, stimulusIds).toSet() != stimulusIds.toSet()) return false
        val rows = questionRowsForStimulusIds(stimulusIds)
        val grouped = rows.groupBy { it.stimulusId }
        return stimulusIds.all { id ->
            val members = grouped[id].orEmpty()
            members.isNotEmpty() && members.all { it.chapterId == chapterId }
        }
    }

    /** Validates that each requested stimulus belongs to this chapter and all of its question rows do too. */
    @Transaction
    open suspend fun stimulusGroupsBelongToChapter(chapterId: String, stimulusIds: List<String>): Boolean =
        stimulusGroupsBelongToChapterBody(chapterId, stimulusIds)


    @Query("""
        SELECT 'CHAPTER_CQ' AS scope, q.question_id AS question_id,
               sb.subject_id AS subject_id, sb.name AS subject_name,
               ch.chapter_id AS chapter_id, ch.name AS chapter_name,
               ch.chapter_id AS container_id, ch.name AS container_name,
               q.stimulus_id AS stimulus_id, COALESCE(st.stimulus_text,'') AS stimulus_text,
               COALESCE(st.reference_text,'') AS reference_text,
               q.subquestion_label AS label, q.marks AS marks, q.question_text AS question_text,
               q.short_answer AS short_answer, q.rating AS rating, NULL AS question_type_id
        FROM chapter_cq_questions q
        JOIN chapter_cq_chapters ch ON ch.chapter_id=q.chapter_id
        JOIN chapter_cq_subjects sb ON sb.subject_id=ch.subject_id
        LEFT JOIN chapter_cq_stimuli st ON st.stimulus_id=q.stimulus_id
        WHERE q.question_id=:questionId LIMIT 1
    """)
    abstract suspend fun paperSource(questionId: String): PaperSourceRowDb?

    @Query("SELECT * FROM chapter_cq_stimuli WHERE stimulus_id = :stimulusId LIMIT 1")
    abstract suspend fun stimulus(stimulusId: String): ChapterCqStimuliEntity?

    @Query("SELECT * FROM chapter_cq_stimulus_boards WHERE stimulus_id=:stimulusId ORDER BY sort_order, year, board_code")
    abstract suspend fun stimulusBoards(stimulusId: String): List<ChapterCqStimulusBoardsEntity>

    @Query("SELECT * FROM chapter_cq_stimuli WHERE chapter_id=:chapterId ORDER BY stimulus_id")
    abstract suspend fun stimuliForChapter(chapterId: String): List<ChapterCqStimuliEntity>

    @Query("SELECT sb.* FROM chapter_cq_stimulus_boards sb JOIN chapter_cq_stimuli s ON s.stimulus_id=sb.stimulus_id WHERE s.chapter_id=:chapterId ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract suspend fun stimulusBoardsForChapter(chapterId: String): List<ChapterCqStimulusBoardsEntity>

    @Query("""
        SELECT si.stimulus_id AS stimulus_id, si.image_id AS image_id, si.position AS position,
               si.placement AS placement, COALESCE(im.width,0) AS width, COALESCE(im.height,0) AS height
        FROM chapter_cq_stimulus_images si
        JOIN chapter_cq_stimuli s ON s.stimulus_id=si.stimulus_id
        LEFT JOIN chapter_cq_images im ON im.image_id=si.image_id
        WHERE s.chapter_id=:chapterId
        ORDER BY si.stimulus_id, si.position, si.image_id
    """)
    abstract suspend fun stimulusImagesForChapter(chapterId: String): List<ChapterCqStimulusImageWithSizeDb>

    @Query("DELETE FROM chapter_cq_questions WHERE question_id = :questionId AND chapter_id = :chapterId")
    abstract suspend fun deleteQuestionRow(questionId: String, chapterId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE stimulus_id = :stimulusId")
    abstract suspend fun countQuestionsForStimulusId(stimulusId: String): Int

    @Query("DELETE FROM chapter_cq_stimuli WHERE stimulus_id = :stimulusId AND chapter_id = :chapterId")
    abstract suspend fun deleteStimulusRow(stimulusId: String, chapterId: String): Int

    @Query("SELECT DISTINCT stimulus_id FROM chapter_cq_questions WHERE question_id IN (:questionIds) AND chapter_id = :chapterId AND stimulus_id IS NOT NULL")
    abstract suspend fun stimulusIdsForQuestionIdsChunk(questionIds: List<String>, chapterId: String): List<String>

    open suspend fun stimulusIdsForQuestionIds(questionIds: List<String>, chapterId: String): List<String> {
        val result = LinkedHashSet<String>()
        for (chunk in chapterCqSqlIdChunks(questionIds)) result.addAll(stimulusIdsForQuestionIdsChunk(chunk, chapterId))
        return result.toList()
    }

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id IN (:questionIds) AND chapter_id = :chapterId")
    abstract suspend fun countQuestionIdsInChapterChunk(questionIds: List<String>, chapterId: String): Int

    open suspend fun countQuestionIdsInChapter(questionIds: List<String>, chapterId: String): Int {
        var count = 0
        for (chunk in chapterCqSqlIdChunks(questionIds)) count += countQuestionIdsInChapterChunk(chunk, chapterId)
        return count
    }

    @Query("DELETE FROM chapter_cq_questions WHERE question_id IN (:questionIds) AND chapter_id = :chapterId")
    abstract suspend fun deleteQuestionRowsChunk(questionIds: List<String>, chapterId: String): Int

    open suspend fun deleteQuestionRows(questionIds: List<String>, chapterId: String): Int {
        var deleted = 0
        for (chunk in chapterCqSqlIdChunks(questionIds)) deleted += deleteQuestionRowsChunk(chunk, chapterId)
        return deleted
    }

    @Query("""
        DELETE FROM chapter_cq_stimuli
        WHERE chapter_id = :chapterId
          AND stimulus_id IN (:stimulusIds)
          AND NOT EXISTS (
              SELECT 1 FROM chapter_cq_questions
              WHERE chapter_cq_questions.stimulus_id = chapter_cq_stimuli.stimulus_id
          )
    """)
    abstract suspend fun deleteUnusedStimulusRowsChunk(stimulusIds: List<String>, chapterId: String): Int

    /** Delete unused candidate stimuli in bounded SQL batches instead of one COUNT + DELETE per stimulus. */
    open suspend fun deleteUnusedStimulusRows(stimulusIds: List<String>, chapterId: String): Int {
        var deleted = 0
        for (chunk in chapterCqSqlIdChunks(stimulusIds)) deleted += deleteUnusedStimulusRowsChunk(chunk, chapterId)
        return deleted
    }

    /** Atomically removes selected questions and only the stimuli no longer referenced by any question. */
    @Transaction
    open suspend fun deleteQuestionBatchAndUnusedStimuli(questionIds: List<String>, chapterId: String): Boolean {
        if (chapterId.isBlank() || questionIds.isEmpty() || questionIds.any(String::isBlank) || questionIds.distinct().size != questionIds.size) return false
        // Each Room statement binds at most 401 values: 400 question IDs plus chapterId.
        if (countQuestionIdsInChapter(questionIds, chapterId) != questionIds.size) return false
        val stimuli = stimulusIdsForQuestionIds(questionIds, chapterId)
        check(deleteQuestionRows(questionIds, chapterId) == questionIds.size) { "Chapter_CQ bulk delete failed" }
        if (countQuestionIdsInChapter(questionIds, chapterId) != 0) error("Chapter_CQ bulk delete read-back failed")
        // One correlated bulk DELETE per 400 candidate stimuli avoids a COUNT/DELETE pair for every stimulus.
        deleteUnusedStimulusRows(stimuli, chapterId)
        return true
    }

    /** Image IDs that may become unreferenced when the supplied complete groups are deleted. Caller holds the media mutation lock. */
    @Query("""
        SELECT DISTINCT image_id FROM (
          SELECT sp.image_id AS image_id
          FROM chapter_cq_solution_parts sp
          JOIN chapter_cq_questions q ON q.question_id=sp.question_id
          WHERE q.chapter_id=:chapterId
            AND (q.question_id IN (:singleQuestionIds) OR q.stimulus_id IN (:stimulusIds))
            AND sp.image_id IS NOT NULL
          UNION
          SELECT si.image_id AS image_id
          FROM chapter_cq_stimulus_images si
          JOIN chapter_cq_questions q ON q.stimulus_id=si.stimulus_id
          WHERE q.chapter_id=:chapterId
            AND (q.question_id IN (:singleQuestionIds) OR q.stimulus_id IN (:stimulusIds))
        ) WHERE image_id IS NOT NULL
    """)
    abstract suspend fun imageIdsForQuestionGroupsInChapterChunk(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): List<String>

    /** Concept pictures of the same groups; a separate statement so each id list is bound only once. */
    @Query("""
        SELECT DISTINCT cp.image_id FROM chapter_cq_concept_parts cp
        JOIN chapter_cq_concepts co ON co.concept_id=cp.concept_id
        WHERE cp.image_id IS NOT NULL AND (
          co.question_id IN (SELECT question_id FROM chapter_cq_questions WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds))
          OR co.stimulus_id IN (SELECT stimulus_id FROM chapter_cq_stimuli WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds))
        )
    """)
    abstract suspend fun conceptImageIdsForQuestionGroupsChunk(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): List<String>

    /** Chunked: each list appears twice in the SQL, so 400 ids per statement stay below 999 variables. */
    open suspend fun imageIdsForQuestionGroupsInChapter(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): List<String> {
        val result = LinkedHashSet<String>()
        for (chunk in chapterCqSqlIdChunks(singleQuestionIds)) {
            result.addAll(imageIdsForQuestionGroupsInChapterChunk(chapterId, chunk, emptyList()))
            result.addAll(conceptImageIdsForQuestionGroupsChunk(chapterId, chunk, emptyList()))
        }
        for (chunk in chapterCqSqlIdChunks(stimulusIds)) {
            result.addAll(imageIdsForQuestionGroupsInChapterChunk(chapterId, emptyList(), chunk))
            result.addAll(conceptImageIdsForQuestionGroupsChunk(chapterId, emptyList(), chunk))
        }
        return result.toList()
    }

    /**
     * Delete whole list groups atomically. A stimulus group is accepted only when its parent belongs to
     * the selected chapter and every question referencing it belongs to that same chapter. This guards
     * against malformed/legacy cross-chapter references that the single-column stimulus FK cannot prevent.
     */
    @Transaction
    open suspend fun deleteQuestionGroupsInChapter(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): Boolean {
        if (chapterId.isBlank() || (singleQuestionIds.isEmpty() && stimulusIds.isEmpty()) ||
            singleQuestionIds.any(String::isBlank) || stimulusIds.any(String::isBlank) ||
            singleQuestionIds.distinct().size != singleQuestionIds.size ||
            stimulusIds.distinct().size != stimulusIds.size
        ) return false

        val singleRows = questionRowsForIds(singleQuestionIds)
        if (singleRows.size != singleQuestionIds.size ||
            singleRows.any { it.chapterId != chapterId || it.stimulusId != null }
        ) return false

        if (stimulusIds.isNotEmpty() && !stimulusGroupsBelongToChapterBody(chapterId, stimulusIds)) return false
        val groupedRows = if (stimulusIds.isEmpty()) emptyList() else questionRowsForStimulusIds(stimulusIds)
        val selectedRows = singleRows + groupedRows
        val selectedIds = selectedRows.map { it.questionId }
        if (selectedIds.isEmpty() || selectedIds.distinct().size != selectedIds.size ||
            selectedRows.any { it.chapterId != chapterId }
        ) return false

        // Re-read within this transaction before deleting; the selected IDs must still be a complete selection.
        if (countQuestionIdsInChapter(selectedIds, chapterId) != selectedIds.size) return false
        val candidateStimuli = selectedRows.mapNotNull { it.stimulusId }.distinct()
        deleteEditorDraftsForGroups(chapterId, singleQuestionIds, stimulusIds)
        check(deleteQuestionRows(selectedIds, chapterId) == selectedIds.size) {
            "Chapter_CQ grouped question delete failed"
        }
        if (countQuestionIdsInChapter(selectedIds, chapterId) != 0) {
            error("Chapter_CQ grouped question delete read-back failed")
        }
        deleteUnusedStimulusRows(candidateStimuli, chapterId)
        return true
    }

    /** Delete a single Chapter_CQ source question and remove its now-unused stimulus, all in one transaction. */
    @Transaction
    open suspend fun deleteQuestionAndUnusedStimulus(questionId: String, chapterId: String): Boolean {
        val existing = question(questionId) ?: return false
        if (existing.chapterId != chapterId) return false
        check(deleteQuestionRow(questionId, chapterId) == 1) { "Chapter_CQ question delete failed" }
        if (existing.stimulusId != null && countQuestionsForStimulusId(existing.stimulusId) == 0) {
            deleteStimulusRow(existing.stimulusId, chapterId)
        }
        return question(questionId) == null
    }

    @Query("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id = :subjectId")
    abstract suspend fun countSubject(subjectId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_subjects WHERE name = :name")
    abstract suspend fun countSubjectName(name: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_subjects WHERE name = :name AND subject_id <> :subjectId")
    abstract suspend fun countSubjectNameExcept(name: String, subjectId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id = :chapterId")
    abstract suspend fun countChapter(chapterId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE subject_id = :subjectId AND name = :name")
    abstract suspend fun countChapterName(subjectId: String, name: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE subject_id = :subjectId AND name = :name AND chapter_id <> :chapterId")
    abstract suspend fun countChapterNameExcept(subjectId: String, name: String, chapterId: String): Int

    @Query("SELECT subject_id FROM chapter_cq_chapters WHERE chapter_id = :chapterId")
    abstract suspend fun subjectIdForChapter(chapterId: String): String?

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE subject_id = :subjectId")
    abstract suspend fun countChaptersForSubject(subjectId: String): Int

    @Query("SELECT COUNT(DISTINCT COALESCE(q.stimulus_id, q.question_id)) FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id=:subjectId")
    abstract suspend fun countQuestionsForSubject(subjectId: String): Int

    @Query("SELECT COUNT(DISTINCT COALESCE(stimulus_id, question_id)) FROM chapter_cq_questions WHERE chapter_id=:chapterId")
    abstract suspend fun countQuestionsForChapter(chapterId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_short_cards WHERE chapter_id = :chapterId")
    abstract suspend fun countShortCards(chapterId: String): Int

    @Query("SELECT name FROM chapter_cq_subjects ORDER BY name, subject_id")
    abstract suspend fun allSubjectNames(): List<String>

    @Query("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) " +
        "SELECT :subjectId, :name, COALESCE(MAX(sort_order), 0) + 1, :now, :now FROM chapter_cq_subjects")
    abstract suspend fun insertSubjectNext(subjectId: String, name: String, now: Long)

    @Query("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) " +
        "SELECT :chapterId, :subjectId, :name, COALESCE(MAX(sort_order), 0) + 1, :now, :now " +
        "FROM chapter_cq_chapters WHERE subject_id=:subjectId")
    abstract suspend fun insertChapterNext(chapterId: String, subjectId: String, name: String, now: Long)

    /** Chapter JSON import: topics are intentionally stripped before this method; one transaction writes subjects + chapters. */
    @Transaction
    open suspend fun importSubjects(items: List<JsonSubject>, now: Long): HierarchyPlan {
        require(items.isNotEmpty()) { "No Chapter_CQ subjects to import" }
        require(items.all { it.chapters.all { chapter -> chapter.topics.isEmpty() } }) {
            "Chapter_CQ import cannot persist topic rows"
        }
        val plan = HierarchyNumbering.plan(items, allSubjectNames().toSet())
        for (subject in plan.subjects) {
            val subjectId = "cqs_${UUID.randomUUID()}"
            insertSubjectNext(subjectId, subject.name, now)
            for (chapter in subject.chapters) {
                insertChapterNext("cqc_${UUID.randomUUID()}", subjectId, chapter.name, now)
            }
        }
        return plan
    }

    @Query("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id IN (:ids)")
    abstract suspend fun countSubjectsIn(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE subject_id IN (:ids)")
    abstract suspend fun countChaptersInSubjects(ids: List<String>): Int

    @Query("SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids) ORDER BY chapter_id")
    abstract suspend fun chapterIdsInSubjects(ids: List<String>): List<String>

    @Query("SELECT (SELECT COUNT(DISTINCT COALESCE(stimulus_id, question_id)) FROM chapter_cq_questions WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))) + (SELECT COUNT(*) FROM chapter_cq_short_cards WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids)))")
    abstract suspend fun countCardsInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_short_cards WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))")
    abstract suspend fun deleteShortCardsInSubjects(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))")
    abstract suspend fun countQuestionsInSubjects(ids: List<String>): Int

    @Query("""
        SELECT DISTINCT sp.image_id FROM chapter_cq_solution_parts sp
        JOIN chapter_cq_questions q ON q.question_id=sp.question_id
        JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id
        WHERE sp.image_id IS NOT NULL AND c.subject_id IN (:ids)
        UNION
        SELECT DISTINCT si.image_id FROM chapter_cq_stimulus_images si
        JOIN chapter_cq_stimuli st ON st.stimulus_id=si.stimulus_id
        JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id
        WHERE c.subject_id IN (:ids)
        UNION
        SELECT DISTINCT cp.image_id FROM chapter_cq_concept_parts cp
        JOIN chapter_cq_concepts co ON co.concept_id=cp.concept_id
        WHERE cp.image_id IS NOT NULL AND (
          co.stimulus_id IN (SELECT st.stimulus_id FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids))
          OR co.question_id IN (SELECT q.question_id FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids))
        )
        UNION
        SELECT DISTINCT tp.image_id FROM chapter_cq_chapter_concept_parts tp
        JOIN chapter_cq_chapter_concepts tc ON tc.concept_id=tp.concept_id
        JOIN chapter_cq_chapters c ON c.chapter_id=tc.chapter_id
        WHERE tp.image_id IS NOT NULL AND c.subject_id IN (:ids)
        UNION
        SELECT kp.image_id FROM chapter_cq_short_concept_parts kp
        JOIN chapter_cq_short_concepts kc ON kc.concept_id=kp.concept_id
        WHERE kp.image_id IS NOT NULL AND kc.card_id IN (SELECT k.card_id FROM chapter_cq_short_cards k JOIN chapter_cq_chapters c ON c.chapter_id=k.chapter_id WHERE c.subject_id IN (:ids))
        UNION
        SELECT ka.image_id FROM chapter_cq_short_answer_parts ka
        JOIN chapter_cq_short_questions kq ON kq.question_id=ka.question_id
        WHERE ka.image_id IS NOT NULL AND kq.card_id IN (SELECT k.card_id FROM chapter_cq_short_cards k JOIN chapter_cq_chapters c ON c.chapter_id=k.chapter_id WHERE c.subject_id IN (:ids))
    """)
    abstract suspend fun imageIdsInSubjects(ids: List<String>): List<String>

    /** Read canonical draft payloads before a subject cascade so image references can be journaled before commit. */
    @Query("""
        SELECT value_json FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:editor:new:' || c.chapter_id
            FROM chapter_cq_chapters c WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:new:' || c.chapter_id || ':group:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:new:' || c.chapter_id
            FROM chapter_cq_chapters c WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:new:' || c.chapter_id || ':group:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:s-' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
        )
    """)
    abstract suspend fun editorDraftJsonInSubjects(ids: List<String>): List<String>

    /** Read canonical and legacy group edit drafts before image cleanup and row deletion. */
    @Query("""
        SELECT value_json FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:editor:edit:s-' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:edit:s-' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
        )
    """)
    abstract suspend fun editorDraftJsonForGroupsChunk(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): List<String>

    open suspend fun editorDraftJsonForGroups(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): List<String> {
        val result = ArrayList<String>()
        for (chunk in singleQuestionIds.distinct().chunked(CHAPTER_CQ_GROUP_DRAFT_CHUNK_SIZE)) result += editorDraftJsonForGroupsChunk(chapterId, chunk, emptyList())
        for (chunk in stimulusIds.distinct().chunked(CHAPTER_CQ_GROUP_DRAFT_CHUNK_SIZE)) result += editorDraftJsonForGroupsChunk(chapterId, emptyList(), chunk)
        return result
    }

    /** Remove canonical and legacy edit drafts for the complete groups selected for deletion, in the same transaction. */
    @Query("""
        DELETE FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:editor:edit:s-' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:edit:s-' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:edit:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:concept:s-' || stimulus_id FROM chapter_cq_stimuli
            WHERE chapter_id=:chapterId AND stimulus_id IN (:stimulusIds)
          UNION SELECT 'draft:chapter_cq:concept:q-' || question_id FROM chapter_cq_questions
            WHERE chapter_id=:chapterId AND question_id IN (:singleQuestionIds)
        )
    """)
    abstract suspend fun deleteEditorDraftsForGroupsChunk(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): Int

    open suspend fun deleteEditorDraftsForGroups(
        chapterId: String,
        singleQuestionIds: List<String>,
        stimulusIds: List<String>,
    ): Int {
        var deleted = 0
        for (chunk in singleQuestionIds.distinct().chunked(CHAPTER_CQ_GROUP_DRAFT_CHUNK_SIZE)) deleted += deleteEditorDraftsForGroupsChunk(chapterId, chunk, emptyList())
        for (chunk in stimulusIds.distinct().chunked(CHAPTER_CQ_GROUP_DRAFT_CHUNK_SIZE)) deleted += deleteEditorDraftsForGroupsChunk(chapterId, emptyList(), chunk)
        return deleted
    }

    /** Remove canonical and known legacy Chapter_CQ draft keys before deleting their owning rows. */
    @Query("""
        DELETE FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:editor:new:' || c.chapter_id
            FROM chapter_cq_chapters c WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:new:' || c.chapter_id || ':group:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:s-' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:q-' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:edit:' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:edit:s-' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:edit:q-' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:new:' || c.chapter_id
            FROM chapter_cq_chapters c WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:new:' || c.chapter_id || ':group:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:editor:legacy:edit:' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:concept:k-' || k.card_id FROM chapter_cq_short_cards k
            JOIN chapter_cq_chapters c ON c.chapter_id=k.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:concept:c-' || c.chapter_id
            FROM chapter_cq_chapters c WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:concept:s-' || st.stimulus_id
            FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids)
          UNION SELECT 'draft:chapter_cq:concept:q-' || q.question_id
            FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids)
        )
    """)
    abstract suspend fun deleteDraftsInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_solution_parts WHERE question_id IN (SELECT q.question_id FROM chapter_cq_questions q JOIN chapter_cq_chapters c ON c.chapter_id=q.chapter_id WHERE c.subject_id IN (:ids))")
    abstract suspend fun deleteSolutionPartsInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_stimulus_images WHERE stimulus_id IN (SELECT st.stimulus_id FROM chapter_cq_stimuli st JOIN chapter_cq_chapters c ON c.chapter_id=st.chapter_id WHERE c.subject_id IN (:ids))")
    abstract suspend fun deleteStimulusImagesInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_questions WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))")
    abstract suspend fun deleteQuestionsInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_stimuli WHERE chapter_id IN (SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))")
    abstract suspend fun deleteStimuliInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_chapters WHERE subject_id IN (:ids)")
    abstract suspend fun deleteChaptersInSubjects(ids: List<String>): Int

    @Query("DELETE FROM chapter_cq_subjects WHERE subject_id IN (:ids)")
    abstract suspend fun deleteSubjectsIn(ids: List<String>): Int

    /** Atomic Chapter_CQ subject cascade. Child order honours RESTRICT foreign keys; paper source ids use SET NULL. */
    @Transaction
    open suspend fun countSubjectContents(ids: List<String>): DeleteCounts {
        var subjects = 0
        var chapters = 0
        var questions = 0
        for (chunk in ids.distinct().chunked(100)) {
            subjects += countSubjectsIn(chunk)
            chapters += countChaptersInSubjects(chunk)
            questions += countCardsInSubjects(chunk)
        }
        return DeleteCounts(subjects, chapters, 0, questions)
    }

    @Query("""
        SELECT value_json FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:concept:k-' || k.card_id FROM chapter_cq_short_cards k
            JOIN chapter_cq_chapters c ON c.chapter_id=k.chapter_id WHERE c.subject_id IN (:ids))
    """)
    abstract suspend fun shortConceptDraftJsonInSubjects(ids: List<String>): List<String>

    @Transaction
    open suspend fun deleteSubjectsWithContents(ids: List<String>): ChapterCqCascadeDeleted {
        val requestedIds = ids.distinct()
        if (requestedIds.isEmpty()) return ChapterCqCascadeDeleted(DeleteCounts(0, 0, 0, 0), emptyList())
        // Validate the entire selection before deleting any chunk. A stale/missing ID must not
        // make the remaining subjects disappear while the caller receives a success result.
        val foundSubjects = requestedIds.chunked(100).sumOf { countSubjectsIn(it) }
        if (foundSubjects == 0) return ChapterCqCascadeDeleted(DeleteCounts(0, 0, 0, 0), emptyList())
        check(foundSubjects == requestedIds.size) {
            "Chapter_CQ subject selection changed; refusing a partial cascade delete"
        }

        var subjectCount = 0
        var chapterCount = 0
        var questionCount = 0
        val images = LinkedHashSet<String>()
        val deletedChapterIds = LinkedHashSet<String>()
        for (chunk in requestedIds.chunked(CHAPTER_CQ_SUBJECT_CASCADE_CHUNK_SIZE)) {
            val subjects = countSubjectsIn(chunk)
            check(subjects == chunk.size) { "Chapter_CQ subject chunk changed during cascade delete" }
            val chapters = countChaptersInSubjects(chunk)
            val questions = countQuestionsInSubjects(chunk)
            val cards = countCardsInSubjects(chunk)
            deletedChapterIds += chapterIdsInSubjects(chunk)
            images += imageIdsInSubjects(chunk)
            images += com.questionbank.app.domain.concept.conceptDraftImageIds(shortConceptDraftJsonInSubjects(chunk))
            deleteDraftsInSubjects(chunk)
            deleteSolutionPartsInSubjects(chunk)
            deleteStimulusImagesInSubjects(chunk)
            check(deleteQuestionsInSubjects(chunk) == questions) { "Chapter_CQ question cascade count mismatch" }
            deleteStimuliInSubjects(chunk)
            deleteShortCardsInSubjects(chunk)
            check(deleteChaptersInSubjects(chunk) == chapters) { "Chapter_CQ chapter cascade count mismatch" }
            check(deleteSubjectsIn(chunk) == subjects) { "Chapter_CQ subject cascade count mismatch" }
            check(countSubjectsIn(chunk) == 0) { "Chapter_CQ subject cascade read-back failed" }
            subjectCount += subjects
            chapterCount += chapters
            questionCount += cards
        }
        return ChapterCqCascadeDeleted(DeleteCounts(subjectCount, chapterCount, 0, questionCount), images.toList(), deletedChapterIds.toList())
    }

    @Query("DELETE FROM chapter_cq_subjects WHERE subject_id=:subjectId")
    abstract suspend fun deleteSubjectRow(subjectId: String): Int

    @Query("DELETE FROM chapter_cq_chapters WHERE chapter_id=:chapterId")
    abstract suspend fun deleteChapterRow(chapterId: String): Int

    @Query("SELECT subject_id FROM chapter_cq_subjects")
    abstract suspend fun allSubjectIds(): List<String>

    @Query("SELECT chapter_id FROM chapter_cq_chapters WHERE subject_id=:subjectId")
    abstract suspend fun chapterIdsForSubject(subjectId: String): List<String>

    @Query("UPDATE chapter_cq_subjects SET sort_order=:position, updated_at=:now WHERE subject_id=:subjectId")
    abstract suspend fun setSubjectOrder(subjectId: String, position: Long, now: Long)

    @Query("UPDATE chapter_cq_chapters SET sort_order=:position, updated_at=:now WHERE chapter_id=:chapterId AND subject_id=:subjectId")
    abstract suspend fun setChapterOrder(subjectId: String, chapterId: String, position: Long, now: Long)

    @Transaction
    open suspend fun deleteSubjectIfEmpty(subjectId: String): DeleteOutcome {
        if (countSubject(subjectId) == 0) return DeleteOutcome.NotFound
        val chapters = countChaptersForSubject(subjectId)
        val questions = countQuestionsForSubject(subjectId)
        if (chapters > 0 || questions > 0) return DeleteOutcome.NotEmpty(chapters, questions)
        deleteSubjectRow(subjectId)
        return DeleteOutcome.Deleted
    }

    /** Canonical and isolated legacy-editor drafts whose owner is this chapter. Read before delete for media journaling. */
    @Query("""
        SELECT value_json FROM app_metadata
        WHERE `key` = 'draft:chapter_cq:editor:new:' || :chapterId
           OR `key` = 'draft:chapter_cq:editor:legacy:new:' || :chapterId
           OR substr(`key`, 1, length('draft:chapter_cq:editor:legacy:new:' || :chapterId || ':group:')) = 'draft:chapter_cq:editor:legacy:new:' || :chapterId || ':group:'
           OR substr(`key`, 1, length('draft:chapter_cq:editor:new:' || :chapterId || ':group:')) = 'draft:chapter_cq:editor:new:' || :chapterId || ':group:'
    """)
    abstract suspend fun editorDraftJsonForChapter(chapterId: String): List<String>

    @Query("""
        DELETE FROM app_metadata
        WHERE `key` = 'draft:chapter_cq:editor:new:' || :chapterId
           OR `key` = 'draft:chapter_cq:editor:legacy:new:' || :chapterId
           OR substr(`key`, 1, length('draft:chapter_cq:editor:legacy:new:' || :chapterId || ':group:')) = 'draft:chapter_cq:editor:legacy:new:' || :chapterId || ':group:'
           OR substr(`key`, 1, length('draft:chapter_cq:editor:new:' || :chapterId || ':group:')) = 'draft:chapter_cq:editor:new:' || :chapterId || ':group:'
           OR `key` = 'draft:chapter_cq:concept:c-' || :chapterId
           OR `key` IN (SELECT 'draft:chapter_cq:concept:s-' || stimulus_id FROM chapter_cq_stimuli WHERE chapter_id = :chapterId)
    """)
    abstract suspend fun deleteNewDraftsForChapter(chapterId: String): Int

    /** Concept pictures of a chapter, read before the empty-chapter delete removes its question-less stimuli. */
    @Query("""
        SELECT DISTINCT cp.image_id FROM chapter_cq_concept_parts cp
        JOIN chapter_cq_concepts co ON co.concept_id=cp.concept_id
        JOIN chapter_cq_stimuli st ON st.stimulus_id=co.stimulus_id
        WHERE cp.image_id IS NOT NULL AND st.chapter_id=:chapterId
        UNION
        SELECT tp.image_id FROM chapter_cq_chapter_concept_parts tp
        JOIN chapter_cq_chapter_concepts tc ON tc.concept_id=tp.concept_id
        WHERE tp.image_id IS NOT NULL AND tc.chapter_id=:chapterId
    """)
    abstract suspend fun conceptImageIdsForChapter(chapterId: String): List<String>

    @Query("SELECT COUNT(*) FROM chapter_cq_chapter_concepts WHERE chapter_id = :chapterId")
    abstract suspend fun chapterConceptCount(chapterId: String): Int

    @Query("SELECT value_json FROM app_metadata WHERE `key` = 'draft:chapter_cq:concept:c-' || :chapterId")
    abstract suspend fun chapterConceptDraftJson(chapterId: String): List<String>

    @Query("""
        SELECT value_json FROM app_metadata WHERE `key` IN (
          SELECT 'draft:chapter_cq:concept:c-' || chapter_id FROM chapter_cq_chapters WHERE subject_id IN (:ids))
    """)
    abstract suspend fun chapterConceptDraftJsonInSubjects(ids: List<String>): List<String>

    @Query("""
        DELETE FROM chapter_cq_stimuli
        WHERE chapter_id = :chapterId
          AND NOT EXISTS (SELECT 1 FROM chapter_cq_questions q WHERE q.stimulus_id = chapter_cq_stimuli.stimulus_id)
    """)
    abstract suspend fun deleteQuestionlessStimuliInChapter(chapterId: String): Int

    @Transaction
    open suspend fun deleteChapterIfEmpty(chapterId: String): DeleteOutcome {
        if (countChapter(chapterId) == 0) return DeleteOutcome.NotFound
        val questions = countQuestionsForChapter(chapterId) + countShortCards(chapterId)
        if (questions > 0) return DeleteOutcome.NotEmpty(0, questions)
        // Remove canonical plus isolated legacy new-editor drafts in the same DB transaction as the chapter.
        deleteNewDraftsForChapter(chapterId)
        // A stimulus without any question (legacy/broken data) would block the chapter delete through FK RESTRICT.
        deleteQuestionlessStimuliInChapter(chapterId)
        deleteChapterRow(chapterId)
        return DeleteOutcome.Deleted
    }

    @Transaction
    open suspend fun reorderSubjects(ids: List<String>, now: Long): Boolean {
        val current = allSubjectIds()
        if (ids.size != current.size || ids.toSet() != current.toSet()) return false
        ids.forEachIndexed { index, id -> setSubjectOrder(id, (index + 1).toLong(), now) }
        return true
    }

    @Transaction
    open suspend fun reorderChapters(subjectId: String, ids: List<String>, now: Long): Boolean {
        val current = chapterIdsForSubject(subjectId)
        if (ids.size != current.size || ids.toSet() != current.toSet()) return false
        ids.forEachIndexed { index, id -> setChapterOrder(subjectId, id, (index + 1).toLong(), now) }
        return true
    }

    @Query("UPDATE chapter_cq_subjects SET name = :name, updated_at = :now WHERE subject_id = :subjectId")
    abstract suspend fun renameSubject(subjectId: String, name: String, now: Long): Int

    @Query("UPDATE chapter_cq_chapters SET name = :name, updated_at = :now WHERE chapter_id = :chapterId")
    abstract suspend fun renameChapter(chapterId: String, name: String, now: Long): Int

    @Query("UPDATE chapter_cq_stimuli SET rating = :rating, updated_at = :now WHERE stimulus_id = :id AND chapter_id = :owner")
    abstract suspend fun setStimulusCardRating(owner: String, id: String, rating: Int, now: Long): Int

    @Query("UPDATE chapter_cq_questions SET rating = :rating, updated_at = :now WHERE question_id = :id AND chapter_id = :owner")
    abstract suspend fun setQuestionCardRating(owner: String, id: String, rating: Int, now: Long): Int

    @Query("UPDATE chapter_cq_stimuli SET stimulus_text = :text, reference_text = :reference, rating = :rating, updated_at = :now WHERE stimulus_id = :stimulusId")
    abstract suspend fun updateStimulusContent(stimulusId: String, text: String, reference: String, rating: Long?, now: Long): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id = :chapterId AND question_text = :text")
    abstract suspend fun countDuplicateQuestion(chapterId: String, text: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id = :chapterId AND question_text = :text AND question_id <> :excludeQuestionId")
    abstract suspend fun countDuplicateQuestionExcept(chapterId: String, text: String, excludeQuestionId: String): Int

    @Query("""
        SELECT DISTINCT pq.chapter_cq_question_id AS question_id, p.paper_id AS paper_id,
               p.short_name AS short_name, p.title AS title
        FROM paper_question_items pq
        JOIN papers p ON p.paper_id=pq.paper_id
        JOIN chapter_cq_questions q ON q.question_id=pq.chapter_cq_question_id
        WHERE q.chapter_id=:chapterId
        ORDER BY pq.chapter_cq_question_id, p.short_name, p.title, p.paper_id
    """)
    abstract suspend fun paperUsagesForChapter(chapterId: String): List<QuestionPaperUsageDb>


    @Query("""
        SELECT pq.chapter_cq_question_id AS question_id, p.paper_id AS paper_id,
               p.short_name AS short_name, p.title AS title,
               pc.paper_category_id AS category_id, pc.name AS category_name,
               MAX(pq.created_at) AS linked_at
        FROM paper_question_items pq
        JOIN chapter_cq_questions q ON q.question_id=pq.chapter_cq_question_id
        JOIN papers p ON p.paper_id=pq.paper_id
        JOIN paper_categories pc ON pc.paper_category_id=p.paper_category_id
        WHERE q.chapter_id=:chapterId
        GROUP BY pq.chapter_cq_question_id, p.paper_id, p.short_name, p.title,
                 pc.paper_category_id, pc.name
        ORDER BY linked_at DESC, pc.paper_category_id, p.paper_id
    """)
    abstract fun observePaperCategoryUsagesForChapter(chapterId: String): Flow<List<ChapterCqPaperCategoryUsageDb>>

    @Query("SELECT * FROM chapter_cq_solution_parts WHERE question_id = :questionId ORDER BY position, part_id")
    abstract suspend fun solutionParts(questionId: String): List<ChapterCqSolutionPartsEntity>

    @Query("SELECT sp.* FROM chapter_cq_solution_parts sp JOIN chapter_cq_questions q ON q.question_id=sp.question_id WHERE q.chapter_id=:chapterId ORDER BY sp.question_id, sp.position, sp.part_id")
    abstract suspend fun solutionPartsForChapter(chapterId: String): List<ChapterCqSolutionPartsEntity>


    @Query("SELECT sp.* FROM chapter_cq_solution_parts sp JOIN chapter_cq_questions q ON q.question_id=sp.question_id WHERE q.chapter_id=:chapterId ORDER BY sp.question_id, sp.position, sp.part_id")
    abstract fun observeSolutionPartsForChapter(chapterId: String): Flow<List<ChapterCqSolutionPartsEntity>>

    /** Every question (ক/খ/গ/ঘ part) of one card, for copying the whole card into a paper (step E). */
    @Query("SELECT question_id FROM chapter_cq_questions WHERE stimulus_id = :stimulusId ORDER BY sort_order, question_id")
    abstract suspend fun questionIdsOfStimulus(stimulusId: String): List<String>


    @Query("SELECT question_id FROM chapter_cq_questions WHERE stimulus_id=:stimulusId AND chapter_id=:chapterId ORDER BY sort_order, question_id")
    abstract suspend fun questionIdsOfStimulusInChapter(stimulusId: String, chapterId: String): List<String>

    @Query("SELECT * FROM chapter_cq_question_boards WHERE question_id = :questionId ORDER BY sort_order, year, board_code")
    abstract suspend fun questionBoards(questionId: String): List<ChapterCqQuestionBoardsEntity>

    @Query("SELECT qb.* FROM chapter_cq_question_boards qb JOIN chapter_cq_questions q ON q.question_id=qb.question_id WHERE q.chapter_id=:chapterId ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract suspend fun questionBoardsForChapter(chapterId: String): List<ChapterCqQuestionBoardsEntity>


    @Query("SELECT qb.* FROM chapter_cq_question_boards qb JOIN chapter_cq_questions q ON q.question_id=qb.question_id WHERE q.chapter_id=:chapterId ORDER BY qb.question_id, qb.sort_order, qb.year, qb.board_code")
    abstract fun observeQuestionBoardsForChapter(chapterId: String): Flow<List<ChapterCqQuestionBoardsEntity>>

    @Query("SELECT l.* FROM chapter_cq_stimulus_category_links l JOIN chapter_cq_stimuli s ON s.stimulus_id=l.stimulus_id WHERE s.chapter_id=:chapterId ORDER BY l.stimulus_id, l.assigned_at, l.category_id")
    abstract fun observeStimulusCategoriesForChapter(chapterId: String): Flow<List<ChapterCqStimulusCategoryLinksEntity>>

    @Query("SELECT * FROM chapter_cq_stimulus_category_links WHERE stimulus_id IN (:stimulusIds) ORDER BY stimulus_id, assigned_at, category_id")
    abstract suspend fun stimulusCategoryLinksForIds(stimulusIds: List<String>): List<ChapterCqStimulusCategoryLinksEntity>

    @Query("SELECT category_id FROM chapter_cq_stimulus_category_links WHERE stimulus_id=:stimulusId ORDER BY assigned_at, category_id")
    abstract suspend fun stimulusCategoryIds(stimulusId: String): List<String>

    @Query("SELECT COUNT(*) FROM chapter_cq_question_categories WHERE category_id=:categoryId AND is_archived=0")
    abstract suspend fun activeChapterCategory(categoryId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_question_categories WHERE category_id=:categoryId")
    abstract suspend fun chapterCategoryExists(categoryId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links WHERE stimulus_id=:stimulusId AND category_id=:categoryId")
    abstract suspend fun stimulusCategoryAlreadyLinked(stimulusId: String, categoryId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id=:stimulusId AND chapter_id=:chapterId")
    abstract suspend fun stimulusInChapter(stimulusId: String, chapterId: String): Int

    @Query("UPDATE chapter_cq_stimuli SET updated_at=:now WHERE stimulus_id=:stimulusId AND chapter_id=:chapterId")
    abstract suspend fun touchStimulus(stimulusId: String, chapterId: String, now: Long): Int

    @Query("UPDATE chapter_cq_questions SET updated_at=:now WHERE question_id=:questionId AND chapter_id=:chapterId")
    abstract suspend fun touchQuestion(questionId: String, chapterId: String, now: Long): Int

    @Query("DELETE FROM chapter_cq_stimulus_category_links WHERE stimulus_id=:stimulusId")
    abstract suspend fun clearStimulusCategories(stimulusId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertStimulusCategory(row: ChapterCqStimulusCategoryLinksEntity)

    /** Replaces either a stimulus category set or a single-question category set in one transaction. */
    @Transaction
    open suspend fun replaceCardCategories(
        chapterId: String,
        stimulusId: String?,
        singleQuestionId: String?,
        categoryIds: List<String>,
        now: Long,
    ): Boolean {
        if (chapterId.isBlank() || categoryIds.any(String::isBlank) || categoryIds.distinct().size != categoryIds.size) return false
        if ((stimulusId == null) == (singleQuestionId == null)) return false
        if (stimulusId != null) {
            if (stimulusInChapter(stimulusId, chapterId) != 1) return false
            // Keep an archived category only if this exact stimulus already owned the link.
            if (categoryIds.any { activeChapterCategory(it) == 0 && stimulusCategoryAlreadyLinked(stimulusId, it) == 0 }) return false
            clearStimulusCategories(stimulusId)
            categoryIds.forEach { insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity(stimulusId, it, now)) }
            check(touchStimulus(stimulusId, chapterId, now) == 1)
            check(stimulusCategoryIds(stimulusId).toSet() == categoryIds.toSet())
            return true
        }
        val questionId = singleQuestionId ?: return false
        val questionRow = question(questionId) ?: return false
        if (questionRow.chapterId != chapterId || questionRow.stimulusId != null) return false
        // Keep an archived category only if this exact single-question card already owned the link.
        if (categoryIds.any { activeChapterCategory(it) == 0 && categoryAlreadyLinked(questionId, it) == 0 }) return false
        clearQuestionCategories(questionId)
        categoryIds.forEach { insertCategoryLink(ChapterCqQuestionCategoryLinksEntity(questionId, it, now)) }
        check(touchQuestion(questionId, chapterId, now) == 1)
        check(questionCategories(questionId).map { it.categoryId }.toSet() == categoryIds.toSet())
        return true
    }

    @Query("SELECT * FROM chapter_cq_question_category_links WHERE question_id = :questionId ORDER BY assigned_at, category_id")
    abstract suspend fun questionCategories(questionId: String): List<ChapterCqQuestionCategoryLinksEntity>


    @Query("SELECT l.* FROM chapter_cq_question_category_links l JOIN chapter_cq_questions q ON q.question_id=l.question_id WHERE q.chapter_id=:chapterId ORDER BY l.question_id, l.assigned_at, l.category_id")
    abstract fun observeQuestionCategoriesForChapter(chapterId: String): Flow<List<ChapterCqQuestionCategoryLinksEntity>>

    @Query("SELECT COUNT(*) FROM chapter_cq_question_boards WHERE question_id = :questionId AND board_code = :boardCode AND year = :year")
    abstract suspend fun boardAlreadyLinked(questionId: String, boardCode: String, year: Long): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_stimulus_boards WHERE stimulus_id = :stimulusId AND board_code = :boardCode AND year = :year")
    abstract suspend fun stimulusBoardAlreadyLinked(stimulusId: String, boardCode: String, year: Long): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_question_category_links WHERE question_id = :questionId AND category_id = :categoryId")
    abstract suspend fun categoryAlreadyLinked(questionId: String, categoryId: String): Int

    @Query("SELECT sb.* FROM chapter_cq_stimulus_boards sb JOIN chapter_cq_stimuli s ON s.stimulus_id=sb.stimulus_id WHERE s.chapter_id=:chapterId ORDER BY sb.stimulus_id, sb.sort_order, sb.year, sb.board_code")
    abstract fun observeStimulusBoardsForChapter(chapterId: String): Flow<List<ChapterCqStimulusBoardsEntity>>

    @Query("SELECT si.stimulus_id AS stimulus_id, si.image_id AS image_id, si.position AS position, si.placement AS placement, COALESCE(im.width,0) AS width, COALESCE(im.height,0) AS height FROM chapter_cq_stimulus_images si JOIN chapter_cq_stimuli s ON s.stimulus_id=si.stimulus_id LEFT JOIN chapter_cq_images im ON im.image_id=si.image_id WHERE s.chapter_id=:chapterId ORDER BY si.stimulus_id, si.position, si.image_id")
    abstract fun observeStimulusImagesForChapter(chapterId: String): Flow<List<ChapterCqStimulusImageWithSizeDb>>

    @Query("SELECT * FROM chapter_cq_stimulus_images WHERE stimulus_id = :stimulusId ORDER BY position, image_id")
    abstract suspend fun stimulusImages(stimulusId: String): List<ChapterCqStimulusImagesEntity>

    // ---- concept travelling with a copied card (plan C1-গ) -------------------------------------------------

    @Query("SELECT * FROM chapter_cq_concepts WHERE stimulus_id = :stimulusId")
    abstract suspend fun conceptOfStimulus(stimulusId: String): ChapterCqConceptsEntity?

    @Query("SELECT * FROM chapter_cq_concepts WHERE question_id = :questionId")
    abstract suspend fun conceptOfQuestion(questionId: String): ChapterCqConceptsEntity?

    @Query("SELECT * FROM chapter_cq_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun conceptPartsOf(conceptId: String): List<ChapterCqConceptPartsEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCopiedConcept(row: ChapterCqConceptsEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCopiedConceptParts(rows: List<ChapterCqConceptPartsEntity>)

    @Query("SELECT COUNT(*) FROM chapter_cq_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun conceptPartCount(conceptId: String): Int

    /** Creates a complete one- or multi-label card atomically, including all parent/child metadata. */
    @Transaction
    open suspend fun saveChapterGroup(
        chapterId: String,
        stimulusRow: ChapterCqStimuliEntity?,
        stimulusBoards: List<ChapterCqStimulusBoardsEntity>,
        stimulusImages: List<ChapterCqStimulusImagesEntity>,
        stimulusCategoryIds: List<String>,
        questionRows: List<ChapterCqQuestionWriteBundle>,
        draftKey: String?,
        allowArchivedBoardCodes: Set<String> = emptySet(),
        allowArchivedQuestionCategoryIds: Set<String> = emptySet(),
        allowArchivedStimulusCategoryIds: Set<String> = emptySet(),
        conceptCopy: NewConceptCopy? = null,
    ): Boolean {
        if (chapterId.isBlank() || chapterExists(chapterId) != 1 || questionRows.isEmpty()) return false
        if (questionRows.map { it.question.subquestionLabel }.distinct().size != questionRows.size) return false
        if (stimulusRow == null && questionRows.size != 1) return false
        if (questionRows.any { it.question.chapterId != chapterId || it.question.stimulusId != stimulusRow?.stimulusId }) return false
        if (stimulusRow != null && (stimulusRow.chapterId != chapterId || stimulusRow.stimulusId.isBlank())) return false
        if (stimulusRow == null && (stimulusBoards.isNotEmpty() || stimulusImages.isNotEmpty() || stimulusCategoryIds.isNotEmpty())) return false
        if (stimulusBoards.any {
                it.stimulusId != stimulusRow?.stimulusId ||
                    (activeBoard(it.boardCode) != 1 && (it.boardCode !in allowArchivedBoardCodes || boardExists(it.boardCode) != 1))
            }) return false
        if (stimulusImages.any { it.stimulusId != stimulusRow?.stimulusId || it.imageId.isBlank() || it.placement !in setOf("TOP", "BOTTOM") || imageExists(it.imageId) != 1 }) return false
        if (stimulusCategoryIds.any {
                activeChapterCategory(it) != 1 &&
                    (it !in allowArchivedStimulusCategoryIds || chapterCategoryExists(it) != 1)
            } || stimulusCategoryIds.distinct().size != stimulusCategoryIds.size) return false
        val allQuestionIds = questionRows.map { it.question.questionId }
        if (allQuestionIds.any(String::isBlank) || allQuestionIds.distinct().size != allQuestionIds.size) return false
        for (bundle in questionRows) {
            val q = bundle.question
            if (!q.marks.isFinite() || q.marks <= 0.0 || q.subquestionLabel !in setOf("ক", "খ", "গ", "ঘ")) return false
            if (bundle.solutionParts.any { it.questionId != q.questionId || it.partType !in setOf("TEXT", "IMAGE") || (it.partType == "IMAGE" && (it.imageId.isNullOrBlank() || imageExists(it.imageId) != 1)) }) return false
            if (bundle.questionBoards.any {
                    it.questionId != q.questionId ||
                        (activeBoard(it.boardCode) != 1 && (it.boardCode !in allowArchivedBoardCodes || boardExists(it.boardCode) != 1))
                }) return false
            if (bundle.questionCategories.any {
                    it.questionId != q.questionId ||
                        (activeChapterCategory(it.categoryId) != 1 &&
                        (it.categoryId !in allowArchivedQuestionCategoryIds || chapterCategoryExists(it.categoryId) != 1) &&
                        categoryAlreadyLinked(q.questionId, it.categoryId) == 0)
                }) return false
            if (bundle.solutionParts.map { it.position }.distinct().size != bundle.solutionParts.size) return false
            if (bundle.questionBoards.map { it.boardCode to it.year }.distinct().size != bundle.questionBoards.size) return false
            if (bundle.questionCategories.map { it.categoryId }.distinct().size != bundle.questionCategories.size) return false
        }

        // All validation that can return normally is above this point. Failures after this point throw and roll back.
        if (stimulusRow != null) {
            insertStimulus(stimulusRow)
            stimulusBoards.sortedWith(compareBy<ChapterCqStimulusBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
                .forEach { insertStimulusBoard(it) }
            stimulusImages.sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId })
                .forEachIndexed { index, row -> insertStimulusImage(row.copy(position = index.toLong())) }
            stimulusCategoryIds.forEachIndexed { index, id -> insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity(stimulusRow.stimulusId, id, stimulusRow.updatedAt + index)) }
        }
        val allocator = FtsIdAllocator(maxFtsId())
        val nextGroupSortOrder = nextQuestionSortOrder(chapterId)
        questionRows.sortedBy { mapOf("ক" to 1, "খ" to 2, "গ" to 3, "ঘ" to 4)[it.question.subquestionLabel] ?: 9 }
            .forEach { bundle ->
                val q = bundle.question.copy(ftsId = allocator.next(), sortOrder = nextGroupSortOrder)
                check(saveQuestionBundleBody(
                    q, bundle.solutionParts, bundle.questionBoards, bundle.questionCategories,
                    allowArchivedQuestionCategoryIds = allowArchivedQuestionCategoryIds,
                    allowArchivedBoardCodes = allowArchivedBoardCodes,
                )) {
                    "Chapter_CQ question bundle was rejected"
                }
            }
        val savedStimulus = stimulusRow?.let { stimulus(it.stimulusId) }
        check(savedStimulus == stimulusRow) { "Chapter_CQ stimulus read-back mismatch" }
        if (stimulusRow != null) {
            check(stimulusImages(stimulusRow.stimulusId).size == stimulusImages.size) { "Chapter_CQ stimulus image read-back mismatch" }
            check(stimulusCategoryIds(stimulusRow.stimulusId).toSet() == stimulusCategoryIds.toSet()) { "Chapter_CQ stimulus category read-back mismatch" }
        }
        for (bundle in questionRows) {
            val q = question(bundle.question.questionId)
            check(q != null && q.chapterId == chapterId && q.questionText == bundle.question.questionText && q.shortAnswer == bundle.question.shortAnswer) {
                "Chapter_CQ question read-back mismatch"
            }
            check(solutionParts(q.questionId).size == bundle.solutionParts.size) { "Chapter_CQ solution read-back mismatch" }
        }
        if (conceptCopy != null && conceptCopy.parts.isNotEmpty()) {
            // Same rule as Type CQ: the concept is written with its card, and any failure rolls back both.
            val ownerQuestionId = if (stimulusRow == null) questionRows.singleOrNull()?.question?.questionId else null
            check(stimulusRow != null || ownerQuestionId != null) { "Chapter_CQ concept copy needs a stimulus or one question" }
            val conceptNow = (stimulusRow?.updatedAt ?: questionRows.first().question.updatedAt)
            insertCopiedConcept(ChapterCqConceptsEntity(conceptCopy.conceptId, stimulusRow?.stimulusId, ownerQuestionId, conceptCopy.categoryId, conceptNow, conceptNow))
            insertCopiedConceptParts(conceptCopy.parts.mapIndexed { index, part ->
                ChapterCqConceptPartsEntity(part.partId, conceptCopy.conceptId, index.toLong(), part.partType, part.textContent, part.imageId, conceptNow)
            })
            check(conceptPartCount(conceptCopy.conceptId) == conceptCopy.parts.size) { "Chapter_CQ concept copy read-back mismatch" }
        }
        if (draftKey != null) check(deleteEditorDraftMetadata(draftKey) >= 0) { "Chapter_CQ draft cleanup failed" }
        return true
    }

    /**
     * Plan ফ৪-খ: the "soft" door for the folder import. The concept is judged BEFORE the first write; a refused one is left out whole,
     * with the reason, and the card is still written by [saveChapterGroup] (the strict door, unchanged) in the same transaction.
     */
    @Transaction
    open suspend fun saveChapterGroupForImport(
        chapterId: String,
        stimulusRow: ChapterCqStimuliEntity?,
        stimulusBoards: List<ChapterCqStimulusBoardsEntity>,
        stimulusImages: List<ChapterCqStimulusImagesEntity>,
        stimulusCategoryIds: List<String>,
        questionRows: List<ChapterCqQuestionWriteBundle>,
        draftKey: String?,
        conceptCopy: NewConceptCopy?,
    ): GroupInsertResult {
        val wanted = conceptCopy?.takeIf { it.parts.isNotEmpty() }
        val skipped = wanted?.let { concept ->
            ImportConceptCheck.refusal(concept, hasOwner = stimulusRow != null || questionRows.size == 1) { imageExists(it) == 1 }
        }
        val written = saveChapterGroup(
            chapterId, stimulusRow, stimulusBoards, stimulusImages, stimulusCategoryIds, questionRows, draftKey,
            conceptCopy = if (skipped == null) wanted else null,
        )
        if (!written) return GroupInsertResult.NotWritten
        return GroupInsertResult.Written(if (skipped == null) wanted?.parts?.size ?: 0 else 0, skipped)
    }

    /** Replaces a complete existing card as one transaction; stale or cross-chapter membership aborts the whole write. */
    @Transaction
    open suspend fun updateChapterGroup(
        chapterId: String,
        groupKey: String,
        expectedQuestionIds: List<String>,
        stimulusRow: ChapterCqStimuliEntity?,
        stimulusBoards: List<ChapterCqStimulusBoardsEntity>?,
        stimulusImages: List<ChapterCqStimulusImagesEntity>?,
        stimulusCategoryIds: List<String>?,
        questionRows: List<ChapterCqQuestionWriteBundle>,
        deleteQuestionIds: List<String>,
        draftKey: String,
    ): Boolean {
        if (chapterId.isBlank() || expectedQuestionIds.isEmpty() || expectedQuestionIds.distinct().size != expectedQuestionIds.size) return false
        val parsed = com.questionbank.app.domain.question.QuestionGroupKey.parse(groupKey) ?: return false
        val currentRows = when (parsed) {
            is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Single -> listOfNotNull(question(parsed.id))
            is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Stimulus -> questionRowsForStimulusIds(listOf(parsed.id))
            is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Topic, is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Chapter, is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.ShortCard -> return false
        }
        if (currentRows.size != expectedQuestionIds.size || currentRows.any { it.chapterId != chapterId } || currentRows.map { it.questionId }.toSet() != expectedQuestionIds.toSet()) return false
        val currentStimulusId = currentRows.first().stimulusId
        if (currentRows.any { it.stimulusId != currentStimulusId }) return false
        if ((parsed is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Single && currentStimulusId != null) ||
            (parsed is com.questionbank.app.domain.question.QuestionGroupKey.Parsed.Stimulus && currentStimulusId != parsed.id)) return false
        if (currentStimulusId != null && (stimulusBelongsToChapter(currentStimulusId, chapterId) != 1 ||
                questionRowsForStimulusIds(listOf(currentStimulusId)).any { it.chapterId != chapterId })) return false
        if (stimulusRow?.stimulusId != currentStimulusId || stimulusRow?.chapterId?.let { it != chapterId } == true) return false
        if (deleteQuestionIds.any { it !in expectedQuestionIds } || deleteQuestionIds.distinct().size != deleteQuestionIds.size) return false
        val survivors = expectedQuestionIds.toSet() - deleteQuestionIds.toSet()
        val finalIds = questionRows.map { it.question.questionId }
        if (finalIds.isEmpty() || finalIds.distinct().size != finalIds.size || finalIds.toSet() != survivors + (finalIds.toSet() - expectedQuestionIds.toSet())) return false
        if (finalIds.any { it in expectedQuestionIds && it !in survivors }) return false
        if (questionRows.any { it.question.chapterId != chapterId || it.question.stimulusId != currentStimulusId }) return false
        if (stimulusBoards != null && stimulusBoards.any {
                it.stimulusId != currentStimulusId ||
                    (activeBoard(it.boardCode) != 1 && stimulusBoardAlreadyLinked(currentStimulusId.orEmpty(), it.boardCode, it.year) == 0)
            }) return false
        if (stimulusImages != null && stimulusImages.any { it.stimulusId != currentStimulusId || imageExists(it.imageId) != 1 || it.placement !in setOf("TOP", "BOTTOM") }) return false
        if (stimulusCategoryIds != null && (stimulusCategoryIds.distinct().size != stimulusCategoryIds.size ||
                stimulusCategoryIds.any {
                    activeChapterCategory(it) != 1 &&
                        (currentStimulusId == null || stimulusCategoryAlreadyLinked(currentStimulusId, it) == 0)
                })) return false
        for (bundle in questionRows) {
            val q = bundle.question
            val old = question(q.questionId)
            if (old != null && old.chapterId != chapterId) return false
            if (bundle.solutionParts.any { it.questionId != q.questionId || (it.imageId != null && imageExists(it.imageId) != 1) }) return false
            if (bundle.questionBoards.any {
                    it.questionId != q.questionId ||
                        (activeBoard(it.boardCode) != 1 && boardAlreadyLinked(q.questionId, it.boardCode, it.year) == 0)
                }) return false
            if (bundle.questionCategories.any {
                    it.questionId != q.questionId ||
                        (activeChapterCategory(it.categoryId) != 1 && categoryAlreadyLinked(q.questionId, it.categoryId) == 0)
                }) return false
        }

        // From here on, exceptions abort the Room transaction; do not return false after a partial mutation.
        if (stimulusRow != null) {
            val oldStimulus = stimulus(currentStimulusId!!) ?: error("Chapter_CQ stimulus disappeared")
            check(oldStimulus.chapterId == chapterId)
            check(updateStimulus(stimulusRow.copy(createdAt = oldStimulus.createdAt)) == 1) { "Chapter_CQ stimulus update failed" }
            if (stimulusBoards != null) {
                clearStimulusBoards(currentStimulusId)
                stimulusBoards.sortedWith(compareBy<ChapterCqStimulusBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode }).forEach { insertStimulusBoard(it) }
            }
            if (stimulusImages != null) {
                clearStimulusImages(currentStimulusId)
                stimulusImages.sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId }).forEachIndexed { index, row -> insertStimulusImage(row.copy(position = index.toLong())) }
            }
            if (stimulusCategoryIds != null) {
                clearStimulusCategories(currentStimulusId)
                stimulusCategoryIds.sorted().forEach { insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity(currentStimulusId, it, stimulusRow.updatedAt)) }
            }
        }
        questionRows.forEach { bundle ->
            val existing = question(bundle.question.questionId)
            val fts = existing?.ftsId ?: FtsIdAllocator(maxFtsId()).next()
            check(saveQuestionBundleBody(bundle.question.copy(ftsId = fts), bundle.solutionParts, bundle.questionBoards, bundle.questionCategories)) {
                "Chapter_CQ question update rejected"
            }
        }
        if (deleteQuestionIds.isNotEmpty()) {
            check(deleteQuestionBatchAndUnusedStimuli(deleteQuestionIds, chapterId)) { "Chapter_CQ deleted label validation failed" }
        }
        check(questionIdsOfStimulusInChapter(currentStimulusId ?: "", chapterId).size == finalIds.size || currentStimulusId == null) {
            "Chapter_CQ group question count read-back mismatch"
        }
        check(deleteEditorDraftMetadata(draftKey) >= 0) { "Chapter_CQ draft cleanup failed" }
        return true
    }

    @Transaction
    open suspend fun saveQuestionBundle(
        question: ChapterCqQuestionsEntity,
        parts: List<ChapterCqSolutionPartsEntity>,
        boards: List<ChapterCqQuestionBoardsEntity>,
        categories: List<ChapterCqQuestionCategoryLinksEntity>,
    ): Boolean = saveQuestionBundleBody(question, parts, boards, categories)

    // Internal transaction body. The two public transactional entry points call this helper
    // directly so that the stimulus + question bundle is one transaction, not nested transactions.
    private suspend fun saveQuestionBundleBody(
        question: ChapterCqQuestionsEntity,
        parts: List<ChapterCqSolutionPartsEntity>,
        boards: List<ChapterCqQuestionBoardsEntity>,
        categories: List<ChapterCqQuestionCategoryLinksEntity>,
        allowArchivedQuestionCategoryIds: Set<String> = emptySet(),
        /** Archived board codes a deliberate copy may preserve (same rule as the outer bundle validation). */
        allowArchivedBoardCodes: Set<String> = emptySet(),
    ): Boolean {
        if (chapterExists(question.chapterId) == 0) return false
        if (!question.marks.isFinite() || question.marks <= 0.0 || question.subquestionLabel !in setOf("ক", "খ", "গ", "ঘ")) return false
        val stimulusId = question.stimulusId
        if (stimulusId != null && stimulusBelongsToChapter(stimulusId, question.chapterId) == 0) return false
        if (parts.any { it.questionId != question.questionId } || boards.any { it.questionId != question.questionId } || categories.any { it.questionId != question.questionId }) return false
        val existing = question(question.questionId)
        if (existing != null && existing.chapterId != question.chapterId) return false
        // Existing archived references may be retained while editing, but an archived reference cannot be newly assigned.
        if (boards.any {
                activeBoard(it.boardCode) == 0 &&
                    (it.boardCode !in allowArchivedBoardCodes || boardExists(it.boardCode) != 1) &&
                    boardAlreadyLinked(question.questionId, it.boardCode, it.year) == 0
            }) return false
        if (categories.any {
                activeCategory(it.categoryId) == 0 &&
                    (it.categoryId !in allowArchivedQuestionCategoryIds || chapterCategoryExists(it.categoryId) != 1) &&
                    categoryAlreadyLinked(question.questionId, it.categoryId) == 0
            }) return false
        if (existing == null) {
            val allocator = FtsIdAllocator(maxFtsId())
            insertQuestion(question.copy(ftsId = allocator.next(), sortOrder = nextQuestionSortOrder(question.chapterId)))
        } else {
            updateQuestion(question.copy(ftsId = existing.ftsId, createdAt = existing.createdAt, sortOrder = existing.sortOrder))
            clearSolutionParts(question.questionId)
            clearQuestionBoards(question.questionId)
            clearQuestionCategories(question.questionId)
        }
        parts.sortedWith(compareBy<ChapterCqSolutionPartsEntity> { it.position }.thenBy { it.partId }).forEach { insertSolutionPart(it) }
        boards.sortedWith(compareBy<ChapterCqQuestionBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode }).forEach { insertQuestionBoard(it) }
        categories.sortedBy { it.categoryId }.forEach { insertCategoryLink(it) }
        return true
    }

    /** Creates or updates the optional stimulus and the question + linked child rows as one transaction. */
    @Transaction
    open suspend fun saveQuestionWithStimulusBundle(
        question: ChapterCqQuestionsEntity,
        stimulusRow: ChapterCqStimuliEntity?,
        parts: List<ChapterCqSolutionPartsEntity>,
        boards: List<ChapterCqQuestionBoardsEntity>,
        categories: List<ChapterCqQuestionCategoryLinksEntity>,
        mustUpdateExisting: Boolean,
        draftKey: String,
        stimulusImageRows: List<ChapterCqStimulusImagesEntity>? = null,
        /** Source stimulus whose complete links should be copied when creating a deliberate duplicate. */
        sourceStimulusIdForClone: String? = null,
        /** Existing archived question-category links that a deliberate duplicate is allowed to preserve. */
        allowArchivedQuestionCategoryIds: Set<String> = emptySet(),
    ): Boolean {
        // Validate every condition that could make saveQuestionBundle return false BEFORE writing a stimulus.
        // Exceptions during later inserts still roll the enclosing Room transaction back.
        if (chapterExists(question.chapterId) == 0) return false
        if (!question.marks.isFinite() || question.marks <= 0.0 || question.subquestionLabel !in setOf("ক", "খ", "গ", "ঘ")) return false
        val existingQuestion = question(question.questionId)
        if (mustUpdateExisting && existingQuestion == null) return false
        if (!mustUpdateExisting && existingQuestion != null) return false
        if (existingQuestion != null && existingQuestion.chapterId != question.chapterId) return false
        if (parts.any { it.questionId != question.questionId } || boards.any { it.questionId != question.questionId } || categories.any { it.questionId != question.questionId }) return false
        if (boards.any { activeBoard(it.boardCode) == 0 && boardAlreadyLinked(question.questionId, it.boardCode, it.year) == 0 }) return false
        if (categories.any {
                activeCategory(it.categoryId) == 0 &&
                    (it.categoryId !in allowArchivedQuestionCategoryIds || chapterCategoryExists(it.categoryId) != 1) &&
                    categoryAlreadyLinked(question.questionId, it.categoryId) == 0
            }) return false
        if (stimulusImageRows != null && stimulusImageRows.any { it.imageId.isBlank() || it.placement !in setOf("TOP", "BOTTOM") || imageExists(it.imageId) == 0 }) return false
        if (stimulusRow == null && (stimulusImageRows.orEmpty().isNotEmpty() || sourceStimulusIdForClone != null)) return false
        if (sourceStimulusIdForClone != null && (sourceStimulusIdForClone == stimulusRow?.stimulusId ||
                stimulusInChapter(sourceStimulusIdForClone, question.chapterId) != 1)) return false
        var target = question
        var effectiveStimulus: ChapterCqStimuliEntity? = null
        var inheritedStimulusSourceId: String? = sourceStimulusIdForClone
        if (stimulusRow != null) {
            if (stimulusRow.chapterId != question.chapterId) return false
            val existingStimulus = stimulus(stimulusRow.stimulusId)
            if (existingStimulus == null) {
                insertStimulus(stimulusRow)
                effectiveStimulus = stimulusRow
                // Duplicate is a full-fidelity operation: copy every relation owned by the source stimulus,
                // not only the image links. Explicit image rows below may still replace the inherited list.
                sourceStimulusIdForClone?.let { sourceId ->
                    copyStimulusRelations(sourceId, stimulusRow.stimulusId)
                }
            } else {
                if (existingStimulus.chapterId != question.chapterId) return false
                val contentChanged = existingStimulus.stimulusText != stimulusRow.stimulusText ||
                    existingStimulus.referenceText != stimulusRow.referenceText || existingStimulus.rating != stimulusRow.rating
                val sharedByOtherQuestions = countQuestionsForStimulus(existingStimulus.stimulusId) > 1
                if (sharedByOtherQuestions && contentChanged) {
                    // A per-question editor must not silently change the stimulus of other questions in the same group.
                    // Clone all stimulus-owned relations, then attach only this question to the clone.
                    val clonedId = "ccs_${UUID.randomUUID()}"
                    val cloned = stimulusRow.copy(stimulusId = clonedId, createdAt = stimulusRow.updatedAt, updatedAt = stimulusRow.updatedAt)
                    insertStimulus(cloned)
                    inheritedStimulusSourceId = existingStimulus.stimulusId
                    copyStimulusRelations(existingStimulus.stimulusId, clonedId)
                    effectiveStimulus = cloned
                } else {
                    if (!sharedByOtherQuestions && contentChanged) {
                        check(updateStimulusContent(stimulusRow.stimulusId, stimulusRow.stimulusText, stimulusRow.referenceText, stimulusRow.rating, stimulusRow.updatedAt) == 1) {
                            "Chapter_CQ stimulus was not updated"
                        }
                    }
                    effectiveStimulus = existingStimulus
                }
            }
            target = question.copy(stimulusId = effectiveStimulus!!.stimulusId)
        } else if (question.stimulusId != null && stimulusBelongsToChapter(question.stimulusId, question.chapterId) == 0) {
            return false
        }
        if (effectiveStimulus != null && stimulusImageRows != null) {
            val effectiveId = effectiveStimulus!!.stimulusId
            val orderedImages = stimulusImageRows.sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId })
            require(orderedImages.map { it.imageId }.distinct().size == orderedImages.size) { "Duplicate Chapter_CQ stimulus image link" }
            clearStimulusImages(effectiveId)
            orderedImages.forEachIndexed { index, row ->
                insertStimulusImage(row.copy(stimulusId = effectiveId, position = index.toLong()))
            }
        }
        if (effectiveStimulus != null && inheritedStimulusSourceId != null) {
            val targetId = effectiveStimulus!!.stimulusId
            val sourceBoards = stimulusBoards(inheritedStimulusSourceId!!)
                .map { Triple(it.boardCode, it.year, it.sortOrder) }
            val targetBoards = stimulusBoards(targetId)
                .map { Triple(it.boardCode, it.year, it.sortOrder) }
            check(targetBoards == sourceBoards) { "Chapter_CQ cloned stimulus board read-back mismatch" }
            check(stimulusCategoryIds(targetId).toSet() == stimulusCategoryIds(inheritedStimulusSourceId!!).toSet()) {
                "Chapter_CQ cloned stimulus category read-back mismatch"
            }
        }
        // If any bundle/read-back condition fails, throw so the enclosing transaction rolls back stimulus edits too.
        check(saveQuestionBundleBody(
            target, parts, boards, categories,
            allowArchivedQuestionCategoryIds = allowArchivedQuestionCategoryIds,
        )) { "Chapter_CQ question bundle was rejected" }
        val expectedStimulusId = effectiveStimulus?.stimulusId ?: question.stimulusId
        val storedQuestion = question(question.questionId)
        check(storedQuestion != null && storedQuestion.chapterId == question.chapterId &&
            storedQuestion.questionText == question.questionText && storedQuestion.shortAnswer == question.shortAnswer &&
            storedQuestion.marks == question.marks && storedQuestion.subquestionLabel == question.subquestionLabel &&
            storedQuestion.rating == question.rating && storedQuestion.stimulusId == expectedStimulusId) {
            "Chapter_CQ question read-back mismatch"
        }
        val savedParts = solutionParts(question.questionId).sortedWith(compareBy<ChapterCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
        val expectedParts = parts.sortedWith(compareBy<ChapterCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
        check(savedParts.map { Triple(it.partType, it.textContent, it.imageId) } ==
            expectedParts.map { Triple(it.partType, it.textContent, it.imageId) }) { "Chapter_CQ solution read-back mismatch" }
        val savedBoards = questionBoards(question.questionId).sortedWith(compareBy<ChapterCqQuestionBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
        val expectedBoards = boards.sortedWith(compareBy<ChapterCqQuestionBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
        check(savedBoards.map { it.boardCode to it.year } == expectedBoards.map { it.boardCode to it.year }) { "Chapter_CQ board read-back mismatch" }
        check(questionCategories(question.questionId).map { it.categoryId }.toSet() == categories.map { it.categoryId }.toSet()) {
            "Chapter_CQ category read-back mismatch"
        }
        if (effectiveStimulus != null) {
            if (stimulusImageRows != null) {
                val savedImages = stimulusImages(effectiveStimulus!!.stimulusId).sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId })
                val wantedImages = stimulusImageRows.sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId })
                check(savedImages.map { Triple(it.imageId, it.placement, it.position) } == wantedImages.mapIndexed { index, row -> Triple(row.imageId, row.placement, index.toLong()) }) {
                    "Chapter_CQ stimulus image read-back mismatch"
                }
            }
            val savedStimulus = stimulus(effectiveStimulus!!.stimulusId)
            check(savedStimulus != null && savedStimulus.stimulusText == effectiveStimulus!!.stimulusText &&
                savedStimulus.referenceText == effectiveStimulus!!.referenceText && savedStimulus.rating == effectiveStimulus!!.rating) {
                "Chapter_CQ stimulus read-back mismatch"
            }
        }
        // Remove the editor draft in this very same transaction. A crash/rollback must leave the draft intact.
        deleteEditorDraftMetadata(draftKey)
        return true
    }

    /** Copy every stimulus-owned relation when a legacy per-question edit detaches a shared stimulus or a card is duplicated. */
    private suspend fun copyStimulusRelations(sourceStimulusId: String, targetStimulusId: String) {
        val sourceImages = stimulusImages(sourceStimulusId)
        sourceImages.forEach { image ->
            insertStimulusImage(image.copy(stimulusId = targetStimulusId))
        }
        stimulusBoards(sourceStimulusId).forEach { board ->
            insertStimulusBoard(board.copy(id = "ccsb_${UUID.randomUUID()}", stimulusId = targetStimulusId))
        }
        stimulusCategoryLinksForIds(listOf(sourceStimulusId)).forEach { link ->
            insertStimulusCategory(link.copy(stimulusId = targetStimulusId))
        }

        // This helper is called only from saveQuestionWithStimulusBundle's Room transaction.
        // Verify the copied image mapping before any caller can commit the new stimulus.
        val expectedImages = sourceImages.map { Triple(it.imageId, it.position, it.placement) }
        val copiedImages = stimulusImages(targetStimulusId).map { Triple(it.imageId, it.position, it.placement) }
        check(copiedImages == expectedImages) { "Chapter_CQ cloned stimulus image read-back mismatch" }
    }

    @Query("DELETE FROM app_metadata WHERE `key` = :draftKey")
    abstract suspend fun deleteEditorDraftMetadata(draftKey: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id = :chapterId")
    abstract suspend fun chapterExists(chapterId: String): Int

    /** v0.2.123: used by the draft writer to detect a card that was deleted while its editor write was still queued. */
    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id = :questionId")
    abstract suspend fun questionRowExists(questionId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun stimulusRowExists(stimulusId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE stimulus_id = :stimulusId")
    abstract suspend fun countQuestionsForStimulus(stimulusId: String): Int

    @Query("SELECT COALESCE(MAX(fts_id), 0) FROM chapter_cq_questions")
    abstract suspend fun maxFtsId(): Long

    /** Which question already owns this solution part id (null = the id is free). Same job as the Type CQ guard `safePartId`. */
    @Query("SELECT question_id FROM chapter_cq_solution_parts WHERE part_id = :partId LIMIT 1")
    abstract suspend fun ownerOfPart(partId: String): String?

    @Query("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM chapter_cq_questions WHERE chapter_id = :chapterId")
    abstract suspend fun nextQuestionSortOrder(chapterId: String): Long

    @Query("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id = :stimulusId AND chapter_id = :chapterId")
    abstract suspend fun stimulusBelongsToChapter(stimulusId: String, chapterId: String): Int

    @Query("SELECT COUNT(*) FROM board_catalog WHERE code = :code")
    abstract suspend fun boardExists(code: String): Int

    @Query("SELECT COUNT(*) FROM board_catalog WHERE code = :code AND is_archived = 0")
    abstract suspend fun activeBoard(code: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_question_categories WHERE category_id = :id AND is_archived = 0")
    abstract suspend fun activeCategory(id: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_images WHERE image_id = :id")
    abstract suspend fun imageExists(id: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertSubject(row: ChapterCqSubjectsEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertChapter(row: ChapterCqChaptersEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertStimulus(row: ChapterCqStimuliEntity)
    @Update abstract suspend fun updateStimulus(row: ChapterCqStimuliEntity): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertQuestion(row: ChapterCqQuestionsEntity)
    @Update abstract suspend fun updateQuestion(row: ChapterCqQuestionsEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertSolutionPart(row: ChapterCqSolutionPartsEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertQuestionBoard(row: ChapterCqQuestionBoardsEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertStimulusBoard(row: ChapterCqStimulusBoardsEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertCategoryLink(row: ChapterCqQuestionCategoryLinksEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) abstract suspend fun insertStimulusImage(row: ChapterCqStimulusImagesEntity)

    @Query("DELETE FROM chapter_cq_question_boards WHERE question_id = :questionId") abstract suspend fun clearQuestionBoards(questionId: String)
    @Query("DELETE FROM chapter_cq_question_category_links WHERE question_id = :questionId") abstract suspend fun clearQuestionCategories(questionId: String)
    @Query("DELETE FROM chapter_cq_solution_parts WHERE question_id = :questionId") abstract suspend fun clearSolutionParts(questionId: String)
    @Query("DELETE FROM chapter_cq_stimulus_images WHERE stimulus_id = :stimulusId") abstract suspend fun clearStimulusImages(stimulusId: String)
    @Query("DELETE FROM chapter_cq_stimulus_boards WHERE stimulus_id = :stimulusId") abstract suspend fun clearStimulusBoards(stimulusId: String)

    @Transaction
    open suspend fun replaceQuestionBoards(questionId: String, rows: List<ChapterCqQuestionBoardsEntity>) {
        require(question(questionId) != null) { "Chapter_CQ question does not exist" }
        require(rows.all { it.questionId == questionId }) { "Board rows must belong to the target Chapter_CQ question" }
        require(rows.all { activeBoard(it.boardCode) == 1 }) { "Archived or unknown board cannot be assigned" }
        clearQuestionBoards(questionId)
        rows.sortedWith(compareBy<ChapterCqQuestionBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
            .forEach { insertQuestionBoard(it) }
    }

    @Transaction
    open suspend fun replaceQuestionCategories(questionId: String, rows: List<ChapterCqQuestionCategoryLinksEntity>) {
        require(question(questionId) != null) { "Chapter_CQ question does not exist" }
        require(rows.all { it.questionId == questionId }) { "Category rows must belong to the target Chapter_CQ question" }
        require(rows.all { activeCategory(it.categoryId) == 1 }) { "Archived or unknown category cannot be assigned" }
        clearQuestionCategories(questionId)
        rows.sortedBy { it.categoryId }.forEach { insertCategoryLink(it) }
    }

    @Transaction
    open suspend fun replaceSolutionParts(questionId: String, rows: List<ChapterCqSolutionPartsEntity>) {
        require(question(questionId) != null) { "Chapter_CQ question does not exist" }
        require(rows.all { it.questionId == questionId }) { "Solution parts must belong to the target Chapter_CQ question" }
        require(rows.all { it.imageId == null || imageExists(it.imageId) == 1 }) { "Solution image does not exist" }
        clearSolutionParts(questionId)
        rows.sortedWith(compareBy<ChapterCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
            .forEach { insertSolutionPart(it) }
    }

    @Transaction
    open suspend fun replaceStimulusImages(stimulusId: String, rows: List<ChapterCqStimulusImagesEntity>) {
        require(stimulus(stimulusId) != null) { "Chapter_CQ stimulus does not exist" }
        require(rows.all { it.stimulusId == stimulusId }) { "Images must belong to the target Chapter_CQ stimulus" }
        require(rows.all { imageExists(it.imageId) == 1 }) { "Stimulus image does not exist" }
        clearStimulusImages(stimulusId)
        rows.sortedWith(compareBy<ChapterCqStimulusImagesEntity> { it.position }.thenBy { it.imageId })
            .forEach { insertStimulusImage(it) }
    }

    @Query("SELECT question_id AS questionId, stimulus_id AS stimulusId FROM chapter_cq_questions WHERE chapter_id = :containerId ORDER BY sort_order, question_id")
    abstract suspend fun cardOrderRows(containerId: String): List<CardOrderRow>

    @Query("UPDATE chapter_cq_questions SET sort_order = :sortOrder WHERE question_id = :questionId AND chapter_id = :containerId")
    abstract suspend fun setQuestionSortOrder(containerId: String, questionId: String, sortOrder: Long): Int

    /** "এর আগে / পরে পেস্ট": renumbers the whole list in one transaction. False = nothing was written. */
    @Transaction
    open suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean {
        val ids = CardOrderRules.place(cardOrderRows(containerId), movedKeys, anchorKey, after) ?: return false
        ids.forEachIndexed { index, id -> check(setQuestionSortOrder(containerId, id, index + 1L) == 1) }
        return true
    }
}
