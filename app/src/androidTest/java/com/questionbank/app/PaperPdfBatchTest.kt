package com.questionbank.app

import android.content.Context
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBatchEntry
import com.questionbank.app.domain.paper.PdfBatchOutcome
import com.questionbank.app.domain.paper.PdfBatchRules
import com.questionbank.app.domain.paper.PdfBatchTarget
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.paper.CreateViewModel
import com.questionbank.app.ui.paper.PaperPdfSaver
import com.questionbank.app.ui.paper.PdfBatchUiState
import com.questionbank.app.ui.paper.PdfSaveResult
import com.questionbank.app.ui.paper.PdfSaveTexts
import com.questionbank.app.ui.paper.toBatchOutcome
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step H-2, on the REAL Room database and real PDFs: several papers saved one after the other (a test folder
 * stands in for the Download folder). A paper that is gone fails and the others still save; a missing permission is one reason for
 * all and writes nothing; the Create list's ViewModel runs the selected papers, shows the finished result, can be stopped, and
 * leaves the selection mode after a run that saved something.
 */
@RunWith(AndroidJUnit4::class)
class PaperPdfBatchTest {
    private val dbName = "paper_pdf_batch_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: PaperRepositoryImpl
    private lateinit var root: File
    private var tick = 1_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "pdf-batch-test").also { it.deleteRecursively() }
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
                it.exec(TestDb.INSERT_QUESTION, "qOne", "t1", "ক", 5.0, "প্রথম প্রশ্ন: মান \$x^2\$ কত?", "উত্তর এক", 1)
                it.exec(TestDb.INSERT_QUESTION, "qTwo", "t1", "ক", 5.0, "দ্বিতীয় প্রশ্ন", "উত্তর দুই", 2)
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
        root.deleteRecursively()
    }

    private fun card(questionId: String) = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-$questionId")

    private fun newPaper(title: String, questionId: String = "qOne"): String = runBlocking {
        repo.createPaperWithQuestions(
            NewPaperRequest(title, PaperRepository.DEFAULT_CATEGORY_ID, "রসায়ন", "২ ঘণ্টা", "দ্রষ্টব্য", 50.0),
            listOf(card(questionId)),
        )
    }

    private suspend fun saveOne(paperId: String, hasAccess: Boolean = true, mode: PdfAnswerMode = PdfAnswerMode.QUESTIONS_ONLY): PdfSaveResult =
        PaperPdfSaver.save(context, repo, paperId, mode, root = root, hasAccess = { hasAccess })

    private fun targets(ids: List<String>) = ids.mapIndexed { i, id -> PdfBatchTarget(id, "প্রশ্নপত্র-$i") }

    private fun saved(entry: PdfBatchEntry): PdfBatchOutcome.Saved = entry.outcome as PdfBatchOutcome.Saved

    @Test
    fun severalPapersAreSavedAndAMissingOneDoesNotStopTheRest() {
        val a = newPaper("প্রথম")
        val b = newPaper("দ্বিতীয়", "qTwo")
        val c = newPaper("তৃতীয়")
        val entries = runBlocking {
            PdfBatchRules.run(targets(listOf(a, "no-such-paper", b, c)), save = { saveOne(it.paperId).toBatchOutcome() })
        }
        assertEquals(listOf(a, "no-such-paper", b, c), entries.map { it.target.paperId })
        assertEquals(PdfBatchOutcome.Failed(PdfSaveTexts.NOT_FOUND), entries[1].outcome)
        val files = listOf(entries[0], entries[2], entries[3]).map { File(saved(it).folderPath, saved(it).fileName) }
        assertEquals(3, files.toSet().size)
        files.forEach { file ->
            assertTrue("${file.name} was not written", file.isFile && file.length() > 500)
            assertEquals("%PDF", file.inputStream().use { String(ByteArray(4).also { b4 -> it.read(b4) }) })
        }
        assertEquals(1, PdfBatchRules.savedFolders(entries).size)
        assertTrue(files.first().parentFile!!.list().orEmpty().none { it.endsWith(".part") })
    }

    @Test
    fun theSamePaperTwiceInARunGetsTwoFilesAndNeverReplacesTheFirst() {
        val a = newPaper("প্রথম")
        val entries = runBlocking { PdfBatchRules.run(targets(listOf(a, a)), save = { saveOne(it.paperId).toBatchOutcome() }) }
        val names = entries.map { saved(it).fileName }
        assertEquals(2, names.toSet().size)
        assertTrue(names[1].endsWith(" (২).pdf"))
    }

    @Test
    fun withoutThePermissionEveryPaperFailsForThatOneReasonAndNothingIsWritten() {
        val a = newPaper("প্রথম")
        val b = newPaper("দ্বিতীয়", "qTwo")
        val entries = runBlocking { PdfBatchRules.run(targets(listOf(a, b)), save = { saveOne(it.paperId, hasAccess = false).toBatchOutcome() }) }
        assertTrue(PdfBatchRules.isNoAccess(entries))
        assertEquals(PdfSaveTexts.NO_ACCESS, (entries[0].outcome as PdfBatchOutcome.Failed).reason)
        assertFalse(root.exists())
    }

    // ---- the Create list's ViewModel

    private fun viewModel(
        hasAccess: Boolean = true,
        saver: suspend (String, PdfAnswerMode, Int) -> PdfSaveResult = { id, mode, zoom ->
            PaperPdfSaver.save(context, repo, id, mode, zoom, root = root, hasAccess = { true })
        },
    ) = CreateViewModel(repo, MutableStateFlow(null), null, saver, { hasAccess })

    /** The ViewModel's list state only runs while somebody collects it (the screen does); the test does the same. */
    private fun withLiveState(vm: CreateViewModel, block: suspend () -> Unit) = runBlocking {
        val collector = CoroutineScope(Dispatchers.Default).launch { vm.state.collect { } }
        try {
            block()
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun theViewModelSavesTheSelectedPapersAndLeavesTheSelectionWhenSomethingWasSaved() {
        val a = newPaper("প্রথম")
        val b = newPaper("দ্বিতীয়", "qTwo")
        val vm = viewModel()
        withLiveState(vm) {
            vm.startSelection(a)
            vm.toggle(b)
            withTimeout(20_000) { vm.state.first { it.selectedIds == listOf(a, b) } }
            vm.savePdfs(PdfAnswerMode.SHORT_ANSWERS, 100)
            val done = withTimeout(120_000) { vm.pdfBatch.first { it is PdfBatchUiState.Done } } as PdfBatchUiState.Done
            assertEquals(2, done.total)
            assertEquals(2, done.entries.size)
            assertTrue(done.entries.all { it.outcome is PdfBatchOutcome.Saved })
            // a teacher copy carries the word in its name
            assertTrue(saved(done.entries[0]).fileName.contains("উত্তরমালা"))
            vm.closePdfResult()
            assertEquals(PdfBatchUiState.Idle, vm.pdfBatch.value)
            withTimeout(20_000) { vm.state.first { !it.selecting && it.selectedIds.isEmpty() } }
        }
    }

    @Test
    fun aRunWhereEveryPaperFailedKeepsTheSelectionSoItCanBeTriedAgain() {
        val a = newPaper("প্রথম")
        var calls = 0
        val vm = viewModel(saver = { _, _, _ ->
            calls++
            PdfSaveResult.Failed("একটি কারণ")
        })
        withLiveState(vm) {
            vm.startSelection(a)
            withTimeout(20_000) { vm.state.first { it.selectedIds == listOf(a) } }
            vm.savePdfs(PdfAnswerMode.QUESTIONS_ONLY, 100)
            withTimeout(60_000) { vm.pdfBatch.first { it is PdfBatchUiState.Done } }
            assertEquals(1, calls)
            vm.closePdfResult()
            assertEquals(PdfBatchUiState.Idle, vm.pdfBatch.value)
            assertTrue(vm.state.value.selecting)
            assertEquals(listOf(a), vm.state.value.selectedIds)
        }
    }

    @Test
    fun aMissingPermissionStopsTheViewModelBeforeAnyPaperIsTried() {
        val a = newPaper("প্রথম")
        var calls = 0
        val vm = viewModel(hasAccess = false, saver = { _, _, _ ->
            calls++
            PdfSaveResult.Failed("কখনো পৌঁছাবে না")
        })
        withLiveState(vm) {
            vm.startSelection(a)
            withTimeout(20_000) { vm.state.first { it.selectedIds == listOf(a) } }
            vm.savePdfs(PdfAnswerMode.QUESTIONS_ONLY, 100)
            val done = withTimeout(20_000) { vm.pdfBatch.first { it is PdfBatchUiState.Done } } as PdfBatchUiState.Done
            assertEquals(0, calls)
            assertTrue(PdfBatchRules.isNoAccess(done.entries))
        }
    }

    @Test
    fun stoppingARunKeepsWhatWasFinishedAndCountsTheRestAsNotStarted() {
        val a = newPaper("প্রথম")
        val b = newPaper("দ্বিতীয়", "qTwo")
        val vm = viewModel(saver = { _, _, _ -> awaitCancellation() })
        withLiveState(vm) {
            vm.startSelection(a)
            vm.toggle(b)
            withTimeout(20_000) { vm.state.first { it.selectedIds == listOf(a, b) } }
            vm.savePdfs(PdfAnswerMode.QUESTIONS_ONLY, 100)
            withTimeout(20_000) { vm.pdfBatch.first { it is PdfBatchUiState.Running } }
            vm.stopPdfs()
            val done = vm.pdfBatch.value as PdfBatchUiState.Done
            assertEquals(2, done.total)
            assertTrue(done.entries.isEmpty())
            assertEquals(2, PdfBatchRules.summarize(done.entries, done.total).notStarted)
        }
    }
}
