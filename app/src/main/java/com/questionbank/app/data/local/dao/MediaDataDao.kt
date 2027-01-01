package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.questionbank.app.data.local.entity.ChapterCqImagesEntity
import com.questionbank.app.data.local.entity.TypeCqImagesEntity
import kotlinx.coroutines.flow.Flow

/** Image metadata only; file I/O remains outside Room transactions. */
@Dao
abstract class MediaDataDao {
    @Query("SELECT * FROM type_cq_images ORDER BY created_at, image_id")
    abstract fun observeTypeImages(): Flow<List<TypeCqImagesEntity>>

    @Query("SELECT * FROM chapter_cq_images ORDER BY created_at, image_id")
    abstract fun observeChapterImages(): Flow<List<ChapterCqImagesEntity>>

    @Query("SELECT * FROM type_cq_images WHERE image_id = :id LIMIT 1")
    abstract suspend fun typeImage(id: String): TypeCqImagesEntity?

    /** Step 7-2 of the plan 2026-11-30: the oldest READY picture that has this digest (sha256 of the stored JPEG), or null. */
    @Query("SELECT image_id FROM type_cq_images WHERE sha256 = :hash AND processing_status = 'READY' ORDER BY created_at, image_id LIMIT 1")
    abstract suspend fun typeImageIdBySha256(hash: String): String?

    @Query("SELECT image_id FROM chapter_cq_images WHERE sha256 = :hash AND processing_status = 'READY' ORDER BY created_at, image_id LIMIT 1")
    abstract suspend fun chapterImageIdBySha256(hash: String): String?

    @Query("SELECT * FROM chapter_cq_images WHERE image_id = :id LIMIT 1")
    abstract suspend fun chapterImage(id: String): ChapterCqImagesEntity?

    @Query("SELECT * FROM type_cq_images ORDER BY created_at, image_id")
    abstract suspend fun allTypeImages(): List<TypeCqImagesEntity>

    @Query("SELECT * FROM chapter_cq_images ORDER BY created_at, image_id")
    abstract suspend fun allChapterImages(): List<ChapterCqImagesEntity>

    @Update
    abstract suspend fun updateTypeImage(row: TypeCqImagesEntity): Int

    @Update
    abstract suspend fun updateChapterImage(row: ChapterCqImagesEntity): Int

    @Query("DELETE FROM type_cq_images WHERE image_id = :id")
    abstract suspend fun deleteTypeImage(id: String): Int

    @Query("DELETE FROM chapter_cq_images WHERE image_id = :id")
    abstract suspend fun deleteChapterImage(id: String): Int

    @Query("SELECT (SELECT COUNT(*) FROM type_cq_stimulus_images WHERE image_id = :id) + (SELECT COUNT(*) FROM type_cq_solution_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM type_cq_concept_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM type_cq_topic_concept_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM type_cq_short_answer_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM type_cq_short_concept_parts WHERE image_id = :id)")
    abstract suspend fun typeImageReferenceCount(id: String): Int

    @Query("SELECT (SELECT COUNT(*) FROM chapter_cq_stimulus_images WHERE image_id = :id) + (SELECT COUNT(*) FROM chapter_cq_solution_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM chapter_cq_concept_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM chapter_cq_chapter_concept_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM chapter_cq_short_answer_parts WHERE image_id = :id) + (SELECT COUNT(*) FROM chapter_cq_short_concept_parts WHERE image_id = :id)")
    abstract suspend fun chapterImageReferenceCount(id: String): Int

    @Transaction
    open suspend fun deleteTypeImageIfUnreferenced(id: String): Boolean {
        if (typeImageReferenceCount(id) != 0) return false
        return deleteTypeImage(id) == 1
    }

    @Transaction
    open suspend fun deleteChapterImageIfUnreferenced(id: String): Boolean {
        if (chapterImageReferenceCount(id) != 0) return false
        return deleteChapterImage(id) == 1
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertTypeImage(row: TypeCqImagesEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertChapterImage(row: ChapterCqImagesEntity)

    @Query("UPDATE type_cq_images SET processing_status = :status, updated_at = :now WHERE image_id = :id")
    abstract suspend fun setTypeImageStatus(id: String, status: String, now: Long): Int

    @Query("UPDATE chapter_cq_images SET processing_status = :status, updated_at = :now WHERE image_id = :id")
    abstract suspend fun setChapterImageStatus(id: String, status: String, now: Long): Int
}
