package com.questionbank.app

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** ক / খ cards: add, edit, delete, and a topic with a card is not "empty". */
@RunWith(AndroidJUnit4::class)
class ShortCardWriteTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), QuestionBankDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
        .build()

    @After
    fun tearDown() = db.close()

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    @Test
    fun addEditDelete() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t1', 'c1', 'টপিক', 0, 1, 1)")
        }
        val dao = db.shortCardDao()
        dao.saveCard(false, "t1", "KA", null, 2L, listOf(Triple("", "প্রশ্ন", "উত্তর"), Triple("", "অথবা", "")), 1L)
        val card = dao.typeCards("t1", "KA").first().single()
        val question = dao.typeQuestions("t1", "KA").first().first()
        dao.saveCard(false, "t1", "KA", card.cardId, null, listOf(Triple(question.questionId, "নতুন", "নতুন উত্তর")), 2L)
        assertEquals(listOf("নতুন"), dao.typeQuestions("t1", "KA").first().map { it.text })
        assertEquals(listOf<String?>("নতুন উত্তর"), dao.typeAnswers("t1", "KA").first().map { it.text })
        assertEquals(1, db.typeCqTopicDao().countShortCards("t1"))
        dao.deleteTypeCard(card.cardId)
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_short_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_short_answer_parts"))
    }
}
