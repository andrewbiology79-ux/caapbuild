package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.entity.ChapterCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptsEntity
import kotlinx.coroutines.flow.Flow

/**
 * Concept storage for Chapter CQ only (plan v4 C1-ক). Plain row access: validation (trimmed unique names,
 * palette colours, one concept per card) and multi-step rules (copy, delete order, image counting) belong to the
 * repository layer added in the next part. Never touches chapter_cq_question_categories or its link tables.
 */
@Dao
abstract class ChapterCqConceptDao {

    // ---- concept categories -------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCategory(row: ChapterCqConceptCategoriesEntity)

    /** Every category, archived ones included (the management page needs both groups). */
    @Query("SELECT * FROM chapter_cq_concept_categories ORDER BY sort_order, name")
    abstract suspend fun allCategories(): List<ChapterCqConceptCategoriesEntity>

    /** Archived categories never appear in pickers or filters; only the management page lists them. */
    @Query("SELECT * FROM chapter_cq_concept_categories WHERE is_archived = 0 ORDER BY sort_order, name")
    abstract suspend fun activeCategories(): List<ChapterCqConceptCategoriesEntity>

    @Query("SELECT * FROM chapter_cq_concept_categories WHERE category_id = :id")
    abstract suspend fun categoryById(id: String): ChapterCqConceptCategoriesEntity?

    @Query("SELECT COUNT(*) FROM chapter_cq_concept_categories WHERE name = :name AND category_id <> :exceptId")
    abstract suspend fun categoryNameCount(name: String, exceptId: String): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM chapter_cq_concept_categories")
    abstract suspend fun nextCategorySortOrder(): Long

    @Query("UPDATE chapter_cq_concept_categories SET name = :name, color = :color, updated_at = :now WHERE category_id = :id")
    abstract suspend fun updateCategory(id: String, name: String, color: String, now: Long): Int

    @Query("UPDATE chapter_cq_concept_categories SET sort_order = :sortOrder, updated_at = :now WHERE category_id = :id")
    abstract suspend fun setCategorySortOrder(id: String, sortOrder: Long, now: Long): Int

    /** Archive keeps every concept (and its colour); restoring is the same call with 0. */
    @Query("UPDATE chapter_cq_concept_categories SET is_archived = :archived, updated_at = :now WHERE category_id = :id")
    abstract suspend fun setCategoryArchived(id: String, archived: Long, now: Long): Int

    /** Used by the delete confirmation dialog ("N concepts will lose their category"). */
    @Query("SELECT (SELECT COUNT(*) FROM chapter_cq_concepts WHERE category_id = :id) + (SELECT COUNT(*) FROM chapter_cq_short_concepts WHERE category_id = :id) + (SELECT COUNT(*) FROM chapter_cq_chapter_concepts WHERE category_id = :id)")
    abstract suspend fun conceptCountInCategory(id: String): Int

    /** Concepts of the deleted category stay and lose the category (ON DELETE SET NULL). */
    @Query("DELETE FROM chapter_cq_concept_categories WHERE category_id = :id")
    abstract suspend fun deleteCategory(id: String): Int

    // ---- concepts -----------------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertConcept(row: ChapterCqConceptsEntity)

    @Query("SELECT * FROM chapter_cq_concepts WHERE concept_id = :conceptId")
    abstract suspend fun conceptById(conceptId: String): ChapterCqConceptsEntity?

    @Query("SELECT * FROM chapter_cq_concepts WHERE stimulus_id = :stimulusId")
    abstract suspend fun conceptByStimulus(stimulusId: String): ChapterCqConceptsEntity?

    @Query("SELECT * FROM chapter_cq_concepts WHERE question_id = :questionId")
    abstract suspend fun conceptByQuestion(questionId: String): ChapterCqConceptsEntity?

