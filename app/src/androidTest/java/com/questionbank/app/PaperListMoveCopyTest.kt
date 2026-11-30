package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.local.entity.PaperItemImagesEntity
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestionScope
import com.questionbank.app.media.ImagePipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.Assert.fail
import org.junit.runner.RunWith

/**
 * Plan 2026-11-30, step A, on the REAL Room database: numbered short names, the all-category list with search, and moving /
 * copying papers (items, paper-only edits, shared picture rows, a source question deleted from the bank, all-or-nothing).
 */
@RunWith(AndroidJUnit4::class)
class PaperListMoveCopyTest {
    private val dbName = "paper_list_move_copy_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: PaperRepositoryImpl
    private var tick = 1_000L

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
            db.useWriterConnection { it.seedHierarchy() }
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun addQuestion(id: String, order: Int) = runBlocking {
        db.useWriterConnection { it.exec(TestDb.INSERT_QUESTION, id, "t1", "ক", 2.0, "প্রশ্ন $id", "উত্তর", order) }
    }

    private fun category(name: String) = runBlocking { repo.createCategory(name) }
    private fun paper(title: String, categoryId: String = PaperRepository.DEFAULT_CATEGORY_ID) = runBlocking { repo.createPaper(title, categoryId) }
    private fun load(paperId: String) = runBlocking { repo.loadPaper(paperId) }!!
    private fun items(paperId: String) = runBlocking { repo.observeItems(paperId).first() }
    private fun sections(paperId: String) = runBlocking { repo.observeSections(paperId).first() }
    private fun shortName(paperId: String) = load(paperId).shortName
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun addQuestionToPaper(paperId: String, questionId: String) = runBlocking {
        assertTrue(repo.addQuestionSnapshot(paperId, sections(paperId).first().sectionId, "TYPE_CQ", questionId))
    }

    // ---- short names ----

    @Test fun newPapersGetNumberedShortNamesPerCategory() {
        val model = category("মডেল টেস্ট")
        val a1 = paper("এক", model)
        val a2 = paper("দুই", model)
        val u1 = paper("তিন")
        assertEquals("মডেল টেস্ট-১", shortName(a1))
        assertEquals("মডেল টেস্ট-২", shortName(a2))
        assertEquals("অশ্রেণিবদ্ধ-১", shortName(u1))
    }

    @Test fun numberContinuesAfterTheHighestEvenWhenAnEarlierPaperIsDeleted() {
        val model = category("মডেল")
        val first = paper("এক", model)
        paper("দুই", model)
        paper("তিন", model)
        runBlocking { repo.deletePaper(first) }
        assertEquals("মডেল-৪", shortName(paper("চার", model)))
    }

    @Test fun renamingACategoryKeepsTheNumbersAndLeavesHandWrittenNamesAlone() {
        val old = category("পুরনো")
        val p1 = paper("এক", old)
        val p2 = paper("দুই", old)
        val manual = paper("তিন", old)
        runBlocking { db.sharedDataDao().updatePaperShortName(manual, "হাতে লেখা", 1) }
        assertTrue(runBlocking { repo.renameCategory(old, "নতুন") })
        assertEquals("নতুন-১", shortName(p1))
        assertEquals("নতুন-২", shortName(p2))
        assertEquals("হাতে লেখা", shortName(manual))
        assertEquals("নতুন-৩", shortName(paper("চার", old)))
    }

    // ---- list and search ----

    @Test fun listShowsEveryCategoryNewestFirstWithCounts() {
        val model = category("মডেল")
        addQuestion("q1", 0)
        addQuestion("q2", 1)
        val oldest = paper("প্রথম", model)
        val middle = paper("দ্বিতীয়")
        val newest = paper("তৃতীয়", model)
        addQuestionToPaper(newest, "q1")
        addQuestionToPaper(newest, "q2")
        val rows = runBlocking { repo.observeAllPaperSummaries().first() }
        assertEquals(listOf(newest, middle, oldest), rows.map { it.paperId })
        val top = rows.first()
        assertEquals(2, top.questionCount)
        assertEquals(model, top.categoryId)
        assertEquals("মডেল-২", top.shortName)
        assertEquals("তৃতীয়", top.title)
        assertNull(top.totalMarks)
        assertEquals(0, rows.last().questionCount)
        assertTrue(top.createdAt > rows.last().createdAt)
    }

    @Test fun categoryFilterShowsOnlyThatCategory() {
        val model = category("মডেল")
        val inModel = paper("এক", model)
        paper("দুই")
        val rows = runBlocking { repo.observeAllPaperSummaries(categoryId = model).first() }
        assertEquals(listOf(inModel), rows.map { it.paperId })
    }

