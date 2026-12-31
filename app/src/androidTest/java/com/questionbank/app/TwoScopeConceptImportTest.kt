package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.ConceptSaveOutcome
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportConcept
import com.questionbank.app.domain.cqimport.ImportConceptDraft
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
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
import java.io.File

/**
 * Plan ফ৪-খ, the two tests that were still open: (1) both scopes in ONE database, same file name and same concept text in two
 * folders: nothing mixes; (2) the life cycle of a concept picture: one picture under two names is one image row with two
 * references, deleting one card keeps it, deleting both makes it an orphan that is cleaned, and it is never deleted while
 * a concept part still points at it.
 */
@RunWith(AndroidJUnit4::class)
class TwoScopeConceptImportTest {
    private val dbName = "two_scope_concept_import_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var typeRepo: TypeCqQuestionRepositoryImpl
    private lateinit var chapterStore: ChapterCqQuestionStoreImpl
    private lateinit var pipeline: ImagePipeline
    private lateinit var topicId: String
    private val chapterId = "cc1"
    private lateinit var typeFolder: File
    private lateinit var chapterFolder: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        typeRepo = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao(), beforeWrite = { db.forceFullSync() })
        chapterStore = ChapterCqQuestionStoreImpl(
            dao = db.chapterCqDataDao(),
            sharedDao = db.sharedDataDao(),
            ftsMatch = { id, match -> db.chapterCqFtsMatch(id, match) },
            beforeWrite = { db.forceFullSync() },
        )
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao()) { db.forceFullSync() }
        runBlocking {
            pipeline.runStartupRecovery()
            val h = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
            val s = (h.addSubject("রসায়ন") as AddResult.Added).id
            val c = (h.addChapter(s, "অধ্যায় ১") as AddResult.Added).id
            topicId = (h.addTopic(c, "টপিক ১") as AddResult.Added).id
            db.chapterCqDataDao().insertSubject(ChapterCqSubjectsEntity("cs1", "পদার্থ", 0, 1, 1))
            db.chapterCqDataDao().insertChapter(ChapterCqChaptersEntity(chapterId, "cs1", "অধ্যায় ২", 0, 1, 1))
        }
        val root = File(context.cacheDir, "two_scope_concept_pictures").apply { deleteRecursively(); mkdirs() }
        typeFolder = File(root, "Type Wise").apply { mkdirs() }
        chapterFolder = File(root, "Chapter Wise").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
        File(context.cacheDir, "two_scope_concept_pictures").deleteRecursively()
    }

    private fun picture(folder: File, name: String, color: Int): File {
        val file = File(folder, name)
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private val resolver: (String) -> BoardResolution = { BoardResolution.Code(it) }

    private fun card(index: Int, parts: List<ImportConceptPart>): PreviewItem = CqImportPreview.build(
        ImportQuestion(
            index, "q$index", ImportStimulus("উদ্দীপক $index", null, emptyList(), emptyList()),
            listOf(ImportSub(CqLabel.GA, "গ প্রশ্ন $index", "", null, emptyList(), emptyList())), emptyList(),
            concept = ImportConcept(parts),
        ),
        resolver,
    )

    /** Wraps a real door and remembers each saved card, so a test can delete exactly that card afterwards. */
    private class Recorder(private val inner: CqImportConceptSaver) : CqImportConceptSaver {
        val saved = ArrayList<SaveResult.Saved>()
        override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome =
            inner.saveWithConcept(input, concept).also { (it.save as? SaveResult.Saved)?.let(saved::add) }
    }

    private fun typeSaver(door: CqImportConceptSaver, folder: File) = CqImportSaver(
        topicId = topicId,
        catalogCodes = { emptySet() },
        importImage = { key ->
            val file = folder.listFiles().orEmpty().firstOrNull { FolderImageMatcher.key(it.name) == key } ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), ImageScope.TYPE_CQ, reuseSameDigest = true)
        },
        conceptSaver = door,
    )

    private fun chapterSaver(door: CqImportConceptSaver, folder: File) = CqImportSaver(
        topicId = chapterId,
        catalogCodes = { emptySet() },
        importImage = { key ->
            val file = folder.listFiles().orEmpty().firstOrNull { FolderImageMatcher.key(it.name) == key } ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), ImageScope.CHAPTER_CQ, reuseSameDigest = true)
        },
        conceptSaver = door,
        containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
    )

    private fun typeReader() = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
    private fun chapterReader() = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())

    // ---- (1) the two scopes never mix -------------------------------------------------------------------------------------------

    @Test
    fun sameFileNameAndSameConceptTextInTwoFoldersStayInTheirOwnScope() = runBlocking {
        picture(typeFolder, "q01_concept_1.png", 0xFFFF0000.toInt())
        picture(chapterFolder, "q01_concept_1.png", 0xFF0000FF.toInt())
        val parts = listOf(
            ImportConceptPart.Heading("মূল কনসেপ্ট"),
            ImportConceptPart.Text("একই লেখা \$x^2\$<br>ক্ষ্ম"),
            ImportConceptPart.Image("q01_concept_1.png"),
        )
        val typeDoor = Recorder(typeRepo)
        val chapterDoor = Recorder(chapterStore)

        val typeReport = typeSaver(typeDoor, typeFolder).run(listOf(card(1, parts)))
        val chapterReport = chapterSaver(chapterDoor, chapterFolder).run(listOf(card(1, parts)))

        assertEquals(ConceptWrite.Written(3, 1), (typeReport.outcomes.single() as ImportItemOutcome.Added).concept)
        assertEquals(ConceptWrite.Written(3, 1), (chapterReport.outcomes.single() as ImportItemOutcome.Added).concept)
        // Each scope table holds exactly its own concept, part rows and picture.
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(3L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
        assertEquals(3L, count("SELECT COUNT(*) FROM chapter_cq_concept_parts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))

        val typeConcept = typeReader().load("s-${typeDoor.saved.single().stimulusId}")!!
        val chapterConcept = chapterReader().load("s-${chapterDoor.saved.single().stimulusId}")!!
        assertTrue(typeConcept.id.startsWith("type_cq_concept_"))
        assertTrue(chapterConcept.id.startsWith("chapter_cq_concept_"))
        assertTrue(typeConcept.parts.all { it.id.startsWith("type_cq_conceptp_") })
        assertTrue(chapterConcept.parts.all { it.id.startsWith("chapter_cq_conceptp_") })
        assertEquals(typeConcept.parts[1].text, chapterConcept.parts[1].text)

        // The picture ids belong to one scope each: the other scope has no such row, and the file sits in that scope's folder.
        val typeImage = typeConcept.parts[2].imageId!!
        val chapterImage = chapterConcept.parts[2].imageId!!
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_images WHERE image_id = '$typeImage'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_images WHERE image_id = '$chapterImage'"))
        val typeFile = pipeline.fileForImage(typeImage, ImageScope.TYPE_CQ)
        val chapterFile = pipeline.fileForImage(chapterImage, ImageScope.CHAPTER_CQ)
        assertNotNull(typeFile)
        assertNotNull(chapterFile)
        assertTrue(typeFile!!.path.contains("type_cq"))
        assertTrue(chapterFile!!.path.contains("chapter_cq"))
        assertNull(pipeline.fileForImage(typeImage, ImageScope.CHAPTER_CQ))
        assertNull(pipeline.fileForImage(chapterImage, ImageScope.TYPE_CQ))

        // Each reader sees only its own card: the other scope's key finds nothing.
        assertNull(typeReader().load("s-${chapterDoor.saved.single().stimulusId}"))
        assertNull(chapterReader().load("s-${typeDoor.saved.single().stimulusId}"))
    }

    @Test
    fun importingIntoOneScopeLeavesTheOtherScopeEmpty() = runBlocking {
        picture(typeFolder, "q01_concept_1.png", 0xFF00FF00.toInt())
        val parts = listOf(ImportConceptPart.Text("শুধু Type"), ImportConceptPart.Image("q01_concept_1.png"))
        typeSaver(Recorder(typeRepo), typeFolder).run(listOf(card(1, parts)))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concept_parts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions"))

        picture(chapterFolder, "q02_concept_1.png", 0xFFFFFF00.toInt())
        chapterSaver(Recorder(chapterStore), chapterFolder)
            .run(listOf(card(2, listOf(ImportConceptPart.Text("শুধু Chapter"), ImportConceptPart.Image("q02_concept_1.png")))))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
    }

    // ---- (2) the life cycle of a concept picture ------------------------------------------------------------------------------

    private suspend fun lifecycle(scope: ImageScope) {
        val type = scope == ImageScope.TYPE_CQ
        val folder = if (type) typeFolder else chapterFolder
        val table = if (type) "type_cq_images" else "chapter_cq_images"
        // The same bytes under two names (the owner crops one figure twice for two cards).
        val a = picture(folder, "q01_concept_2.png", 0xFF123456.toInt())
        val b = picture(folder, "q05_concept_1.png", 0xFF123456.toInt())
        val door = Recorder(if (type) typeRepo else chapterStore)
        val saver = if (type) typeSaver(door, folder) else chapterSaver(door, folder)
        val report = saver.run(
            listOf(
                card(1, listOf(ImportConceptPart.Image(a.name))),
                card(5, listOf(ImportConceptPart.Image(b.name))),
            ),
        )
        assertEquals(2, report.conceptsWritten)

        val reader = if (type) typeReader() else chapterReader()
        val first = door.saved[0]
        val second = door.saved[1]
        val imageId = reader.load("s-${first.stimulusId}")!!.parts.single().imageId!!
        assertEquals(imageId, reader.load("s-${second.stimulusId}")!!.parts.single().imageId)
        fun refs(): Int = runBlocking {
            if (type) db.mediaDataDao().typeImageReferenceCount(imageId) else db.mediaDataDao().chapterImageReferenceCount(imageId)
        }
        // One image row, two references, the file is there.
        assertEquals(1L, count("SELECT COUNT(*) FROM $table"))
        assertEquals(2, refs())
        val file = pipeline.fileForImage(imageId, scope)!!
        assertTrue(file.exists())
        // While a concept part points at it the picture is never deleted.
        assertFalse(pipeline.deleteImage(imageId, scope))

        fun deleteCard(saved: SaveResult.Saved) = runBlocking {
            if (type) {
                assertTrue(db.typeCqQuestionDao().deleteGroup(topicId, saved.stimulusId, saved.questionIds))
            } else {
                assertTrue(db.chapterCqDataDao().deleteQuestionGroupsInChapter(chapterId, emptyList(), listOf(saved.stimulusId!!)))
            }
        }

        // One card gone: its part went with it, the other card still has the picture.
        deleteCard(first)
        assertEquals(1, refs())
        assertEquals(1L, count("SELECT COUNT(*) FROM $table"))
        assertTrue(file.exists())
        assertFalse(pipeline.deleteImage(imageId, scope))
        assertEquals(imageId, reader.load("s-${second.stimulusId}")!!.parts.single().imageId)

        // Both gone: nothing refers to it any more, it is an orphan and the cleanup removes the row and the file.
        deleteCard(second)
        assertEquals(0, refs())
        assertTrue(pipeline.deleteImage(imageId, scope))
        assertEquals(0L, count("SELECT COUNT(*) FROM $table"))
        assertFalse(file.exists())
    }

    @Test
    fun aTypeConceptPictureLivesAsLongAsAnyCardNeedsIt() = runBlocking { lifecycle(ImageScope.TYPE_CQ) }

    @Test
    fun aChapterConceptPictureLivesAsLongAsAnyCardNeedsIt() = runBlocking { lifecycle(ImageScope.CHAPTER_CQ) }

    @Test
    fun deletingTheCardsOfOneScopeNeverTouchesThePicturesOfTheOther() = runBlocking {
        picture(typeFolder, "q01_concept_1.png", 0xFFAA0000.toInt())
        picture(chapterFolder, "q01_concept_1.png", 0xFF0000AA.toInt())
        val parts = listOf(ImportConceptPart.Image("q01_concept_1.png"))
        val typeDoor = Recorder(typeRepo)
        val chapterDoor = Recorder(chapterStore)
        typeSaver(typeDoor, typeFolder).run(listOf(card(1, parts)))
        chapterSaver(chapterDoor, chapterFolder).run(listOf(card(1, parts)))
        val chapterImage = chapterReader().load("s-${chapterDoor.saved.single().stimulusId}")!!.parts.single().imageId!!
        val chapterFile = pipeline.fileForImage(chapterImage, ImageScope.CHAPTER_CQ)!!

        val t = typeDoor.saved.single()
        assertTrue(db.typeCqQuestionDao().deleteGroup(topicId, t.stimulusId, t.questionIds))

        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_images"))
        assertEquals(1, db.mediaDataDao().chapterImageReferenceCount(chapterImage))
        assertTrue(chapterFile.exists())
        assertNotNull(chapterReader().load("s-${chapterDoor.saved.single().stimulusId}"))
        // CqScopeSpec names the two folders apart (the static gate checks the same in the source).
        assertEquals("Type Wise", CqScopeSpec.TYPE.importFolderName)
        assertEquals("Chapter Wise", CqScopeSpec.CHAPTER.importFolderName)
    }
}
