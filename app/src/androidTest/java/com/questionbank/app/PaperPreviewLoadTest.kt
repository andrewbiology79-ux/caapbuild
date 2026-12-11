package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PaperEditRequest
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.paper.PaperPreviewLoader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step G, on the REAL Room database: what the A4 preview reads from a saved paper. The details of the paper, one
 * card per CQ (stimulus once, ক/খ/গ/ঘ in order with their marks), the card marks of the editor, a saved paper-only edit, a paper
 * that is gone, and a deleted paper. The preview only reads: loading changes nothing.
 */
@RunWith(AndroidJUnit4::class)
class PaperPreviewLoadTest {
    private val dbName = "paper_preview_load_test.db"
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
        NewPaperRequest("মডেল টেস্ট", PaperRepository.DEFAULT_CATEGORY_ID, "রসায়ন", "২ ঘণ্টা ৩০ মিনিট", "দ্রষ্টব্য লেখা", 50.0)

    private fun create(cards: List<SelectedQuestionRef>) = runBlocking { repo.createPaperWithQuestions(request(), cards) }
    private fun items(paperId: String) = runBlocking { repo.observeItems(paperId).first() }
    private fun load(paperId: String) = runBlocking { PaperPreviewLoader.load(repo, paperId) }

    @Test fun thePreviewHoldsTheDetailsOfThePaper() {
        val paperId = create(emptyList())
        val preview = load(paperId)
        assertNotNull(preview)
        val header = preview!!.header
        assertEquals("মডেল টেস্ট", header.title)
        assertEquals("রসায়ন", header.subjectLine)
        assertEquals("২ ঘণ্টা ৩০ মিনিট", header.durationText)
        assertEquals("দ্রষ্টব্য লেখা", header.noteText)
        assertEquals(50.0, header.declaredTotal!!, 0.0)
        assertTrue(preview.cards.isEmpty())
    }

    @Test fun aCardIsOneQuestionWithTheStimulusOnceAndThePartsInOrder() {
        val paperId = create(listOf(card()))
        val loaded = load(paperId)!!.cards.single()
        // stimulus once, then ক খ গ ঘ - not in the order they were inserted into the bank
        assertEquals("একটি উদ্দীপক", loaded.card.stimulus)
        assertEquals(listOf("ক", "খ", "গ", "ঘ"), loaded.card.parts.map { it.label })
        assertEquals(listOf("ক প্রশ্ন", "খ প্রশ্ন", "গ প্রশ্ন", "ঘ প্রশ্ন"), loaded.card.parts.map { it.text })
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), loaded.card.parts.map { it.marks })
        assertEquals(10.0, loaded.card.marks, 0.0001)
        assertNull(loaded.card.questionOverride)
        assertTrue(loaded.stimulusImages.isEmpty())
        // the parts add up to the card: the preview prints each part's marks
        assertTrue(PaperPreviewRules.showPartMarks(loaded.card))
    }

    @Test fun cardsAreLoadedInThePaperOrder() {
        val paperId = create(listOf(single(), card()))
        val cards = load(paperId)!!.cards.map { it.card }
        assertEquals(items(paperId).map { it.itemId }, cards.map { it.itemId })
        assertEquals(5.0, cards[0].marks, 0.0001)
        assertEquals(10.0, cards[1].marks, 0.0001)
        assertEquals(15.0, PaperPreviewRules.totalMarks(cards), 0.0001)
    }

    @Test fun aSingleQuestionWithoutAStimulusHasNoStimulusText() {
        val paperId = create(listOf(single()))
        val loaded = load(paperId)!!.cards.single()
        assertEquals("", loaded.card.stimulus)
        assertEquals(1, loaded.card.parts.size)
        assertEquals("একক প্রশ্ন", loaded.card.parts.single().text)
    }

    @Test fun marksTypedInTheEditorAreWhatThePreviewCounts() {
        val paperId = create(listOf(card()))
        val itemId = items(paperId).single().itemId
        saveEdit(paperId, listOf(itemId), marks = mapOf(itemId to 12.0))
        val loaded = load(paperId)!!.cards.single()
        assertEquals(12.0, loaded.card.marks, 0.0001)
        // the parts still add up to 10, so their own marks are not printed any more: the card total is
        assertFalse(PaperPreviewRules.showPartMarks(loaded.card))
    }

    @Test fun aSavedPaperOnlyEditIsWhatThePreviewPrints() {
        val paperId = create(listOf(card()))
        val itemId = items(paperId).single().itemId
        saveEdit(
            paperId,
            listOf(itemId),
            overrides = mapOf(itemId to EditorOverride("শুধু এই প্রশ্নপত্রের প্রশ্ন", "নতুন উদ্দীপক", "উত্তর", null)),
        )
        val loaded = load(paperId)!!.cards.single()
        assertEquals("নতুন উদ্দীপক", loaded.card.stimulus)
        assertEquals("শুধু এই প্রশ্নপত্রের প্রশ্ন", loaded.card.questionOverride)
        assertFalse(PaperPreviewRules.showPartMarks(loaded.card))
        // the bank's own stimulus is not changed by it
        assertEquals("একটি উদ্দীপক", runBlocking { db.useReaderConnection { it.scalarText("SELECT stimulus_text FROM type_cq_stimuli WHERE stimulus_id = 'st1'") } })
    }

    @Test fun editedDetailsShowInThePreview() {
        val paperId = create(listOf(single()))
        val itemId = items(paperId).single().itemId
        saveEdit(paperId, listOf(itemId), title = "নতুন শিরোনাম", subject = "পদার্থ", duration = "১ ঘণ্টা", note = "নতুন নোট", total = null)
        val header = load(paperId)!!.header
        assertEquals("নতুন শিরোনাম", header.title)
        assertEquals("পদার্থ", header.subjectLine)
        assertEquals("১ ঘণ্টা", header.durationText)
        assertEquals("নতুন নোট", header.noteText)
        assertNull(header.declaredTotal)
        assertEquals("", PaperPreviewRules.fullMarksLine(header))
    }

    @Test fun aPaperThatDoesNotExistGivesNothing() {
        assertNull(load("paper_does_not_exist"))
    }

    @Test fun aDeletedPaperIsGoneFromThePreviewAndTheBankIsUntouched() {
        val paperId = create(listOf(card()))
        assertNotNull(load(paperId))
        assertEquals(1, runBlocking { repo.deletePapersByIds(listOf(paperId)) })
        assertNull(load(paperId))
        assertEquals(4L, runBlocking { db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM type_cq_questions WHERE stimulus_id = 'st1'") } })
    }

    @Test fun loadingChangesNothing() {
        val paperId = create(listOf(single(), card()))
        val before = items(paperId)
        load(paperId)
        load(paperId)
        assertEquals(before, items(paperId))
    }

    private fun saveEdit(
        paperId: String,
        kept: List<String>,
        marks: Map<String, Double?> = emptyMap(),
        overrides: Map<String, EditorOverride> = emptyMap(),
        title: String = "মডেল টেস্ট",
        subject: String = "রসায়ন",
        duration: String = "২ ঘণ্টা ৩০ মিনিট",
        note: String = "দ্রষ্টব্য লেখা",
        total: Double? = 50.0,
    ) {
        val request = PaperEditRequest(
            title = title,
            subjectLine = subject,
            durationText = duration,
            noteText = note,
            totalMarks = total,
            keptItemIds = kept,
            removedItemIds = emptySet(),
            marksByItem = marks,
            overridesByItem = overrides,
        )
        assertTrue(runBlocking { repo.savePaperEdits(paperId, request) })
    }
}