    @Test fun searchFindsTitleOrShortNameIgnoringLatinCase() {
        val model = category("মডেল টেস্ট")
        val byTitle = paper("Weekly Exam", model)
        val other = paper("অন্য", model)
        assertEquals(listOf(byTitle), runBlocking { repo.observeAllPaperSummaries(query = "weekly").first() }.map { it.paperId })
        assertEquals(listOf(other, byTitle), runBlocking { repo.observeAllPaperSummaries(query = "টেস্ট-").first() }.map { it.paperId })
        assertEquals(listOf(other), runBlocking { repo.observeAllPaperSummaries(query = "অন্য").first() }.map { it.paperId })
        assertTrue(runBlocking { repo.observeAllPaperSummaries(query = "নেই").first() }.isEmpty())
    }

    @Test fun searchTextIsLiteralNotAWildcard() {
        val withPercent = paper("১০০% নম্বর")
        paper("সাধারণ")
        assertEquals(listOf(withPercent), runBlocking { repo.observeAllPaperSummaries(query = "%").first() }.map { it.paperId })
        assertTrue(runBlocking { repo.observeAllPaperSummaries(query = "_").first() }.isEmpty())
    }

    // ---- Create window step E: atomic new-paper form ----

    @Test fun createFormSavesMetadataAndSelectedCqSnapshotsInSelectionOrder() {
        val model = category("মডেল")
        addQuestion("q1", 0)
        addQuestion("q2", 1)
        val paperId = runBlocking {
            repo.createPaperWithSelectedQuestions(
                title = "পদার্থবিজ্ঞান মডেল টেস্ট",
                categoryId = model,
                subjectLine = "বিষয়: পদার্থবিজ্ঞান",
                noteText = "দ্রষ্টব্য",
                durationText = "২ ঘণ্টা ৩০ মিনিট",
                totalMarks = 50.0,
                selectedQuestions = listOf(
                    SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "q2"),
                    SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "q1"),
                ),
            )
        }
        val saved = load(paperId)
        assertEquals("মডেল-১", saved.shortName)
        assertEquals("পদার্থবিজ্ঞান মডেল টেস্ট", saved.title)
        assertEquals("বিষয়: পদার্থবিজ্ঞান", saved.subjectLine)
        assertEquals("দ্রষ্টব্য", saved.noteText)
        assertEquals("২ ঘণ্টা ৩০ মিনিট", saved.durationText)
        assertEquals(50.0, saved.totalMarks!!, 0.0)
        assertEquals(listOf("সাধারণ অংশ"), sections(paperId).map { it.title })
        val savedItems = items(paperId)
        assertEquals(2, savedItems.size)
        assertEquals(listOf("q2", "q1"), savedItems.mapNotNull { it.typeCqQuestionId })
        assertEquals(listOf(0L, 1L), savedItems.map { it.sortOrder })
    }

    @Test fun missingSelectedQuestionLeavesNoHalfCreatedPaperOrSnapshot() {
        addQuestion("q1", 0)
        val beforePapers = count("SELECT COUNT(*) FROM papers")
        val beforeItems = count("SELECT COUNT(*) FROM paper_question_items")
        val failed = runCatching {
            runBlocking {
                repo.createPaperWithSelectedQuestions(
                    title = "আংশিক হবে না",
                    categoryId = PaperRepository.DEFAULT_CATEGORY_ID,
                    subjectLine = "",
                    noteText = "",
                    durationText = "",
                    totalMarks = 50.0,
                    selectedQuestions = listOf(
                        SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "q1"),
                        SelectedQuestionRef(SelectedQuestionScope.TYPE_CQ, "missing"),
                    ),
                )
            }
        }.isFailure
        assertTrue(failed)
        assertEquals(beforePapers, count("SELECT COUNT(*) FROM papers"))
        assertEquals(beforeItems, count("SELECT COUNT(*) FROM paper_question_items"))
    }

    // ---- move ----

    @Test fun movedPapersGetTheNextNumbersOfTheTargetCategory() {
        val a = category("এ")
        val b = category("বি")
        val a1 = paper("এক", a)
        val a2 = paper("দুই", a)
        val b1 = paper("বি-এক", b)
        assertEquals(2, runBlocking { repo.movePapers(listOf(a1, a2), b) })
        assertEquals(b, load(a1).paperCategoryId)
        assertEquals("বি-২", shortName(a1))
        assertEquals("বি-৩", shortName(a2))
        assertEquals("বি-১", shortName(b1))
        // sorted to the end of the target category
        assertTrue(load(a1).sortOrder > load(b1).sortOrder)
        assertTrue(load(a2).sortOrder > load(a1).sortOrder)
        // nothing left in A, and a paper already in B is skipped
        assertEquals(0, runBlocking { repo.movePapers(listOf(a1, a2, b1), b) })
        assertEquals("বি-২", shortName(a1))
    }

    @Test fun moveKeepsItemsAndMissingPapersAreSkipped() {
        val a = category("এ")
        val b = category("বি")
        addQuestion("q1", 0)
        val p = paper("এক", a)
        addQuestionToPaper(p, "q1")
        assertEquals(1, runBlocking { repo.movePapers(listOf("paper_missing", p), b) })
        assertEquals(1, items(p).size)
    }

    @Test fun moveToAnUnknownCategoryChangesNothing() {
        val a = category("এ")
        val p = paper("এক", a)
        val failed = try { runBlocking { repo.movePapers(listOf(p), "category_missing") }; false } catch (e: IllegalArgumentException) { true }
        assertTrue(failed)
        assertEquals(a, load(p).paperCategoryId)
        assertEquals("এ-১", shortName(p))
    }

    // ---- copy ----

    @Test fun copyIsAnIndependentPaperWithItemsAndPaperOnlyEdits() {
        val a = category("এ")
        val b = category("বি")
        addQuestion("q1", 0)
        addQuestion("q2", 1)
        val original = paper("মূল", a)
        runBlocking { repo.updatePaperMetadata(original, "বিষয় লাইন", "২ ঘণ্টা", "দ্রষ্টব্য", 4.0) }
        addQuestionToPaper(original, "q1")
        addQuestionToPaper(original, "q2")
        val firstItem = items(original).first()
        runBlocking {
            repo.updateItemMarks(original, firstItem.itemId, 3.0)
            repo.updateItemOverride(original, firstItem.itemId, "সম্পাদিত প্রশ্ন", null, "সংক্ষিপ্ত", null)
        }

        val copyIds = runBlocking { repo.duplicatePapers(listOf(original), b) }
        assertEquals(1, copyIds.size)
        val copyId = copyIds.single()
        assertNotEquals(original, copyId)

        val copy = load(copyId)
        assertEquals(b, copy.paperCategoryId)
        assertEquals("বি-১", copy.shortName)
        assertEquals("মূল", copy.title)
        assertEquals("বিষয় লাইন", copy.subjectLine)
        assertEquals("২ ঘণ্টা", copy.durationText)
        assertEquals("দ্রষ্টব্য", copy.noteText)
        assertEquals(4.0, copy.totalMarks!!, 0.0)

        // own section, own items, same order and content
        val copySections = sections(copyId)
        assertEquals(1, copySections.size)
        assertNotEquals(sections(original).single().sectionId, copySections.single().sectionId)
        val originalItems = items(original)
        val copyItems = items(copyId)
        assertEquals(originalItems.size, copyItems.size)
        originalItems.zip(copyItems).forEach { (o, c) ->
            assertNotEquals(o.itemId, c.itemId)
            assertEquals(copyId, c.paperId)
            assertEquals(copySections.single().sectionId, c.sectionId)
            assertEquals(o.snapshotJson, c.snapshotJson)
            assertEquals(o.typeCqQuestionId, c.typeCqQuestionId)
            assertEquals(o.marksOverride, c.marksOverride)
            assertEquals(o.sortOrder, c.sortOrder)
        }
        val copiedOverride = runBlocking { repo.loadItemOverride(copyItems.first().itemId) }
        assertNotNull(copiedOverride)
        assertEquals("সম্পাদিত প্রশ্ন", copiedOverride!!.questionTextOverride)
        assertEquals("সংক্ষিপ্ত", copiedOverride.shortAnswerOverride)
        assertNull(runBlocking { repo.loadItemOverride(copyItems.last().itemId) })

        // independent: changing the copy leaves the original alone
        runBlocking { repo.removeItem(copyId, copyItems.first().itemId) }
        assertEquals(2, items(original).size)
        assertNotNull(runBlocking { repo.loadItemOverride(firstItem.itemId) })
        // and the original stays where it was, with its own number
        assertEquals("এ-১", shortName(original))
    }

    @Test fun copiesInOneGoGetConsecutiveNumbersInTheGivenOrder() {
        val a = category("এ")
        val b = category("বি")
        val p1 = paper("এক", a)
        val p2 = paper("দুই", a)
        val ids = runBlocking { repo.duplicatePapers(listOf(p2, p1), b) }
        assertEquals(listOf("বি-১", "বি-২"), ids.map { shortName(it) })
        assertEquals(listOf("দুই", "এক"), ids.map { load(it).title })
    }

    @Test fun copyIntoTheSameCategoryAddsTheNextNumber() {
        val a = category("এ")
        val p = paper("এক", a)
        val copy = runBlocking { repo.duplicatePapers(listOf(p), a) }.single()
        assertEquals("এ-১", shortName(p))
        assertEquals("এ-২", shortName(copy))
    }

    @Test fun pictureRowsAreSharedAndSurviveDeletingEitherPaper() {
        val a = category("এ")
        val b = category("বি")
        addQuestion("q1", 0)
        val original = paper("মূল", a)
        addQuestionToPaper(original, "q1")
        val itemId = items(original).single().itemId
        val dao = db.sharedDataDao()
        runBlocking {
            dao.insertPaperImage(PaperImagesEntity("paper_image_test", "paper_media/paper_image_test.png", "image/png", 10, 10, 1, "a".repeat(64), 1))
            dao.insertPaperItemImage(PaperItemImagesEntity(itemId, "paper_image_test", 0, "STIMULUS_TOP"))
        }
        val copyId = runBlocking { repo.duplicatePapers(listOf(original), b) }.single()
        val copyItemId = items(copyId).single().itemId
        val links = runBlocking { repo.loadItemImageLinks(copyItemId) }
        assertEquals(1, links.size)
        assertEquals("paper_image_test", links.single().paperImageId)
        assertEquals("STIMULUS_TOP", links.single().placement)
        assertEquals(0L, links.single().position)
        assertEquals(1L, count("SELECT COUNT(*) FROM paper_images"))

        // deleting the original keeps the picture for the copy
        assertTrue(runBlocking { repo.deletePaper(original) })
        assertEquals(1L, count("SELECT COUNT(*) FROM paper_images"))
        assertEquals(1, runBlocking { repo.loadItemImageLinks(copyItemId) }.size)

        // deleting the last paper that uses it lets the cleaner remove the row
        assertTrue(runBlocking { repo.deletePaper(copyId) })
        assertEquals(0L, count("SELECT COUNT(*) FROM paper_images"))
    }

    @Test fun copyWorksWhenTheSourceQuestionWasDeletedFromTheBank() {
        val a = category("এ")
        val b = category("বি")
        addQuestion("q1", 0)
        addQuestion("q2", 1)
        val original = paper("মূল", a)
        addQuestionToPaper(original, "q1")
        runBlocking { db.useWriterConnection { it.exec("DELETE FROM type_cq_questions WHERE question_id = ?", "q1") } }
        val gone = items(original).single()
        assertNull(gone.typeCqQuestionId)
        assertNull(gone.chapterCqQuestionId)

        val copyId = runBlocking { repo.duplicatePapers(listOf(original), b) }.single()
        val copied = items(copyId).single()
        assertNull(copied.typeCqQuestionId)
        assertNull(copied.chapterCqQuestionId)
        assertEquals(gone.snapshotJson, copied.snapshotJson)
    }

    @Test fun copyIsAllOrNothingWhenNoQuestionIsLeftToHoldTheLink() {
        val a = category("এ")
        val b = category("বি")
        addQuestion("q1", 0)
        val fine = paper("ঠিক", a)
        val broken = paper("ভাঙা", a)
        addQuestionToPaper(broken, "q1")
        runBlocking { db.useWriterConnection { it.exec("DELETE FROM type_cq_questions WHERE question_id = ?", "q1") } }
        val papersBefore = count("SELECT COUNT(*) FROM papers")
        try {
            runBlocking { repo.duplicatePapers(listOf(fine, broken), b) }
            fail("copy of a paper whose source question is gone must fail when the bank has no question at all")
        } catch (expected: IllegalStateException) {
            // all or nothing: the first paper's copy is rolled back too
        }
        assertEquals(papersBefore, count("SELECT COUNT(*) FROM papers"))
        assertTrue(runBlocking { repo.observeAllPaperSummaries(categoryId = b).first() }.isEmpty())
    }

    @Test fun copyToAnUnknownCategoryChangesNothing() {
        val p = paper("এক")
        val before = count("SELECT COUNT(*) FROM papers")
        val failed = try { runBlocking { repo.duplicatePapers(listOf(p), "category_missing") }; false } catch (e: IllegalArgumentException) { true }
        assertTrue(failed)
        assertEquals(before, count("SELECT COUNT(*) FROM papers"))
    }
}
