package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.entity.TypeCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqShortConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptsEntity
import kotlinx.coroutines.flow.Flow

/**
 * Concept storage for Type CQ only (plan v4 C1-ক). Plain row access: validation (trimmed unique names,
 * palette colours, one concept per card) and multi-step rules (copy, delete order, image counting) belong to the
 * repository layer added in the next part. Never touches type_cq_question_categories or its link tables.
 */
@Dao
abstract class TypeCqConceptDao {

    // ---- concept categories -------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCategory(row: TypeCqConceptCategoriesEntity)

    /** Every category, archived ones included (the management page needs both groups). */
    @Query("SELECT * FROM type_cq_concept_categories ORDER BY sort_order, name")
    abstract suspend fun allCategories(): List<TypeCqConceptCategoriesEntity>

    /** Archived categories never appear in pickers or filters; only the management page lists them. */
    @Query("SELECT * FROM type_cq_concept_categories WHERE is_archived = 0 ORDER BY sort_order, name")
    abstract suspend fun activeCategories(): List<TypeCqConceptCategoriesEntity>

    @Query("SELECT * FROM type_cq_concept_categories WHERE category_id = :id")
    abstract suspend fun categoryById(id: String): TypeCqConceptCategoriesEntity?

    @Query("SELECT COUNT(*) FROM type_cq_concept_categories WHERE name = :name AND category_id <> :exceptId")
    abstract suspend fun categoryNameCount(name: String, exceptId: String): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM type_cq_concept_categories")
    abstract suspend fun nextCategorySortOrder(): Long

    @Query("UPDATE type_cq_concept_categories SET name = :name, color = :color, updated_at = :now WHERE category_id = :id")
    abstract suspend fun updateCategory(id: String, name: String, color: String, now: Long): Int

    @Query("UPDATE type_cq_concept_categories SET sort_order = :sortOrder, updated_at = :now WHERE category_id = :id")
    abstract suspend fun setCategorySortOrder(id: String, sortOrder: Long, now: Long): Int

    /** Archive keeps every concept (and its colour); restoring is the same call with 0. */
    @Query("UPDATE type_cq_concept_categories SET is_archived = :archived, updated_at = :now WHERE category_id = :id")
    abstract suspend fun setCategoryArchived(id: String, archived: Long, now: Long): Int

    /** Used by the delete confirmation dialog ("N concepts will lose their category"). */
    @Query("SELECT (SELECT COUNT(*) FROM type_cq_concepts WHERE category_id = :id) + (SELECT COUNT(*) FROM type_cq_short_concepts WHERE category_id = :id) + (SELECT COUNT(*) FROM type_cq_topic_concepts WHERE category_id = :id)")
    abstract suspend fun conceptCountInCategory(id: String): Int

    /** Concepts of the deleted category stay and lose the category (ON DELETE SET NULL). */
    @Query("DELETE FROM type_cq_concept_categories WHERE category_id = :id")
    abstract suspend fun deleteCategory(id: String): Int

    // ---- concepts -----------------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertConcept(row: TypeCqConceptsEntity)

    @Query("SELECT * FROM type_cq_concepts WHERE concept_id = :conceptId")
    abstract suspend fun conceptById(conceptId: String): TypeCqConceptsEntity?

    @Query("SELECT * FROM type_cq_concepts WHERE stimulus_id = :stimulusId")
    abstract suspend fun conceptByStimulus(stimulusId: String): TypeCqConceptsEntity?

    @Query("SELECT * FROM type_cq_concepts WHERE question_id = :questionId")
    abstract suspend fun conceptByQuestion(questionId: String): TypeCqConceptsEntity?

