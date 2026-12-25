package com.questionbank.app

import com.questionbank.app.data.local.dao.SavedQuestionDao
import com.questionbank.app.data.local.entity.SavedQuestionEntity
import com.questionbank.app.data.repository.SavedQuestionRepositoryImpl
import com.questionbank.app.domain.saved.SavedQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SavedQuestionRepositoryImplTest {
    @Test
    fun concurrentToggleCallsAreSerializedAndClearAllIsAtomic() = runBlocking {
        val dao = FakeSavedQuestionDao()
        val repository = SavedQuestionRepositoryImpl(dao) { delay(2) }
        val saved = SavedQuestion(
            bookmarkId = "mcq:q1:MCQ", sourceScope = "mcq", sourceQuestionId = "q1",
            sourceContainerId = "অধ্যায়", sourceSubjectId = "বিষয়", groupKey = "q1", partLabel = "MCQ",
            questionText = "প্রশ্ন", stimulusText = "", subjectName = "বিষয়", chapterName = "অধ্যায়",
            typeName = "ধরন", savedAt = 1L,
        )

        (0 until 20).map { index ->
            async(Dispatchers.Default) { repository.toggle(saved.copy(savedAt = index.toLong())) }
        }.awaitAll()

        assertFalse(dao.exists(saved.bookmarkId))
        repository.toggle(saved)
        assertEquals(1, repository.clearAll())
        assertFalse(dao.exists(saved.bookmarkId))
    }

    private class FakeSavedQuestionDao : SavedQuestionDao {
        private val rows = linkedMapOf<String, SavedQuestionEntity>()
        private val flow = MutableStateFlow<List<SavedQuestionEntity>>(emptyList())
        private val lock = Any()

        override fun observeAll(): Flow<List<SavedQuestionEntity>> = flow
        override suspend fun exists(bookmarkId: String): Boolean = synchronized(lock) { bookmarkId in rows }
        override suspend fun upsert(entity: SavedQuestionEntity) = synchronized(lock) {
            rows[entity.bookmarkId] = entity
            flow.value = rows.values.toList()
        }
        override suspend fun delete(bookmarkId: String): Int = synchronized(lock) {
            val removed = rows.remove(bookmarkId) != null
            flow.value = rows.values.toList()
            if (removed) 1 else 0
        }
        override suspend fun deleteAll(): Int = synchronized(lock) {
            val count = rows.size
            rows.clear()
            flow.value = emptyList()
            count
        }
    }
}