    @Query("UPDATE chapter_cq_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("UPDATE chapter_cq_concepts SET updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun touchConcept(conceptId: String, now: Long): Int

    /** Parts go with it (ON DELETE CASCADE). Image rows are not deleted here; see the delete-order work in part 2. */
    @Query("DELETE FROM chapter_cq_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteConcept(conceptId: String): Int

    // ---- concept parts ------------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertParts(rows: List<ChapterCqConceptPartsEntity>)

    @Query("SELECT * FROM chapter_cq_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun partsOf(conceptId: String): List<ChapterCqConceptPartsEntity>

    @Query("DELETE FROM chapter_cq_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteParts(conceptId: String): Int

    /** Replace all parts of a concept in one transaction (delete first, so the (concept, position) key never clashes). */
    @Transaction
    open suspend fun replaceParts(conceptId: String, rows: List<ChapterCqConceptPartsEntity>) {
        deleteParts(conceptId)
        if (rows.isNotEmpty()) insertParts(rows)
    }

    // ---- used by ConceptRepository (step C1-খ) -------------------------------------------------------------

    @Query("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun stimulusCount(stimulusId: String): Int

    /** A question below a stimulus is part of that stimulus card and has no card of its own. */
    @Query("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id = :questionId AND stimulus_id IS NULL")
    abstract suspend fun standAloneQuestionCount(questionId: String): Int

    /** All badges of one container in one query (never one query per card). */
    @Query(
        "SELECT c.concept_id, c.stimulus_id, c.question_id, c.category_id, k.color " +
            "FROM chapter_cq_concepts c LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "WHERE c.stimulus_id IN (SELECT stimulus_id FROM chapter_cq_stimuli WHERE chapter_id = :containerId) " +
            "OR c.question_id IN (SELECT question_id FROM chapter_cq_questions WHERE chapter_id = :containerId)"
    )
    abstract fun observeBadges(containerId: String): Flow<List<ConceptBadgeDb>>

    // ---- all-concepts page (step C4) -----------------------------------------------------------------------

    /** Card order of one chapter: the same rows and order as the card list (ChapterCqDataDao.observeQuestionCards), ids only. */
    @Query(
        "SELECT q.stimulus_id AS stimulus_id, q.question_id AS question_id " +
            "FROM chapter_cq_questions q " +
            "LEFT JOIN chapter_cq_stimuli s ON s.stimulus_id = q.stimulus_id AND s.chapter_id = q.chapter_id " +
            "WHERE q.chapter_id = :containerId " +
            "AND (q.stimulus_id IS NULL OR (s.stimulus_id IS NOT NULL AND NOT EXISTS (" +
            "SELECT 1 FROM chapter_cq_questions other WHERE other.stimulus_id = q.stimulus_id AND other.chapter_id <> q.chapter_id))) " +
            "ORDER BY q.sort_order, q.question_id"
    )
    abstract fun observeCardOrder(containerId: String): Flow<List<ConceptCardOrderDb>>

    /** Every concept of one chapter with its category colour and its parts in order, by one query. */
    @Query(
        "SELECT c.concept_id AS concept_id, c.stimulus_id AS stimulus_id, c.question_id AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id " +
            "FROM chapter_cq_concepts c " +
            "LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN chapter_cq_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE c.stimulus_id IN (SELECT stimulus_id FROM chapter_cq_stimuli WHERE chapter_id = :containerId) " +
            "OR c.question_id IN (SELECT question_id FROM chapter_cq_questions WHERE chapter_id = :containerId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observePageRows(containerId: String): Flow<List<ConceptPageRowDb>>

    // ---- Profile concept window: many chapters at once (step C5-খ, level = all / one subject / one chapter) ----

    /** Card order of every chapter of the level that has at least one concept: the same rows and order as [observeCardOrder]. */
    @Query(
        "SELECT q.chapter_id AS container_id, q.stimulus_id AS stimulus_id, q.question_id AS question_id " +
            "FROM chapter_cq_questions q " +
            "LEFT JOIN chapter_cq_stimuli s ON s.stimulus_id = q.stimulus_id AND s.chapter_id = q.chapter_id " +
            "JOIN chapter_cq_chapters ch ON ch.chapter_id = q.chapter_id " +
            "WHERE (:subjectId IS NULL OR ch.subject_id = :subjectId) AND (:chapterId IS NULL OR q.chapter_id = :chapterId) " +
            "AND q.chapter_id IN (SELECT COALESCE(st.chapter_id, qq.chapter_id) FROM chapter_cq_concepts c " +
            "LEFT JOIN chapter_cq_stimuli st ON st.stimulus_id = c.stimulus_id " +
            "LEFT JOIN chapter_cq_questions qq ON qq.question_id = c.question_id) " +
            "AND (q.stimulus_id IS NULL OR (s.stimulus_id IS NOT NULL AND NOT EXISTS (" +
            "SELECT 1 FROM chapter_cq_questions other WHERE other.stimulus_id = q.stimulus_id AND other.chapter_id <> q.chapter_id))) " +
            "ORDER BY q.chapter_id, q.sort_order, q.question_id"
    )
    abstract fun observeLevelOrder(subjectId: String?, chapterId: String?): Flow<List<ConceptLevelOrderDb>>

    /** Every concept of the level with its category colour, its parts in order and where it lives, by one query. */
    @Query(
        "SELECT c.concept_id AS concept_id, c.stimulus_id AS stimulus_id, c.question_id AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id, " +
            "ch.chapter_id AS container_id, sb.subject_id AS subject_id, sb.name AS subject_name, ch.name AS chapter_name, NULL AS topic_name, " +
            "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, 0 AS topic_sort " +
            "FROM chapter_cq_concepts c " +
            "LEFT JOIN chapter_cq_stimuli st ON st.stimulus_id = c.stimulus_id " +
            "LEFT JOIN chapter_cq_questions qq ON qq.question_id = c.question_id " +
            "JOIN chapter_cq_chapters ch ON ch.chapter_id = COALESCE(st.chapter_id, qq.chapter_id) " +
            "JOIN chapter_cq_subjects sb ON sb.subject_id = ch.subject_id " +
            "LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN chapter_cq_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE (:subjectId IS NULL OR sb.subject_id = :subjectId) AND (:chapterId IS NULL OR ch.chapter_id = :chapterId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observeLevelRows(subjectId: String?, chapterId: String?): Flow<List<ConceptLevelRowDb>>

    /** The concept row and all its parts, or nothing. Foreign keys and unique indexes refuse a bad or second concept. */
    @Transaction
    open suspend fun writeConcept(row: ChapterCqConceptsEntity, isNew: Boolean, parts: List<ChapterCqConceptPartsEntity>) {
        if (isNew) {
            insertConcept(row)
        } else {
            check(setConceptCategory(row.conceptId, row.categoryId, row.updatedAt) == 1) { "Concept is gone" }
        }
        replaceParts(row.conceptId, parts)
    }

    @Transaction
    open suspend fun reorderCategories(orderedIds: List<String>, now: Long): Boolean {
        val current = activeCategories().map { it.categoryId }
        if (orderedIds.size != current.size || orderedIds.toSet() != current.toSet()) return false
        orderedIds.forEachIndexed { index, id -> setCategorySortOrder(id, index.toLong(), now) }
        return true
    }

    // ---- chapter concept (one per chapter, plan T2) ----

    @Query("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id = :chapterId")
    abstract suspend fun chapterCount(chapterId: String): Int

    @Query("SELECT * FROM chapter_cq_chapter_concepts WHERE chapter_id = :chapterId")
    abstract suspend fun conceptByChapter(chapterId: String): ChapterCqChapterConceptsEntity?

    @Query(
        "SELECT c.concept_id, NULL AS stimulus_id, NULL AS question_id, c.category_id, k.color " +
            "FROM chapter_cq_chapter_concepts c LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "WHERE c.chapter_id = :chapterId"
    )
    abstract fun observeChapterBadge(chapterId: String): Flow<ConceptBadgeDb?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertChapterConcept(row: ChapterCqChapterConceptsEntity)

    @Query("UPDATE chapter_cq_chapter_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setChapterConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("DELETE FROM chapter_cq_chapter_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteChapterConcept(conceptId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertChapterParts(rows: List<ChapterCqChapterConceptPartsEntity>)

    @Query("SELECT * FROM chapter_cq_chapter_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun chapterPartsOf(conceptId: String): List<ChapterCqChapterConceptPartsEntity>

    @Query("DELETE FROM chapter_cq_chapter_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteChapterParts(conceptId: String): Int

    @Transaction
    open suspend fun writeChapterConcept(row: ChapterCqChapterConceptsEntity, isNew: Boolean, parts: List<ChapterCqChapterConceptPartsEntity>) {
        if (isNew) {
            insertChapterConcept(row)
        } else {
            check(setChapterConceptCategory(row.conceptId, row.categoryId, row.updatedAt) == 1) { "Concept is gone" }
        }
        deleteChapterParts(row.conceptId)
        if (parts.isNotEmpty()) insertChapterParts(parts)
    }

    /** The chapter's own concept in the same row shape as [observePageRows] (plan T5). */
    @Query(
        "SELECT c.concept_id AS concept_id, NULL AS stimulus_id, NULL AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id " +
            "FROM chapter_cq_chapter_concepts c " +
            "LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN chapter_cq_chapter_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE c.chapter_id = :containerId " +
            "ORDER BY p.position"
    )
    abstract fun observeContainerPageRows(containerId: String): Flow<List<ConceptPageRowDb>>

    /** The own concepts of every chapter of the level, in the row shape of [observeLevelRows]; a chapter needs no card (plan T5). */
    @Query(
        "SELECT c.concept_id AS concept_id, NULL AS stimulus_id, NULL AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id, " +
            "ch.chapter_id AS container_id, sb.subject_id AS subject_id, sb.name AS subject_name, ch.name AS chapter_name, NULL AS topic_name, " +
            "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, 0 AS topic_sort " +
            "FROM chapter_cq_chapter_concepts c " +
            "JOIN chapter_cq_chapters ch ON ch.chapter_id = c.chapter_id " +
            "JOIN chapter_cq_subjects sb ON sb.subject_id = ch.subject_id " +
            "LEFT JOIN chapter_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN chapter_cq_chapter_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE (:subjectId IS NULL OR sb.subject_id = :subjectId) AND (:chapterId IS NULL OR ch.chapter_id = :chapterId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observeContainerLevelRows(subjectId: String?, chapterId: String?): Flow<List<ConceptLevelRowDb>>

    // ---- ক / খ card concept (one per card) ----

    @Query("SELECT COUNT(*) FROM chapter_cq_short_cards WHERE card_id = :cardId")
    abstract suspend fun shortCardCount(cardId: String): Int

    @Query("SELECT * FROM chapter_cq_short_concepts WHERE card_id = :cardId")
    abstract suspend fun conceptByShortCard(cardId: String): ChapterCqShortConceptsEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertShortConcept(row: ChapterCqShortConceptsEntity)

    @Query("UPDATE chapter_cq_short_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setShortConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("DELETE FROM chapter_cq_short_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteShortConcept(conceptId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertShortParts(rows: List<ChapterCqShortConceptPartsEntity>)

    @Query("SELECT * FROM chapter_cq_short_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun shortPartsOf(conceptId: String): List<ChapterCqShortConceptPartsEntity>

    @Query("DELETE FROM chapter_cq_short_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteShortParts(conceptId: String): Int

    @Transaction
    open suspend fun writeShortConcept(row: ChapterCqShortConceptsEntity, isNew: Boolean, parts: List<ChapterCqShortConceptPartsEntity>) {
        if (isNew) {
            insertShortConcept(row)
        } else {
            check(setShortConceptCategory(row.conceptId, row.categoryId, row.updatedAt) == 1) { "Concept is gone" }
        }
        deleteShortParts(row.conceptId)
        if (parts.isNotEmpty()) insertShortParts(parts)
    }
}
