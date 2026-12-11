package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqMultiImportFolder
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiImportNames
import com.questionbank.app.domain.cqimport.MultiLoadResult
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.domain.cqimport.MultiTopicRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The multi-topic import's folders: names, creating "Multi Create / অধ্যায় / টপিক" and reading every topic folder. Pure JVM with a temporary folder. */
class CqMultiImportFolderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val good = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u"},"ga":{"text":"a"}}]}"""
    private val goodWithPicture = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u","images":[{"file":"fig.png","placement":"TOP"}]},"ga":{"text":"a"}}]}"""

    private fun topic(id: String, name: String) = MultiTopic(id, name)
    private fun chapter(vararg topics: MultiTopic) = MultiChapter("অধ্যায় ১", topics.toList())

    private fun done(r: MultiLoadResult): MultiLoadResult.Done {
        assertTrue("expected Done but got $r", r is MultiLoadResult.Done)
        return r as MultiLoadResult.Done
    }

    // ------------------------------------------------------------------ names

    @Test fun theRootFolderIsMultiCreateInsideTheCreateQaFolder() {
        assertEquals("Multi Create", MultiImportNames.ROOT_FOLDER_NAME)
        val base = File(tmp.root, "00. Create QA")
        assertEquals(File(base, "Multi Create"), CqMultiImportFolder.rootFolder(base))
        assertEquals(File(File(base, "Multi Create"), "অধ্যায় ১"), CqMultiImportFolder.chapterFolder("অধ্যায় ১", base))
    }

    @Test fun aNameThatIsLegalStaysExactlyAsItIs() {
        assertEquals("গতি ও বেগ", MultiImportNames.safeName("গতি ও বেগ"))
        assertEquals("Newton's Laws (1)", MultiImportNames.safeName("Newton's Laws (1)"))
    }

    @Test fun charactersAFileSystemCannotHoldAreReplaced() {
        assertEquals("বল_ভর", MultiImportNames.safeName("বল/ভর"))
        assertEquals("a_b_c_d_e_f_g_h_i", MultiImportNames.safeName("a\\b:c*d?e\"f<g>h|i"))
        assertEquals("a_b", MultiImportNames.safeName("a\tb"))
    }

    @Test fun aNameThatCannotBeAFolderNameBecomesAnUnderscore() {
        assertEquals("_", MultiImportNames.safeName(""))
        assertEquals("_", MultiImportNames.safeName("   "))
        assertEquals("_", MultiImportNames.safeName("."))
        assertEquals("_", MultiImportNames.safeName(".."))
        assertEquals("hidden", MultiImportNames.safeName(".hidden"))
        assertEquals("end", MultiImportNames.safeName("end. "))
    }

    @Test fun aVeryLongNameIsCut() {
        val long = "ক".repeat(500)
        assertEquals(MultiImportNames.MAX_NAME_LENGTH, MultiImportNames.safeName(long).length)
    }

    @Test fun twoTopicsWithTheSameNameGetDifferentFolders() {
        val names = MultiImportNames.folderNames(listOf(topic("1", "গতি"), topic("2", "বল"), topic("3", "গতি"), topic("4", "গতি")))
        assertEquals(listOf("গতি", "বল", "গতি (2)", "গতি (3)"), names)
    }

    @Test fun namesThatDifferOnlyByLetterCaseOrUnicodeFormAreTreatedAsTheSame() {
        val names = MultiImportNames.folderNames(listOf(topic("1", "Force"), topic("2", "FORCE")))
        assertEquals(listOf("Force", "FORCE (2)"), names)
        // YA with nukta written as one character and as two characters is the same name after NFC, so the second one gets a suffix
        val names2 = MultiImportNames.folderNames(listOf(topic("1", "\u09DF"), topic("2", "\u09AF\u09BC")))
        assertEquals(2, names2.toSet().size)
        assertTrue(names2[1].endsWith(" (2)"))
    }

    @Test fun aSuffixNeverCollidesWithAnotherTopicThatIsReallyNamedLikeThat() {
        val names = MultiImportNames.folderNames(listOf(topic("1", "A"), topic("2", "A (2)"), topic("3", "A")))
        assertEquals(3, names.map { MultiImportNames.key(it) }.toSet().size)
        assertEquals("A", names[0])
        assertEquals("A (2)", names[1])
        assertEquals("A (3)", names[2])
    }

    // ------------------------------------------------------------------ creating

    @Test fun createFoldersMakesOneFolderPerTopicInsideMultiCreateAndTheChapter() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        val r = CqMultiImportFolder.createFolders(c, base)
        assertEquals(2, r.created)
        assertEquals(0, r.alreadyThere)
        assertTrue(r.ok)
        assertTrue(File(base, "Multi Create/অধ্যায় ১/গতি").isDirectory)
        assertTrue(File(base, "Multi Create/অধ্যায় ১/বল").isDirectory)
        assertEquals(File(base, "Multi Create/অধ্যায় ১"), r.chapterFolder)
    }

    @Test fun createFoldersNeverTouchesWhatIsAlreadyInsideAFolder() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        val keep = File(base, "Multi Create/অধ্যায় ১/গতি/q.json").also { it.writeText(good) }
        val again = CqMultiImportFolder.createFolders(c, base)
        assertEquals(0, again.created)
        assertEquals(2, again.alreadyThere)
        assertEquals(good, keep.readText())
    }

    @Test fun aNewTopicGetsItsFolderWhileTheOldOnesStay() {
        val base = File(tmp.root, "Create QA")
        CqMultiImportFolder.createFolders(chapter(topic("t1", "গতি")), base)
        val r = CqMultiImportFolder.createFolders(chapter(topic("t1", "গতি"), topic("t2", "বল")), base)
        assertEquals(1, r.created)
        assertEquals(1, r.alreadyThere)
    }

    @Test fun twoChaptersWithDifferentNamesDoNotMix() {
        val base = File(tmp.root, "Create QA")
        CqMultiImportFolder.createFolders(MultiChapter("অধ্যায় ১", listOf(topic("a", "গতি"))), base)
        CqMultiImportFolder.createFolders(MultiChapter("অধ্যায় ২", listOf(topic("b", "বল"))), base)
        assertEquals(listOf("অধ্যায় ১", "অধ্যায় ২"), File(base, "Multi Create").list()!!.sorted())
    }

    @Test fun aTopicFolderThatCannotBeMadeIsReportedAndTheOthersAreStillMade() {
        val base = File(tmp.root, "Create QA")
        val chapterDir = File(base, "Multi Create/অধ্যায় ১").also { it.mkdirs() }
        File(chapterDir, "গতি").writeText("a file where the folder should be")
        val r = CqMultiImportFolder.createFolders(chapter(topic("t1", "গতি"), topic("t2", "বল")), base)
        assertEquals(1, r.created)
        assertEquals(1, r.failed.size)
        assertFalse(r.ok)
        assertTrue(r.failed.single().contains("গতি"))
    }

    // ------------------------------------------------------------------ reading

    @Test fun aChapterWithoutTopicsIsAProblem() {
        val r = CqMultiImportFolder.load(MultiChapter("অধ্যায় ১", emptyList()), File(tmp.root, "x"))
        assertTrue(r is MultiLoadResult.Problem)
        assertTrue((r as MultiLoadResult.Problem).message.contains("কোনো টপিক নেই"))
    }

    @Test fun aMissingChapterFolderAsksForTheCreateButtonAndSaysWhereItLooked() {
        val base = File(tmp.root, "none")
        val r = CqMultiImportFolder.load(chapter(topic("t1", "গতি")), base)
        assertTrue(r is MultiLoadResult.Problem)
        val msg = (r as MultiLoadResult.Problem).message
        assertTrue(msg.contains("ফোল্ডার তৈরি করুন"))
        assertTrue(msg.contains(CqMultiImportFolder.chapterFolder("অধ্যায় ১", base).path))
        assertFalse("reading must not create anything", File(base, "Multi Create").exists())
    }

    @Test fun readingNeverCreatesFolders() {
        val base = File(tmp.root, "Create QA")
        File(base, "Multi Create/অধ্যায় ১").mkdirs()
        CqMultiImportFolder.load(chapter(topic("t1", "গতি")), base)
        assertFalse(File(base, "Multi Create/অধ্যায় ১/গতি").exists())
    }

    @Test fun everyTopicIsReadFromItsOwnFolderInTheOrderOfTheTopicList() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText(good)
        File(base, "Multi Create/অধ্যায় ১/বল/b.json").writeText(good)
        val d = done(CqMultiImportFolder.load(c, base))
        assertEquals(listOf("t1", "t2"), d.topics.map { it.topic.id })
        val loaded = d.topics.filterIsInstance<MultiTopicRead.Loaded>()
        assertEquals(listOf("a.json", "b.json"), loaded.map { it.jsonName })
        assertEquals(1, loaded[0].document.questions.size)
    }

    @Test fun anEmptyFolderIsSkippedWithAReasonAndTheOthersAreStillRead() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/বল/b.json").writeText(good)
        val d = done(CqMultiImportFolder.load(c, base))
        val first = d.topics[0] as MultiTopicRead.Skipped
        assertTrue(first.reason.contains("কোনো JSON ফাইল নেই"))
        assertTrue(d.topics[1] is MultiTopicRead.Loaded)
    }

    @Test fun aWrongJsonSkipsOnlyThatTopic() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText("{ not json")
        File(base, "Multi Create/অধ্যায় ১/বল/b.json").writeText(good)
        val d = done(CqMultiImportFolder.load(c, base))
        val skipped = d.topics[0] as MultiTopicRead.Skipped
        assertTrue(skipped.reason.startsWith("a.json:"))
        assertTrue(d.topics[1] is MultiTopicRead.Loaded)
    }

    @Test fun severalJsonFilesInOneTopicFolderSkipThatTopicAndNameTheFiles() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText(good)
        File(base, "Multi Create/অধ্যায় ১/গতি/b.json").writeText(good)
        val skipped = done(CqMultiImportFolder.load(c, base)).topics.single() as MultiTopicRead.Skipped
        assertTrue(skipped.reason.contains("a.json") && skipped.reason.contains("b.json"))
    }

    @Test fun aTopicWhoseFolderIsMissingIsSkippedAndNothingIsCreated() {
        val base = File(tmp.root, "Create QA")
        File(base, "Multi Create/অধ্যায় ১").mkdirs()
        val d = done(CqMultiImportFolder.load(chapter(topic("t1", "গতি")), base))
        val skipped = d.topics.single() as MultiTopicRead.Skipped
        assertTrue(skipped.reason.contains("ফোল্ডার তৈরি করুন"))
        assertFalse(skipped.folder.exists())
    }

    @Test fun aPictureIsLookedForInTheTopicsOwnFolderOnly() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        val dir1 = File(base, "Multi Create/অধ্যায় ১/গতি")
        val dir2 = File(base, "Multi Create/অধ্যায় ১/বল")
        File(dir1, "a.json").writeText(goodWithPicture)
        File(dir2, "b.json").writeText(goodWithPicture)
        File(dir1, "fig.png").writeBytes(byteArrayOf(1, 2, 3))
        // topic 2 has no picture: its question must be blocked, although topic 1 has a picture of the same name
        val d = done(CqMultiImportFolder.load(c, base))
        val one = d.topics[0] as MultiTopicRead.Loaded
        val two = d.topics[1] as MultiTopicRead.Loaded
        assertEquals(1, one.images.size)
        assertEquals(File(dir1, "fig.png"), one.images.values.single())
        assertTrue(two.images.isEmpty())
        assertFalse(one.document.questions.single().hasErrors)
        assertTrue(two.document.questions.single().hasErrors)
    }

    @Test fun twoTopicsWithAPictureOfTheSameNameKeepTheirOwnFiles() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "বল"))
        CqMultiImportFolder.createFolders(c, base)
        val dir1 = File(base, "Multi Create/অধ্যায় ১/গতি")
        val dir2 = File(base, "Multi Create/অধ্যায় ১/বল")
        File(dir1, "a.json").writeText(goodWithPicture)
        File(dir2, "b.json").writeText(goodWithPicture)
        File(dir1, "fig.png").writeBytes(byteArrayOf(1, 2, 3))
        File(dir2, "fig.png").writeBytes(byteArrayOf(9, 9, 9, 9))
        val d = done(CqMultiImportFolder.load(c, base))
        val files = d.topics.map { (it as MultiTopicRead.Loaded).images.values.single() }
        assertEquals(listOf(File(dir1, "fig.png"), File(dir2, "fig.png")), files)
    }

    @Test fun aFolderThatBelongsToNoTopicIsReportedNotRead() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/পুরনো নাম").mkdirs()
        File(base, "Multi Create/অধ্যায় ১/পুরনো নাম/x.json").writeText(good)
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText(good)
        val d = done(CqMultiImportFolder.load(c, base))
        assertEquals(listOf("পুরনো নাম"), d.unknownFolders)
        assertEquals(1, d.topics.size)
    }

    @Test fun aDifferentChaptersFolderIsNeverReadHere() {
        val base = File(tmp.root, "Create QA")
        CqMultiImportFolder.createFolders(MultiChapter("অধ্যায় ২", listOf(topic("x", "গতি"))), base)
        File(base, "Multi Create/অধ্যায় ২/গতি/a.json").writeText(good)
        // chapter 1 has its own (empty) folder
        val c = chapter(topic("t1", "গতি"))
        CqMultiImportFolder.createFolders(c, base)
        val d = done(CqMultiImportFolder.load(c, base))
        assertNotNull(d.topics.single() as? MultiTopicRead.Skipped)
        assertTrue(d.unknownFolders.isEmpty())
    }
}
