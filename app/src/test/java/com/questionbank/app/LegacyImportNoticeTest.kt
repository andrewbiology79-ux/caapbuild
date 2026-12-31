package com.questionbank.app

import com.questionbank.app.domain.cqimport.LegacyImportFiles
import com.questionbank.app.domain.cqimport.LegacyImportNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Plan ফ১-খ: the message about old files lying directly in "00. Create QA". Pure JVM with a temporary folder. */
class LegacyImportNoticeTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun root() = File(tmp.root, "00. Create QA").also { it.mkdirs() }
    private fun file(dir: File, name: String, bytes: ByteArray = byteArrayOf(1)) = File(dir, name).also { it.writeBytes(bytes) }

    @Test fun anEmptyRootGivesNoMessage() {
        val r = root()
        assertTrue(LegacyImportNotice.scan(r).isEmpty)
        assertNull(LegacyImportNotice.messageFor(r))
    }

    @Test fun aMissingOrNotAFolderRootGivesNoMessage() {
        assertNull(LegacyImportNotice.messageFor(File(tmp.root, "nothing-here")))
        val plainFile = file(tmp.root, "a-file")
        assertNull(LegacyImportNotice.messageFor(plainFile))
    }

    @Test fun theTwoScopeFoldersAreNeverCounted() {
        val r = root()
        File(r, "Type Wise").mkdirs(); File(r, "Chapter Wise").mkdirs()
        file(File(r, "Type Wise"), "q.json"); file(File(r, "Chapter Wise"), "q.png")
        assertTrue(LegacyImportNotice.scan(r).isEmpty)
        assertNull(LegacyImportNotice.messageFor(r))
    }

    @Test fun scopeFolderNamesAreMatchedIgnoringLetterCase() {
        val r = root()
        File(r, "type cq").mkdirs()
        assertNull(LegacyImportNotice.messageFor(r))
    }

    @Test fun oldJsonAndPicturesAreCounted() {
        val r = root()
        file(r, "a.json"); file(r, "B.JSON")
        file(r, "p1.png"); file(r, "p2.JPG"); file(r, "p3.jpeg"); file(r, "p4.webp")
        assertEquals(LegacyImportFiles(2, 4, false), LegacyImportNotice.scan(r))
    }

    @Test fun theOldMultiCreateFolderIsFoundAlsoWithAnotherLetterCase() {
        val r = root()
        File(File(File(r, "Multi Create"), "অধ্যায় ১"), "টপিক").mkdirs()
        assertEquals(LegacyImportFiles(0, 0, true), LegacyImportNotice.scan(r))
        val r2 = File(tmp.root, "second").also { it.mkdirs() }
        File(r2, "multi create").mkdirs()
        assertTrue(LegacyImportNotice.scan(r2).hasOldMultiCreate)
    }

    @Test fun thePersonsOwnOtherThingsAreNotMentioned() {
        val r = root()
        file(r, "notes.txt"); file(r, "paper.pdf"); file(r, ".nomedia"); file(r, ".hidden.json"); file(r, ".hidden.png")
        File(r, "My PDFs").mkdirs(); File(r, ".thumbs").mkdirs()
        assertTrue(LegacyImportNotice.scan(r).isEmpty)
        assertNull(LegacyImportNotice.messageFor(r))
    }

    @Test fun theMessageNamesWhatLiesThereInBengaliDigits() {
        val m = LegacyImportNotice.message(LegacyImportFiles(jsonCount = 2, pictureCount = 12, hasOldMultiCreate = true))
        assertNotNull(m)
        m!!
        assertTrue(m.startsWith("আগের ফাইল/ফোল্ডার নতুন ফোল্ডারে (Type Wise বা Chapter Wise) সরান।"))
        assertTrue(m.contains("২টি JSON ফাইল"))
        assertTrue(m.contains("১২টি ছবি"))
        assertTrue(m.contains("পুরোনো \"Multi Create\" ফোল্ডার"))
        // The real folder name "00. Create QA" keeps its ASCII digits; every number the message itself counts must be Bengali.
        val rootName = "\"00. Create QA\""
        assertTrue("the root folder is named as it is on the phone", m.contains(rootName))
        assertFalse("no ASCII digits outside the folder name", m.replace(rootName, "").any { it in '0'..'9' })
    }

    @Test fun onlyTheKindsThatArePresentAreNamed() {
        val m = LegacyImportNotice.message(LegacyImportFiles(jsonCount = 0, pictureCount = 3, hasOldMultiCreate = false))!!
        assertTrue(m.contains("৩টি ছবি"))
        assertFalse(m.contains("JSON ফাইল"))
        assertFalse(m.contains("Multi Create"))
    }

    @Test fun nothingIsMovedCopiedOrDeletedAndLookingTwiceGivesTheSameAnswer() {
        val r = root()
        val a = file(r, "a.json", byteArrayOf(5, 6)); val p = file(r, "p.png", byteArrayOf(7))
        val multi = File(File(r, "Multi Create"), "x").also { it.mkdirs() }
        val inner = file(multi, "t.json", byteArrayOf(8))
        val first = LegacyImportNotice.messageFor(r)
        val second = LegacyImportNotice.messageFor(r)
        assertEquals(first, second)
        assertTrue(a.isFile && p.isFile && inner.isFile)
        assertEquals(listOf<Byte>(5, 6), a.readBytes().toList())
        assertEquals(listOf("Multi Create", "a.json", "p.png"), r.listFiles()!!.map { it.name }.sorted())
    }

    @Test fun theMessageGoesAwayOnceTheFilesAreMovedByHand() {
        val r = root()
        val old = file(r, "a.json")
        assertNotNull(LegacyImportNotice.messageFor(r))
        File(r, "Type Wise").mkdirs()
        assertTrue(old.renameTo(File(File(r, "Type Wise"), "a.json")))
        assertNull(LegacyImportNotice.messageFor(r))
    }
}
