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
import com.questionbank.app.domain.cqimport.CqMultiImportFolder
import com.questionbank.app.domain.cqimport.CqMultiImportPreview
import com.questionbank.app.domain.cqimport.CqMultiImportSaver
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.DuplicateKind
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiChoices
import com.questionbank.app.domain.cqimport.MultiLoadResult
import com.questionbank.app.domain.cqimport.MultiSaveSection
import com.questionbank.app.domain.cqimport.MultiSection
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.domain.cqimport.MultiTopicRead
import com.questionbank.app.domain.hierarchy.AddResult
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
 * 0.2.107: the multi-topic import ("ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর") on the REAL Room database and the REAL image pipeline:
 * real folders on the phone's storage (the app's cache folder), the real folder reader, the preview, the saver and the repository.
 * It does not open the window (no ViewModel, no Compose); it checks that every question lands in ITS OWN topic, that two topics with a
 * picture of the same name keep two different pictures, that a topic that no longer exists fails alone, and that the duplicate warning
 * is made per topic from the cards the database really holds.
 */
@RunWith(AndroidJUnit4::class)
class CqMultiImportSaveTest {
    private val dbName = "cq_multi_import_save_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var pipeline: ImagePipeline
    private lateinit var topic1: String
    private lateinit var topic2: String
    private lateinit var work: File
    private lateinit var base: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao(), beforeWrite = { db.forceFullSync() })
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao()) { db.forceFullSync() }
        runBlocking {
            pipeline.runStartupRecovery()
            val h = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
            val s = (h.addSubject("পদার্থবিজ্ঞান") as AddResult.Added).id
            val c = (h.addChapter(s, "অধ্যায় ১") as AddResult.Added).id
            topic1 = (h.addTopic(c, "গতি") as AddResult.Added).id
            topic2 = (h.addTopic(c, "বল") as AddResult.Added).id
        }
        work = File(context.cacheDir, "cq_multi_import_test").apply { deleteRecursively(); mkdirs() }
        base = File(work, "Create QA")
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
        work.deleteRecursively()
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun picture(dir: File, name: String, color: Int) {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun q(id: String, stimulus: String, text: String, picture: String? = null): String {
        val images = if (picture == null) "" else ""","images":[{"file":"$picture","placement":"TOP"}]"""
        return """{"id":"$id","stimulus":{"text":"$stimulus"$images},"ga":{"text":"$text"}}"""
    }

    private fun json(vararg questions: String) = """{"version":1,"questions":[${questions.joinToString(",")}]}"""

    private fun folderOf(chapter: MultiChapter, topicId: String): File =
        CqMultiImportFolder.topicFolders(chapter, base).first { it.first.id == topicId }.second

    /** Makes the folders, then reads them like the window does. */
    private fun readAll(chapter: MultiChapter): List<MultiTopicRead.Loaded> {
        val d = CqMultiImportFolder.load(chapter, base)
        assertTrue("expected Done but got $d", d is MultiLoadResult.Done)
        return (d as MultiLoadResult.Done).topics.filterIsInstance<MultiTopicRead.Loaded>()
    }

    private fun sectionsOf(loaded: List<MultiTopicRead.Loaded>, existing: Map<String, List<com.questionbank.app.domain.question.SavedGroup>> = emptyMap()): List<MultiSection> {
        val boards = runBlocking { repo.observeBoards().first() }
        return CqMultiImportPreview.sections(loaded, boards, emptyMap(), MultiChoices(), existing)
    }

    private fun saver(loaded: List<MultiTopicRead.Loaded>): CqMultiImportSaver {
        val files = loaded.associate { it.topic.id to it.images }
        return CqMultiImportSaver(
            catalogCodes = { repo.observeBoards().first().map { it.code }.toSet() },
            importImage = { topicId, key ->
                val file = files[topicId]?.get(key) ?: error("ছবি নেই: $topicId/$key")
                pipeline.importImage(Uri.fromFile(file), ImageScope.TYPE_CQ, reuseSameDigest = true)
            },
            conceptSaver = PlainCqImportConceptSaver(save = { repo.saveGroup(it) }),
        )
    }

    @Test
    fun everyQuestionLandsInItsOwnTopicAndTwoPicturesOfTheSameNameStayTwoPictures() {
        runBlocking {
            val chapter = MultiChapter("অধ্যায় ১", listOf(MultiTopic(topic1, "গতি"), MultiTopic(topic2, "বল")))
            assertEquals(2, CqMultiImportFolder.createFolders(chapter, base).created)
            val dir1 = folderOf(chapter, topic1)
            val dir2 = folderOf(chapter, topic2)
            File(dir1, "a.json").writeText(
                json(q("q1", "উদ্দীপক গতি ১", "প্রশ্ন গতি ১", picture = "fig.png"), q("q2", "উদ্দীপক গতি ২", "প্রশ্ন গতি ২")),
            )
            File(dir2, "b.json").writeText(json(q("q1", "উদ্দীপক বল ১", "প্রশ্ন বল ১", picture = "fig.png")))
            picture(dir1, "fig.png", 0xFFFF0000.toInt()) // red in topic 1
            picture(dir2, "fig.png", 0xFF0000FF.toInt()) // blue in topic 2, same file name

            val loaded = readAll(chapter)
            val sections = sectionsOf(loaded)
            assertEquals(3, CqMultiImportPreview.addable(sections))

            val report = saver(loaded).run(sections.map { MultiSaveSection(it.topic, it.items) })
            assertEquals(3, report.added)
            assertEquals(0, report.failed)

            val groups1 = repo.observeGroups(topic1).first()
            val groups2 = repo.observeGroups(topic2).first()
            assertEquals(2, groups1.size)
            assertEquals(1, groups2.size)
            assertTrue(groups1.all { it.stimulusText.startsWith("উদ্দীপক গতি") })
            assertTrue(groups2.all { it.stimulusText.startsWith("উদ্দীপক বল") })

            // different pixels: two stored pictures, each used by one stimulus
            assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_images"))
            assertEquals(2L, count("SELECT COUNT(*) FROM type_cq_stimulus_images"))
            assertEquals(2L, count("SELECT COUNT(DISTINCT image_id) FROM type_cq_stimulus_images"))
        }
    }

    @Test
    fun aTopicThatNoLongerExistsFailsAloneAndWritesNothing() {
        runBlocking {
            val ghost = "ghost-topic-id"
            val chapter = MultiChapter("অধ্যায় ১", listOf(MultiTopic(topic1, "গতি"), MultiTopic(ghost, "বল")))
            CqMultiImportFolder.createFolders(chapter, base)
            File(folderOf(chapter, topic1), "a.json").writeText(json(q("q1", "উদ্দীপক গতি ১", "প্রশ্ন গতি ১")))
            File(folderOf(chapter, ghost), "b.json").writeText(json(q("q1", "উদ্দীপক বল ১", "প্রশ্ন বল ১")))

            val loaded = readAll(chapter)
            val report = saver(loaded).run(sectionsOf(loaded).map { MultiSaveSection(it.topic, it.items) })

            assertEquals(1, report.added)
            assertEquals(1, report.failed)
            val ghostReport = report.topics.first { it.topic.id == ghost }.report
            assertEquals(1, ghostReport.failedItems.size)
            assertTrue(ghostReport.failedItems.single().reason.isNotBlank())
            assertEquals(1, repo.observeGroups(topic1).first().size)
            assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_questions WHERE topic_id = '$ghost'"))
        }
    }

    @Test
    fun theDuplicateWarningIsMadePerTopicFromTheCardsTheDatabaseHolds() {
        runBlocking {
            val chapter = MultiChapter("অধ্যায় ১", listOf(MultiTopic(topic1, "গতি"), MultiTopic(topic2, "বল")))
            CqMultiImportFolder.createFolders(chapter, base)
            val same = json(q("q1", "একই উদ্দীপক", "একই প্রশ্ন"))
            File(folderOf(chapter, topic1), "a.json").writeText(same)
            File(folderOf(chapter, topic2), "b.json").writeText(same)

            val loaded = readAll(chapter)
            // Only topic 1 is saved.
            val first = sectionsOf(loaded)
            val report = saver(loaded).run(listOf(MultiSaveSection(first[0].topic, first[0].items)))
            assertEquals(1, report.added)

            val existing = mapOf(topic1 to repo.observeGroups(topic1).first(), topic2 to repo.observeGroups(topic2).first())
            val again = sectionsOf(readAll(chapter), existing)
            assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), again[0].duplicates)
            assertTrue("topic 2 holds nothing yet, so its copy is not a duplicate", again[1].duplicates.isEmpty())
        }
    }
}
