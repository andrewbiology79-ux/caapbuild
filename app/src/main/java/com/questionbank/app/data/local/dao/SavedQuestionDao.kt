package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.questionbank.app.data.local.entity.SavedQuestionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedQuestionDao {
    @Query("SELECT * FROM saved_questions ORDER BY saved_at DESC, bookmark_id")
    fun observeAll(): Flow<List<SavedQuestionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_questions WHERE bookmark_id = :bookmarkId)")
    suspend fun exists(bookmarkId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedQuestionEntity)

    @Query("DELETE FROM saved_questions WHERE bookmark_id = :bookmarkId")
    suspend fun delete(bookmarkId: String): Int

    @Query("DELETE FROM saved_questions")
    suspend fun deleteAll(): Int
}
