package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plan T2: the concept of a topic ("t-") and of a chapter ("c-") on the real Room database. */
@RunWith(AndroidJUnit4::class)
class ContainerConceptRepositoryTest {
    private val dbName = "container_concept_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository
    private var released: List<String> = emptyList()

    private class Side(val repo: ConceptRepository, val key: String, val container: String, val prefix: String, val parent: String)

    private fun sides() = listOf(
        Side(type, "t-t", "t", "type_cq_topic", "type_cq_topics WHERE topic_id"),
        Side(chapter, "c-c", "c", "chapter_cq_chapter", "chapter_cq_chapters WHERE chapter_id"),
    )

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        val cleanup: suspend (suspend () -> List<String>, suspend () -> Unit) -> Unit = { collect, commit ->
            released = collect()
            commit()
        }
        type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao(), withImageCleanup = cleanup)
        chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao(), withImageCleanup = cleanup)
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)

    @Test
    fun saveEditAndDeleteReleasePictures() = runBlocking {
        for (s in sides()) {
            assertNull(s.repo.observeContainerBadge(s.container).first())
            val picture = ConceptPart(ConceptPartKind.IMAGE, imageId = "img")
            assertTrue(s.repo.save(s.key, listOf(body("ক"), picture), null) is ConceptSaveResult.Saved)
            val first = s.repo.load(s.key)!!
            assertEquals(2, first.parts.size)
            assertTrue(s.repo.save(s.key, listOf(first.parts[0]), null) is ConceptSaveResult.Saved)
            assertEquals(first.id, s.repo.load(s.key)!!.id)
            assertEquals(listOf("img"), released)
            assertEquals(first.id, s.repo.observeContainerBadge(s.container).first()!!.conceptId)
            assertTrue(s.repo.delete(s.key))
            assertNull(s.repo.load(s.key))
            assertEquals(0L, count("SELECT COUNT(*) FROM ${s.prefix}_concept_parts"))
        }
    }

    @Test
    fun wrongScopeOrMissingContainerSavesNothing() = runBlocking {
        assertEquals(ConceptSaveResult.CardMissing, type.save("c-c", listOf(body("ক")), null))
        assertEquals(ConceptSaveResult.CardMissing, chapter.save("t-t", listOf(body("ক")), null))
        assertEquals(ConceptSaveResult.CardMissing, type.save("t-none", listOf(body("ক")), null))
    }

    @Test
    fun archivedAndDeletedCategory() = runBlocking {
        for (s in sides()) {
            val hard = (s.repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
            assertTrue(s.repo.save(s.key, listOf(body("ক")), hard.id) is ConceptSaveResult.Saved)
            assertEquals(1, s.repo.conceptCountInCategory(hard.id))
            assertTrue(s.repo.setCategoryArchived(hard.id, true))
            assertTrue(s.repo.save(s.key, listOf(body("খ")), hard.id) is ConceptSaveResult.Saved)
            assertEquals("#C62828", s.repo.observeContainerBadge(s.container).first()!!.color)
            assertTrue(s.repo.deleteCategory(hard.id))
            assertNull(s.repo.load(s.key)!!.categoryId)
        }
    }

    @Test
    fun checkTriggerAndContainerCascade() = runBlocking {
        for (s in sides()) {
            assertTrue(s.repo.save(s.key, listOf(body("ক")), null) is ConceptSaveResult.Saved)
            val id = s.repo.load(s.key)!!.id
            val bad = runCatching {
                db.useWriterConnection {
                    it.exec("INSERT INTO ${s.prefix}_concept_parts(part_id, concept_id, position, part_type, text_content, image_id, created_at) VALUES('bad', '$id', 9, 'IMAGE', 'x', NULL, 1)")
                }
            }
            assertTrue(bad.isFailure)
            // Cards go first: they hold their topic or chapter.
            val scope = if (s.container == "t") "type_cq" else "chapter_cq"
            db.useWriterConnection {
                it.exec("PRAGMA foreign_keys = ON")
                it.exec("DELETE FROM ${scope}_questions")
                it.exec("DELETE FROM ${scope}_stimuli")
                it.exec("DELETE FROM ${s.parent} = '${s.container}'")
            }
            assertEquals(0L, count("SELECT COUNT(*) FROM ${s.prefix}_concepts"))
            assertEquals(0L, count("SELECT COUNT(*) FROM ${s.prefix}_concept_parts"))
        }
    }
}
