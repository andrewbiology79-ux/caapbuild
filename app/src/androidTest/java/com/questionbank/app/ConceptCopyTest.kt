package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step C1-গ: a card copy (duplicate, paste) and a cut take the concept with the card, in the same Room transaction,
 * in both scopes. Delete of the old card removes only the old concept. A concept write that fails rolls the whole copy back.
 */
@RunWith(AndroidJUnit4::class)
class ConceptCopyTest {
    private val dbName = "concept_copy_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var sides: List<Side>

    /** One scope, seen through the same few operations, so each test runs once per scope with identical checks. */
    private class Side(
        val prefix: String,
        val container: String,
        val otherContainer: String,
        val concepts: ConceptRepository,
        val duplicate: suspend (String) -> SaveResult,
        val copyTo: suspend (from: String, key: String, to: String) -> SaveResult,
        val delete: suspend (container: String, keys: List<String>) -> Boolean,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        seedConceptCards(db)
        runBlocking {
            db.useWriterConnection { c ->
                c.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t2','c','টপিক ২',1,1,1)")
                c.exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c2','s','অধ্যায় ২',1,1,1)")
            }
        }
        val typeRepo = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao())
        val chapterStore = ChapterCqQuestionStoreImpl(
            dao = db.chapterCqDataDao(),
            sharedDao = db.sharedDataDao(),
            ftsMatch = { id, match -> db.chapterCqFtsMatch(id, match) },
        )
        sides = listOf(
            Side(
                "type_cq", "t", "t2",
                ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao()),
                { key -> typeRepo.duplicateGroup("t", key) },
                { from, key, to -> typeRepo.copyGroupToTopic(from, key, to) },
                { container, keys -> typeRepo.deleteGroups(container, keys) },
            ),
            Side(
                "chapter_cq", "c", "c2",
                ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao()),
                { key -> chapterStore.duplicateGroup("c", key) },
                { from, key, to -> chapterStore.copyGroupToContainer(from, key, to) },
                { container, keys -> chapterStore.deleteGroups(container, keys) },
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }
    private fun exec(sql: String) = runBlocking { db.useWriterConnection { it.exec(sql) } }

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)
    private fun picture(id: String) = ConceptPart(ConceptPartKind.IMAGE, imageId = id)

    private fun cardKey(saved: SaveResult): String {
        val ok = saved as SaveResult.Saved
        return ok.stimulusId?.let { "s-$it" } ?: "q-${ok.questionIds.single()}"
    }

    /** A concept with every part kind and a category on the seeded stimulus card (s-st) or stand-alone question (q-q). */
    private suspend fun seedConcept(side: Side, key: String): String {
        val category = (side.concepts.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
        val saved = side.concepts.save(key, listOf(heading("সূত্র"), body("\$x^2\$ এর মান"), picture("img")), category.id)
        assertTrue("concept seed failed: $saved", saved is ConceptSaveResult.Saved)
        return category.id
    }

    @Test
    fun duplicateOfAStimulusCardCarriesTheConceptWithNewIds() = runBlocking {
        for (side in sides) {
            val categoryId = seedConcept(side, "s-st")
            val original = side.concepts.load("s-st")!!

            val newKey = cardKey(side.duplicate("s-st"))
            val copy = side.concepts.load(newKey)
            assertNotNull("${side.prefix}: the copy has no concept", copy)
            copy!!
            assertNotEquals(original.id, copy.id)
            assertEquals(categoryId, copy.categoryId)
            assertEquals(original.parts.map { it.kind to it.text }, copy.parts.map { it.kind to it.text })
            assertEquals(listOf("img"), copy.parts.mapNotNull { it.imageId })
            assertTrue("part ids must be new", original.parts.map { it.id }.intersect(copy.parts.map { it.id }.toSet()).isEmpty())

            // The original is untouched; both concepts exist; the picture row is shared, not duplicated.
            assertEquals(original.parts.map { it.id }, side.concepts.load("s-st")!!.parts.map { it.id })
            assertEquals(2L, count("SELECT COUNT(*) FROM ${side.prefix}_concepts"))
            assertEquals(6L, count("SELECT COUNT(*) FROM ${side.prefix}_concept_parts"))
            assertEquals(1L, count("SELECT COUNT(*) FROM ${side.prefix}_images"))
        }
    }

    @Test
    fun duplicateOfAStandAloneQuestionCarriesTheConcept() = runBlocking {
        for (side in sides) {
            seedConcept(side, "q-q")
            val newKey = cardKey(side.duplicate("q-q"))
            assertTrue(newKey.startsWith("q-"))
            val copy = side.concepts.load(newKey)
            assertNotNull("${side.prefix}: the copy has no concept", copy)
            assertEquals(3, copy!!.parts.size)
            assertEquals(2L, count("SELECT COUNT(*) FROM ${side.prefix}_concepts"))
        }
    }

    @Test
    fun pasteIntoAnotherContainerCarriesTheConcept() = runBlocking {
        for (side in sides) {
            seedConcept(side, "s-st")
            val newKey = cardKey(side.copyTo(side.container, "s-st", side.otherContainer))
            assertNotNull("${side.prefix}: the pasted card has no concept", side.concepts.load(newKey))
            assertNotNull("${side.prefix}: the source lost its concept", side.concepts.load("s-st"))
        }
    }

    @Test
    fun aCardWithoutAConceptCopiesWithoutOne() = runBlocking {
        for (side in sides) {
            val newKey = cardKey(side.duplicate("s-st"))
            assertNull(side.concepts.load(newKey))
            assertEquals(0L, count("SELECT COUNT(*) FROM ${side.prefix}_concepts"))
        }
    }

    @Test
    fun cutKeepsTheConceptOnTheNewCardAndRemovesTheOldOne() = runBlocking {
        for (side in sides) {
            val categoryId = seedConcept(side, "s-st")
            val newKey = cardKey(side.copyTo(side.container, "s-st", side.otherContainer))
            assertTrue(side.delete(side.container, listOf("s-st")))

            assertNull("${side.prefix}: old concept must go with the old card", side.concepts.load("s-st"))
            val moved = side.concepts.load(newKey)
            assertNotNull("${side.prefix}: the moved card lost its concept", moved)
            assertEquals(categoryId, moved!!.categoryId)
            assertEquals(3, moved.parts.size)
            assertEquals(1L, count("SELECT COUNT(*) FROM ${side.prefix}_concepts"))
            assertEquals(3L, count("SELECT COUNT(*) FROM ${side.prefix}_concept_parts"))
            // The picture is still used by the moved concept, so its row must still exist.
            assertEquals(1L, count("SELECT COUNT(*) FROM ${side.prefix}_images WHERE image_id = 'img'"))
        }
    }

    @Test
    fun aCategoryArchivedAfterwardsStaysOnTheCopy() = runBlocking {
        for (side in sides) {
            val categoryId = seedConcept(side, "s-st")
            assertTrue(side.concepts.setCategoryArchived(categoryId, true))
            val newKey = cardKey(side.duplicate("s-st"))
            assertEquals(categoryId, side.concepts.load(newKey)!!.categoryId)
        }
    }

    @Test
    fun aFailedConceptWriteRollsTheWholeCopyBack() = runBlocking {
        for (side in sides) {
            seedConcept(side, "s-st")
            val stimuliBefore = count("SELECT COUNT(*) FROM ${side.prefix}_stimuli")
            val questionsBefore = count("SELECT COUNT(*) FROM ${side.prefix}_questions")
            exec(
                "CREATE TRIGGER block_concept_parts_${side.prefix} BEFORE INSERT ON ${side.prefix}_concept_parts " +
                    "BEGIN SELECT RAISE(ABORT, 'blocked for test'); END"
            )

            val result = side.duplicate("s-st")

            assertTrue("${side.prefix}: expected a failure, got $result", result is SaveResult.Failed)
            assertEquals("${side.prefix}: a card without its concept must not stay", stimuliBefore, count("SELECT COUNT(*) FROM ${side.prefix}_stimuli"))
            assertEquals(questionsBefore, count("SELECT COUNT(*) FROM ${side.prefix}_questions"))
            assertEquals(1L, count("SELECT COUNT(*) FROM ${side.prefix}_concepts"))
            exec("DROP TRIGGER block_concept_parts_${side.prefix}")
        }
    }
}
