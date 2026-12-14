package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.CqImportDuplicates
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.DuplicateKind
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImagePlacement
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportImageRef
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSolutionPart
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Step 7-2 of the plan 2026-11-30: the import save on the REAL Room database and the REAL image pipeline.
 * The same folder picture (same pixels) used twice is stored once; a failing question leaves nothing behind; a saved question is
 * recognised as a duplicate by the same comparison the page uses.
 */
@RunWith(AndroidJUnit4::class)
class CqImportSaveTest {
    private val dbName = "cq_import_save_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var pipeline: ImagePipeline
    private lateinit var topicId: String
    private lateinit var pictures: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao(), beforeWrite = { db.forceFullSync() })
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao()) { db.forceFullSync() }
        runBlocking {
            pipeline.runStartupRecovery()
            val h = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
            val s = (h.addSubject("রসায়ন") as AddResult.Added).id
            val c = (h.addChapter(s, "অধ্যায় ১") as AddResult.Added).id
            topicId = (h.addTopic(c, "টপিক ১") as AddResult.Added).id
        }
        pictures = File(context.cacheDir, "cq_import_pictures").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
        pictures.deleteRecursively()
    }

    private fun picture(name: String, color: Int): File {
        val file = File(pictures, name)
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private val resolver: (String) -> BoardResolution = { BoardResolution.Code(it) }

    private fun question(index: Int, stimulusImage: String, solutionImage: String? = null, board: String? = null): PreviewItem {
        val solution = buildList<ImportSolutionPart> {
            add(ImportSolutionPart.Text("সমাধান $index"))
            if (solutionImage != null) add(ImportSolutionPart.Image(solutionImage))
        }
        val boards = if (board != null) listOf(ImportBoardRef(board, listOf(2022))) else emptyList()
        return CqImportPreview.build(
            ImportQuestion(
                index, "q$index",
                ImportStimulus("উদ্দীপক $index", null, boards, listOf(ImportImageRef(stimulusImage, ImagePlacement.TOP))),
                listOf(ImportSub(CqLabel.GA, "গ প্রশ্ন $index", "", null, emptyList(), solution)),
                emptyList(),
            ),
            resolver,
        )
    }

    private fun saver(files: Map<String, File>) = CqImportSaver(
        topicId = topicId,
        catalogCodes = { repo.observeBoards().first().map { it.code }.toSet() },
        importImage = { key ->
            val file = files[key] ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), ImageScope.TYPE_CQ, reuseSameDigest = true)
        },
        conceptSaver = PlainCqImportConceptSaver(save = { repo.saveGroup(it) }),
    )

    private fun files(vararg f: File): Map<String, File> = f.associateBy { FolderImageMatcher.key(it.name) }

    @Test
    fun theSamePictureInTwoQuestionsIsStoredOnce() = runBlocking {
        val a = picture("a.png", 0xFFFF0000.toInt())
        val a2 = picture("a_copy.png", 0xFFFF0000.toInt()) // same pixels, other name
        val b = picture("b.png", 0xFF0000FF.toInt())
        val report = saver(files(a, a2, b)).run(listOf(question(1, "a.png", "b.png"), question(2, "a_copy.png")))

        assertEquals(2, report.added)
        assertEquals(0, report.failed)
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_images"))
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_stimulus_images"))
        assertEquals(1L, count("SELECT COUNT(DISTINCT image_id) FROM type_cq_stimulus_images"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_solution_parts WHERE part_type = 'IMAGE'"))
        assertEquals(2, repo.observeGroups(topicId).first().size)
    }

    @Test
    fun aQuestionWithABoardThatIsNotInTheCatalogLeavesNothingAndTheOthersAreSaved() = runBlocking {
        val a = picture("a.png", 0xFF00FF00.toInt())
        val x = picture("x.png", 0xFF123456.toInt())
        val report = saver(files(a, x)).run(listOf(question(1, "a.png"), question(2, "x.png", board = "NO_SUCH_BOARD"), question(3, "a.png")))

        assertTrue(report.outcomes[0] is ImportItemOutcome.Added)
        assertTrue(report.outcomes[1] is ImportItemOutcome.Failed)
        assertTrue(report.outcomes[2] is ImportItemOutcome.Added)
        assertEquals(2L, count("SELECT COUNT(DISTINCT stimulus_id) FROM type_cq_questions WHERE stimulus_id IS NOT NULL"))
        // The failed question's own picture was never imported (the board is checked first).
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images"))
    }

    @Test
    fun aSavedQuestionIsRecognisedAsADuplicateByTheSameComparisonThePageUses() = runBlocking {
        val a = picture("a.png", 0xFFAAAAAA.toInt())
        val item = question(1, "a.png")
        val report = saver(files(a)).run(listOf(item))
        assertEquals(1, report.added)

        val existing = repo.observeGroups(topicId).first()
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), CqImportDuplicates.find(listOf(item), existing))
    }
}
