package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.entity.ChapterCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptsEntity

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
    @Query("SELECT COUNT(*) FROM chapter_cq_concepts WHERE category_id = :id")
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
}
