package com.questionbank.app

import com.questionbank.app.domain.cqimport.AiInstructionFile
import com.questionbank.app.domain.cqimport.AiInstructionSave
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.cqimport.ImportParseResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Step 7ক of the plan 2026-11-30: the AI instruction file shipped in the app, and saving it into the import folder. Pure JVM. */
class AiInstructionFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private val shipped: String by lazy {
        javaClass.classLoader!!.getResourceAsStream(AiInstructionFile.ASSET_NAME)!!.readBytes().toString(Charsets.UTF_8)
    }

    @Test fun theFileNameIsTheOneThePlanNames() {
        assertEquals("AI_Instruction_Sample.json", AiInstructionFile.FILE_NAME)
        assertEquals(AiInstructionFile.FILE_NAME, AiInstructionFile.ASSET_NAME)
    }

    @Test fun theShippedTextIsPlainJsonObjectWithoutByteOrderMark() {
        assertTrue(shipped.isNotBlank())
        assertFalse(shipped.startsWith("\uFEFF"))
        assertTrue(shipped.trimStart().startsWith("{"))
        assertTrue(shipped.contains("\"_ai_instructions\""))
    }

    @Test fun theShippedTextPassesTheImporterWithoutErrorsOrWarnings() {
        val r = CqImportParser.parse(shipped)
        assertTrue(r is ImportParseResult.Success)
        val d = (r as ImportParseResult.Success).document
        assertEquals(0, d.errorCount)
        assertEquals(0, d.warningCount)
    }

    @Test fun savingCreatesTheFolderAndTheFileWithExactUtf8Bytes() {
        val folder = File(tmp.root, "Download/00. QB Collection SQL/00. Create QA")
        val r = AiInstructionFile.saveTo(folder, shipped)
        assertTrue(r is AiInstructionSave.Created)
        val file = File(folder, AiInstructionFile.FILE_NAME)
        assertEquals(file.path, (r as AiInstructionSave.Created).file.path)
        assertArrayEquals(shipped.toByteArray(Charsets.UTF_8), file.readBytes())
        assertTrue(AiInstructionFile.isOk(r))
    }

    @Test fun savingLeavesNoTemporaryFileBehind() {
        val folder = tmp.newFolder("qa")
        AiInstructionFile.saveTo(folder, shipped)
        assertEquals(listOf(AiInstructionFile.FILE_NAME), folder.listFiles()!!.map { it.name }.sorted())
    }

    @Test fun savingTheSameTextAgainWritesNothing() {
        val folder = tmp.newFolder("qa")
        AiInstructionFile.saveTo(folder, shipped)
        val file = File(folder, AiInstructionFile.FILE_NAME)
        file.setLastModified(1_000_000_000L)
        val before = file.lastModified()
        val r = AiInstructionFile.saveTo(folder, shipped)
        assertTrue(r is AiInstructionSave.Unchanged)
        assertEquals(before, file.lastModified())
        assertTrue(AiInstructionFile.message(r).contains("আগে থেকেই"))
    }

    @Test fun aDifferentOldFileIsReplacedAndTheMessageSaysSo() {
        val folder = tmp.newFolder("qa")
        File(folder, AiInstructionFile.FILE_NAME).writeText("old text", Charsets.UTF_8)
        val r = AiInstructionFile.saveTo(folder, shipped)
        assertTrue(r is AiInstructionSave.Updated)
        assertEquals(shipped, File(folder, AiInstructionFile.FILE_NAME).readText(Charsets.UTF_8))
        assertTrue(AiInstructionFile.message(r).contains("বদলানো"))
    }

    @Test fun otherFilesInTheFolderAreNeverTouched() {
        val folder = tmp.newFolder("qa")
        val mine = File(folder, "my_questions.json").apply { writeText("{\"version\":1}") }
        val pic = File(folder, "q01_stim_top_1.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        AiInstructionFile.saveTo(folder, shipped)
        assertEquals("{\"version\":1}", mine.readText())
        assertArrayEquals(byteArrayOf(1, 2, 3), pic.readBytes())
    }

    @Test fun aPathThatIsAFileIsReportedAsFailure() {
        val blocker = tmp.newFile("blocker")
        val r = AiInstructionFile.saveTo(blocker, shipped)
        assertTrue(r is AiInstructionSave.Failed)
        assertFalse(AiInstructionFile.isOk(r))
        assertTrue(AiInstructionFile.message(r).isNotBlank())
    }

    @Test fun aFolderThatCannotBeCreatedIsReportedAsFailure() {
        val blocker = tmp.newFile("blocker2")
        val r = AiInstructionFile.saveTo(File(blocker, "sub"), shipped)
        assertTrue(r is AiInstructionSave.Failed)
    }

    @Test fun aFolderNamedLikeTheFileIsReportedAndNotReplaced() {
        val folder = tmp.newFolder("qa")
        File(folder, AiInstructionFile.FILE_NAME).mkdir()
        val r = AiInstructionFile.saveTo(folder, shipped)
        assertTrue(r is AiInstructionSave.Failed)
        assertTrue(File(folder, AiInstructionFile.FILE_NAME).isDirectory)
    }

    @Test fun theSavedFileIsReadByTheFolderReaderAsTheSampleQuestions() {
        val folder = tmp.newFolder("qa")
        AiInstructionFile.saveTo(folder, shipped)
        val loaded = CqImportFolder.load(folder)
        assertTrue(loaded is FolderLoadResult.Loaded)
        loaded as FolderLoadResult.Loaded
        assertEquals(AiInstructionFile.FILE_NAME, loaded.jsonFile.name)
        assertEquals(2, loaded.document.questions.size)
    }

    @Test fun theSavedFileNextToAnotherJsonMakesTheChooseList() {
        val folder = tmp.newFolder("qa")
        File(folder, "mine.json").writeText("{\"version\":1,\"questions\":[]}")
        AiInstructionFile.saveTo(folder, shipped)
        val loaded = CqImportFolder.load(folder)
        assertTrue(loaded is FolderLoadResult.ChooseJson)
        assertEquals(listOf(AiInstructionFile.FILE_NAME, "mine.json"), (loaded as FolderLoadResult.ChooseJson).jsonNames)
    }
}
