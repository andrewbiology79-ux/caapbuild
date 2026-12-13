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
import com.questionbank.app.domain.paper.PaperEditorDraft
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.repository.MissingQuestionException
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.media.ImagePipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step F part 2, on the REAL Room database: adding the selected CQ cards to an EXISTING paper (the editor's
 * "+ N টি নির্বাচিত প্রশ্ন যোগ করো"). One card = one item, added at the end of the first section in the picked order; a card deleted
 * meanwhile stops everything; a paper that is gone adds nothing; and the editor's draft can save the paper with the added cards.
 */
@RunWith(AndroidJUnit4::class)
class PaperAddCardsTest {
    private val dbName = "paper_add_cards_test.db"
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
    private fun request() =
        NewPaperRequest("মডেল টেস্ট", PaperRepository.DEFAULT_CATEGORY_ID, "বিষয়", "২ ঘণ্টা", "দ্রষ্টব্য", 50.0)

    private fun create(cards: List<SelectedQuestionRef>) = runBlocking { repo.createPaperWithQuestions(request(), cards) }
    private fun add(paperId: String, cards: List<SelectedQuestionRef>) = runBlocking { repo.addCardsToPaper(paperId, cards) }
    private fun items(paperId: String) = runBlocking { repo.observeItems(paperId).first() }
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    @Test fun addedCardsGoToTheEndInThePickedOrderAndOldItemsStayAsTheyAre() {
        val paperId = create(listOf(single()))
        val before = items(paperId).single()
        val newIds = add(paperId, listOf(card()))
        assertEquals(1, newIds.size)
        val rows = items(paperId)
        assertEquals(2, rows.size)
        // the old item is untouched
        assertEquals(before, rows[0])
        // the new one is the full card: stimulus once, four parts, marks summed, anchor = first part (ক)
        val added = rows[1]
        assertEquals(newIds.single(), added.itemId)
        assertEquals("qA", added.typeCqQuestionId)
        assertEquals(4, PaperSnapshotCodec.partCount(added.snapshotJson))
        assertEquals(10.0, PaperSnapshotCodec.marks(added.snapshotJson), 0.0001)
        assertEquals(listOf(0L, 1L), rows.map { it.sortOrder })
        // same (only) section as the first item
        assertEquals(rows[0].sectionId, added.sectionId)
    }

    @Test fun severalCardsKeepThePickedOrder() {
        val paperId = create(emptyList())
        val newIds = add(paperId, listOf(single(), card()))
        assertEquals(2, newIds.size)
        val rows = items(paperId)
        assertEquals(newIds, rows.map { it.itemId })
        assertEquals("qSingle", rows[0].typeCqQuestionId)
        assertEquals("qA", rows[1].typeCqQuestionId)
        assertEquals(listOf(0L, 1L), rows.map { it.sortOrder })
    }

    @Test fun theSameCardTwiceIsAddedOnce() {
        val paperId = create(emptyList())
        assertEquals(1, add(paperId, listOf(card(), card())).size)
        assertEquals(1, items(paperId).size)
    }

    @Test fun aCardAlreadyInThePaperCanBeAddedAgainAsAnotherItem() {
        val paperId = create(listOf(card()))
        assertEquals(1, add(paperId, listOf(card())).size)
        assertEquals(2, items(paperId).size)
    }

    @Test fun aDeletedCardStopsEverythingAndNothingIsAdded() {
        val paperId = create(listOf(single()))
        val ghost = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-ghost")
        try {
            add(paperId, listOf(card(), ghost))
            fail("expected MissingQuestionException")
        } catch (expected: MissingQuestionException) {
            // fine
        }
        assertEquals(1, items(paperId).size)
        assertEquals(1L, count("SELECT COUNT(*) FROM paper_question_items"))
    }

    @Test fun nothingToAddOrAPaperThatIsGoneAddsNothing() {
        val paperId = create(emptyList())
        assertTrue(add(paperId, emptyList()).isEmpty())
        assertTrue(add("paper_does_not_exist", listOf(card())).isEmpty())
        assertEquals(0L, count("SELECT COUNT(*) FROM paper_question_items"))
    }

    @Test fun theEditorDraftSavesThePaperTogetherWithTheAddedCards() {
        val paperId = create(listOf(single()))
        val paper = runBlocking { repo.loadPaper(paperId) }!!
        val firstRows = items(paperId)
        // the editor opens with the one saved card
        var draft = PaperEditorDraft.open(
            paperId,
            PaperEditorDraft.infoOf(paper.title, paper.subjectLine, paper.durationText, paper.noteText, paper.totalMarks),
            firstRows.map { Triple(it.itemId, it.sectionId, PaperSnapshotCodec.marks(it.snapshotJson)) },
        )
        assertTrue(!draft.isDirty())
        // a card is added from the collection (written at once), then the draft takes it over as saved
        val newIds = add(paperId, listOf(card()))
        val addedRow = items(paperId).first { it.itemId == newIds.single() }
        val addedMarks = PaperSnapshotCodec.marks(addedRow.snapshotJson)
        draft = draft.withAddedCards(listOf(PaperEditorDraft.cardOf(addedRow.itemId, addedRow.sectionId, addedMarks)), mapOf(addedRow.itemId to addedMarks))
        assertTrue("adding alone is not an unsaved change", !draft.isDirty())
        // one more change in the draft: the new card moves up, and its marks are typed
        draft = draft.moved(addedRow.itemId, -1).withMarksText(addedRow.itemId, "১২")
        assertTrue(draft.isDirty())
        val request = draft.toRequest()
        assertNotNull(request)
        assertTrue(runBlocking { repo.savePaperEdits(paperId, request!!) })
        val rows = items(paperId)
        assertEquals(listOf(addedRow.itemId, firstRows.single().itemId), rows.map { it.itemId })
        assertEquals(12.0, rows[0].marksOverride!!, 0.0001)
    }
}