    @Query("UPDATE type_cq_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("UPDATE type_cq_concepts SET updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun touchConcept(conceptId: String, now: Long): Int

    /** Parts go with it (ON DELETE CASCADE). Image rows are not deleted here; see the delete-order work in part 2. */
    @Query("DELETE FROM type_cq_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteConcept(conceptId: String): Int

    // ---- concept parts ------------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertParts(rows: List<TypeCqConceptPartsEntity>)

    @Query("SELECT * FROM type_cq_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun partsOf(conceptId: String): List<TypeCqConceptPartsEntity>

    @Query("DELETE FROM type_cq_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteParts(conceptId: String): Int

    /** Replace all parts of a concept in one transaction (delete first, so the (concept, position) key never clashes). */
    @Transaction
    open suspend fun replaceParts(conceptId: String, rows: List<TypeCqConceptPartsEntity>) {
        deleteParts(conceptId)
        if (rows.isNotEmpty()) insertParts(rows)
    }

    // ---- used by ConceptRepository (step C1-খ) -------------------------------------------------------------

    @Query("SELECT COUNT(*) FROM type_cq_stimuli WHERE stimulus_id = :stimulusId")
    abstract suspend fun stimulusCount(stimulusId: String): Int

    /** A question below a stimulus is part of that stimulus card and has no card of its own. */
    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE question_id = :questionId AND stimulus_id IS NULL")
    abstract suspend fun standAloneQuestionCount(questionId: String): Int

    /** All badges of one container in one query (never one query per card). */
    @Query(
        "SELECT c.concept_id, c.stimulus_id, c.question_id, c.category_id, k.color " +
            "FROM type_cq_concepts c LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "WHERE c.stimulus_id IN (SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id = :containerId) " +
            "OR c.question_id IN (SELECT question_id FROM type_cq_questions WHERE topic_id = :containerId)"
    )
    abstract fun observeBadges(containerId: String): Flow<List<ConceptBadgeDb>>

    // ---- all-concepts page (step C4) -----------------------------------------------------------------------

    /** Card order of one topic: the same rows and order as the card list, ids only, so the page can number its cards. */
    @Query("SELECT q.stimulus_id AS stimulus_id, q.question_id AS question_id FROM type_cq_questions q WHERE q.topic_id = :containerId ORDER BY q.sort_order ASC, q.question_id")
    abstract fun observeCardOrder(containerId: String): Flow<List<ConceptCardOrderDb>>

    /** Every concept of one topic with its category colour and its parts in order, by one query (never one query per card). */
    @Query(
        "SELECT c.concept_id AS concept_id, c.stimulus_id AS stimulus_id, c.question_id AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id " +
            "FROM type_cq_concepts c " +
            "LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN type_cq_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE c.stimulus_id IN (SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id = :containerId) " +
            "OR c.question_id IN (SELECT question_id FROM type_cq_questions WHERE topic_id = :containerId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observePageRows(containerId: String): Flow<List<ConceptPageRowDb>>

    // ---- Profile concept window: many topics at once (step C5-খ, level = all / one subject / one chapter / one topic) ----

    /** Card order of every topic of the level that has at least one concept (ids only); each topic's rows are in its list order. */
    @Query(
        "SELECT t.topic_id AS container_id, q.stimulus_id AS stimulus_id, q.question_id AS question_id " +
            "FROM type_cq_questions q " +
            "JOIN type_cq_topics t ON t.topic_id = q.topic_id " +
            "JOIN type_cq_chapters ch ON ch.chapter_id = t.chapter_id " +
            "WHERE (:subjectId IS NULL OR ch.subject_id = :subjectId) AND (:chapterId IS NULL OR ch.chapter_id = :chapterId) " +
            "AND (:topicId IS NULL OR t.topic_id = :topicId) " +
            "AND t.topic_id IN (SELECT COALESCE(st.topic_id, qq.topic_id) FROM type_cq_concepts c " +
            "LEFT JOIN type_cq_stimuli st ON st.stimulus_id = c.stimulus_id " +
            "LEFT JOIN type_cq_questions qq ON qq.question_id = c.question_id) " +
            "ORDER BY t.topic_id, q.sort_order ASC, q.question_id"
    )
    abstract fun observeLevelOrder(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelOrderDb>>

    /** Every concept of the level with its category colour, its parts in order and where it lives, by one query. */
    @Query(
        "SELECT c.concept_id AS concept_id, c.stimulus_id AS stimulus_id, c.question_id AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id, " +
            "t.topic_id AS container_id, sb.subject_id AS subject_id, sb.name AS subject_name, ch.name AS chapter_name, t.name AS topic_name, " +
            "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, t.sort_order AS topic_sort " +
            "FROM type_cq_concepts c " +
            "LEFT JOIN type_cq_stimuli st ON st.stimulus_id = c.stimulus_id " +
            "LEFT JOIN type_cq_questions qq ON qq.question_id = c.question_id " +
            "JOIN type_cq_topics t ON t.topic_id = COALESCE(st.topic_id, qq.topic_id) " +
            "JOIN type_cq_chapters ch ON ch.chapter_id = t.chapter_id " +
            "JOIN type_cq_subjects sb ON sb.subject_id = ch.subject_id " +
            "LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN type_cq_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE (:subjectId IS NULL OR sb.subject_id = :subjectId) AND (:chapterId IS NULL OR ch.chapter_id = :chapterId) " +
            "AND (:topicId IS NULL OR t.topic_id = :topicId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observeLevelRows(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelRowDb>>

    /** The concept row and all its parts, or nothing. Foreign keys and unique indexes refuse a bad or second concept. */
    @Transaction
    open suspend fun writeConcept(row: TypeCqConceptsEntity, isNew: Boolean, parts: List<TypeCqConceptPartsEntity>) {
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

    // ---- topic concept (one per topic, plan T2) ----

    @Query("SELECT COUNT(*) FROM type_cq_topics WHERE topic_id = :topicId")
    abstract suspend fun topicCount(topicId: String): Int

    @Query("SELECT * FROM type_cq_topic_concepts WHERE topic_id = :topicId")
    abstract suspend fun conceptByTopic(topicId: String): TypeCqTopicConceptsEntity?

    @Query(
        "SELECT c.concept_id, NULL AS stimulus_id, NULL AS question_id, c.category_id, k.color " +
            "FROM type_cq_topic_concepts c LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "WHERE c.topic_id = :topicId"
    )
    abstract fun observeTopicBadge(topicId: String): Flow<ConceptBadgeDb?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertTopicConcept(row: TypeCqTopicConceptsEntity)

    @Query("UPDATE type_cq_topic_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setTopicConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("DELETE FROM type_cq_topic_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteTopicConcept(conceptId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertTopicParts(rows: List<TypeCqTopicConceptPartsEntity>)

    @Query("SELECT * FROM type_cq_topic_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun topicPartsOf(conceptId: String): List<TypeCqTopicConceptPartsEntity>

    @Query("DELETE FROM type_cq_topic_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteTopicParts(conceptId: String): Int

    @Transaction
    open suspend fun writeTopicConcept(row: TypeCqTopicConceptsEntity, isNew: Boolean, parts: List<TypeCqTopicConceptPartsEntity>) {
        if (isNew) {
            insertTopicConcept(row)
        } else {
            check(setTopicConceptCategory(row.conceptId, row.categoryId, row.updatedAt) == 1) { "Concept is gone" }
        }
        deleteTopicParts(row.conceptId)
        if (parts.isNotEmpty()) insertTopicParts(parts)
    }

    /** The topic's own concept in the same row shape as [observePageRows] (plan T5). */
    @Query(
        "SELECT c.concept_id AS concept_id, NULL AS stimulus_id, NULL AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id " +
            "FROM type_cq_topic_concepts c " +
            "LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN type_cq_topic_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE c.topic_id = :containerId " +
            "ORDER BY p.position"
    )
    abstract fun observeContainerPageRows(containerId: String): Flow<List<ConceptPageRowDb>>

    /** The own concepts of every topic of the level, in the row shape of [observeLevelRows]; a topic needs no card (plan T5). */
    @Query(
        "SELECT c.concept_id AS concept_id, NULL AS stimulus_id, NULL AS question_id, " +
            "c.category_id AS category_id, k.name AS category_name, k.color AS color, " +
            "p.part_id AS part_id, p.part_type AS part_type, p.text_content AS text_content, p.image_id AS image_id, " +
            "t.topic_id AS container_id, sb.subject_id AS subject_id, sb.name AS subject_name, ch.name AS chapter_name, t.name AS topic_name, " +
            "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, t.sort_order AS topic_sort " +
            "FROM type_cq_topic_concepts c " +
            "JOIN type_cq_topics t ON t.topic_id = c.topic_id " +
            "JOIN type_cq_chapters ch ON ch.chapter_id = t.chapter_id " +
            "JOIN type_cq_subjects sb ON sb.subject_id = ch.subject_id " +
            "LEFT JOIN type_cq_concept_categories k ON k.category_id = c.category_id " +
            "LEFT JOIN type_cq_topic_concept_parts p ON p.concept_id = c.concept_id " +
            "WHERE (:subjectId IS NULL OR sb.subject_id = :subjectId) AND (:chapterId IS NULL OR ch.chapter_id = :chapterId) " +
            "AND (:topicId IS NULL OR t.topic_id = :topicId) " +
            "ORDER BY c.concept_id, p.position"
    )
    abstract fun observeContainerLevelRows(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelRowDb>>

    // ---- ক / খ card concept (one per card) ----

    @Query("SELECT COUNT(*) FROM type_cq_short_cards WHERE card_id = :cardId")
    abstract suspend fun shortCardCount(cardId: String): Int

    @Query("SELECT * FROM type_cq_short_concepts WHERE card_id = :cardId")
    abstract suspend fun conceptByShortCard(cardId: String): TypeCqShortConceptsEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertShortConcept(row: TypeCqShortConceptsEntity)

    @Query("UPDATE type_cq_short_concepts SET category_id = :categoryId, updated_at = :now WHERE concept_id = :conceptId")
    abstract suspend fun setShortConceptCategory(conceptId: String, categoryId: String?, now: Long): Int

    @Query("DELETE FROM type_cq_short_concepts WHERE concept_id = :conceptId")
    abstract suspend fun deleteShortConcept(conceptId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertShortParts(rows: List<TypeCqShortConceptPartsEntity>)

    @Query("SELECT * FROM type_cq_short_concept_parts WHERE concept_id = :conceptId ORDER BY position")
    abstract suspend fun shortPartsOf(conceptId: String): List<TypeCqShortConceptPartsEntity>

    @Query("DELETE FROM type_cq_short_concept_parts WHERE concept_id = :conceptId")
    abstract suspend fun deleteShortParts(conceptId: String): Int

    @Transaction
    open suspend fun writeShortConcept(row: TypeCqShortConceptsEntity, isNew: Boolean, parts: List<TypeCqShortConceptPartsEntity>) {
        if (isNew) {
            insertShortConcept(row)
        } else {
            check(setShortConceptCategory(row.conceptId, row.categoryId, row.updatedAt) == 1) { "Concept is gone" }
        }
        deleteShortParts(row.conceptId)
        if (parts.isNotEmpty()) insertShortParts(parts)
    }
}
