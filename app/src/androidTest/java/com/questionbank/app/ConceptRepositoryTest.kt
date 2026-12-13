package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Step C1-খ: repository rules, picture counting and category isolation on the real Room database, both scopes. */
@RunWith(AndroidJUnit4::class)
class ConceptRepositoryTest {
    private val dbName = "concept_repository_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository
    private var released: List<String> = emptyList()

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

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)
    private fun picture(id: String) = ConceptPart(ConceptPartKind.IMAGE, imageId = id)

    private suspend fun add(repo: ConceptRepository, name: String, color: String = "#C62828"): ConceptCategory =
        (repo.addCategory(name, color) as ConceptCategoryResult.Done).category

    @Test
    fun saveLoadReplaceAndDeleteInBothScopes() = runBlocking {
        for ((repo, p) in listOf(type to "type_cq", chapter to "chapter_cq")) {
            val saved = repo.save("s-st", listOf(heading("  সূত্র   এক "), body("\$x^2\$"), body("  "), picture("img")), null)
            assertTrue(saved is ConceptSaveResult.Saved)
            val first = repo.load("s-st")!!
            assertEquals(listOf("সূত্র এক", "\$x^2\$", null), first.parts.map { it.text })

            // Second save keeps the concept and the kept part ids, and releases the removed picture.
            assertTrue(repo.save("s-st", listOf(first.parts[1]), null) is ConceptSaveResult.Saved)
            val second = repo.load("s-st")!!
            assertEquals(first.id, second.id)
            assertEquals(listOf(first.parts[1].id), second.parts.map { it.id })
            assertEquals(listOf("img"), released)
            assertEquals(1L, count("SELECT COUNT(*) FROM ${p}_concepts"))

            assertTrue(repo.save("q-q", listOf(body("একক")), null) is ConceptSaveResult.Saved)
            assertTrue(repo.delete("s-st"))
            assertNull(repo.load("s-st"))
            assertFalse(repo.delete("s-st"))
        }
    }

    @Test
    fun badInputSavesNothing() = runBlocking {
        for (repo in listOf(type, chapter)) {
            assertEquals(ConceptSaveResult.Empty, repo.save("s-st", listOf(body(" "), heading("")), null))
            assertEquals(ConceptSaveResult.CardMissing, repo.save("s-none", listOf(body("ক")), null))
            // A question below a stimulus has no card of its own.
            assertEquals(ConceptSaveResult.CardMissing, repo.save("q-child", listOf(body("ক")), null))
            assertEquals(ConceptSaveResult.ImageMissing, repo.save("s-st", listOf(picture("none")), null))
            assertEquals(ConceptSaveResult.CategoryMissing, repo.save("s-st", listOf(body("ক")), "none"))
            assertNull(repo.load("s-st"))
        }
    }

    @Test
    fun categoryRulesAndBadges() = runBlocking {
        for ((repo, container) in listOf(type to "t", chapter to "c")) {
            assertTrue(repo.allCategories().isEmpty())
            val hard = add(repo, "  খুব   কঠিন ", "#c62828")
            assertEquals("খুব কঠিন", hard.name)
            assertEquals("#C62828", hard.color)
            assertEquals(ConceptCategoryResult.Blank, repo.addCategory("  ", "#C62828"))
            assertEquals(ConceptCategoryResult.BadColor, repo.addCategory("অন্য", "#000000"))
            assertEquals(ConceptCategoryResult.Duplicate(false), repo.addCategory("খুব কঠিন", "#1565C0"))
            val easy = add(repo, "সহজ", "#2E7D32")
            assertTrue(repo.reorderCategories(listOf(easy.id, hard.id)))
            assertEquals(listOf(easy.id, hard.id), repo.activeCategories().map { it.id })
            assertFalse(repo.reorderCategories(listOf(easy.id)))

            repo.save("s-st", listOf(body("ক")), hard.id)
            repo.save("q-q", listOf(body("খ")), null)
            assertTrue(repo.setCategoryArchived(hard.id, true))
            assertEquals(listOf(easy.id), repo.activeCategories().map { it.id })
            assertEquals(ConceptCategoryResult.Duplicate(true), repo.addCategory("খুব কঠিন", "#1565C0"))
            val badges = repo.observeBadges(container).first()
            assertEquals(setOf("s-st", "q-q"), badges.keys)
            assertEquals("#C62828", badges.getValue("s-st").color)
            assertNull(badges.getValue("q-q").color)
            // Kept on the concept that already has it, refused as a new choice.
            assertTrue(repo.save("s-st", listOf(body("ক২")), hard.id) is ConceptSaveResult.Saved)
            assertEquals(ConceptSaveResult.CategoryMissing, repo.save("q-q", listOf(body("খ")), hard.id))

            assertEquals(1, repo.conceptCountInCategory(hard.id))
            assertTrue(repo.deleteCategory(hard.id))
            assertNull(repo.load("s-st")!!.categoryId)
        }
    }

    @Test
    fun conceptAndQuestionCategoriesNeverTouchEachOther() = runBlocking {
        db.useWriterConnection { c ->
            c.exec("INSERT INTO type_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('qc','কঠিন','','','',0,0,1,1)")
        }
        val mine = add(type, "কঠিন")
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_question_categories"))
        assertTrue(type.deleteCategory(mine.id))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_question_categories"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concept_categories"))
    }

    @Test
    fun aPictureUsedByAConceptIsNotDeletable() = runBlocking {
        type.save("s-st", listOf(picture("img")), null)
        chapter.save("s-st", listOf(picture("img")), null)
        val media = db.mediaDataDao()
        assertEquals(1, media.typeImageReferenceCount("img"))
        assertEquals(1, media.chapterImageReferenceCount("img"))
        assertFalse(media.deleteTypeImageIfUnreferenced("img"))
        assertFalse(media.deleteChapterImageIfUnreferenced("img"))
        type.delete("s-st")
        assertTrue(media.deleteTypeImageIfUnreferenced("img"))
    }
}
