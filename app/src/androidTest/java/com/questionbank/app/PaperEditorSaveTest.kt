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
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PaperEditRequest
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step F (part 1), on the REAL Room database: the editor's one-transaction save (details, removed cards, changed
 * marks, paper-only edits, new order), the refusal when the paper changed elsewhere, and the "used before" lookup that also finds
 * a card by a part that is not its first one.
 */
@RunWith(AndroidJUnit4::class)
class PaperEditorSaveTest {
    private val dbName = "paper_editor_save_test.db"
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

    private fun card() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-st1")
    private fun single() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-qSingle")
    private fun request(total: Double? = 50.0) =
        NewPaperRequest("মডেল টেস্ট", PaperRepository.DEFAULT_CATEGORY_ID, "বিষয়", "২ ঘণ্টা", "দ্রষ্টব্য", total)

    private fun create(vararg cards: SelectedQuestionRef) = runBlocking { repo.createPaperWithQuestions(request(), cards.toList()) }
    private fun items(paperId: String) = runBlocking { repo.observeItems(paperId).first() }
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun edit(
        keep: List<String>,
        removed: Set<String> = emptySet(),
        title: String = "নতুন নাম",
        total: Double? = 15.0,
        marks: Map<String, Double?> = emptyMap(),
        overrides: Map<String, EditorOverride> = emptyMap(),
    ) = PaperEditRequest(title, "নতুন বিষয়", "৩ ঘণ্টা", "নতুন নোট", total, keep, removed, marks, overrides)

    private fun save(paperId: String, request: PaperEditRequest) = runBlocking { repo.savePaperEdits(paperId, request) }

    @Test fun oneSaveChangesTheOrderMarksOverrideAndDetails() {
        val paperId = create(single(), card())
        val (first, second) = items(paperId)
        val override = EditorOverride("শুধু এই প্রশ্নপত্রের প্রশ্ন", null, null, null)
        assertTrue(save(paperId, edit(listOf(second.itemId, first.itemId), marks = mapOf(first.itemId to 7.5), overrides = mapOf(second.itemId to override))))

        val rows = items(paperId)
        assertEquals(listOf(second.itemId, first.itemId), rows.map { it.itemId })
        assertEquals(listOf(0L, 1L), rows.map { it.sortOrder })
        assertEquals(7.5, rows.single { it.itemId == first.itemId }.marksOverride!!, 0.0)
        assertNull(rows.single { it.itemId == second.itemId }.marksOverride)
        assertEquals("শুধু এই প্রশ্নপত্রের প্রশ্ন", runBlocking { repo.loadItemOverride(second.itemId) }!!.questionTextOverride)

        val paper = runBlocking { repo.loadPaper(paperId) }!!
        assertEquals("নতুন নাম", paper.title)
        assertEquals("নতুন বিষয়", paper.subjectLine)
        assertEquals("৩ ঘণ্টা", paper.durationText)
        assertEquals("নতুন নোট", paper.noteText)
        assertEquals(15.0, paper.totalMarks!!, 0.0)
    }

    @Test fun theBankQuestionIsNeverChangedByAPaperOnlyEdit() {
        val paperId = create(card())
        val item = items(paperId).single()
        save(paperId, edit(listOf(item.itemId), overrides = mapOf(item.itemId to EditorOverride("বদলানো", "বদলানো উদ্দীপক", "উ", null))))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_questions WHERE question_id = 'qA' AND question_text = 'ক প্রশ্ন'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_stimuli WHERE stimulus_id = 'st1' AND stimulus_text = 'একটি উদ্দীপক'"))
    }

    @Test fun aRemovedCardIsGoneAndTheRestKeepAContinuousOrder() {
        val paperId = create(single(), card())
        val (first, second) = items(paperId)
        assertTrue(save(paperId, edit(listOf(second.itemId), removed = setOf(first.itemId))))
        val rows = items(paperId)
        assertEquals(listOf(second.itemId), rows.map { it.itemId })
        assertEquals(listOf(0L), rows.map { it.sortOrder })
        assertEquals(0L, count("SELECT COUNT(*) FROM paper_question_items WHERE item_id = '${first.itemId}'"))
        // the question bank is untouched
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_questions WHERE question_id = 'qSingle'"))
    }

    @Test fun removingEveryCardLeavesAnEmptyPaper() {
        val paperId = create(single())
        val only = items(paperId).single()
        assertTrue(save(paperId, edit(emptyList(), removed = setOf(only.itemId))))
        assertEquals(0, items(paperId).size)
        assertNotNull(runBlocking { repo.loadPaper(paperId) })
    }

