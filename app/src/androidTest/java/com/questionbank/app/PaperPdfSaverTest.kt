package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfLayoutRules
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.paper.PaperPdfSaver
import com.questionbank.app.ui.paper.PdfSaveResult
import com.questionbank.app.ui.paper.PdfSaveTexts
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step H-1b, on the REAL Room database and a real PDF: saving one paper as a PDF. The file goes to
 * `<root>/<category>/<short name> - <title>.pdf` (a test folder stands in for the Download folder), a second save gets " (২)", no
 * permission writes nothing, a missing paper fails, no temporary file stays, a long paper fills several pages, and the three
 * copies differ. The saved PDF is opened again with PdfRenderer and its pixels are looked at.
 */
@RunWith(AndroidJUnit4::class)
class PaperPdfSaverTest {
    private val dbName = "paper_pdf_saver_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: PaperRepositoryImpl
    private lateinit var root: File
    private var tick = 1_000L

    private val insertStimulusQuestion =
        "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, " +
            "subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES(?, (SELECT COALESCE(MAX(fts_id), 0) + 1 FROM type_cq_questions), 'st1', 't1', 'qt1', ?, ?, ?, ?, NULL, ?, 1, 1)"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "pdf-saver-test").also { it.deleteRecursively() }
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
                it.exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, reference_text, created_at, updated_at) VALUES('st1','t1','একটি উদ্দীপক \$x^2\$ আছে','',1,1)")
                it.exec(insertStimulusQuestion, "qA", "ক", 1.0, "ক প্রশ্ন: মান \$\\frac{a}{b}\$ কত?", "ক উত্তর", 1)
                it.exec(insertStimulusQuestion, "qB", "খ", 2.0, "খ প্রশ্ন", "", 2)
                it.exec(TestDb.INSERT_SOLUTION, "sol_a", "qA", 0, "ক সমাধান: \$x=2\$")
                it.exec(TestDb.INSERT_QUESTION, "qSingle", "t2", "ক", 5.0, "একক প্রশ্ন", "উত্তর", 9)
                for (i in 0 until 60) {
                    it.exec(TestDb.INSERT_QUESTION, "qMany$i", "t2", "ক", 1.0, "অনেক প্রশ্নের একটি: প্রশ্ন নম্বর $i, লেখাটি একটু লম্বা যাতে লাইন ভাঙে এবং পাতা ভরে", "", 10 + i)
                }
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
        root.deleteRecursively()
    }

    private fun card() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-st1")
    private fun single() = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-qSingle")
    private fun many(i: Int) = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-qMany$i")
    private fun request() =
        NewPaperRequest("মডেল টেস্ট", PaperRepository.DEFAULT_CATEGORY_ID, "রসায়ন", "২ ঘণ্টা ৩০ মিনিট", "দ্রষ্টব্য লেখা", 50.0)

    private fun create(cards: List<SelectedQuestionRef>) = runBlocking { repo.createPaperWithQuestions(request(), cards) }

    private fun save(paperId: String, mode: PdfAnswerMode = PdfAnswerMode.QUESTIONS_ONLY, hasAccess: Boolean = true): PdfSaveResult =
        runBlocking { PaperPdfSaver.save(context, repo, paperId, mode, root = root, hasAccess = { hasAccess }) }

    private fun saved(result: PdfSaveResult): File {
        if (result !is PdfSaveResult.Saved) fail("save failed: ${(result as PdfSaveResult.Failed).reason}")
        return (result as PdfSaveResult.Saved).file
    }

    private fun inkCount(bitmap: Bitmap): Int {
        var count = 0
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (p in row) if (Color.red(p) < 200 || Color.green(p) < 200 || Color.blue(p) < 200) count++
        }
        return count
    }

    /** The number of pages and the ink of every page of a saved PDF. */
    private fun inspect(file: File): Pair<Int, List<Int>> {
        val inks = ArrayList<Int>()
        var pages = 0
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                pages = renderer.pageCount
                for (p in 0 until pages) {
                    renderer.openPage(p).use { page ->
                        assertEquals(PdfLayoutRules.PAGE_WIDTH_PT, page.width)
                        assertEquals(PdfLayoutRules.PAGE_HEIGHT_PT, page.height)
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        inks += inkCount(bitmap)
                        bitmap.recycle()
                    }
                }
            }
        }
        return pages to inks
    }

    private val categoryName: String
        get() = runBlocking { repo.observeCategories().first().first { it.paperCategoryId == PaperRepository.DEFAULT_CATEGORY_ID }.name }

    @Test fun aPaperIsSavedInTheCategoryFolderUnderItsShortNameAndTitle() {
        val paperId = create(listOf(card(), single()))
        val file = saved(save(paperId))
        val paper = runBlocking { repo.loadPaper(paperId)!! }
        assertEquals(File(root, categoryName), file.parentFile)
        assertEquals("${paper.shortName} - মডেল টেস্ট.pdf", file.name)
        assertTrue(file.length() > 500)
        assertEquals("%PDF", file.inputStream().use { String(ByteArray(4).also { b -> it.read(b) }) })
        val (pages, inks) = inspect(file)
        assertEquals(1, pages)
        assertTrue("the page is almost empty: ${inks[0]}", inks[0] > 3000)
    }

    @Test fun aSecondSaveNeverReplacesTheFirstFile() {
        val paperId = create(listOf(single()))
        val first = saved(save(paperId))
        val second = saved(save(paperId))
        val third = saved(save(paperId))
        assertTrue(first.isFile && second.isFile && third.isFile)
        assertEquals(first.name.removeSuffix(".pdf") + " (২).pdf", second.name)
        assertEquals(first.name.removeSuffix(".pdf") + " (৩).pdf", third.name)
    }

    @Test fun withoutThePermissionNothingIsWritten() {
        val paperId = create(listOf(single()))
        val result = save(paperId, hasAccess = false)
        assertTrue(result is PdfSaveResult.Failed)
        assertEquals(PdfSaveTexts.NO_ACCESS, (result as PdfSaveResult.Failed).reason)
        assertFalse("the folder was made without the permission", root.exists())
    }

    @Test fun aPaperThatIsGoneFailsAndWritesNothing() {
        val result = save("no-such-paper")
        assertTrue(result is PdfSaveResult.Failed)
        assertEquals(PdfSaveTexts.NOT_FOUND, (result as PdfSaveResult.Failed).reason)
        assertTrue(root.listFiles().orEmpty().flatMap { it.listFiles().orEmpty().toList() }.isEmpty())
    }

    @Test fun noTemporaryFileStaysAfterASave() {
        val paperId = create(listOf(card()))
        val file = saved(save(paperId))
        assertTrue(file.parentFile!!.list().orEmpty().none { it.endsWith(".part") })
    }

    @Test fun aPaperWithoutQuestionsStillMakesOnePageWithItsTitle() {
        val file = saved(save(create(emptyList())))
        val (pages, inks) = inspect(file)
        assertEquals(1, pages)
        assertTrue("the title left no ink: ${inks[0]}", inks[0] > 500)
    }

    @Test fun aLongPaperFillsSeveralPagesAndEveryPageHasInk() {
        val paperId = create((0 until 60).map { many(it) })
        val file = saved(save(paperId))
        val (pages, inks) = inspect(file)
        assertTrue("60 questions should need more than one page, got $pages", pages > 1)
        inks.forEachIndexed { index, ink -> assertTrue("page ${index + 1} is empty", ink > 500) }
    }

    @Test fun theThreeCopiesDiffer() {
        val paperId = create(listOf(card(), single()))
        val questions = inspect(saved(save(paperId, PdfAnswerMode.QUESTIONS_ONLY))).second.sum()
        val answers = inspect(saved(save(paperId, PdfAnswerMode.SHORT_ANSWERS))).second.sum()
        val solutions = inspect(saved(save(paperId, PdfAnswerMode.FULL_SOLUTIONS))).second.sum()
        assertTrue("the answer copy has no more ink than the question copy ($answers <= $questions)", answers > questions)
        assertTrue("the solution copy has no more ink than the question copy ($solutions <= $questions)", solutions > questions)
        val names = File(root, categoryName).list().orEmpty().toList()
        assertEquals(3, names.size)
        assertTrue(names.any { it.endsWith(" - উত্তরমালা.pdf") })
        assertTrue(names.any { it.endsWith(" - সমাধান.pdf") })
    }

    @Test fun theTextSizeChangesTheLayout() {
        val paperId = create((0 until 20).map { many(it) })
        val small = runBlocking { PaperPdfSaver.save(context, repo, paperId, PdfAnswerMode.QUESTIONS_ONLY, 80, root, { true }) }
        val large = runBlocking { PaperPdfSaver.save(context, repo, paperId, PdfAnswerMode.QUESTIONS_ONLY, 175, root, { true }) }
        val smallPages = inspect(saved(small)).first
        val largePages = inspect(saved(large)).first
        assertTrue("the larger text should need more pages ($largePages <= $smallPages)", largePages > smallPages)
    }
}
