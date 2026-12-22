package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plan T5: the topic's / chapter's own concept in the all-concepts page and in the Profile concept window. */
@RunWith(AndroidJUnit4::class)
class ContainerConceptPageTest {
    private val dbName = "container_concept_page_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository

    private class Side(val repo: ConceptRepository, val key: String, val container: String, val path: String)

    private fun sides() = listOf(
        Side(type, "t-t", "t", "বিষয় › অধ্যায় › টপিক"),
        Side(chapter, "c-c", "c", "বিষয় › অধ্যায়"),
    )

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

    private suspend fun ConceptRepository.put(key: String) =
        assertTrue(save(key, listOf(ConceptPart(ConceptPartKind.TEXT, "ক")), null) is ConceptSaveResult.Saved)

    @Test
    fun aContainerWithOnlyItsOwnConceptIsListed() = runBlocking {
        for (s in sides()) {
            s.repo.put(s.key)
            assertEquals(listOf(s.key), s.repo.observePage(s.container).first().map { it.groupKey })
            val row = s.repo.observeLevel(null, null, null).first().single()
            assertEquals(s.key, row.groupKey)
            assertEquals(s.container, row.containerId)
            assertEquals("s", row.subjectId)
            assertEquals(s.path, row.containerTitle)
        }
    }

    @Test
    fun itComesAboveTheCardsAtEveryLevel() = runBlocking {
        for (s in sides()) {
            s.repo.put("q-q")
            s.repo.put(s.key)
            val expected = listOf(s.key, "q-q")
            assertEquals(expected, s.repo.observePage(s.container).first().map { it.groupKey })
            for (rows in listOf(s.repo.observeLevel(null, null, null), s.repo.observeLevel("s", null, null), s.repo.observeLevel("s", "c", null))) {
                assertEquals(expected, rows.first().map { it.groupKey })
            }
            assertTrue(s.repo.observeLevel("none", null, null).first().isEmpty())
        }
    }
}
