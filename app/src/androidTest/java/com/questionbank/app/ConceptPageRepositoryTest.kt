package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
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

/**
 * Step C4-ক: the rows of the all-concepts page on the real Room database, both scopes. The seed has two cards in the
 * container: the stimulus card "s-st" (number 1) and the single question "q-q" (number 2).
 */
@RunWith(AndroidJUnit4::class)
class ConceptPageRepositoryTest {
    private val dbName = "concept_page_repository_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)
    private fun picture(id: String) = ConceptPart(ConceptPartKind.IMAGE, imageId = id)

    private val both get() = listOf(type to "t", chapter to "c")

    @Test
    fun aContainerWithoutConceptsHasAnEmptyPage() = runBlocking {
        for ((repo, container) in both) assertTrue(repo.observePage(container).first().isEmpty())
    }

    @Test
    fun theRowsComeInCardOrderWithNumbersColoursHeadingsAndParts() = runBlocking {
        for ((repo, container) in both) {
            val hard = (repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
            // The single question is saved first, yet the stimulus card is number 1.
            repo.save("q-q", listOf(body("একক")), null)
            repo.save("s-st", listOf(heading("সূত্র"), body("\$x^2\$"), picture("img"), heading("প্রমাণ")), hard.id)

            val rows = repo.observePage(container).first()
            assertEquals(listOf("s-st", "q-q"), rows.map { it.groupKey })
            assertEquals(listOf(1, 2), rows.map { it.number })

            val first = rows[0]
            assertEquals(hard.id, first.categoryId)
            assertEquals("কঠিন", first.categoryName)
            assertEquals("#C62828", first.color)
            assertEquals(listOf("সূত্র", "প্রমাণ"), first.headings.map { it.title })
            assertEquals(listOf(0, 3), first.headings.map { it.partIndex })
            assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT, ConceptPartKind.IMAGE, ConceptPartKind.HEADING), first.parts.map { it.kind })
            assertEquals("img", first.parts[2].imageId)
            assertTrue(first.parts.all { it.id.isNotBlank() })

            assertNull(rows[1].categoryId)
            assertNull(rows[1].color)
            assertEquals(listOf("একক"), rows[1].parts.map { it.text })
        }
    }

    @Test
    fun anArchivedCategoryKeepsItsColourAndADeletedOneLeavesGrey() = runBlocking {
        for ((repo, container) in both) {
            val hard = (repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
            repo.save("s-st", listOf(body("ক")), hard.id)
            repo.setCategoryArchived(hard.id, true)
            assertEquals("#C62828", repo.observePage(container).first().single().color)
            repo.deleteCategory(hard.id)
            val row = repo.observePage(container).first().single()
            assertNull(row.categoryId)
            assertNull(row.color)
        }
    }

    @Test
    fun aDeletedConceptLeavesThePage() = runBlocking {
        for ((repo, container) in both) {
            repo.save("s-st", listOf(body("ক")), null)
            repo.save("q-q", listOf(body("খ")), null)
            assertTrue(repo.delete("s-st"))
            val rows = repo.observePage(container).first()
            assertEquals(listOf("q-q"), rows.map { it.groupKey })
            // The number is the card's place in the list, not its place among the rows that have a concept.
            assertEquals(2, rows.single().number)
        }
    }

    @Test
    fun theTwoScopesNeverMix() = runBlocking {
        type.save("s-st", listOf(body("শুধু Type")), null)
        assertEquals(1, type.observePage("t").first().size)
        assertTrue(chapter.observePage("c").first().isEmpty())
        // Another container id of the same scope has no cards, so no rows.
        assertTrue(type.observePage("other").first().isEmpty())
    }
}
