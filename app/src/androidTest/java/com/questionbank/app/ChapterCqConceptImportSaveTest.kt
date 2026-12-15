package com.questionbank.app

import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.ImportConcept
import com.questionbank.app.domain.cqimport.ImportConceptDraft
import com.questionbank.app.domain.cqimport.ImportConceptPart
import org.junit.Assert.assertNotNull
import com.questionbank.app.domain.question.SaveResult
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionRepositoryAdapter
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.cq.ChapterCqHierarchySource
import com.questionbank.app.domain.cq.CqScopeSpec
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
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.ui.question.ImportEditSession
import com.questionbank.app.ui.question.QuestionEditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Plan ফ৪-খ (Chapter CQ, real Room database and image pipeline): the Chapter form of the Type CQ concept import tests. */
@RunWith(AndroidJUnit4::class)
class ChapterCqConceptImportSaveTest {
    private val dbName = "chapter_cq_concept_import_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl
    private lateinit var pipeline: ImagePipeline
    private lateinit var pictures: File
    private val chapterId = "cc1"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { id, match -> db.chapterCqFtsMatch(id, match) },
            beforeWrite = { db.forceFullSync() },
        )
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao()) { db.forceFullSync() }
        runBlocking {
            pipeline.runStartupRecovery()
            dao.insertSubject(ChapterCqSubjectsEntity("cs1", "রসায়ন", 0, 1, 1))
            dao.insertChapter(ChapterCqChaptersEntity(chapterId, "cs1", "অধ্যায় ১", 0, 1, 1))
        }
        pictures = File(context.cacheDir, "chapter_cq_concept_pictures").apply { deleteRecursively(); mkdirs() }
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

    private fun item(index: Int, parts: List<ImportConceptPart>?, stimulus: Boolean = true): PreviewItem = CqImportPreview.build(
        ImportQuestion(
            index, "q$index", if (stimulus) ImportStimulus("উদ্দীপক $index", null, emptyList(), emptyList()) else null,
            listOf(ImportSub(CqLabel.GA, "গ প্রশ্ন $index", "", null, emptyList(), emptyList())), emptyList(),
            concept = parts?.let { ImportConcept(it) },
        ),
        resolver,
    )

    private fun saver(files: List<File> = emptyList()) = CqImportSaver(
        topicId = chapterId,
        catalogCodes = { emptySet() },
        importImage = { key ->
            val file = files.firstOrNull { FolderImageMatcher.key(it.name) == key } ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), CqScopeSpec.CHAPTER.imageScope, reuseSameDigest = true)
        },
        conceptSaver = store,
        containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
    )

    private fun reader() = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())

    private fun nothingOfTypeCq() {
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_images"))
    }

    @Test
    fun theConceptIsStoredWithItsCardAndReadsBackExactly() = runBlocking {
        val a = picture("q1_concept_1.png", 0xFFFF0000.toInt())
        val parts = listOf(
            ImportConceptPart.Heading("শিরোনাম"),
            ImportConceptPart.Text("\$x^2\$<br>ক্ষ্ম"),
            ImportConceptPart.Image("q1_concept_1.png"),
        )
        val report = saver(listOf(a)).run(listOf(item(1, parts)))

        assertEquals(ConceptWrite.Written(3, 1), (report.outcomes.single() as ImportItemOutcome.Added).concept)
        val stimulusId = store.observeGroups(chapterId).first().single().stimulusId
        val stored = reader().load("s-$stimulusId")!!
        assertTrue(stored.id.startsWith("chapter_cq_concept_"))
        assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT, ConceptPartKind.IMAGE), stored.parts.map { it.kind })
        assertEquals("\$x^2\$<br>ক্ষ্ম", stored.parts[1].text)
        assertNotNull(stored.parts[2].imageId)
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        nothingOfTypeCq()
    }

    @Test
    fun aStandAloneQuestionOwnsItsConcept() = runBlocking {
        saver().run(listOf(item(1, listOf(ImportConceptPart.Text("লেখা")), stimulus = false)))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_concepts WHERE question_id IS NOT NULL AND stimulus_id IS NULL"))
        nothingOfTypeCq()
    }

    @Test
    fun conceptProblemsNeverStopTheQuestion() = runBlocking {
        val report = saver().run(listOf(item(1, null), item(2, listOf(ImportConceptPart.Image("missing.png")))))
        assertEquals(2, report.added)
        assertEquals(1, report.conceptsSkipped)
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concept_parts"))
    }

    @Test
    fun theDatabaseDoorLeavesOutAConceptWithAnUnknownPictureAndKeepsTheCard() = runBlocking {
        val spy = object : com.questionbank.app.domain.cqimport.CqImportConceptSaver {
            override suspend fun saveWithConcept(input: com.questionbank.app.domain.question.QuestionGroupInput, concept: ImportConceptDraft?) =
                store.saveWithConcept(input, ImportConceptDraft(listOf(ConceptPart(ConceptPartKind.IMAGE, imageId = "no-such-image"))))
        }
        val input = com.questionbank.app.domain.cqimport.CqImportDraftAdapter.toGroupInput(chapterId, item(1, null).draft.draft)
        val outcome = spy.saveWithConcept(input, null)
        assertTrue(outcome.save is SaveResult.Saved)
        assertTrue(outcome.concept is ConceptWrite.Skipped)
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
    }

    @Test
    fun theSamePictureUnderTwoNamesIsOneImageRow() = runBlocking {
        val a = picture("q1_concept_1.png", 0xFF00FF00.toInt())
        val b = picture("q2_concept_1.png", 0xFF00FF00.toInt())
        val report = saver(listOf(a, b)).run(
            listOf(item(1, listOf(ImportConceptPart.Image(a.name))), item(2, listOf(ImportConceptPart.Image(b.name)))),
        )
        assertEquals(2, report.conceptsWritten)
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        assertEquals(2L, count("SELECT COUNT(*) FROM chapter_cq_concept_parts"))
    }

    /** Plan ফ৬ (phone finding): the same file imported a second time, also into another chapter, must not fail on the solution part ids. */
    @Test
    fun theSameFileImportedTwiceAlsoIntoAnotherChapterIsAddedBothTimes() = runBlocking {
        db.chapterCqDataDao().insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "অধ্যায় ২", 1, 1, 1))
        fun withSolution(index: Int) = CqImportPreview.build(
            ImportQuestion(
                index, "q$index", ImportStimulus("উদ্দীপক $index", null, emptyList(), emptyList()),
                listOf(ImportSub(CqLabel.GA, "গ প্রশ্ন $index", "", null, emptyList(), listOf(ImportSolutionPart.Text("সমাধান $index")))),
                emptyList(), concept = null,
            ),
            resolver,
        )
        fun saverFor(chapter: String) = CqImportSaver(
            topicId = chapter, catalogCodes = { emptySet() }, importImage = { error("no pictures") },
            conceptSaver = store, containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
        )
        val items = listOf(withSolution(1), withSolution(2), withSolution(3))
        repeat(2) { round ->
            val report = saverFor(chapterId).run(items)
            assertEquals("round $round into the same chapter", 3, report.outcomes.count { it is ImportItemOutcome.Added })
        }
        val other = saverFor("cc2").run(items)
        assertEquals(3, other.outcomes.count { it is ImportItemOutcome.Added })
        assertEquals(9L, count("SELECT COUNT(*) FROM chapter_cq_solution_parts"))
        assertEquals(9L, count("SELECT COUNT(DISTINCT part_id) FROM chapter_cq_solution_parts"))
    }
}
