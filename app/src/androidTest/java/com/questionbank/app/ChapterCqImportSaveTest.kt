package com.questionbank.app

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

/**
 * Plan P4 (tests T11-1 .. T11-6): "ফোল্ডার থেকে প্রশ্ন তৈরি" into a CHAPTER, on the REAL Room database and the REAL image pipeline.
 * The same [CqImportSaver] as Type CQ is used; what changes is the store (Chapter), the container id (chapterId) and the picture
 * namespace (CHAPTER_CQ). Nothing may reach a type_cq_* table.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqImportSaveTest {
    private val dbName = "chapter_cq_import_save_test.db"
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
        pictures = File(context.cacheDir, "chapter_cq_import_pictures").apply { deleteRecursively(); mkdirs() }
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

    /** The saver exactly as the Chapter import route builds it: Chapter store, chapterId, CHAPTER_CQ pictures, Chapter wording. */
    private fun saver(files: Map<String, File>, container: String = chapterId) = CqImportSaver(
        topicId = container,
        catalogCodes = { store.observeBoards().first().map { it.code }.toSet() },
        importImage = { key ->
            val file = files[key] ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), CqScopeSpec.CHAPTER.imageScope, reuseSameDigest = true)
        },
        conceptSaver = PlainCqImportConceptSaver(save = { store.saveGroup(it.topicId, it) }),
        containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
    )

    private fun files(vararg f: File): Map<String, File> = f.associateBy { FolderImageMatcher.key(it.name) }

    @Test
    fun t11_1_importedQuestionsAndPicturesLandInChapterTablesOnly() = runBlocking {
        val a = picture("a.png", 0xFFFF0000.toInt())
        val b = picture("b.png", 0xFF0000FF.toInt())
        val report = saver(files(a, b)).run(listOf(question(1, "a.png", "b.png"), question(2, "b.png")))

        assertEquals(2, report.added)
        assertEquals(0, report.failed)
        assertEquals(2, store.observeGroups(chapterId).first().size)
        assertEquals(2L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        assertEquals(3L, count("SELECT COUNT(*) FROM chapter_cq_stimulus_images") + count("SELECT COUNT(*) FROM chapter_cq_solution_parts WHERE part_type = 'IMAGE'"))
        // Nothing reached Type CQ: no question, no stimulus, no picture.
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_stimuli"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_images"))
    }

    @Test
    fun t11_2_theSamePictureInTwoQuestionsIsStoredOnceInTheChapterNamespace() = runBlocking {
        val a = picture("a.png", 0xFF00AA00.toInt())
        val a2 = picture("a_copy.png", 0xFF00AA00.toInt()) // same pixels, other name
        val report = saver(files(a, a2)).run(listOf(question(1, "a.png"), question(2, "a_copy.png")))

        assertEquals(2, report.added)
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        assertEquals(1L, count("SELECT COUNT(DISTINCT image_id) FROM chapter_cq_stimulus_images"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_images"))
    }

    @Test
    fun t11_3_aSavedQuestionIsRecognisedAsAChapterDuplicateWithTheChapterWording() = runBlocking {
        val a = picture("a.png", 0xFFAAAAAA.toInt())
        val item = question(1, "a.png")
        assertEquals(1, saver(files(a)).run(listOf(item)).added)

        val existing = store.observeGroups(chapterId).first()
        val found = CqImportDuplicates.find(listOf(item), existing)
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), found)
        assertEquals(
            "এই অধ্যায়ে একই লেখার প্রশ্ন আগে থেকেই আছে বলে মনে হচ্ছে।",
            found.getValue(1).messageIn("অধ্যায়ে"),
        )
        // Type's wording is the same text as before.
        assertEquals(DuplicateKind.IN_TOPIC.message, DuplicateKind.IN_TOPIC.messageIn("টপিকে"))
    }

    @Test
    fun t11_4_aQuestionWithAnUnknownBoardLeavesNothingAndTheOthersAreSaved() = runBlocking {
        val a = picture("a.png", 0xFF00FF00.toInt())
        val x = picture("x.png", 0xFF123456.toInt())
        val report = saver(files(a, x)).run(listOf(question(1, "a.png"), question(2, "x.png", board = "NO_SUCH_BOARD"), question(3, "a.png")))

        assertTrue(report.outcomes[0] is ImportItemOutcome.Added)
        assertTrue(report.outcomes[1] is ImportItemOutcome.Failed)
        assertTrue(report.outcomes[2] is ImportItemOutcome.Added)
        assertEquals(2L, count("SELECT COUNT(DISTINCT stimulus_id) FROM chapter_cq_questions WHERE stimulus_id IS NOT NULL"))
        // The failed question's own picture was never imported (the board is checked first).
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
    }

    @Test
    fun t11_5_aChapterThatIsGoneFailsEveryQuestionWholeWithTheChapterText() = runBlocking {
        val a = picture("a.png", 0xFF777777.toInt())
        val report = saver(files(a), container = "no-such-chapter").run(listOf(question(1, "a.png")))

        val outcome = report.outcomes.single()
        assertTrue(outcome is ImportItemOutcome.Failed)
        assertEquals("অধ্যায়টি আর পাওয়া যাচ্ছে না।", (outcome as ImportItemOutcome.Failed).reason)
        // The group is stored whole or not at all: no question, no stimulus, no link to a picture.
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimuli"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimulus_images"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_questions"))
    }

    @Test
    fun t11_6_theImportEditorWritesNothingToTheDatabase() {
        val before = listOf(
            "chapter_cq_questions", "chapter_cq_stimuli", "chapter_cq_images", "type_cq_questions", "type_cq_stimuli",
        ).associateWith { count("SELECT COUNT(*) FROM $it") }

        val hierarchy = ChapterCqHierarchySource(ChapterCqRepositoryImpl(db.chapterCqDataDao()), "cs1", chapterId)
        val adapter = ChapterCqQuestionRepositoryAdapter(
            store = store, searchStore = store, clipboardStore = store, categoryStore = store, hierarchy = hierarchy,
        )
        val initial = DraftText(stimulus = "উদ্দীপক")
        var confirmed: DraftText? = null
        var saved = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val vm = QuestionEditorViewModel(
                topicId = chapterId,
                repository = adapter,
                draftScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
                importEdit = ImportEditSession(initial) { confirmed = it },
                scopeSpec = CqScopeSpec.CHAPTER,
                editorHierarchyIds = listOf("cs1", chapterId),
            )
            vm.save { saved = true }
        }

        assertTrue(saved)
        assertEquals(initial, confirmed)
        val after = before.keys.associateWith { count("SELECT COUNT(*) FROM $it") }
        assertEquals(before, after)
        // A draft would be stored under app_metadata "draft:..." keys; the import editor must not create one.
        assertEquals(0L, count("SELECT COUNT(*) FROM app_metadata WHERE `key` LIKE 'draft:%'"))
    }
}
