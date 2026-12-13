package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.ChapterCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptsEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan v4, step C1-ক: the concept DAOs on the REAL Room database (bundled driver, WAL, canonical callback, foreign keys on).
 * Covers category CRUD / archive, one concept per card, ordered parts, SET NULL on category delete, CASCADE on card delete,
 * and that concept categories and question categories never touch each other.
 */
@RunWith(AndroidJUnit4::class)
class ConceptDaoTest {
    private val dbName = "concept_dao_test.db"
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        runBlocking {
            db.useWriterConnection { c ->
                c.exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s','বিষয়',0,1,1)")
                c.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c','s','অধ্যায়',0,1,1)")
                c.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t','c','টপিক',0,1,1)")
                c.exec("INSERT INTO type_cq_question_types(question_type_id, code, label, sort_order, is_active) VALUES('qt','QT','ধরন',0,1)")
                c.exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('st','t','উদ্দীপক',NULL,'',1,1)")
                c.exec(
                    "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                        "VALUES('q',1,NULL,'t','qt','ক',1,'প্রশ্ন','',NULL,1,1,1)"
                )
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun category(id: String, name: String, sort: Long = 0, color: String = "#C62828", archived: Long = 0) =
        TypeCqConceptCategoriesEntity(id, name, color, sort, archived, 1, 1)

    private fun part(id: String, concept: String, position: Long, type: String, text: String?, image: String? = null) =
        TypeCqConceptPartsEntity(id, concept, position, type, text, image, 1)

    @Test
    fun startsWithNoCategories() = runBlocking {
        val dao = db.typeCqConceptDao()
        assertTrue(dao.allCategories().isEmpty())
        assertEquals(0L, dao.nextCategorySortOrder())
    }

    @Test
    fun categoryCrudKeepsOrderAndArchiveHidesFromActiveList() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertCategory(category("a", "সহজ", 0, "#2E7D32"))
        dao.insertCategory(category("b", "কঠিন", 1, "#C62828"))
        dao.insertCategory(category("c", "আরও কঠিন", 2, "#6A1B9A"))
        assertEquals(3L, dao.nextCategorySortOrder())
        assertEquals(listOf("a", "b", "c"), dao.allCategories().map { it.categoryId })

        assertEquals(1, dao.updateCategory("b", "মাঝারি", "#E65100", 5))
        assertEquals("মাঝারি", dao.categoryById("b")!!.name)
        assertEquals("#E65100", dao.categoryById("b")!!.color)

        assertEquals(1, dao.setCategorySortOrder("c", -1, 6))
        assertEquals(listOf("c", "a", "b"), dao.allCategories().map { it.categoryId })

        // archive: gone from the active list, still in the full list, colour kept; restore brings it back
        assertEquals(1, dao.setCategoryArchived("a", 1, 7))
        assertEquals(listOf("c", "b"), dao.activeCategories().map { it.categoryId })
        assertEquals(3, dao.allCategories().size)
        assertEquals("#2E7D32", dao.categoryById("a")!!.color)
        assertEquals(1, dao.setCategoryArchived("a", 0, 8))
        assertEquals(3, dao.activeCategories().size)
    }

    @Test
    fun duplicateNameIsRejectedInOneScopeButAllowedInTheOther() = runBlocking {
        db.typeCqConceptDao().insertCategory(category("a", "কঠিন"))
        val failed = runCatching { db.typeCqConceptDao().insertCategory(category("b", "কঠিন")) }.exceptionOrNull()
        assertNotNull("second Type concept category with the same name must fail", failed)
        assertEquals(1, db.typeCqConceptDao().categoryNameCount("কঠিন", "other"))
        assertEquals(0, db.typeCqConceptDao().categoryNameCount("কঠিন", "a"))
        // the Chapter list is a separate table: the same name is fine there
        db.chapterCqConceptDao().insertCategory(ChapterCqConceptCategoriesEntity("a", "কঠিন", "#C62828", 0, 0, 1, 1))
        assertEquals(1, db.chapterCqConceptDao().allCategories().size)
        assertEquals(1, db.typeCqConceptDao().allCategories().size)
    }

    @Test
    fun conceptWithOrderedPartsRoundTripsAndPartsCanBeReplaced() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, null, 1, 1))
        dao.replaceParts(
            "k1",
            listOf(
                part("p1", "k1", 0, "HEADING", "প্রথম হেডিং"),
                part("p2", "k1", 1, "TEXT", "লেখা \$x^2\$"),
                part("p3", "k1", 2, "HEADING", "দ্বিতীয় হেডিং"),
                part("p4", "k1", 3, "TEXT", "আরও লেখা"),
            ),
        )
        assertEquals(listOf("p1", "p2", "p3", "p4"), dao.partsOf("k1").map { it.partId })
        assertEquals("k1", dao.conceptByStimulus("st")!!.conceptId)
        assertNull(dao.conceptByQuestion("q"))

        // replacing with fewer parts, reusing the same positions, must not clash
        dao.replaceParts("k1", listOf(part("n1", "k1", 0, "TEXT", "নতুন"), part("n2", "k1", 1, "HEADING", "নতুন হেডিং")))
        assertEquals(listOf("n1", "n2"), dao.partsOf("k1").map { it.partId })
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun oneConceptPerCardAndStandaloneQuestionUsesQuestionId() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, null, 1, 1))
        dao.insertConcept(TypeCqConceptsEntity("k2", null, "q", null, 1, 1))
        assertEquals("k2", dao.conceptByQuestion("q")!!.conceptId)
        assertNotNull(runCatching { dao.insertConcept(TypeCqConceptsEntity("k3", "st", null, null, 1, 1)) }.exceptionOrNull())
        assertNotNull(runCatching { dao.insertConcept(TypeCqConceptsEntity("k4", null, "q", null, 1, 1)) }.exceptionOrNull())
        assertNotNull("neither stimulus nor question", runCatching { dao.insertConcept(TypeCqConceptsEntity("k5", null, null, null, 1, 1)) }.exceptionOrNull())
        assertNotNull("both stimulus and question", runCatching { dao.insertConcept(TypeCqConceptsEntity("k6", "st", "q", null, 1, 1)) }.exceptionOrNull())
    }

    @Test
    fun deletingACategoryKeepsTheConceptWithoutCategory() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertCategory(category("a", "কঠিন"))
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, "a", 1, 1))
        assertEquals(1, dao.conceptCountInCategory("a"))
        assertEquals(1, dao.deleteCategory("a"))
        assertNull(dao.categoryById("a"))
        val concept = dao.conceptById("k1")
        assertNotNull(concept)
        assertNull(concept!!.categoryId)
    }

    @Test
    fun archivingACategoryKeepsConceptsAndTheirCategory() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertCategory(category("a", "কঠিন"))
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, "a", 1, 1))
        dao.setCategoryArchived("a", 1, 2)
        assertEquals("a", dao.conceptById("k1")!!.categoryId)
        assertEquals("#C62828", dao.categoryById("a")!!.color)
        assertTrue(dao.activeCategories().isEmpty())
    }

    @Test
    fun deletingTheCardDeletesConceptAndParts() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, null, 1, 1))
        dao.insertConcept(TypeCqConceptsEntity("k2", null, "q", null, 1, 1))
        dao.insertParts(listOf(part("p1", "k1", 0, "TEXT", "ক"), part("p2", "k2", 0, "TEXT", "খ")))
        db.useWriterConnection { it.exec("DELETE FROM type_cq_stimuli WHERE stimulus_id='st'") }
        assertNull(dao.conceptById("k1"))
        assertEquals(0, dao.partsOf("k1").size)
        assertNotNull(dao.conceptById("k2"))
        db.useWriterConnection { it.exec("DELETE FROM type_cq_questions WHERE question_id='q'") }
        assertNull(dao.conceptById("k2"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun conceptCategoriesNeverTouchQuestionCategories() = runBlocking {
        db.useWriterConnection { it.exec("INSERT INTO type_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('qc','কঠিন','','','',0,0,1,1)") }
        val dao = db.typeCqConceptDao()
        dao.insertCategory(category("a", "কঠিন"))
        dao.setCategoryArchived("a", 1, 2)
        dao.deleteCategory("a")
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_question_categories WHERE category_id='qc' AND is_archived=0"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_categories"))
        // and a question category delete does not touch concept categories
        dao.insertCategory(category("b", "কঠিন"))
        db.useWriterConnection { it.exec("DELETE FROM type_cq_question_categories WHERE category_id='qc'") }
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_concept_categories WHERE category_id='b'"))
    }

    @Test
    fun checkTriggersRejectBrokenParts() = runBlocking {
        val dao = db.typeCqConceptDao()
        dao.insertConcept(TypeCqConceptsEntity("k1", "st", null, null, 1, 1))
        assertNotNull("unknown part type", runCatching { dao.insertParts(listOf(part("p1", "k1", 0, "VIDEO", "x"))) }.exceptionOrNull())
        assertNotNull("heading without text", runCatching { dao.insertParts(listOf(part("p2", "k1", 0, "HEADING", null))) }.exceptionOrNull())
        assertNotNull("image without image id", runCatching { dao.insertParts(listOf(part("p3", "k1", 0, "IMAGE", null))) }.exceptionOrNull())
        assertEquals(0, dao.partsOf("k1").size)
    }
}
