package com.questionbank.app

import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.FolderLoadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Step 3 of the plan 2026-11-29: finding the JSON and the pictures in the import folder. Pure JVM with a temporary folder. */
class CqImportFolderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val json = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u","images":[{"file":"q1_stim_top_1.png","placement":"TOP"}]},"ga":{"text":"a"}}]}"""

    private fun problem(r: FolderLoadResult): String {
        if (r !is FolderLoadResult.Problem) fail("expected a problem")
        return (r as FolderLoadResult.Problem).message
    }

    @Test fun theRootFolderPathIsKeptInOnePlaceAndTheScopeFoldersSitInsideIt() {
        assertEquals("/storage/emulated/0/Download/00. QB Collection SQL/00. Create QA", CqImportFolder.DEFAULT_PATH)
        assertEquals(CqImportFolder.DEFAULT_PATH + "/Type Wise", CqImportFolder.folderFor(CqScopeSpec.TYPE).path)
        assertEquals(CqImportFolder.DEFAULT_PATH + "/Chapter Wise", CqImportFolder.folderFor(CqScopeSpec.CHAPTER).path)
    }

    @Test fun aMissingFolderIsReportedWithThePathSearched() {
        val missing = File(tmp.root, "nope")
        val msg = problem(CqImportFolder.load(missing))
        assertTrue(msg.contains("পাওয়া যায়নি"))
        assertTrue(msg.contains(missing.path))
    }

    @Test fun aMissingFolderIsCreatedEmptyWhenAsked() {
        val missing = File(tmp.root, "a/b/Create QA")
        val msg = problem(CqImportFolder.load(missing, createIfMissing = true))
        assertTrue(msg.contains("তৈরি করা হয়েছে"))
        assertTrue(missing.isDirectory)
        assertEquals(0, missing.listFiles()!!.size)
    }

    @Test fun aMissingFolderIsNotCreatedByDefault() {
        val missing = File(tmp.root, "keep-missing")
        problem(CqImportFolder.load(missing))
        assertTrue(!missing.exists())
    }

    @Test fun aFolderThatCannotBeCreatedIsReported() {
        val blocker = tmp.newFile("blocker")
        val msg = problem(CqImportFolder.load(File(blocker, "sub"), createIfMissing = true))
        assertTrue(msg.contains("তৈরি করা যায়নি"))
    }

    @Test fun aFileInsteadOfAFolderIsReported() {
        val f = tmp.newFile("x.txt")
        assertTrue(problem(CqImportFolder.load(f)).contains("ফোল্ডার নয়"))
    }

    @Test fun noJsonIsAProblem() {
        val dir = tmp.newFolder("a")
        File(dir, "a.png").writeBytes(byteArrayOf(1))
        assertTrue(problem(CqImportFolder.load(dir)).contains("কোনো JSON ফাইল নেই"))
    }

    /** Plan Q২ (step 5): several JSON files -> the person picks one; the names are listed in file-name order. */
    @Test fun manyJsonFilesAskThePersonToChoose() {
        val dir = tmp.newFolder("m")
        File(dir, "two.JSON").writeText(json)
        File(dir, "one.json").writeText(json)
        File(dir, "q1_stim_top_1.png").writeBytes(byteArrayOf(1))
        val r = CqImportFolder.load(dir)
        if (r !is FolderLoadResult.ChooseJson) fail("expected ChooseJson")
        r as FolderLoadResult.ChooseJson
        assertEquals(listOf("one.json", "two.JSON"), r.jsonNames)
        assertEquals(dir, r.folder)
    }

    @Test fun aChosenJsonIsLoadedEvenWhenThereAreSeveral() {
        val dir = tmp.newFolder("p")
        File(dir, "one.json").writeText(json)
        File(dir, "two.json").writeText("{ broken")
        File(dir, "q1_stim_top_1.png").writeBytes(byteArrayOf(1))
        val r = CqImportFolder.load(dir, jsonName = "one.json") as FolderLoadResult.Loaded
        assertEquals("one.json", r.jsonFile.name)
        assertEquals(1, r.document.questions.size)
        // The other file is not read at all: choosing it shows its own error.
        assertTrue(problem(CqImportFolder.load(dir, jsonName = "two.json")).startsWith("two.json:"))
    }

    @Test fun aChosenJsonThatIsGoneIsAProblem() {
        val dir = tmp.newFolder("g")
        File(dir, "one.json").writeText(json)
        val msg = problem(CqImportFolder.load(dir, jsonName = "gone.json"))
        assertTrue(msg.contains("gone.json") && msg.contains("খোঁজা হয়েছে"))
    }

    @Test fun aSingleJsonNeedsNoChoice() {
        val dir = tmp.newFolder("s")
        File(dir, "only.json").writeText(json)
        File(dir, "q1_stim_top_1.png").writeBytes(byteArrayOf(1))
        assertEquals("only.json", (CqImportFolder.load(dir) as FolderLoadResult.Loaded).jsonFile.name)
    }

    @Test fun anUnreadableJsonNamesTheFile() {
        val dir = tmp.newFolder("b")
        File(dir, "q.json").writeText("{ broken")
        val msg = problem(CqImportFolder.load(dir))
        assertTrue(msg.startsWith("q.json:"))
        assertTrue(msg.contains("JSON পড়া যায়নি"))
    }

    @Test fun jsonAndPicturesAreReadAndChecked() {
        val dir = tmp.newFolder("c")
        File(dir, "questions.json").writeText(json)
        File(dir, "Q1_STIM_TOP_1.PNG").writeBytes(byteArrayOf(1, 2, 3))
        File(dir, "extra.png").writeBytes(byteArrayOf(1))
        File(dir, "sub").mkdir()
        val r = CqImportFolder.load(dir) as FolderLoadResult.Loaded
        assertEquals("questions.json", r.jsonFile.name)
        assertEquals(0, r.document.errorCount)
        assertEquals(1, r.document.fileIssues.size) // extra.png is unused
        assertEquals("Q1_STIM_TOP_1.PNG", r.images.getValue(FolderImageMatcher.key("q1_stim_top_1.png")).name)
    }

    @Test fun aMissingPictureMakesOnlyThatQuestionWrong() {
        val dir = tmp.newFolder("d")
        File(dir, "questions.json").writeText(json)
        val r = CqImportFolder.load(dir) as FolderLoadResult.Loaded
        assertEquals(1, r.document.errorCount)
        assertTrue(r.images.isEmpty())
    }

    @Test fun anEmptyPictureFileCountsAsBrokenByDefaultAndTheCheckCanBeReplaced() {
        val dir = tmp.newFolder("e")
        File(dir, "questions.json").writeText(json)
        File(dir, "q1_stim_top_1.png").writeBytes(ByteArray(0))
        assertEquals(1, (CqImportFolder.load(dir) as FolderLoadResult.Loaded).document.errorCount)
        assertEquals(0, (CqImportFolder.load(dir, isReadable = { true }) as FolderLoadResult.Loaded).document.errorCount)
    }
}
