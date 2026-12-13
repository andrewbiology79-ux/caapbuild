package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.data.repository.PaperSnapshotCodec
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.repository.MissingQuestionException
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.media.ImagePipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-11-30, step E, on the REAL Room database: the new-paper form's save. One selected CQ card = one paper item holding the
 * stimulus and every part (ক/খ/গ/ঘ, in that order, marks summed); the picked order is kept; a card deleted meanwhile stops the whole
 * creation (no half-made paper); an empty paper and the form's metadata are stored.
 */
@RunWith(AndroidJUnit4::class)
class PaperCreateFromSelectionTest {
    private val dbName = "paper_create_from_selection_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: PaperRepositoryImpl
    private var tick = 1_000L

    private val insertStimulusQuestion =
        "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, " +
            "subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES(?, (SELECT COALESCE(MAX(fts_id), 0) + 1 FROM type_cq_questions), 'st1', 't1', 'qt1', ?, ?, ?, ?, NULL, ?, 1, 1)"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao()) { db.forceFullSync() }
        repo = PaperRepositoryImpl(
            dao = db.sharedDataDao(),
            typeDao = db.typeCqQuestionDao(),
            chapterDao = db.chapterCqDataDao(),
            imagePipeline = pipeline,
            beforeWrite = { db.forceFullSync() },
            clock = { tick++ },
        )
        runBlocking {
            pipeline.runStartupRecovery()
            db.useWriterConnection {
                it.seedHierarchy()
                it.exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, reference_text, created_at, updated_at) VALUES('st1','t1','একটি উদ্দীপক','তথ্য',1,1)")
                // inserted out of order on purpose: গ, ক, ঘ, খ
                it.exec(insertStimulusQuestion, "qC", "গ", 3.0, "গ প্রশ্ন", "", 1)
                it.exec(insertStimulusQuestion, "qA", "ক", 1.0, "ক প্রশ্ন", "", 2)
                it.exec(insertStimulusQuestion, "qD", "ঘ", 4.0, "ঘ প্রশ্ন", "", 3)
                it.exec(insertStimulusQuestion, "qB", "খ", 2.0, "খ প্রশ্ন", "", 4)
                it.exec(TestDb.INSERT_SOLUTION, "sol_a", "qA", 0, "ক সমাধান")
                it.exec(TestDb.INSERT_SOLUTION, "sol_c", "qC", 0, "গ সমাধান")
                // a single question without a stimulus
                it.exec(TestDb.INSERT_QUESTION, "qSingle", "t2", "ক", 5.0, "একক প্রশ্ন", "উত্তর", 9)
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun card() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-st1")
    private fun single() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-qSingle")
    private fun request(categoryId: String = PaperRepository.DEFAULT_CATEGORY_ID, total: Double? = 50.0) =
        NewPaperRequest("মডেল টেস্ট", categoryId, "বিষয়: পদার্থ", "২ ঘণ্টা ৩০ মিনিট", "দ্রষ্টব্য", total)

    private fun create(request: NewPaperRequest, cards: List<SelectedQuestionRef>) = runBlocking { repo.createPaperWithQuestions(request, cards) }
    private fun items(paperId: String) = runBlocking { repo.observeItems(paperId).first() }
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    @Test fun oneCardBecomesOneItemWithAllPartsInOrderAndSummedMarks() {
        val paperId = create(request(total = 10.0), listOf(card()))
        val rows = items(paperId)
        assertEquals(1, rows.size)
        val item = rows.single()
        val json = JSONObject(item.snapshotJson)
        assertEquals(2, json.getInt("schemaVersion"))
        assertEquals("একটি উদ্দীপক", json.getString("stimulus"))
        assertEquals(10.0, PaperSnapshotCodec.marks(item.snapshotJson), 0.0001)
        assertEquals(4, PaperSnapshotCodec.partCount(item.snapshotJson))
        val parts = json.getJSONArray("parts")
        assertEquals(listOf("ক", "খ", "গ", "ঘ"), (0 until 4).map { parts.getJSONObject(it).getString("label") })
        // the anchor is the first part (ক); the other parts live only in the snapshot
        assertEquals("qA", item.typeCqQuestionId)
        assertNull(item.chapterCqQuestionId)
        assertTrue(PaperSnapshotCodec.title(item.snapshotJson).startsWith("ক) ক প্রশ্ন"))
        assertTrue(PaperSnapshotCodec.solutionPreview(item.snapshotJson).contains("সমাধান ক) ক সমাধান"))
        assertTrue(PaperSnapshotCodec.solutionPreview(item.snapshotJson).contains("সমাধান গ) গ সমাধান"))
    }

    @Test fun totalMarksOfTheSelectedCardsIsTheSumOfTheirParts() {
        assertEquals(10.0, runBlocking { repo.totalMarksOfCards(listOf(card())) }, 0.0001)
        // a card picked twice counts once; an empty selection and a card that does not exist count 0
        assertEquals(10.0, runBlocking { repo.totalMarksOfCards(listOf(card(), card())) }, 0.0001)
        assertEquals(0.0, runBlocking { repo.totalMarksOfCards(emptyList()) }, 0.0001)
        assertEquals(0.0, runBlocking { repo.totalMarksOfCards(listOf(SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-gone"))) }, 0.0001)
    }

    @Test fun marksOfTheCardAddUpSoThePaperValidates() {
        val paperId = create(request(total = 10.0), listOf(card()))
        val validation = runBlocking { repo.validatePaper(paperId) }
        assertTrue(validation.issues.toString(), validation.valid)
        assertEquals(1, validation.itemCount)
        assertEquals(10.0, validation.calculatedMarks, 0.0001)
    }

    @Test fun singleQuestionWithoutStimulusIsOneItemAndThePickedOrderIsKept() {
        val paperId = create(request(), listOf(single(), card()))
        val rows = items(paperId)
        assertEquals(2, rows.size)
        assertEquals("qSingle", rows[0].typeCqQuestionId)
        assertEquals(1, PaperSnapshotCodec.partCount(rows[0].snapshotJson))
        assertEquals("qA", rows[1].typeCqQuestionId)
        assertEquals(listOf(0L, 1L), rows.map { it.sortOrder })
        // every item sits in the one default section
        val sections = runBlocking { repo.observeSections(paperId).first() }
        assertEquals(1, sections.size)
        assertEquals(setOf(sections.single().sectionId), rows.map { it.sectionId }.toSet())
    }

    @Test fun theFormsBoxesAreStoredAndTheShortNameIsNumbered() {
        val model = runBlocking { repo.createCategory("মডেল টেস্ট") }
        val first = create(request(model), emptyList())
        val second = create(request(model, total = null), emptyList())
        val paper = runBlocking { repo.loadPaper(first) }!!
        assertEquals("মডেল টেস্ট", paper.title)
        assertEquals("বিষয়: পদার্থ", paper.subjectLine)
        assertEquals("২ ঘণ্টা ৩০ মিনিট", paper.durationText)
        assertEquals("দ্রষ্টব্য", paper.noteText)
        assertEquals(50.0, paper.totalMarks!!, 0.0)
        assertEquals("মডেল টেস্ট-১", paper.shortName)
        assertEquals("মডেল টেস্ট-২", runBlocking { repo.loadPaper(second) }!!.shortName)
        assertNull(runBlocking { repo.loadPaper(second) }!!.totalMarks)
        assertEquals(0, items(first).size)
    }

    @Test fun aDeletedCardStopsTheWholeCreationAndLeavesNothingBehind() {
        val ghost = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-ghost")
        try {
            create(request(), listOf(card(), ghost))
            fail("expected MissingQuestionException")
        } catch (expected: MissingQuestionException) {
            // fine
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM papers"))
        assertEquals(0L, count("SELECT COUNT(*) FROM paper_question_items"))
        assertEquals(0L, count("SELECT COUNT(*) FROM paper_sections"))
    }

    @Test fun aWrongCategoryOrBlankTitleIsRefusedBeforeAnythingIsWritten() {
        try {
            create(request(categoryId = "no_such_category"), listOf(card()))
            fail("expected an exception")
        } catch (expected: IllegalArgumentException) {
            assertNotNull(expected.message)
        }
        try {
            create(request().copy(title = "   "), listOf(card()))
            fail("expected an exception")
        } catch (expected: IllegalArgumentException) {
            assertNotNull(expected.message)
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM papers"))
    }

    @Test fun theSameCardPickedTwiceIsAddedOnce() {
        val paperId = create(request(), listOf(card(), card()))
        assertEquals(1, items(paperId).size)
    }
}
