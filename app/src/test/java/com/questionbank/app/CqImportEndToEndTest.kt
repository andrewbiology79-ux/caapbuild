package com.questionbank.app

import com.questionbank.app.domain.cqimport.AiInstructionFile
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Step 8 of the plan 2026-11-30: the whole import chain on the shipped sample, in the order the app runs it:
 * folder (JSON + pictures) -> parse + picture check -> board decisions -> preview items -> saver (fake picture import and fake save).
 * Pure JVM; the database and the real picture import are covered by CqImportSaveTest (instrumented).
 */
class CqImportEndToEndTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sampleText: String by lazy {
        javaClass.classLoader!!.getResourceAsStream(AiInstructionFile.ASSET_NAME)!!.readBytes().toString(Charsets.UTF_8)
    }
    private val pictureNames = listOf("q01_stim_top_1.png", "q01_stim_bottom_1.png", "q01_ga_sol_1.png", "q01_gha_sol_1.png")
    private val catalog = listOf(
        BoardItem("DHA", "ঢাকা", isCustom = false, isArchived = false),
        BoardItem("RAJ", "রাজশাহী", isCustom = false, isArchived = false),
    )

    private fun folderWith(vararg pictures: String): File {
        val folder = tmp.newFolder()
        File(folder, "questions.json").writeText(sampleText, Charsets.UTF_8)
        pictures.forEach { File(folder, it).writeBytes(byteArrayOf(1, 2, 3, 4)) }
        return folder
    }

    private fun loaded(folder: File): FolderLoadResult.Loaded {
        val r = CqImportFolder.load(folder)
        assertTrue("expected Loaded but got $r", r is FolderLoadResult.Loaded)
        return r as FolderLoadResult.Loaded
    }

    private class Recorder {
        val imported = ArrayList<String>()
        val saved = ArrayList<QuestionGroupInput>()
        fun saver() = CqImportSaver(
            topicId = "topic-1",
            catalogCodes = { setOf("DHA", "RAJ") },
            importImage = { key -> imported += key; "img_$key" },
            conceptSaver = PlainCqImportConceptSaver(save = { input -> saved += input; SaveResult.Saved("s${saved.size}", listOf("q${saved.size}")) }),
        )
    }

    @Test fun theSampleWithAllPicturesAndTheUnknownBoardDroppedAddsBothQuestionsInTheRightOrder() {
        val l = loaded(folderWith(*pictureNames.toTypedArray()))
        assertEquals(2, l.document.questions.size)
        assertEquals(0, l.document.errorCount)
        assertEquals(4, l.images.size)

        // Before any decision the question with the unknown board (q02) is held back, q01 is fine.
        val before = CqImportPreview.buildAll(l.document, CqImportBoards.resolver(catalog, emptyMap()))
        assertEquals(listOf(true, false), before.map { it.canAdd })
        val newBoards = CqImportBoards.newBoards(l.document.questions, catalog)
        assertEquals(listOf("নটর ডেম কলেজ"), newBoards.map { it.name })
        assertEquals(1, newBoards.single().questionCount)

        // "বাদ দিন" releases q02; nothing else changes.
        val items = CqImportPreview.buildAll(l.document, CqImportBoards.resolver(catalog, mapOf(newBoards.single().key to BoardDecision.Drop)))
        assertEquals(listOf(true, true), items.map { it.canAdd })

        val rec = Recorder()
        val report = runBlocking { rec.saver().run(items) }
        assertEquals(2, report.added)
        assertEquals(0, report.failed)
        assertEquals(2, report.addedIndexes.size)

        // Every picture is imported exactly once, and only the ones the questions use.
        assertEquals(pictureNames.sorted(), rec.imported.sorted())

        val q01 = rec.saved[0]
        assertEquals("topic-1", q01.topicId)
        assertEquals("পদার্থবিজ্ঞান, নবম-দশম শ্রেণি, পৃষ্ঠা ১২৩, প্রশ্ন নং ৫", q01.referenceText)
        assertEquals(listOf("TOP", "BOTTOM"), q01.stimulusImages.map { it.placement })
        assertEquals(listOf("img_q01_stim_top_1.png", "img_q01_stim_bottom_1.png"), q01.stimulusImages.map { it.imageId })
        // One tag per board-year pair, in the file's order: DHA 2022, DHA 2023, RAJ 2021.
        assertEquals(listOf(BoardTag("DHA", 2022), BoardTag("DHA", 2023), BoardTag("RAJ", 2021)), q01.boards!!.stimulus)
        assertEquals(listOf(CqLabel.KA, CqLabel.KHA, CqLabel.GA, CqLabel.GHA), q01.subQuestions.map { it.label })
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), q01.subQuestions.map { it.marks })

        // গ: text -> picture -> text, in this order; ঘ: the picture alone.
        val ga = q01.solutionPartsByLabel.getValue(CqLabel.GA)
        assertEquals(listOf("TEXT", "IMAGE", "TEXT"), ga.map { it.partType })
        assertEquals(listOf(0L, 1L, 2L), ga.map { it.position })
        assertEquals("img_q01_ga_sol_1.png", ga[1].imageId)
        val gha = q01.solutionPartsByLabel.getValue(CqLabel.GHA)
        assertEquals(listOf("IMAGE"), gha.map { it.partType })
        assertEquals("img_q01_gha_sol_1.png", gha.single().imageId)

        // q02: no pictures, the dropped board is not tagged, the plain-text reference is kept.
        val q02 = rec.saved[1]
        assertEquals("ঘরে বসে অনুশীলন, পৃষ্ঠা ৪৫, প্রশ্ন ২", q02.referenceText)
        assertTrue(q02.stimulusImages.isEmpty())
        assertTrue(q02.boards?.stimulus.orEmpty().isEmpty())
        // A saved CQ always has the four parts ক খ গ ঘ; q02 gives text only for গ, so the other three stay empty.
        assertEquals(listOf(CqLabel.KA, CqLabel.KHA, CqLabel.GA, CqLabel.GHA), q02.subQuestions.map { it.label })
        assertEquals(listOf(CqLabel.GA), q02.subQuestions.filter { it.text.isNotBlank() }.map { it.label })
        assertEquals("বস্তুটির ত্বরণ কত?", q02.subQuestions.single { it.label == CqLabel.GA }.text)
    }

    @Test fun aBoardMappedToAnExistingBoardIsTaggedWithThatCode() {
        val l = loaded(folderWith(*pictureNames.toTypedArray()))
        val nb = CqImportBoards.newBoards(l.document.questions, catalog).single()
        val items = CqImportPreview.buildAll(l.document, CqImportBoards.resolver(catalog, mapOf(nb.key to BoardDecision.MapTo("RAJ"))))
        val rec = Recorder()
        runBlocking { rec.saver().run(items) }
        assertEquals(listOf(BoardTag("RAJ", 2022)), rec.saved[1].boards!!.stimulus)
    }

    @Test fun aMissingPictureBlocksOnlyItsQuestionAndTheRestIsStillAdded() {
        val l = loaded(folderWith("q01_stim_top_1.png", "q01_stim_bottom_1.png", "q01_gha_sol_1.png")) // q01_ga_sol_1.png is missing
        assertEquals(1, l.document.errorCount)
        val nb = CqImportBoards.newBoards(l.document.questions, catalog).single()
        val items = CqImportPreview.buildAll(l.document, CqImportBoards.resolver(catalog, mapOf(nb.key to BoardDecision.Drop)))
        assertEquals(listOf(false, true), items.map { it.canAdd })
        assertTrue(items[0].errors.any { it.contains("q01_ga_sol_1.png") })

        val rec = Recorder()
        val report = runBlocking { rec.saver().run(items) }
        assertEquals(1, report.added)
        assertEquals(listOf(ImportItemOutcome.NotTried::class, ImportItemOutcome.Added::class), report.outcomes.map { it::class })
        assertEquals(1, rec.saved.size)
        assertTrue("no picture of the blocked question may be imported", rec.imported.isEmpty())
    }

    @Test fun anUnusedPictureInTheFolderIsOnlyAWarning() {
        val l = loaded(folderWith(*pictureNames.toTypedArray(), "extra.png"))
        assertEquals(0, l.document.errorCount)
        assertTrue(l.document.fileIssues.any { it.severity == ImportSeverity.WARNING && it.message.contains("extra.png") })
        val nb = CqImportBoards.newBoards(l.document.questions, catalog).single()
        val items = CqImportPreview.buildAll(l.document, CqImportBoards.resolver(catalog, mapOf(nb.key to BoardDecision.Drop)))
        val rec = Recorder()
        val report = runBlocking { rec.saver().run(items) }
        assertEquals(2, report.added)
        assertTrue("extra.png" !in rec.imported)
    }

    @Test fun pictureNamesAreMatchedIgnoringCaseSoAnUppercaseFileStillWorks() {
        val names = pictureNames.map { if (it == "q01_ga_sol_1.png") "Q01_GA_SOL_1.PNG" else it }
        val l = loaded(folderWith(*names.toTypedArray()))
        assertEquals(0, l.document.errorCount)
        assertEquals(4, l.images.size)
    }
}