    @Test fun anEditThatNoLongerMatchesThePaperWritesNothing() {
        val paperId = create(single(), card())
        val (first, second) = items(paperId)
        // a card is missing from both lists (it was added elsewhere meanwhile)
        assertFalse(save(paperId, edit(listOf(first.itemId), title = "অন্য")))
        // an unknown card id
        assertFalse(save(paperId, edit(listOf(first.itemId, second.itemId, "ghost"), title = "অন্য")))
        // a card both kept and removed
        assertFalse(save(paperId, edit(listOf(first.itemId, second.itemId), removed = setOf(first.itemId), title = "অন্য")))
        // a card listed twice
        assertFalse(save(paperId, edit(listOf(first.itemId, first.itemId, second.itemId), title = "অন্য")))
        assertEquals("মডেল টেস্ট", runBlocking { repo.loadPaper(paperId) }!!.title)
        assertEquals(listOf(first.itemId, second.itemId), items(paperId).map { it.itemId })
    }

    @Test fun badValuesAreRefusedAndNothingIsWritten() {
        val paperId = create(single())
        val item = items(paperId).single()
        assertFalse(save(paperId, edit(listOf(item.itemId), title = "  ")))
        assertFalse(save(paperId, edit(listOf(item.itemId), marks = mapOf(item.itemId to -1.0))))
        assertFalse(save(paperId, edit(listOf(item.itemId), marks = mapOf(item.itemId to Double.NaN))))
        assertFalse(save(paperId, edit(listOf(item.itemId), total = -5.0)))
        assertFalse(save(paperId, edit(listOf(item.itemId), marks = mapOf("ghost" to 1.0))))
        assertFalse(save("no_such_paper", edit(listOf(item.itemId))))
        assertEquals("মডেল টেস্ট", runBlocking { repo.loadPaper(paperId) }!!.title)
        assertNull(items(paperId).single().marksOverride)
    }

    @Test fun anEmptyTotalIsStoredAsNoDeclaredTotal() {
        val paperId = create(single())
        val item = items(paperId).single()
        assertTrue(save(paperId, edit(listOf(item.itemId), total = null)))
        assertNull(runBlocking { repo.loadPaper(paperId) }!!.totalMarks)
    }

    @Test fun aMarksMismatchDoesNotStopTheSave() {
        val paperId = create(single())
        val item = items(paperId).single()
        // declared 15, the card now counts 2: only a warning in the editor, the save works
        assertTrue(save(paperId, edit(listOf(item.itemId), total = 15.0, marks = mapOf(item.itemId to 2.0))))
        assertEquals(2.0, items(paperId).single().marksOverride!!, 0.0)
    }

    @Test fun aCardIsFoundByAnyOfItsPartsNotOnlyTheFirst() {
        val paperId = create(card())
        // qA is the anchor; qB, qC, qD live only in the snapshot
        for (id in listOf("qA", "qB", "qC", "qD")) {
            val uses = runBlocking { repo.loadPaperUsesOfQuestions(listOf(id)) }
            assertEquals("part $id", listOf(paperId), uses.map { it.paperId })
        }
        assertTrue(runBlocking { repo.loadPaperUsesOfQuestions(listOf("qSingle")) }.isEmpty())
        assertTrue(runBlocking { repo.loadPaperUsesOfQuestions(listOf("nobody", "")) }.isEmpty())
        assertTrue(runBlocking { repo.loadPaperUsesOfQuestions(emptyList()) }.isEmpty())
    }

    @Test fun aPaperUsingTwoPartsOfACardIsListedOnce() {
        val paperId = create(card())
        val uses = runBlocking { repo.loadPaperUsesOfQuestions(listOf("qA", "qC")) }
        assertEquals(listOf(paperId), uses.map { it.paperId })
    }

    @Test fun twoPapersUsingTheSameCardBothShowUp() {
        val a = create(card())
        val b = create(card(), single())
        val uses = runBlocking { repo.loadPaperUsesOfQuestions(listOf("qB")) }
        assertEquals(setOf(a, b), uses.map { it.paperId }.toSet())
        assertEquals(2, uses.size)
    }

    @Test fun aRemovedCardNoLongerCountsAsUsed() {
        val paperId = create(card())
        val item = items(paperId).single()
        assertTrue(save(paperId, edit(emptyList(), removed = setOf(item.itemId))))
        assertTrue(runBlocking { repo.loadPaperUsesOfQuestions(listOf("qA", "qB", "qC", "qD")) }.isEmpty())
    }

    @Test fun questionIdsListEveryPartOfACard() {
        val paperId = create(card(), single())
        val (cardItem, singleItem) = items(paperId)
        assertEquals(setOf("qA", "qB", "qC", "qD"), PaperSnapshotCodec.questionIds(cardItem.snapshotJson).toSet())
        assertEquals(listOf("qSingle"), PaperSnapshotCodec.questionIds(singleItem.snapshotJson))
    }
}
