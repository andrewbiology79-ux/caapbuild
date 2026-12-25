package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.domain.paper.PaperEditRequest
import com.questionbank.app.domain.paper.PaperEditor
import com.questionbank.app.domain.paper.PaperLabelRules
import java.util.UUID
import kotlinx.coroutines.flow.Flow



data class PaperCategorySummaryDb(
    val categoryId: String,
    val name: String,
    val sortOrder: Long,
    val isSystem: Long,
    val paperCount: Int,
    val questionCount: Int,
)

data class PaperListSummaryDb(
    val paperId: String,
    val title: String,
    val subjectLine: String,
    val sortOrder: Long,
    val questionCount: Int,
)

/** A paper that holds a given question (the "আগে ব্যবহৃত" lookup). */
data class PaperUseRowDb(
    val paperId: String,
    val shortName: String,
    val title: String,
)

data class PaperCardRowDb(
    val paperId: String,
    val categoryId: String,
    val shortName: String,
    val title: String,
    val subjectLine: String,
    val totalMarks: Double?,
    val questionCount: Int,
    val createdAt: Long,
)




/** Shared catalog, metadata, journal and paper persistence. No question-scope tables are exposed here. */
/** Where a CQ card now lives; used to move a saved ক/খ bookmark along with a cut-and-pasted card. */
data class SavedCqLocationRow(
    val subjectId: String,
    val subjectName: String,
    val chapterName: String,
    val containerName: String,
)

@Dao
abstract class SharedDataDao {
    @Query(
        "SELECT s.subject_id AS subjectId, s.name AS subjectName, c.name AS chapterName, t.name AS containerName " +
            "FROM type_cq_topics t JOIN type_cq_chapters c ON c.chapter_id = t.chapter_id " +
            "JOIN type_cq_subjects s ON s.subject_id = c.subject_id WHERE t.topic_id = :topicId"
    )
    abstract suspend fun typeCqSavedLocation(topicId: String): SavedCqLocationRow?

    @Query(
        "SELECT s.subject_id AS subjectId, s.name AS subjectName, c.name AS chapterName, c.name AS containerName " +
            "FROM chapter_cq_chapters c JOIN chapter_cq_subjects s ON s.subject_id = c.subject_id " +
            "WHERE c.chapter_id = :chapterId"
    )
    abstract suspend fun chapterCqSavedLocation(chapterId: String): SavedCqLocationRow?

    @Query("SELECT * FROM board_catalog ORDER BY is_archived, sort_order, display_name, board_id")
    abstract fun observeBoards(): Flow<List<BoardCatalogEntity>>

    /** Reference catalog of question types (shared by Type CQ and, read-only, Chapter CQ). */
    @Query("SELECT * FROM type_cq_question_types ORDER BY sort_order, label, question_type_id")
    abstract fun observeQuestionTypeCatalog(): Flow<List<TypeCqQuestionTypesEntity>>

    @Query("SELECT * FROM board_catalog WHERE board_id = :id LIMIT 1")
    abstract suspend fun boardById(id: String): BoardCatalogEntity?

    @Query("SELECT * FROM board_catalog WHERE code = :code LIMIT 1")
    abstract suspend fun boardByCode(code: String): BoardCatalogEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertBoard(row: BoardCatalogEntity)

    @Query("SELECT COUNT(*) FROM board_catalog WHERE code = :code")
    abstract suspend fun boardCodeExists(code: String): Int

    @Query("UPDATE board_catalog SET display_name = :name, updated_at = :now WHERE board_id = :id")
    abstract suspend fun renameBoard(id: String, name: String, now: Long): Int

    /** The four tag tables follow a changed code by ON UPDATE CASCADE. */
    @Query("UPDATE board_catalog SET code = :code, display_name = :name, updated_at = :now WHERE board_id = :id")
    abstract suspend fun updateBoard(id: String, code: String, name: String, now: Long): Int

    @Query("DELETE FROM type_cq_question_boards WHERE board_code = :code")
    abstract suspend fun deleteTypeCqQuestionBoardTags(code: String): Int

    @Query("DELETE FROM type_cq_stimulus_boards WHERE board_code = :code")
    abstract suspend fun deleteTypeCqStimulusBoardTags(code: String): Int

    @Query("DELETE FROM chapter_cq_question_boards WHERE board_code = :code")
    abstract suspend fun deleteChapterCqQuestionBoardTags(code: String): Int

    @Query("DELETE FROM chapter_cq_stimulus_boards WHERE board_code = :code")
    abstract suspend fun deleteChapterCqStimulusBoardTags(code: String): Int

    @Query("DELETE FROM board_catalog WHERE board_id = :id AND board_kind = 'CUSTOM'")
    abstract suspend fun deleteCustomBoardRow(id: String): Int

    /** Removes every tag of a custom board and then the board (the tags first: ON DELETE RESTRICT). False for a built-in or unknown board. */
    @Transaction
    open suspend fun deleteCustomBoardWithTags(id: String): Boolean {
        val board = boardById(id) ?: return false
        if (board.boardKind != "CUSTOM") return false
        deleteTypeCqQuestionBoardTags(board.code)
        deleteTypeCqStimulusBoardTags(board.code)
        deleteChapterCqQuestionBoardTags(board.code)
        deleteChapterCqStimulusBoardTags(board.code)
        return deleteCustomBoardRow(id) == 1
    }

