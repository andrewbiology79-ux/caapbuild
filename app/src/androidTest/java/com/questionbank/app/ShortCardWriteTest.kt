package com.questionbank.app

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.CategoryRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.BoardTag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        dao.saveCard(false, "t1", "KA", null, 2L, listOf(Triple("", "প্রশ্ন", "উত্তর"), Triple("", "অথবা", "")), 1L, emptyList())
        val card = dao.typeCards("t1", "KA").first().single()
        val question = dao.typeQuestions("t1", "KA").first().first()
        dao.saveCard(false, "t1", "KA", card.cardId, null, listOf(Triple(question.questionId, "নতুন", "নতুন উত্তর")), 2L, emptyList())
        assertEquals(listOf("নতুন"), dao.typeQuestions("t1", "KA").first().map { it.text })
        assertEquals(listOf<String?>("নতুন উত্তর"), dao.typeAnswers("t1", "KA").first().map { it.text })
        assertEquals(1, db.typeCqTopicDao().countShortCards("t1"))
        // a rating change touches only the rating
        dao.updateTypeCard(card.cardId, 4L, 3L)
        assertEquals(4L, dao.typeCards("t1", "KA").first().single().rating)
        assertEquals(listOf<String?>("নতুন উত্তর"), dao.typeAnswers("t1", "KA").first().map { it.text })
        dao.deleteTypeCard(card.cardId)
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_short_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_short_answer_parts"))
    }

    @Test
    fun categoryLinkCountsAsUseAndMovesOnMerge() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t1', 'c1', 'টপিক', 0, 1, 1)")
        }
        val categories = CategoryRepositoryImpl(db.categoryDataDao())
        assertTrue(categories.addTypeCategory("এক", ""))
        assertTrue(categories.addTypeCategory("দুই", ""))
        val dao = db.shortCardDao()
        dao.saveCard(false, "t1", "KA", null, null, listOf(Triple("", "প্রশ্ন", "")), 1L, emptyList())
        val card = dao.typeCards("t1", "KA").first().single().cardId
        fun idOf(name: String) = runBlocking {
            db.useReaderConnection { c ->
                c.usePrepared("SELECT category_id FROM type_cq_question_categories WHERE name = '$name'") { s -> s.step(); s.getText(0) }
            }
        }
        val first = idOf("এক")
        val second = idOf("দুই")
        dao.addTypeCategory(card, first, 2L)
        assertEquals(1, db.categoryDataDao().typeCategoryLinkCount(first))
        assertTrue(!categories.setTypeCategoryArchived(first, true, 3L))
        assertTrue(categories.reassignAndArchiveTypeCategory(first, second, 4L))
        assertEquals(listOf(second), dao.typeCategories("t1", "KA").first().map { it.categoryId })
        dao.removeTypeCategory(card, second)
        assertTrue(dao.typeCategories("t1", "KA").first().isEmpty())
    }

    @Test
    fun conceptIsSavedReadAndGoesWithTheCard() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
        }
        val dao = db.shortCardDao()
        dao.saveCard(true, "c1", "KA", null, null, listOf(Triple("", "প্রশ্ন", "")), 1L, emptyList())
        val card = dao.chapterCards("c1", "KA").first().single().cardId
        val concepts = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        val key = QuestionGroupKey.ofShortCard(card)
        assertTrue(concepts.cardExists(key))
        assertTrue(concepts.save(key, listOf(ConceptPart(ConceptPartKind.TEXT, "ধারণা")), null) is ConceptSaveResult.Saved)
        assertTrue(concepts.save(key, listOf(ConceptPart(ConceptPartKind.TEXT, "নতুন ধারণা")), null) is ConceptSaveResult.Saved)
        assertEquals(listOf<String?>("নতুন ধারণা"), concepts.load(key)?.parts?.map { it.text })
        assertEquals(1, dao.chapterConcepts("c1", "KA").first().size)
        dao.deleteCardAndDraft(true, card, "draft:chapter_cq:concept:$key")
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_short_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_short_concept_parts"))
    }

    @Test
    fun copyKeepsTheContentAndCutMovesTheCard() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t1', 'c1', 'টপিক ১', 0, 1, 1)")
            it.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t2', 'c1', 'টপিক ২', 1, 1, 1)")
        }
        val dao = db.shortCardDao()
        dao.saveCard(false, "t1", "KA", null, 4L, listOf(Triple("", "এক", "উত্তর"), Triple("", "অথবা", "")), 1L, emptyList())
        val first = dao.typeCardIds("t1", "KA").single()
        val concepts = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        assertTrue(concepts.save(QuestionGroupKey.ofShortCard(first), listOf(ConceptPart(ConceptPartKind.TEXT, "ধারণা")), null) is ConceptSaveResult.Saved)
        // copy before the original: a new card with the same content
        assertTrue(dao.pasteCard(false, first, false, "t1", "KA", first, false, 2L))
        val copy = dao.typeCardIds("t1", "KA").first()
        assertTrue(copy != first)
        assertEquals(listOf("এক", "অথবা"), dao.typeQuestions("t1", "KA").first().filter { it.cardId == copy }.map { it.text })
        assertEquals(listOf<String?>("ধারণা"), concepts.load(QuestionGroupKey.ofShortCard(copy))?.parts?.map { it.text })
        // not into the other kind
        assertTrue(!dao.pasteCard(false, first, true, "t1", "KHA", null, true, 3L))
        // cut moves the same card
        assertTrue(dao.pasteCard(false, first, true, "t2", "KA", null, true, 4L))
        assertEquals(listOf(first), dao.typeCardIds("t2", "KA"))
        assertEquals(listOf(copy), dao.typeCardIds("t1", "KA"))
    }

    @Test
    fun removingAMiddleAlternativeKeepsTheOthers() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
        }
        val dao = db.shortCardDao()
        dao.saveCard(true, "c1", "KA", null, null, listOf("ক১", "ক২", "ক৩", "ক৪").map { Triple("", it, "উ-$it") }, 1L, emptyList())
        val card = dao.chapterCardIds("c1", "KA").single()
        val old = dao.chapterQuestions("c1", "KA").first()
        val kept = listOf(old[0], old[2], old[3]).map { Triple(it.questionId, it.text, "উ-${it.text}") }
        dao.saveCard(true, "c1", "KA", card, null, kept + Triple("", "নতুন", ""), 2L, emptyList())
        assertEquals(listOf("ক১", "ক৩", "ক৪", "নতুন"), dao.chapterQuestions("c1", "KA").first().map { it.text })
        assertEquals(3L, count("SELECT COUNT(*) FROM chapter_cq_short_answer_parts"))
    }

    @Test
    fun deletingACustomBoardAlsoRemovesItsShortQuestionTags() = runBlocking {
        db.useWriterConnection {
            it.exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)")
            it.exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)")
            it.exec("INSERT INTO board_catalog(board_id, code, display_name, board_kind, is_archived, sort_order, created_at, updated_at) VALUES('b1', 'XYZ', 'কলেজ', 'CUSTOM', 0, 99, 1, 1)")
        }
        db.shortCardDao().saveCard(true, "c1", "KHA", null, null, listOf(Triple("", "প্রশ্ন", "")), 1L, listOf(listOf(BoardTag("XYZ", 2024))))
        assertEquals(listOf("XYZ"), db.shortCardDao().chapterBoards("c1", "KHA").first().map { it.boardCode })
        val question = db.shortCardDao().chapterQuestions("c1", "KHA").first().single()
        db.useWriterConnection {
            it.exec("INSERT INTO chapter_cq_short_question_boards(id, question_id, board_code, year, sort_order) VALUES('x1', '${question.questionId}', 'XYZ', 2025, 0)")
        }
        assertTrue(db.sharedDataDao().deleteCustomBoardWithTags("b1"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_short_question_boards"))
    }
}
