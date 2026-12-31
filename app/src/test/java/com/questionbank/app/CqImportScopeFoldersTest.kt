package com.questionbank.app

import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.CqMultiImportFolder
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiLoadResult
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.domain.cqimport.MultiTopicRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Plan ফ১-ক: "00. Create QA" holds two separate folders, "Type CQ" and "Chapter CQ". Each import screen reads only its own folder;
 * "Multi Create" lives inside "Type CQ". Pure JVM with a temporary folder (no Android).
 */
class CqImportScopeFoldersTest {
    @get:Rule val tmp = TemporaryFolder()

    private val withPicture = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u","images":[{"file":"q01_stim_top_1.png","placement":"TOP"}]},"ga":{"text":"a"}}]}"""
    private val plain = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u"},"ga":{"text":"a"}}]}"""

    private fun root() = File(tmp.root, "00. Create QA")
    private fun typeDir() = CqImportFolder.folderFor(CqScopeSpec.TYPE, root())
    private fun chapterDir() = CqImportFolder.folderFor(CqScopeSpec.CHAPTER, root())

    @Test fun theScopeFolderNamesLiveInTheScopeSpecOnly() {
        assertEquals("Type Wise", CqScopeSpec.TYPE.importFolderName)
        assertEquals("Chapter Wise", CqScopeSpec.CHAPTER.importFolderName)
        assertNotEquals(CqScopeSpec.TYPE.importFolderName, CqScopeSpec.CHAPTER.importFolderName)
    }

    @Test fun eachScopeFolderIsInsideTheRoot() {
        assertEquals(File(root(), "Type Wise"), typeDir())
        assertEquals(File(root(), "Chapter Wise"), chapterDir())
        assertEquals(root(), typeDir().parentFile)
        assertEquals(root(), chapterDir().parentFile)
        assertEquals(File(CqImportFolder.DEFAULT_PATH, "Type Wise"), CqImportFolder.folderFor(CqScopeSpec.TYPE))
        assertEquals(File(CqImportFolder.DEFAULT_PATH, "Chapter Wise"), CqImportFolder.folderFor(CqScopeSpec.CHAPTER))
    }

    @Test fun aFileInOneScopeFolderIsInvisibleToTheOther() {
        typeDir().mkdirs(); chapterDir().mkdirs()
        File(typeDir(), "only-type.json").writeText(plain)
        File(chapterDir(), "only-chapter.json").writeText(plain)
        val t = CqImportFolder.load(typeDir()) as FolderLoadResult.Loaded
        val c = CqImportFolder.load(chapterDir()) as FolderLoadResult.Loaded
        assertEquals("only-type.json", t.jsonFile.name)
        assertEquals("only-chapter.json", c.jsonFile.name)
    }

    @Test fun theSameFileNameInBothFoldersStaysTwoIndependentFiles() {
        typeDir().mkdirs(); chapterDir().mkdirs()
        File(typeDir(), "q.json").writeText(withPicture)
        File(chapterDir(), "q.json").writeText(withPicture)
        // The picture exists only in Type CQ: Chapter CQ must NOT find it in the other folder.
        File(typeDir(), "q01_stim_top_1.png").writeBytes(byteArrayOf(1, 2, 3))
        val t = CqImportFolder.load(typeDir()) as FolderLoadResult.Loaded
        val c = CqImportFolder.load(chapterDir()) as FolderLoadResult.Loaded
        assertEquals(0, t.document.errorCount)
        assertTrue("Chapter must not borrow a picture from Type Wise", c.document.errorCount > 0)
        assertTrue(t.images.values.all { it.parentFile == typeDir() })
        assertTrue(c.images.isEmpty())
    }

    @Test fun theMultiCreateSubFolderInsideTypeCqIsNotReadAsAnImportFolder() {
        typeDir().mkdirs()
        File(typeDir(), "single.json").writeText(plain)
        val multi = File(File(File(typeDir(), "Multi Create"), "অধ্যায় ১"), "টপিক ক")
        multi.mkdirs()
        File(multi, "topic.json").writeText(plain)
        File(multi, "q01_stim_top_1.png").writeBytes(byteArrayOf(1))
        val r = CqImportFolder.load(typeDir()) as FolderLoadResult.Loaded
        assertEquals("single.json", r.jsonFile.name)
        assertTrue(r.images.isEmpty())
    }

    @Test fun multiCreateIsInsideTheTypeCqFolder() {
        val base = typeDir()
        assertEquals(File(base, "Multi Create"), CqMultiImportFolder.rootFolder(base))
        val chapter = MultiChapter("অধ্যায় ১", listOf(MultiTopic("t1", "গতি")))
        val made = CqMultiImportFolder.createFolders(chapter, base)
        assertEquals(1, made.created)
        assertTrue(File(File(File(base, "Multi Create"), "অধ্যায় ১"), "গতি").isDirectory)
        // Nothing was made next to it, and nothing in the Chapter CQ folder.
        assertTrue(!chapterDir().exists())
        assertEquals(listOf("Multi Create"), base.listFiles()!!.map { it.name })
    }

    @Test fun multiCreateReadsItsOwnTopicFolderUnderTypeCq() {
        val base = typeDir()
        val chapter = MultiChapter("অধ্যায় ১", listOf(MultiTopic("t1", "গতি")))
        CqMultiImportFolder.createFolders(chapter, base)
        val topicDir = CqMultiImportFolder.topicFolders(chapter, base).single().second
        File(topicDir, "t.json").writeText(plain)
        val done = CqMultiImportFolder.load(chapter, base) as MultiLoadResult.Done
        assertTrue(done.topics.single() is MultiTopicRead.Loaded)
    }

    @Test fun aMissingScopeFolderIsCreatedEmptyAndOnlyThatOne() {
        val r = CqImportFolder.load(chapterDir(), createIfMissing = true)
        assertTrue(r is FolderLoadResult.Problem)
        assertTrue(chapterDir().isDirectory)
        assertEquals(0, chapterDir().listFiles()!!.size)
        assertTrue("the other scope's folder must not appear", !typeDir().exists())
    }

    @Test fun nothingIsMovedOrDeletedInTheRoot() {
        root().mkdirs()
        val old = File(root(), "old.json").also { it.writeText(plain) }
        val oldPic = File(root(), "old.png").also { it.writeBytes(byteArrayOf(9)) }
        CqImportFolder.load(typeDir(), createIfMissing = true)
        CqImportFolder.load(chapterDir(), createIfMissing = true)
        assertTrue(old.isFile && oldPic.isFile)
        assertEquals(plain, old.readText())
        assertEquals(listOf(9.toByte()), oldPic.readBytes().toList())
    }

    @Test fun oldFilesInTheRootAreNotReadByEitherScope() {
        root().mkdirs()
        File(root(), "old.json").writeText(plain)
        typeDir().mkdirs(); chapterDir().mkdirs()
        val t = CqImportFolder.load(typeDir())
        val c = CqImportFolder.load(chapterDir())
        assertTrue(t is FolderLoadResult.Problem && c is FolderLoadResult.Problem)
    }
}