    @Query("UPDATE board_catalog SET is_archived = :archived, updated_at = :now WHERE board_id = :id")
    abstract suspend fun setBoardArchived(id: String, archived: Long, now: Long): Int

    @Query("SELECT value_json FROM app_metadata WHERE `key` = :key LIMIT 1")
    abstract suspend fun metadata(key: String): String?

    /** Draft payloads are read by the media safety resolver; exact prefix matching avoids LIKE '_' wildcard semantics. */
    @Query("SELECT value_json FROM app_metadata WHERE substr(`key`, 1, length(:prefix)) = :prefix")
    abstract suspend fun editorDraftJsonByPrefix(prefix: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putMetadata(row: AppMetadataEntity)

    @Query("DELETE FROM app_metadata WHERE `key` = :key")
    abstract suspend fun deleteMetadata(key: String): Int

    // Plan 2026-11-30, step D: which selected cards still exist (the selection drops a card whose question was deleted).
    @Query("SELECT DISTINCT stimulus_id FROM type_cq_questions WHERE stimulus_id IN (:ids)")
    abstract suspend fun typeCqStimuliWithQuestions(ids: List<String>): List<String>

    @Query("SELECT question_id FROM type_cq_questions WHERE question_id IN (:ids)")
    abstract suspend fun typeCqQuestionsExisting(ids: List<String>): List<String>

    @Query("SELECT DISTINCT stimulus_id FROM chapter_cq_questions WHERE stimulus_id IN (:ids)")
    abstract suspend fun chapterCqStimuliWithQuestions(ids: List<String>): List<String>

    @Query("SELECT question_id FROM chapter_cq_questions WHERE question_id IN (:ids)")
    abstract suspend fun chapterCqQuestionsExisting(ids: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertOperation(row: OperationJournalEntity)

    @Query("UPDATE operation_journal SET status = :status, payload_json = :payload, updated_at = :now WHERE operation_id = :id")
    abstract suspend fun updateOperation(id: String, status: String, payload: String, now: Long): Int

    @Query("SELECT * FROM operation_journal WHERE status IN (:statuses) ORDER BY created_at, operation_id")
    abstract fun observeOperations(statuses: List<String>): Flow<List<OperationJournalEntity>>

    @Query("SELECT * FROM operation_journal WHERE status IN ('PENDING','RUNNING') ORDER BY created_at, operation_id")
    abstract suspend fun pendingOperations(): List<OperationJournalEntity>

    @Query("SELECT * FROM papers WHERE paper_category_id = :categoryId ORDER BY sort_order, title, paper_id")
    abstract fun observePapers(categoryId: String): Flow<List<PapersEntity>>

    @Query("SELECT * FROM papers WHERE paper_id = :paperId LIMIT 1")
    abstract suspend fun paper(paperId: String): PapersEntity?

    @Query("SELECT * FROM paper_images ORDER BY created_at, paper_image_id")
    abstract fun observePaperImages(): Flow<List<PaperImagesEntity>>

    @Query("SELECT * FROM paper_images ORDER BY created_at, paper_image_id")
    abstract suspend fun allPaperImages(): List<PaperImagesEntity>

    @Query("SELECT * FROM paper_categories ORDER BY sort_order, name, paper_category_id")
    abstract fun observePaperCategories(): Flow<List<PaperCategoriesEntity>>

    @Query("""
        SELECT c.paper_category_id AS categoryId, c.name AS name, c.sort_order AS sortOrder,
               c.is_system AS isSystem, COUNT(DISTINCT p.paper_id) AS paperCount,
               COUNT(DISTINCT i.item_id) AS questionCount
        FROM paper_categories c
        LEFT JOIN papers p ON p.paper_category_id = c.paper_category_id
        LEFT JOIN paper_question_items i ON i.paper_id = p.paper_id
        GROUP BY c.paper_category_id, c.name, c.sort_order, c.is_system
        ORDER BY CASE WHEN c.is_system = 1 THEN 0 ELSE 1 END, c.sort_order, c.name, c.paper_category_id
    """)
    abstract fun observePaperCategorySummaries(): Flow<List<PaperCategorySummaryDb>>

    @Query("""
        SELECT p.paper_id AS paperId, p.title AS title, p.subject_line AS subjectLine,
               p.sort_order AS sortOrder, COUNT(i.item_id) AS questionCount
        FROM papers p LEFT JOIN paper_question_items i ON i.paper_id = p.paper_id
        WHERE p.paper_category_id = :categoryId
        GROUP BY p.paper_id, p.title, p.subject_line, p.sort_order
        ORDER BY p.sort_order, p.title, p.paper_id
    """)
    abstract fun observePaperListSummaries(categoryId: String): Flow<List<PaperListSummaryDb>>

    /**
     * Create list (plan 2026-11-30, step A): every category or one ([categoryId] null = all), the title or the short name contains
     * [query] (empty = no filter; instr/lower, so no LIKE wildcard in the search text can misbehave), newest first.
     */
    @Query("""
        SELECT p.paper_id AS paperId, p.paper_category_id AS categoryId, p.short_name AS shortName, p.title AS title,
               p.subject_line AS subjectLine, p.total_marks AS totalMarks, COUNT(i.item_id) AS questionCount,
               p.created_at AS createdAt
        FROM papers p LEFT JOIN paper_question_items i ON i.paper_id = p.paper_id
        WHERE (:categoryId IS NULL OR p.paper_category_id = :categoryId)
          AND (:query = '' OR instr(lower(p.title), lower(:query)) > 0 OR instr(lower(p.short_name), lower(:query)) > 0)
        GROUP BY p.paper_id, p.paper_category_id, p.short_name, p.title, p.subject_line, p.total_marks, p.created_at
        ORDER BY p.created_at DESC, p.paper_id DESC
    """)
    abstract fun observePaperCards(categoryId: String?, query: String): Flow<List<PaperCardRowDb>>

    @Query("SELECT * FROM paper_categories ORDER BY sort_order, name, paper_category_id")
    abstract suspend fun allPaperCategories(): List<PaperCategoriesEntity>

    @Query("SELECT name FROM paper_categories WHERE paper_category_id = :categoryId LIMIT 1")
    abstract suspend fun paperCategoryName(categoryId: String): String?

    @Query("SELECT short_name FROM papers WHERE paper_category_id = :categoryId")
    abstract suspend fun paperShortNamesInCategory(categoryId: String): List<String>

    @Query("SELECT * FROM papers WHERE paper_category_id = :categoryId")
    abstract suspend fun papersInCategory(categoryId: String): List<PapersEntity>

    @Query("UPDATE papers SET short_name = :shortName, updated_at = :now WHERE paper_id = :paperId")
    abstract suspend fun updatePaperShortName(paperId: String, shortName: String, now: Long): Int

    @Query("UPDATE papers SET paper_category_id = :categoryId, short_name = :shortName, sort_order = :sortOrder, updated_at = :now WHERE paper_id = :paperId")
    abstract suspend fun updatePaperCategoryAndLabel(paperId: String, categoryId: String, shortName: String, sortOrder: Long, now: Long): Int

    @Query("SELECT * FROM paper_sections WHERE paper_id = :paperId ORDER BY sort_order, section_id")
    abstract suspend fun paperSectionsOf(paperId: String): List<PaperSectionsEntity>

    @Query("SELECT * FROM paper_question_items WHERE paper_id = :paperId ORDER BY sort_order, item_id")
    abstract suspend fun paperItemsOf(paperId: String): List<PaperQuestionItemsEntity>

    @Query("SELECT question_id FROM type_cq_questions LIMIT 1")
    abstract suspend fun anyTypeQuestionId(): String?

    @Query("SELECT question_id FROM chapter_cq_questions LIMIT 1")
    abstract suspend fun anyChapterQuestionId(): String?

    @Query("UPDATE paper_question_items SET type_cq_question_id = NULL, chapter_cq_question_id = NULL WHERE item_id = :itemId")
    abstract suspend fun clearPaperItemSources(itemId: String): Int

    @Query("SELECT COUNT(*) FROM paper_categories WHERE lower(trim(name)) = lower(trim(:name))")
    abstract suspend fun paperCategoryNameExists(name: String): Int

    @Query("UPDATE paper_categories SET sort_order = :sortOrder, updated_at = :now WHERE paper_category_id = :categoryId AND is_system = 0")
    abstract suspend fun updatePaperCategoryOrder(categoryId: String, sortOrder: Long, now: Long): Int

    /** One database-level keyset page across both independent question scopes; no deep OFFSET scan. */
    @Query("""
        WITH paper_sources AS (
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
            UNION ALL
            SELECT 'CHAPTER_CQ' AS scope, q.question_id AS question_id,
                   sb.subject_id AS subject_id, sb.name AS subject_name,
                   ch.chapter_id AS chapter_id, ch.name AS chapter_name,
                   ch.chapter_id AS container_id, ch.name AS container_name,
                   q.stimulus_id AS stimulus_id, COALESCE(st.stimulus_text,'') AS stimulus_text,
                   COALESCE(st.reference_text,'') AS reference_text,
                   q.subquestion_label AS label, q.marks AS marks, q.question_text AS question_text,
                   q.short_answer AS short_answer, q.rating AS rating, CAST(NULL AS TEXT) AS question_type_id
            FROM chapter_cq_questions q
            JOIN chapter_cq_chapters ch ON ch.chapter_id=q.chapter_id
            JOIN chapter_cq_subjects sb ON sb.subject_id=ch.subject_id
            LEFT JOIN chapter_cq_stimuli st ON st.stimulus_id=q.stimulus_id
        )
        SELECT * FROM paper_sources
        WHERE (:scope = 'ALL' OR scope = :scope)
          AND (:query = '' OR lower(question_text) LIKE '%' || lower(:query) || '%'
            OR lower(stimulus_text) LIKE '%' || lower(:query) || '%'
            OR lower(subject_name) LIKE '%' || lower(:query) || '%'
            OR lower(chapter_name) LIKE '%' || lower(:query) || '%'
            OR lower(container_name) LIKE '%' || lower(:query) || '%')
          AND (:afterSubject IS NULL
            OR subject_name COLLATE NOCASE > :afterSubject COLLATE NOCASE
            OR (subject_name COLLATE NOCASE = :afterSubject COLLATE NOCASE AND subject_name > :afterSubject)
            OR (subject_name = :afterSubject AND chapter_name COLLATE NOCASE > :afterChapter COLLATE NOCASE)
            OR (subject_name = :afterSubject AND chapter_name COLLATE NOCASE = :afterChapter COLLATE NOCASE AND chapter_name > :afterChapter)
            OR (subject_name = :afterSubject AND chapter_name = :afterChapter AND container_name COLLATE NOCASE > :afterContainer COLLATE NOCASE)
            OR (subject_name = :afterSubject AND chapter_name = :afterChapter AND container_name COLLATE NOCASE = :afterContainer COLLATE NOCASE AND container_name > :afterContainer)
            OR (subject_name = :afterSubject AND chapter_name = :afterChapter AND container_name = :afterContainer AND question_id > :afterQuestionId)
            OR (subject_name = :afterSubject AND chapter_name = :afterChapter AND container_name = :afterContainer AND question_id = :afterQuestionId AND scope > :afterScope))
        ORDER BY subject_name COLLATE NOCASE, subject_name,
                 chapter_name COLLATE NOCASE, chapter_name,
                 container_name COLLATE NOCASE, container_name, question_id, scope
        LIMIT :limit
    """)
    abstract suspend fun paperSourcePage(
        scope: String, query: String, limit: Int,
        afterSubject: String?, afterChapter: String?, afterContainer: String?, afterQuestionId: String?, afterScope: String?,
    ): List<PaperSourceRowDb>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperCategory(row: PaperCategoriesEntity)

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM paper_categories")
    abstract suspend fun nextPaperCategorySortOrder(): Long

    @Query("UPDATE paper_categories SET name = :name, updated_at = :now WHERE paper_category_id = :categoryId AND is_system = 0")
    abstract suspend fun renamePaperCategory(categoryId: String, name: String, now: Long): Int

    @Query("SELECT is_system FROM paper_categories WHERE paper_category_id = :categoryId LIMIT 1")
    abstract suspend fun paperCategoryIsSystem(categoryId: String): Long?

    @Query("SELECT paper_id FROM papers WHERE paper_category_id = :categoryId ORDER BY sort_order, title, paper_id")
    abstract suspend fun paperIdsInCategory(categoryId: String): List<String>

    @Query("DELETE FROM paper_categories WHERE paper_category_id = :categoryId AND is_system = 0")
    abstract suspend fun deletePaperCategory(categoryId: String): Int

    @Transaction
    open suspend fun deletePaperCategoriesWithPapers(categoryIds: List<String>): Int {
        var deleted = 0
        categoryIds.distinct().forEach { categoryId ->
            if (paperCategoryIsSystem(categoryId) != 0L) return@forEach
            paperIdsInCategory(categoryId).forEach { paperId -> deletePaper(paperId) }
            deleted += deletePaperCategory(categoryId)
        }
        return deleted
    }

    @Transaction
    open suspend fun deletePapers(paperIds: List<String>): Int =
        paperIds.distinct().sumOf { deletePaper(it) }

    @Transaction
    open suspend fun reorderPaperCategories(orderedCategoryIds: List<String>, now: Long): Boolean {
        val currentIds = allPaperCategories().filter { it.isSystem == 0L }.map { it.paperCategoryId }.toSet()
        if (orderedCategoryIds.toSet() != currentIds || orderedCategoryIds.size != currentIds.size) return false
        orderedCategoryIds.forEachIndexed { index, id ->
            if (updatePaperCategoryOrder(id, index + 1L, now) != 1) return false
        }
        return true
    }


    @Query("SELECT * FROM paper_sections WHERE paper_id = :paperId ORDER BY sort_order, section_id")
    abstract fun observePaperSections(paperId: String): Flow<List<PaperSectionsEntity>>

    @Query("""
        SELECT * FROM paper_question_items
        WHERE paper_id = :paperId
        ORDER BY COALESCE((SELECT sort_order FROM paper_sections WHERE section_id = paper_question_items.section_id), 9223372036854775807),
                 sort_order, item_id
    """)
    abstract fun observePaperItems(paperId: String): Flow<List<PaperQuestionItemsEntity>>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM papers WHERE paper_category_id = :categoryId")
    abstract suspend fun nextPaperSortOrder(categoryId: String): Long

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM paper_sections WHERE paper_id = :paperId")
    abstract suspend fun nextSectionSortOrder(paperId: String): Long

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM paper_question_items WHERE paper_id = :paperId AND ((section_id = :sectionId) OR (section_id IS NULL AND :sectionId IS NULL))")
    abstract suspend fun nextItemSortOrder(paperId: String, sectionId: String?): Long

    @Query("SELECT COUNT(*) FROM paper_categories WHERE paper_category_id = :categoryId")
    abstract suspend fun paperCategoryExists(categoryId: String): Int

    @Query("UPDATE papers SET title = :title, updated_at = :now WHERE paper_id = :paperId")
    abstract suspend fun renamePaper(paperId: String, title: String, now: Long): Int

    @Query("UPDATE papers SET subject_line = :subjectLine, duration_text = :durationText, note_text = :noteText, total_marks = :totalMarks, updated_at = :now WHERE paper_id = :paperId")
    abstract suspend fun updatePaperMetadata(paperId: String, subjectLine: String, durationText: String, noteText: String, totalMarks: Double?, now: Long): Int

    @Query("SELECT section_id FROM paper_sections WHERE paper_id = :paperId")
    abstract suspend fun paperSectionIds(paperId: String): List<String>

    @Query("UPDATE paper_sections SET title = :title, sort_order = :sortOrder WHERE section_id = :sectionId AND paper_id = :paperId")
    abstract suspend fun updatePaperSection(sectionId: String, paperId: String, title: String, sortOrder: Long): Int

    @Transaction
    open suspend fun reorderPaperSections(paperId: String, orderedRows: List<PaperSectionsEntity>) {
        require(orderedRows.all { it.paperId == paperId }) { "All sections must belong to the target paper" }
        val requestedIds = orderedRows.map { it.sectionId }
        require(requestedIds.toSet().size == orderedRows.size) { "Duplicate section in reorder request" }
        require(paperSectionIds(paperId).toSet() == requestedIds.toSet()) { "Section list changed during reorder; reload before saving" }
        orderedRows.forEachIndexed { index, row ->
            check(updatePaperSection(row.sectionId, paperId, row.title, index.toLong()) == 1) { "A section changed during reorder" }
        }
    }

    @Query("DELETE FROM paper_sections WHERE section_id = :sectionId AND paper_id = :paperId AND NOT EXISTS (SELECT 1 FROM paper_question_items WHERE section_id = :sectionId)")
    abstract suspend fun deleteEmptyPaperSection(sectionId: String, paperId: String): Int

    @Query("SELECT COUNT(*) FROM paper_question_items WHERE section_id = :sectionId AND paper_id = :paperId")
    abstract suspend fun countItemsInPaperSection(sectionId: String, paperId: String): Int

    @Query("SELECT item_id FROM paper_question_items WHERE paper_id = :paperId AND ((section_id = :sectionId) OR (section_id IS NULL AND :sectionId IS NULL))")
    abstract suspend fun paperItemIdsInSection(paperId: String, sectionId: String?): List<String>

    @Query("UPDATE paper_question_items SET sort_order = :sortOrder WHERE item_id = :itemId AND paper_id = :paperId")
    abstract suspend fun updatePaperItemOrder(itemId: String, paperId: String, sortOrder: Long): Int

    @Transaction
    open suspend fun reorderPaperItems(paperId: String, sectionId: String?, orderedRows: List<PaperQuestionItemsEntity>) {
        require(orderedRows.all { it.paperId == paperId && it.sectionId == sectionId }) { "All items must belong to the target paper section" }
        val requestedIds = orderedRows.map { it.itemId }
        require(requestedIds.toSet().size == orderedRows.size) { "Duplicate item in reorder request" }
        require(paperItemIdsInSection(paperId, sectionId).toSet() == requestedIds.toSet()) { "Question list changed during reorder; reload before saving" }
        orderedRows.forEachIndexed { index, row ->
            check(updatePaperItemOrder(row.itemId, paperId, index.toLong()) == 1) { "A question changed during reorder" }
        }
    }

    @Query("UPDATE paper_question_items SET marks_override = :marks WHERE item_id = :itemId AND paper_id = :paperId")
    abstract suspend fun updatePaperItemMarks(itemId: String, paperId: String, marks: Double?): Int

    @Query("DELETE FROM paper_question_items WHERE item_id = :itemId AND paper_id = :paperId")
    abstract suspend fun deletePaperItem(itemId: String, paperId: String): Int

    /**
     * Papers that hold the question: through the anchor columns (first part of a card) OR through the card's snapshot, which lists
     * every part by id ([needle] = the exact text `"questionId":"<id>"`; instr is exact, no wildcards). Step F.
     */
    @Query("""
        SELECT DISTINCT p.paper_id AS paperId, p.short_name AS shortName, p.title AS title
        FROM paper_question_items i JOIN papers p ON p.paper_id = i.paper_id
        WHERE i.type_cq_question_id = :questionId OR i.chapter_cq_question_id = :questionId
           OR instr(i.snapshot_json, :needle) > 0
        ORDER BY p.short_name, p.title, p.paper_id
    """)
    abstract suspend fun papersUsingQuestion(questionId: String, needle: String): List<PaperUseRowDb>

    /**
     * Step F: applies the editor's whole draft in ONE transaction - title and details, removed cards, changed marks, paper-only
     * edits, the new order. Returns false (nothing written) when the paper's cards are no longer exactly the ones the editor
     * started from (changed elsewhere); any write problem throws, which rolls everything back.
     */
    @Transaction
    open suspend fun applyPaperEdits(paperId: String, request: PaperEditRequest, now: Long): Boolean {
        if (paper(paperId) == null) return false
        val current = paperItemsOf(paperId)
        val byId = current.associateBy { it.itemId }
        val kept = request.keptItemIds
        if (kept.toSet().size != kept.size) return false
        if (kept.any { it in request.removedItemIds }) return false
        if (kept.toSet() + request.removedItemIds != byId.keys) return false
        if (request.marksByItem.any { (id, marks) -> id !in kept || (marks != null && (!marks.isFinite() || marks < 0.0)) }) return false
        if (request.overridesByItem.keys.any { it !in kept }) return false
        if (request.totalMarks != null && (!request.totalMarks.isFinite() || request.totalMarks < 0.0)) return false
        if (request.title.isBlank()) return false

        check(renamePaper(paperId, request.title, now) == 1) { PaperEditor.CHANGED_ELSEWHERE }
        check(updatePaperMetadata(paperId, request.subjectLine, request.durationText, request.noteText, request.totalMarks, now) == 1) {
            PaperEditor.CHANGED_ELSEWHERE
        }
        for (id in request.removedItemIds) check(deletePaperItem(id, paperId) == 1) { PaperEditor.CHANGED_ELSEWHERE }
        for ((id, marks) in request.marksByItem) check(updatePaperItemMarks(id, paperId, marks) == 1) { PaperEditor.CHANGED_ELSEWHERE }
        for ((id, edit) in request.overridesByItem) {
            replacePaperItemOverride(PaperItemOverridesEntity(id, edit.questionText, edit.stimulusText, edit.shortAnswer, edit.solutionJson, null, now))
        }
        // new order, section by section (a card never changes section)
        for ((sectionId, ids) in kept.groupBy { byId.getValue(it).sectionId }) {
            reorderPaperItems(paperId, sectionId, ids.map { byId.getValue(it) })
        }
        return true
    }

    @Query("DELETE FROM papers WHERE paper_id = :paperId")
    abstract suspend fun deletePaper(paperId: String): Int

    @Query("SELECT * FROM paper_images WHERE paper_image_id NOT IN (SELECT paper_image_id FROM paper_item_images)")
    abstract suspend fun unreferencedPaperImages(): List<PaperImagesEntity>

    @Query("DELETE FROM paper_images WHERE paper_image_id = :imageId AND paper_image_id NOT IN (SELECT paper_image_id FROM paper_item_images)")
    abstract suspend fun deleteUnreferencedPaperImage(imageId: String): Int

    /** Renames a non-system category and gives the papers whose short name followed "<old name>-<number>" the new name (same numbers). */
    @Transaction
    open suspend fun renamePaperCategoryAndLabels(categoryId: String, newName: String, now: Long): Boolean {
        val oldName = paperCategoryName(categoryId) ?: return false
        if (renamePaperCategory(categoryId, newName, now) != 1) return false
        for (paper in papersInCategory(categoryId)) {
            val relabeled = PaperLabelRules.relabelForRename(paper.shortName, oldName, newName)
            if (relabeled != paper.shortName) updatePaperShortName(paper.paperId, relabeled, now)
        }
        return true
    }

    /**
     * Moves the papers into [categoryId] (plan step A). Each moved paper gets the next number of the target category and goes to
     * its end; a paper that is already there, or no longer exists, is skipped. All or nothing. Returns how many papers moved.
     */
    @Transaction
    open suspend fun movePapersToCategory(paperIds: List<String>, categoryId: String, now: Long): Int {
        val targetName = paperCategoryName(categoryId) ?: throw IllegalArgumentException("গন্তব্য ক্যাটাগরি পাওয়া যায়নি")
        var moved = 0
        for (paperId in paperIds.distinct()) {
            val paper = paper(paperId) ?: continue
            if (paper.paperCategoryId == categoryId) continue
            val label = PaperLabelRules.nextLabel(targetName, paperShortNamesInCategory(categoryId))
            if (updatePaperCategoryAndLabel(paperId, categoryId, label, nextPaperSortOrder(categoryId), now) == 1) moved++
        }
        return moved
    }

    /**
     * Makes an independent copy of each paper inside [categoryId] (plan step A): same title and details, new short name (next number
     * of the target category), its own sections and question items (new ids), the paper-only edits and the picture links. The
     * picture rows themselves are shared: `paper_item_images` is keyed by (item, picture), and a picture row is deleted only when no
     * item links to it any more, so deleting either paper never removes the other's pictures. All or nothing.
     * Returns the new paper ids in the order of [paperIds] (missing papers are skipped).
     */
    @Transaction
    open suspend fun duplicatePapersInto(paperIds: List<String>, categoryId: String, now: Long): List<String> {
        val targetName = paperCategoryName(categoryId) ?: throw IllegalArgumentException("গন্তব্য ক্যাটাগরি পাওয়া যায়নি")
        val created = mutableListOf<String>()
        for (sourceId in paperIds.distinct()) {
            val source = paper(sourceId) ?: continue
            val newPaperId = "paper_${UUID.randomUUID()}"
            insertPaper(
                source.copy(
                    paperId = newPaperId,
                    paperCategoryId = categoryId,
                    shortName = PaperLabelRules.nextLabel(targetName, paperShortNamesInCategory(categoryId)),
                    sortOrder = nextPaperSortOrder(categoryId),
                    createdAt = now,
                    updatedAt = now,
                )
            )
            val sectionIds = HashMap<String, String>()
            for (section in paperSectionsOf(sourceId)) {
                val newSectionId = "section_${UUID.randomUUID()}"
                sectionIds[section.sectionId] = newSectionId
                insertPaperSection(section.copy(sectionId = newSectionId, paperId = newPaperId))
            }
            for (item in paperItemsOf(sourceId)) {
                val newItemId = "paper_item_${UUID.randomUUID()}"
                var row = item.copy(itemId = newItemId, paperId = newPaperId, sectionId = item.sectionId?.let { sectionIds[it] })
                // The source question may have been deleted from the bank later (the link then became NULL). The insert trigger
                // wants one source, so the row goes in with any existing question and the link is cleared again at once; the
                // snapshot inside the row is what the paper really uses.
                val sourceGone = row.typeCqQuestionId == null && row.chapterCqQuestionId == null
                if (sourceGone) {
                    val anyType = anyTypeQuestionId()
                    val anyChapter = if (anyType == null) anyChapterQuestionId() else null
                    check(anyType != null || anyChapter != null) { "প্রশ্নব্যাংকে কোনো প্রশ্ন নেই, তাই মূল প্রশ্ন মুছে যাওয়া প্রশ্নসহ প্রশ্নপত্র কপি করা যায়নি" }
                    row = if (anyType != null) row.copy(typeCqQuestionId = anyType) else row.copy(chapterCqQuestionId = anyChapter)
                }
                insertPaperItem(row)
                if (sourceGone) clearPaperItemSources(newItemId)
                paperItemOverride(item.itemId)?.let { insertPaperItemOverride(it.copy(itemId = newItemId)) }
                paperItemImages(item.itemId).forEach { insertPaperItemImage(it.copy(itemId = newItemId)) }
            }
            created += newPaperId
        }
        return created
    }

    @Transaction
    open suspend fun createPaperWithSection(paper: PapersEntity, section: PaperSectionsEntity) {
        require(paper.paperId == section.paperId) { "Paper and section IDs must match" }
        require(paperCategoryExists(paper.paperCategoryId) == 1) { "Paper category does not exist" }
        insertPaper(paper)
        insertPaperSection(section)
    }

    @Transaction
    open suspend fun addSnapshotItemWithAssets(
        item: PaperQuestionItemsEntity,
        images: List<PaperImagesEntity>,
        links: List<PaperItemImagesEntity>,
    ): Boolean {
        val hasType = item.typeCqQuestionId != null
        val hasChapter = item.chapterCqQuestionId != null
        if (hasType == hasChapter || paperExists(item.paperId) == 0) return false
        if (item.sectionId != null && sectionBelongsToPaper(item.sectionId, item.paperId) == 0) return false
        if (hasType && typeQuestionExists(item.typeCqQuestionId!!) == 0) return false
        if (hasChapter && chapterQuestionExists(item.chapterCqQuestionId!!) == 0) return false
        require(links.all { it.itemId == item.itemId }) { "Paper image link belongs to another item" }
        require(images.map { it.paperImageId }.toSet().containsAll(links.map { it.paperImageId })) { "Missing paper image metadata" }
        insertPaperItem(item)
        images.forEach { insertPaperImage(it) }
        links.forEach { insertPaperItemImage(it) }
        return true
    }

    /**
     * Step F part 2: adds full CQ cards (items with their picture rows) to an EXISTING paper in ONE transaction. Returns false
     * (nothing written) when the paper or the section is gone; any failed check or insert throws, and Room rolls everything back.
     */
    @Transaction
    open suspend fun addCardItemsWithAssets(
        paperId: String,
        items: List<PaperQuestionItemsEntity>,
        images: List<PaperImagesEntity>,
        links: List<PaperItemImagesEntity>,
    ): Boolean {
        if (paperExists(paperId) == 0) return false
        val itemIds = items.map { it.itemId }.toSet()
        require(itemIds.size == items.size) { "Duplicate paper item IDs" }
        require(items.all { it.paperId == paperId }) { "Paper item belongs to another paper" }
        require(links.all { it.itemId in itemIds }) { "Paper image link belongs to another item" }
        require(images.map { it.paperImageId }.toSet().containsAll(links.map { it.paperImageId })) { "Missing paper image metadata" }
        for (item in items) {
            val hasType = item.typeCqQuestionId != null
            val hasChapter = item.chapterCqQuestionId != null
            require(hasType != hasChapter) { "A paper item needs exactly one source question" }
            if (item.sectionId != null && sectionBelongsToPaper(item.sectionId, paperId) == 0) return false
            if (hasType) require(typeQuestionExists(item.typeCqQuestionId!!) == 1) { "Type CQ question does not exist" }
            if (hasChapter) require(chapterQuestionExists(item.chapterCqQuestionId!!) == 1) { "Chapter CQ question does not exist" }
        }
        items.forEach { insertPaperItem(it) }
        images.forEach { insertPaperImage(it) }
        links.forEach { insertPaperItemImage(it) }
        return true
    }

    /**
     * Step E: creates a paper with its default section and all its items (one full CQ card each) in ONE transaction. Any failed
     * check or insert throws, and Room rolls everything back, so no half-made paper is left.
     */
    @Transaction
    open suspend fun createPaperWithItems(
        paper: PapersEntity,
        section: PaperSectionsEntity,
        items: List<PaperQuestionItemsEntity>,
        images: List<PaperImagesEntity>,
        links: List<PaperItemImagesEntity>,
    ) {
        require(paper.paperId == section.paperId) { "Paper and section IDs must match" }
        require(paperCategoryExists(paper.paperCategoryId) == 1) { "Paper category does not exist" }
        val itemIds = items.map { it.itemId }.toSet()
        require(itemIds.size == items.size) { "Duplicate paper item IDs" }
        require(items.all { it.paperId == paper.paperId && it.sectionId == section.sectionId }) { "Paper item belongs to another paper" }
        require(links.all { it.itemId in itemIds }) { "Paper image link belongs to another item" }
        require(images.map { it.paperImageId }.toSet().containsAll(links.map { it.paperImageId })) { "Missing paper image metadata" }
        items.forEach { item ->
            val hasType = item.typeCqQuestionId != null
            val hasChapter = item.chapterCqQuestionId != null
            require(hasType != hasChapter) { "A paper item needs exactly one source question" }
            if (hasType) require(typeQuestionExists(item.typeCqQuestionId!!) == 1) { "Type CQ question does not exist" }
            if (hasChapter) require(chapterQuestionExists(item.chapterCqQuestionId!!) == 1) { "Chapter CQ question does not exist" }
        }
        insertPaper(paper)
        insertPaperSection(section)
        items.forEach { insertPaperItem(it) }
        images.forEach { insertPaperImage(it) }
        links.forEach { insertPaperItemImage(it) }
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaper(row: PapersEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperSection(row: PaperSectionsEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperItem(row: PaperQuestionItemsEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperItemOverride(row: PaperItemOverridesEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperItemImage(row: PaperItemImagesEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPaperImage(row: PaperImagesEntity)

    @Query("SELECT COUNT(*) FROM papers WHERE paper_id = :paperId")
    abstract suspend fun paperExists(paperId: String): Int

    @Query("SELECT COUNT(*) FROM paper_sections WHERE section_id = :sectionId AND paper_id = :paperId")
    abstract suspend fun sectionBelongsToPaper(sectionId: String, paperId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id = :questionId")
    abstract suspend fun typeQuestionExists(questionId: String): Int

    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id = :questionId")
    abstract suspend fun chapterQuestionExists(questionId: String): Int

    @Transaction
    open suspend fun addSnapshotItem(item: PaperQuestionItemsEntity): Boolean {
        val hasType = item.typeCqQuestionId != null
        val hasChapter = item.chapterCqQuestionId != null
        if (hasType == hasChapter || paperExists(item.paperId) == 0) return false
        if (item.sectionId != null && sectionBelongsToPaper(item.sectionId, item.paperId) == 0) return false
        if (hasType && typeQuestionExists(item.typeCqQuestionId!!) == 0) return false
        if (hasChapter && chapterQuestionExists(item.chapterCqQuestionId!!) == 0) return false
        insertPaperItem(item)
        return true
    }

    @Query("SELECT * FROM paper_question_items WHERE item_id = :itemId LIMIT 1")
    abstract suspend fun paperItem(itemId: String): PaperQuestionItemsEntity?

    @Query("SELECT * FROM paper_item_overrides WHERE item_id = :itemId LIMIT 1")
    abstract suspend fun paperItemOverride(itemId: String): PaperItemOverridesEntity?

    @Query("SELECT * FROM paper_item_images WHERE item_id = :itemId ORDER BY position, paper_image_id")
    abstract suspend fun paperItemImages(itemId: String): List<PaperItemImagesEntity>

    @Query("SELECT pi.* FROM paper_images pi JOIN paper_item_images pui ON pui.paper_image_id=pi.paper_image_id WHERE pui.item_id=:itemId ORDER BY pui.position, pi.paper_image_id")
    abstract suspend fun paperItemImageAssets(itemId: String): List<PaperImagesEntity>

    @Query("DELETE FROM paper_item_images WHERE item_id = :itemId")
    abstract suspend fun clearPaperItemImages(itemId: String)

    @Query("DELETE FROM paper_item_overrides WHERE item_id = :itemId")
    abstract suspend fun clearPaperItemOverride(itemId: String)

    @Transaction
    open suspend fun replacePaperItemOverride(row: PaperItemOverridesEntity) {
        require(paperItem(row.itemId) != null) { "Paper item does not exist" }
        clearPaperItemOverride(row.itemId)
        insertPaperItemOverride(row)
    }

    @Transaction
    open suspend fun replacePaperItemImages(itemId: String, rows: List<PaperItemImagesEntity>) {
        require(paperItem(itemId) != null) { "Paper item does not exist" }
        require(rows.all { it.itemId == itemId }) { "All images must belong to the target paper item" }
        clearPaperItemImages(itemId)
        rows.sortedWith(compareBy<PaperItemImagesEntity> { it.position }.thenBy { it.paperImageId })
            .forEach { insertPaperItemImage(it) }
    }
}
