package com.questionbank.app

import com.questionbank.app.domain.cqimport.AiInstructionFile
import com.questionbank.app.domain.cqimport.AiInstructionSave
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.ImportGuide
import com.questionbank.app.domain.cqimport.ImportGuideFiles
import com.questionbank.app.domain.cqimport.ImportParseResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * "AI Instruction" and "Sample Json" of the page "ফোল্ডার থেকে প্রশ্ন": the two shipped files and saving them into the Download folder.
 * Pure JVM (the assets are on the test class path, see build.gradle.kts).
 */
class ImportGuideFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun asset(guide: ImportGuide): String =
        javaClass.classLoader!!.getResourceAsStream(guide.assetName)!!.readBytes().toString(Charsets.UTF_8)

    @Test fun theMenuHasTheTwoOptionsInThisOrderWithStableFileNames() {
        assertEquals(listOf("AI Instruction", "Sample Json"), ImportGuide.entries.map { it.label })
        assertEquals("QuestionBank_AI_Instruction.txt", ImportGuide.AI_INSTRUCTION.fileName)
        assertEquals("QuestionBank_Sample.json", ImportGuide.SAMPLE_JSON.fileName)
    }

    @Test fun theInstructionIsPlainUtf8TextWithoutByteOrderMarkOrCarriageReturns() {
        val text = asset(ImportGuide.AI_INSTRUCTION)
        assertFalse(text.startsWith("\uFEFF"))
        assertFalse(text.contains('\r'))
        assertTrue(text.contains("QUESTIONBANK - AI INSTRUCTION"))
        assertTrue(text.contains("SAMPLE OUTPUT"))
        assertTrue(text.length > 10_000)
    }

    @Test fun theSampleJsonIsExactlyTheJsonThatEndsTheInstruction() {
        val instruction = asset(ImportGuide.AI_INSTRUCTION)
        val from = instruction.indexOf("SAMPLE OUTPUT")
        assertTrue(from >= 0)
        val start = instruction.indexOf("\n{\n", from) + 1
        assertTrue("the sample JSON must start at the beginning of a line", start > 0)
        assertEquals(instruction.substring(start).trim(), asset(ImportGuide.SAMPLE_JSON).trim())
    }

    @Test fun theSampleJsonIsPlainJsonObjectAndTheImporterReadsItWithoutErrors() {
        val text = asset(ImportGuide.SAMPLE_JSON)
        assertFalse(text.startsWith("\uFEFF"))
        assertTrue(text.trimStart().startsWith("{"))
        val r = CqImportParser.parse(text)
        assertTrue(r is ImportParseResult.Success)
        val d = (r as ImportParseResult.Success).document
        assertTrue(d.questions.isNotEmpty())
        assertEquals(0, d.errorCount)
        // The sample has one figure-only stimulus, which the app answers with its "empty text" warning (the instruction says so).
        assertTrue(d.warningCount <= 1)
    }

    @Test fun savingEachOptionCreatesTheFileInTheDownloadFolderWithExactUtf8Bytes() {
        val download = File(tmp.root, "Download")
        ImportGuide.entries.forEach { guide ->
            val text = asset(guide)
            val r = ImportGuideFiles.saveTo(download, guide, text)
            assertTrue(r is AiInstructionSave.Created)
            val file = File(download, guide.fileName)
            assertEquals(file.path, (r as AiInstructionSave.Created).file.path)
            assertArrayEquals(text.toByteArray(Charsets.UTF_8), file.readBytes())
            assertTrue(AiInstructionFile.isOk(r))
            assertTrue(AiInstructionFile.message(r).contains(guide.fileName))
        }
        assertEquals(ImportGuide.entries.map { it.fileName }.sorted(), download.list()!!.sorted())
    }

    @Test fun savingTwiceWritesNothingTheSecondTimeAndTheMessageNamesTheFile() {
        val download = tmp.newFolder("Download")
        val guide = ImportGuide.SAMPLE_JSON
        val text = asset(guide)
        ImportGuideFiles.saveTo(download, guide, text)
        val file = File(download, guide.fileName)
        file.setLastModified(1_000_000_000L)
        val before = file.lastModified()
        val r = ImportGuideFiles.saveTo(download, guide, text)
        assertTrue(r is AiInstructionSave.Unchanged)
        assertEquals(before, file.lastModified())
        assertTrue(AiInstructionFile.message(r).startsWith(guide.fileName))
    }

    @Test fun anOlderFileOfTheSameNameIsReplacedAndOtherFilesStayUntouched() {
        val download = tmp.newFolder("Download")
        val mine = File(download, "my notes.txt").apply { writeText("keep me", Charsets.UTF_8) }
        val guide = ImportGuide.AI_INSTRUCTION
        File(download, guide.fileName).writeText("old edition", Charsets.UTF_8)
        val text = asset(guide)
        val r = ImportGuideFiles.saveTo(download, guide, text)
        assertTrue(r is AiInstructionSave.Updated)
        assertEquals(text, File(download, guide.fileName).readText(Charsets.UTF_8))
        assertEquals("keep me", mine.readText(Charsets.UTF_8))
        assertTrue(AiInstructionFile.message(r).contains(guide.fileName))
        // No temporary file is left behind.
        assertEquals(listOf(guide.fileName, "my notes.txt").sorted(), download.list()!!.sorted())
    }

    @Test fun aFolderWithTheFileNameBlocksTheSaveAndIsNotDeleted() {
        val download = tmp.newFolder("Download")
        File(download, ImportGuide.SAMPLE_JSON.fileName).mkdir()
        val r = ImportGuideFiles.saveTo(download, ImportGuide.SAMPLE_JSON, asset(ImportGuide.SAMPLE_JSON))
        assertTrue(r is AiInstructionSave.Failed)
        assertTrue(File(download, ImportGuide.SAMPLE_JSON.fileName).isDirectory)
    }

    @Test fun aFileNameWithAPathIsRefusedAndNothingIsWritten() {
        val download = tmp.newFolder("Download")
        listOf("../evil.txt", "a/b.txt", "a\\b.txt", "", "  ").forEach { name ->
            val r = AiInstructionFile.saveTo(download, name, "x")
            assertTrue("name '$name' must be refused", r is AiInstructionSave.Failed)
        }
        assertTrue(download.list()!!.isEmpty())
        assertFalse(File(tmp.root, "evil.txt").exists())
    }

    @Test fun theInstructionTeachesTheConceptStepWithItsFiveHeadingsAndPictureNames() {
        val text = asset(ImportGuide.AI_INSTRUCTION)
        assertTrue(text.contains("TEXT EDITION 3.8"))
        val step9b = text.indexOf("STEP 9b - THE CONCEPT OF EACH QUESTION")
        assertTrue("the concept step is missing", step9b > 0)
        // The concept step stands between STEP 9 (pictures) and STEP 10 (the keys).
        assertTrue(text.indexOf("STEP 9 - PICTURES") < step9b)
        assertTrue(step9b < text.indexOf("STEP 10 - BUILD THE JSON"))
        listOf("কী কী জানতে হবে", "পুরো টপিকের কনসেপ্ট", "মূল কনসেপ্ট", "ধাপে ধাপে সমাধানের তথ্য", "বোঝার সহজ উপমা").forEach {
            assertTrue("heading $it missing", text.contains("\"$it\""))
        }
        assertTrue(text.contains("<question id>_concept_<number>"))
        assertTrue(text.contains("q01_concept_1.png"))
        assertTrue(text.contains("inferred, concept, page, other"))
        assertTrue(text.contains("CONCEPT = yes"))
        assertTrue(text.contains("CONCEPT = no"))
        assertTrue(text.contains("INCLUDE_PAGE_MAP, INFER_UNCLEAR, CONCEPT."))
    }

    @Test fun theSampleJsonCarriesConceptExamplesThatTheImporterKeepsWhole() {
        val d = (CqImportParser.parse(asset(ImportGuide.SAMPLE_JSON)) as ImportParseResult.Success).document
        // Every sample question has a concept and none is dropped; the concept adds no warning of its own.
        assertTrue(d.questions.all { it.concept != null && !it.concept!!.dropped && it.concept!!.parts.isNotEmpty() })
        assertEquals(0, d.fileWarningCount)
        assertTrue(d.questions.flatMap { it.issues }.none { it.message.contains("কনসেপ্ট") })
        fun headings(i: Int) = d.questions[i].concept!!.parts.filterIsInstance<ImportConceptPart.Heading>().map { it.text }
        val ordinary = listOf("কী কী জানতে হবে", "মূল কনসেপ্ট", "ধাপে ধাপে সমাধানের তথ্য", "বোঝার সহজ উপমা")
        // q01 is the first question of its topic: the whole-topic heading sits between the first and the second heading.
        assertEquals(listOf("কী কী জানতে হবে", "পুরো টপিকের কনসেপ্ট", "মূল কনসেপ্ট", "ধাপে ধাপে সমাধানের তথ্য", "বোঝার সহজ উপমা"), headings(0))
        assertEquals(ordinary, headings(1))
        assertEquals(ordinary, headings(2))
        // The concept picture stands between two texts, has its own name and is listed in "_images_needed".
        assertEquals(listOf("q01_concept_1.png"), d.questions[0].conceptImageFiles)
        assertTrue(d.imagesNeeded.containsKey("q01_concept_1.png"))
        val wholeTopic = d.questions[0].concept!!.parts
        val at = wholeTopic.indexOfFirst { it is ImportConceptPart.Image }
        assertTrue(wholeTopic[at - 1] is ImportConceptPart.Text && wholeTopic[at + 1] is ImportConceptPart.Text)
        // The setting is echoed in "_run".
        assertTrue(asset(ImportGuide.SAMPLE_JSON).contains("\"concept\": \"yes\""))
    }
}
