package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Step C1-খ: subject and card deletes remove concepts, parts and concept drafts, and report the concept pictures. */
@RunWith(AndroidJUnit4::class)
class ConceptDeleteCascadeTest {
    private val dbName = "concept_delete_cascade_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        seedConceptCards(db)
        runBlocking {
            for ((repo, scope) in listOf(type to CqScopeSpec.TYPE, chapter to CqScopeSpec.CHAPTER)) {
                for (key in listOf("s-st", "q-q")) {
                    val part = ConceptPart(ConceptPartKind.IMAGE, imageId = "img")
                    assertTrue(repo.save(key, listOf(part), null) is ConceptSaveResult.Saved)
                    db.useWriterConnection {
                        it.exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", scope.conceptDraftKey(key))
                    }
                }
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun assertScopeEmpty(p: String) {
        assertEquals(0L, count("SELECT COUNT(*) FROM ${p}_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM ${p}_concept_parts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM app_metadata WHERE key LIKE 'draft:$p:concept:%'"))
    }

    private fun assertScopeUntouched(p: String) {
        assertEquals(2L, count("SELECT COUNT(*) FROM ${p}_concepts"))
        assertEquals(2L, count("SELECT COUNT(*) FROM app_metadata WHERE key LIKE 'draft:$p:concept:%'"))
    }

    @Test
    fun typeSubjectDelete() = runBlocking {
        val deleted = db.typeCqSubjectDao().deleteWithContents(listOf("s"))
        assertEquals(listOf("img"), deleted.imageIds)
        assertScopeEmpty("type_cq")
        assertScopeUntouched("chapter_cq")
    }

    @Test
    fun chapterSubjectDelete() = runBlocking {
        val deleted = db.chapterCqDataDao().deleteSubjectsWithContents(listOf("s"))
        assertEquals(listOf("img"), deleted.imageIds)
        assertScopeEmpty("chapter_cq")
        assertScopeUntouched("type_cq")
    }

    @Test
    fun chapterCardDelete() = runBlocking {
        val dao = db.chapterCqDataDao()
        assertEquals(listOf("img"), dao.imageIdsForQuestionGroupsInChapter("c", listOf("q"), emptyList()))
        assertEquals(listOf("img"), dao.imageIdsForQuestionGroupsInChapter("c", emptyList(), listOf("st")))
        assertTrue(dao.deleteQuestionGroupsInChapter("c", listOf("q"), listOf("st")))
        assertScopeEmpty("chapter_cq")
        assertScopeUntouched("type_cq")
    }

    @Test
    fun typeCardDeleteTakesItsConcept() = runBlocking {
        val dao = db.typeCqQuestionDao()
        assertTrue(dao.deleteGroup("t", null, listOf("q")))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertTrue(dao.deleteGroup("t", "st", listOf("child")))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }
}
