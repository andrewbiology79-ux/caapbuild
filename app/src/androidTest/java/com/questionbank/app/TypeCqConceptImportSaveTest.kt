package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.ConceptSaveOutcome
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqMultiImportSaver
import com.questionbank.app.domain.cqimport.MultiSaveSection
import com.questionbank.app.domain.cqimport.MultiTopic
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Plan ফ৪-ক (Type CQ, real Room database and real image pipeline): the import stores a question TOGETHER with its concept in one
 * transaction; every concept problem leaves the concept out whole and the question is still there; no half concept is ever stored.
 */
@RunWith(AndroidJUnit4::class)
class TypeCqConceptImportSaveTest {
    private val dbName = "type_cq_concept_import_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var pipeline: ImagePipeline
    private lateinit var topicId: String
    private lateinit var secondTopicId: String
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
            secondTopicId = (h.addTopic(c, "টপিক ২") as AddResult.Added).id
        }
        pictures = File(context.cacheDir, "cq_concept_import_pictures").apply { deleteRecursively(); mkdirs() }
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

    /** The real door (the repository), watched, and optionally given a different concept than the saver prepared (to force faults). */
    private class Spy(
        private val inner: CqImportConceptSaver,
        private val change: (ImportConceptDraft?) -> ImportConceptDraft? = { it },
    ) : CqImportConceptSaver {
        val saved = ArrayList<SaveResult.Saved>()
        val fates = ArrayList<ConceptWrite>()
        override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome =
            inner.saveWithConcept(input, change(concept)).also {
                fates += it.concept
                (it.save as? SaveResult.Saved)?.let(saved::add)
            }
    }

    private fun saver(door: CqImportConceptSaver, files: Map<String, File> = emptyMap()) = CqImportSaver(
        topicId = topicId,
        catalogCodes = { setOf("DHA") },
        importImage = { key ->
            val file = files[key] ?: error("ছবি নেই: $key")
            pipeline.importImage(Uri.fromFile(file), ImageScope.TYPE_CQ, reuseSameDigest = true)
        },
        conceptSaver = door,
    )

    private fun files(vararg f: File): Map<String, File> = f.associateBy { FolderImageMatcher.key(it.name) }

    private val resolver: (String) -> BoardResolution = { BoardResolution.Code(it) }

    private fun sub(label: CqLabel, text: String) = ImportSub(label, text, "", null, emptyList(), emptyList())

    /** A question WITH a stimulus (one card) and a concept of the given parts; null concept = none in the file. */
    private fun withStimulus(index: Int, parts: List<ImportConceptPart>?): PreviewItem = CqImportPreview.build(
        ImportQuestion(
            index, "q$index", ImportStimulus("উদ্দীপক $index", null, emptyList(), emptyList()),
            listOf(sub(CqLabel.GA, "গ প্রশ্ন $index"), sub(CqLabel.GHA, "ঘ প্রশ্ন $index")), emptyList(),
            concept = parts?.let { ImportConcept(it) },
        ),
        resolver,
    )

    /** One stand-alone block without a stimulus (one card, the concept belongs to that one question). */
    private fun standAlone(index: Int, parts: List<ImportConceptPart>?): PreviewItem = CqImportPreview.build(
        ImportQuestion(index, "q$index", null, listOf(sub(CqLabel.KA, "একক প্রশ্ন $index")), emptyList(), concept = parts?.let { ImportConcept(it) }),
        resolver,
    )

    private fun fullConcept(image: String) = listOf(
        ImportConceptPart.Heading("কী কী জানতে হবে"),
        ImportConceptPart.Text("\$\\frac{1}{2}\$<br>বাংলা যুক্তাক্ষর ক্ষ্ম"),
        ImportConceptPart.Image(image),
        ImportConceptPart.Heading("বোঝার সহজ উপমা"),
        ImportConceptPart.Text("শেষ"),
    )

    private fun partsOfStimulus(stimulusId: String) = runBlocking {
        val dao = db.typeCqQuestionDao()
        val concept = dao.conceptOfStimulus(stimulusId)
        concept to concept?.let { dao.conceptPartsOf(it.conceptId) }.orEmpty()
    }

    @Test
    fun aQuestionWithAStimulusIsStoredWithItsWholeConceptInReadingOrderAndThePictureWorks() = runBlocking {
        val a = picture("q1_concept_1.png", 0xFFFF0000.toInt())
        val spy = Spy(repo)
        val report = saver(spy, files(a)).run(listOf(withStimulus(1, fullConcept("q1_concept_1.png"))))

        val added = report.outcomes.single() as ImportItemOutcome.Added
        assertEquals(ConceptWrite.Written(5, 1), added.concept)
        val stimulusId = spy.saved.single().stimulusId!!
        val (concept, parts) = partsOfStimulus(stimulusId)
        assertNotNull(concept)
        assertTrue(concept!!.conceptId.startsWith("type_cq_concept_"))
        assertNull(concept.categoryId)
        assertNull(concept.questionId)
        assertEquals(listOf("HEADING", "TEXT", "IMAGE", "HEADING", "TEXT"), parts.map { it.partType })
        assertEquals("কী কী জানতে হবে", parts[0].textContent)
        assertEquals("\$\\frac{1}{2}\$<br>বাংলা যুক্তাক্ষর ক্ষ্ম", parts[1].textContent)
        assertNull(parts[2].textContent)
        assertEquals("শেষ", parts[4].textContent)
        assertTrue(parts.all { it.partId.startsWith("type_cq_conceptp_") })
        // The picture is a real image row of THIS scope, the file exists and decodes.
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images WHERE image_id = '${parts[2].imageId}'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_concepts"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(5L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun aStandAloneQuestionOwnsItsConcept() = runBlocking {
        val spy = Spy(repo)
        val report = saver(spy).run(listOf(standAlone(1, listOf(ImportConceptPart.Heading("শিরোনাম"), ImportConceptPart.Text("লেখা")))))

        assertEquals(ConceptWrite.Written(2, 0), (report.outcomes.single() as ImportItemOutcome.Added).concept)
        val questionId = spy.saved.single().questionIds.single()
        val concept = db.typeCqQuestionDao().conceptOfQuestion(questionId)
        assertNotNull(concept)
        assertNull(concept!!.stimulusId)
        assertEquals(2, db.typeCqQuestionDao().conceptPartsOf(concept.conceptId).size)
    }

    @Test
    fun aQuestionWithoutAConceptIsStoredAsBefore() = runBlocking {
        val report = saver(Spy(repo)).run(listOf(withStimulus(1, null), standAlone(2, null)))
        assertEquals(2, report.added)
        assertTrue(report.outcomes.all { (it as ImportItemOutcome.Added).concept == ConceptWrite.None })
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun aConceptWithAnUnknownPictureIdIsLeftOutWholeAndTheQuestionIsStillThere() = runBlocking {
        // The saver prepared a good concept; the spy adds a part whose picture does not exist (a database-level fault).
        val ghost = Spy(repo) { it?.copy(parts = it.parts + ConceptPart(ConceptPartKind.IMAGE, imageId = "no-such-image")) }
        val report = saver(ghost).run(listOf(withStimulus(1, listOf(ImportConceptPart.Heading("শিরোনাম"), ImportConceptPart.Text("লেখা")))))

        val added = report.outcomes.single() as ImportItemOutcome.Added
        val skipped = added.concept as ConceptWrite.Skipped
        assertTrue(skipped.reason, "ছবি" in skipped.reason)
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_questions"))
        assertEquals(1L, count("SELECT COUNT(DISTINCT stimulus_id) FROM type_cq_questions WHERE stimulus_id IS NOT NULL"))
        assertEquals("no concept row, no half concept", 0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun aMalformedPartIsLeftOutWholeAndTheQuestionIsStillThere() = runBlocking {
        val bad = Spy(repo) { it?.copy(parts = it.parts + ConceptPart(ConceptPartKind.TEXT, text = "   ")) }
        val report = saver(bad).run(listOf(standAlone(1, listOf(ImportConceptPart.Text("লেখা")))))
        assertTrue((report.outcomes.single() as ImportItemOutcome.Added).concept is ConceptWrite.Skipped)
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun severalBlocksWithoutAStimulusHaveNoSingleOwnerSoEvenAForcedConceptIsLeftOut() = runBlocking {
        val item = CqImportPreview.build(
            ImportQuestion(1, "q1", null, listOf(sub(CqLabel.KA, "ক"), sub(CqLabel.KHA, "খ")), emptyList()),
            resolver,
        )
        val forced = Spy(repo) { ImportConceptDraft(listOf(ConceptPart(ConceptPartKind.TEXT, text = "জোর করে"))) }
        val report = saver(forced).run(listOf(item))
        // The saver sent no concept of its own, so its report says "none"; the refusal of the forced one is the door's answer.
        assertEquals(ConceptWrite.None, (report.outcomes.single() as ImportItemOutcome.Added).concept)
        val fate = forced.fates.single()
        assertTrue(fate.toString(), fate is ConceptWrite.Skipped && "উদ্দীপক" in fate.reason)
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    /** Golden check: what the app's own concept reader returns equals what the file said, part by part. */
    @Test
    fun theStoredConceptReadsBackThroughTheConceptRepositoryExactly() = runBlocking {
        val a = picture("q1_concept_1.png", 0xFF0000FF.toInt())
        val spy = Spy(repo)
        saver(spy, files(a)).run(listOf(withStimulus(1, fullConcept("q1_concept_1.png"))))

        val reader = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao(), withImageCleanup = { _, commit -> commit() })
        val parts = reader.load("s-${spy.saved.single().stimulusId}")!!.parts
        assertEquals(
            listOf("কী কী জানতে হবে", "\$\\frac{1}{2}\$<br>বাংলা যুক্তাক্ষর ক্ষ্ম", null, "বোঝার সহজ উপমা", "শেষ"),
            parts.map { if (it.imageId == null) it.text else null },
        )
        assertEquals(1, parts.count { it.imageId != null })
        assertNotNull(parts[2].imageId)
    }

    /** "The question is always added": no concept, a missing picture and no single owner, in one run. */
    @Test
    fun everyConceptProblemStillAddsItsQuestion() = runBlocking {
        val noOwner = CqImportPreview.build(
            ImportQuestion(
                3, "q3", null, listOf(sub(CqLabel.KA, "ক তিন"), sub(CqLabel.KHA, "খ তিন")), emptyList(),
                concept = ImportConcept(listOf(ImportConceptPart.Text("লেখা"))),
            ),
            resolver,
        )
        val report = saver(Spy(repo)).run(
            listOf(withStimulus(1, null), withStimulus(2, listOf(ImportConceptPart.Image("missing.png"))), noOwner),
        )

        assertEquals(3, report.added)
        assertEquals(0, report.conceptsWritten)
        assertEquals(2, report.conceptsSkipped)
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concept_parts"))
    }

    @Test
    fun multiImportStoresEachConceptWithTheQuestionOfItsOwnTopic() = runBlocking {
        val multi = CqMultiImportSaver(
            catalogCodes = { setOf("DHA") },
            importImage = { _, key -> error("ছবি নেই: $key") },
            conceptSaver = repo,
        )
        val report = multi.run(
            listOf(
                MultiSaveSection(MultiTopic(topicId, "টপিক ১"), listOf(withStimulus(1, listOf(ImportConceptPart.Text("প্রথম"))))),
                MultiSaveSection(MultiTopic(secondTopicId, "টপিক ২"), listOf(withStimulus(1, null))),
            ),
        )

        assertEquals(2, report.added)
        assertEquals(listOf(1, 0), report.topics.map { it.report.conceptsWritten })
        val inTopic = "SELECT COUNT(*) FROM type_cq_concepts c JOIN type_cq_stimuli s ON s.stimulus_id = c.stimulus_id WHERE s.topic_id = "
        assertEquals(1L, count("$inTopic'$topicId'"))
        assertEquals(0L, count("$inTopic'$secondTopicId'"))
    }

    @Test
    fun theSameConceptPictureUsedByTwoQuestionsIsOneImageRowAndEachConceptKeepsItAlive() = runBlocking {
        val a = picture("q1_concept_1.png", 0xFF00FF00.toInt())
        val same = picture("q2_concept_1.png", 0xFF00FF00.toInt()) // same pixels, another name
        val spy = Spy(repo)
        val report = saver(spy, files(a, same)).run(
            listOf(
                withStimulus(1, listOf(ImportConceptPart.Image("q1_concept_1.png"))),
                withStimulus(2, listOf(ImportConceptPart.Image("q2_concept_1.png"))),
            ),
        )
        assertEquals(2, report.conceptsWritten)
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_images"))
        assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_concept_parts WHERE part_type = 'IMAGE'"))
    }

    @Test
    fun whenQuestionAndConceptCannotBeStoredTogetherNothingIsLeftAndTheRetryAddsTheQuestionOnce() = runBlocking {
        // First try: the door refuses with a failure for a concept (nothing stored); the saver retries without the concept.
        var firstTry = true
        val flaky = object : CqImportConceptSaver {
            override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome {
                if (concept != null && firstTry) {
                    firstTry = false
                    return ConceptSaveOutcome(SaveResult.Failed("পরীক্ষামূলক ব্যর্থতা"), ConceptWrite.None)
                }
                return repo.saveWithConcept(input, concept)
            }
        }
        val report = saver(flaky).run(listOf(withStimulus(1, listOf(ImportConceptPart.Text("লেখা")))))
        assertTrue((report.outcomes.single() as ImportItemOutcome.Added).concept is ConceptWrite.Skipped)
        assertEquals(1L, count("SELECT COUNT(DISTINCT stimulus_id) FROM type_cq_questions WHERE stimulus_id IS NOT NULL"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_concepts"))
    }
}
