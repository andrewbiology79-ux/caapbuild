package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.domain.concept.ConceptEditorDraft
import com.questionbank.app.domain.concept.ConceptEditorDraftCodec
import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.editor.EditorMode
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.EditResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plan T3: deleting a topic, chapter or subject leaves no concept, concept draft or unreported picture. */
@RunWith(AndroidJUnit4::class)
class ContainerConceptDeleteTest {
    private val dbName = "container_concept_delete_test.db"
    private lateinit var db: QuestionBankDatabase
    private val cleaned = ArrayList<String>()

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun typeRepo() = TypeCqHierarchyRepositoryImpl(
        db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao(),
        cleanupImages = { ids -> cleaned += ids; ids.size },
    )

    private fun chapterRepo() = ChapterCqRepositoryImpl(
        db.chapterCqDataDao(),
        withCascadeMediaJournal = { collect, commit ->
            cleaned += collect()
            commit() to 0
        },
    )

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private suspend fun saveConcept(type: Boolean) {
        val repo = if (type) ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        else ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        val key = if (type) "t-t" else "c-c"
        assertTrue(repo.save(key, listOf(ConceptPart(ConceptPartKind.IMAGE, imageId = "img")), null) is ConceptSaveResult.Saved)
        val draft = ConceptEditorDraft(key, null, EditorMode.MINIMUM, listOf(ConceptEditorPart("k", ConceptPartKind.IMAGE, imageId = "draft-img")), null)
        val scope = if (type) "type_cq" else "chapter_cq"
        db.sharedDataDao().putMetadata(AppMetadataEntity("draft:$scope:concept:$key", ConceptEditorDraftCodec.encode(draft), 1L))
    }

    private suspend fun removeCards(scope: String) {
        db.useWriterConnection {
            it.exec("DELETE FROM ${scope}_questions")
            it.exec("DELETE FROM ${scope}_stimuli")
        }
    }

    private fun assertNothingLeft(prefix: String) {
        assertEquals(0L, count("SELECT COUNT(*) FROM ${prefix}_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM ${prefix}_concept_parts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM app_metadata WHERE \"key\" LIKE 'draft:%:concept:%'"))
        assertTrue(cleaned.containsAll(listOf("img", "draft-img")))
    }

    @Test
    fun emptyTopicTakesItsConceptAlong() = runBlocking {
        removeCards("type_cq")
        saveConcept(type = true)
        assertTrue(typeRepo().topicHasConcept("t"))
        assertEquals(EditResult.Done, typeRepo().deleteTopic("t"))
        assertNothingLeft("type_cq_topic")
    }

    @Test
    fun emptyChapterTakesItsConceptAlong() = runBlocking {
        removeCards("chapter_cq")
        saveConcept(type = false)
        assertTrue(chapterRepo().chapterHasConcept("c"))
        assertEquals(EditResult.Done, chapterRepo().deleteChapterItem("c"))
        assertNothingLeft("chapter_cq_chapter")
    }

    @Test
    fun typeSubjectCascade() = runBlocking {
        saveConcept(type = true)
        assertTrue(typeRepo().deleteSubjectsWithContents(listOf("s")) is CascadeDeleteResult.Done)
        assertNothingLeft("type_cq_topic")
    }

    @Test
    fun chapterSubjectCascade() = runBlocking {
        saveConcept(type = false)
        assertTrue(chapterRepo().deleteSubjectsWithContents(listOf("s")) is CascadeDeleteResult.Done)
        assertNothingLeft("chapter_cq_chapter")
    }
}
