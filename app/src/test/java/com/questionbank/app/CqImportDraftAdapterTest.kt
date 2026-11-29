package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImagePlacement
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportImageRef
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.ImportSolutionPart
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Step 4 of the plan 2026-11-29: import question -> existing editor draft / save input. Pure JVM. */
class CqImportDraftAdapterTest {
    private val known: (String) -> String? = { name -> mapOf("DHA" to "DHA", "RAJ" to "RAJ", "ঢাকা" to "DHA")[name] }

    private fun sub(
        label: CqLabel,
        text: String = "প্রশ্ন ${label.letter}",
        answer: String = "",
        marks: Double? = null,
        boards: List<ImportBoardRef> = emptyList(),
        solution: List<ImportSolutionPart> = emptyList(),
    ) = ImportSub(label, text, answer, marks, boards, solution)

    private fun question(
        subs: List<ImportSub>,
        stimulus: ImportStimulus? = null,
        issues: List<ImportIssue> = emptyList(),
        index: Int = 1,
    ) = ImportQuestion(index, "q$index", stimulus, subs, issues)

    private fun stimulus(
        text: String = "উদ্দীপক",
        reference: String? = null,
        boards: List<ImportBoardRef> = emptyList(),
        images: List<ImportImageRef> = emptyList(),
    ) = ImportStimulus(text, reference, boards, images)

    // ------------------------------------------------------------------ pictures: order and placement

    @Test fun stimulusPicturesKeepTheWrittenOrderAndPlacement() {
        val q = question(
            listOf(sub(CqLabel.GA)),
            stimulus(
                images = listOf(
                    ImportImageRef("Top_1.PNG", ImagePlacement.TOP),
                    ImportImageRef("top_2.png", ImagePlacement.TOP),
                    ImportImageRef("bottom_1.png", ImagePlacement.BOTTOM),
                ),
            ),
        )
        val images = CqImportDraftAdapter.toDraft(q, known).draft.stimulusImages!!
        assertEquals(listOf("TOP", "TOP", "BOTTOM"), images.map { it.placement })
        assertEquals(listOf(0L, 1L, 2L), images.map { it.position })
        assertEquals(
            listOf("top_1.png", "top_2.png", "bottom_1.png").map { CqImportDraftAdapter.pendingImageId(it) },
            images.map { it.imageId },
        )
    }

    @Test fun aPictureIsAFileReferenceUntilItIsImported() {
        val id = CqImportDraftAdapter.pendingImageId("Q01_Stim_Top_1.PNG")
        assertTrue(CqImportDraftAdapter.isPending(id))
        assertEquals(FolderImageMatcher.key("Q01_Stim_Top_1.PNG"), CqImportDraftAdapter.pendingKey(id))
        assertFalse(CqImportDraftAdapter.isPending("a-real-image-id"))
        assertFalse(CqImportDraftAdapter.isPending(null))
    }

    // ------------------------------------------------------------------ solution parts

    @Test fun solutionKeepsTheMixedOrderAndClosesUpPositions() {
        val q = question(
            listOf(
                sub(
                    CqLabel.GA,
                    solution = listOf(
                        ImportSolutionPart.Image("a.png"),
                        ImportSolutionPart.Text("প্রথম"),
                        ImportSolutionPart.Text("   "),
                        ImportSolutionPart.Image("b.png"),
                        ImportSolutionPart.Text("শেষ"),
                    ),
                ),
            ),
        )
        val d = CqImportDraftAdapter.toDraft(q, known)
        val parts = d.draft.solutionPartsByLabel!![CqLabel.GA.ordinal]
        assertEquals(listOf("IMAGE", "TEXT", "IMAGE", "TEXT"), parts.map { it.partType })
        assertEquals(listOf(0L, 1L, 2L, 3L), parts.map { it.position })
        assertEquals("প্রথম", parts[1].textContent)
        assertEquals(CqImportDraftAdapter.pendingImageId("b.png"), parts[2].imageId)
        assertEquals(4, parts.map { it.partId }.distinct().size)
        // The legacy text list holds the text rows only, in order.
        assertEquals(listOf("প্রথম", "শেষ"), d.draft.solutionTexts[CqLabel.GA.ordinal])
        assertEquals(listOf("a.png", "b.png").map { FolderImageMatcher.key(it) }, d.pendingImageKeys)
    }

    @Test fun theSamePictureTwiceIsOnePendingKey() {
        val q = question(
            listOf(sub(CqLabel.GA, solution = listOf(ImportSolutionPart.Image("x.png"))), sub(CqLabel.GHA, solution = listOf(ImportSolutionPart.Image("X.PNG")))),
            stimulus(images = listOf(ImportImageRef("x.png", ImagePlacement.TOP))),
        )
        assertEquals(listOf("x.png"), CqImportDraftAdapter.toDraft(q, known).pendingImageKeys)
    }

    // ------------------------------------------------------------------ marks, labels, types

    @Test fun marksDefaultToTheLabelAndExplicitMarksWin() {
        val q = question(listOf(sub(CqLabel.KA), sub(CqLabel.GA, marks = 2.0)))
        val d = CqImportDraftAdapter.toDraft(q, known).draft
        assertEquals(listOf(1.0, 2.0, 2.0, 4.0), d.marks)
        assertEquals(CqLabel.entries.map { it.typeId }, d.questionTypeIds)
    }

    @Test fun absentLabelsStayEmptyAndTheOrderIsKaKhaGaGha() {
        val q = question(listOf(sub(CqLabel.GA, answer = "উত্তর")))
        val d = CqImportDraftAdapter.toDraft(q, known).draft
        assertEquals(listOf("", "", "প্রশ্ন গ", ""), d.texts)
        assertEquals(listOf("", "", "উত্তর", ""), d.answers)
        assertTrue(d.ratings.all { it == null })
        assertNull(d.stimulusRating)
    }

    // ------------------------------------------------------------------ blocks without text (plan 14.3 ঘ and the QuestionRules clash)

    @Test fun aBlockWithoutQuestionTextIsLeftOutWithItsAnswerBoardsAndSolution() {
        val q = question(
            listOf(
                sub(CqLabel.KA),
                sub(
                    CqLabel.GHA,
                    text = "  ",
                    answer = "শুধু উত্তর",
                    boards = listOf(ImportBoardRef("DHA", listOf(2022))),
                    solution = listOf(ImportSolutionPart.Image("lost.png")),
                ),
            ),
        )
        val d = CqImportDraftAdapter.toDraft(q, known)
        assertEquals(listOf(CqLabel.GHA), d.droppedLabels)
        assertEquals("", d.draft.texts[3])
        assertEquals("", d.draft.answers[3])
        assertTrue(d.draft.boards[3].isEmpty())
        assertTrue(d.draft.solutionPartsByLabel!![3].isEmpty())
        assertTrue(d.pendingImageKeys.isEmpty())
        assertEquals(4.0, d.draft.marks[3], 0.0)
        // The rest of the question is still addable.
        assertTrue(d.canAdd)
    }

    @Test fun noTextInAnyBlockIsAnErrorBecauseTheAppWouldRefuseToSave() {
        val q = question(listOf(sub(CqLabel.KA, text = "", answer = "x")), stimulus())
        val d = CqImportDraftAdapter.toDraft(q, known)
        assertFalse(d.canAdd)
        assertTrue(d.notes.any { it.severity == ImportSeverity.ERROR })
    }

    @Test fun aStimulusWithOnlyAReferenceKeepsTheReference() {
        // plan 13.1 / 14.3 (ঘ): the save path makes a stimulus record when the reference alone is present.
        val q = question(listOf(sub(CqLabel.GA)), stimulus(text = "", reference = "বই, পৃষ্ঠা ১২"))
        val draft = CqImportDraftAdapter.toDraft(q, known).draft
        assertEquals("", draft.stimulus)
        assertEquals("বই, পৃষ্ঠা ১২", draft.referenceText)
    }

    @Test fun noStimulusGivesAnEmptyStimulusDraft() {
        val draft = CqImportDraftAdapter.toDraft(question(listOf(sub(CqLabel.GA))), known).draft
        assertEquals("", draft.stimulus)
        assertEquals("", draft.referenceText)
        assertTrue(draft.stimulusImages!!.isEmpty())
        assertTrue(draft.stimulusBoards.isEmpty())
    }

    // ------------------------------------------------------------------ boards

    @Test fun boardsBecomeOneTagPerYearAndTheStimulusAndBlocksAreSeparate() {
        val q = question(
            listOf(sub(CqLabel.KA, boards = listOf(ImportBoardRef("ঢাকা", listOf(2020)), ImportBoardRef("DHA", listOf(2020, 2021))))),
            stimulus(boards = listOf(ImportBoardRef("DHA", listOf(2022, 2023)), ImportBoardRef("RAJ", listOf(2021)))),
        )
        val d = CqImportDraftAdapter.toDraft(q, known)
        assertEquals(listOf(BoardTag("DHA", 2022), BoardTag("DHA", 2023), BoardTag("RAJ", 2021)), d.draft.stimulusBoards)
        // "ঢাকা" and "DHA" are one board: the repeated 2020 is kept once.
        assertEquals(listOf(BoardTag("DHA", 2020), BoardTag("DHA", 2021)), d.draft.boards[0])
        assertTrue(d.unresolvedBoards.isEmpty())
        assertTrue(d.canAdd)
    }

    @Test fun anUnknownBoardIsListedLeftOutOfTheTagsAndBlocksAdding() {
        val q = question(
            listOf(sub(CqLabel.GA, boards = listOf(ImportBoardRef("নটর ডেম কলেজ", listOf(2022))))),
            stimulus(boards = listOf(ImportBoardRef("নটর ডেম কলেজ", listOf(2022)), ImportBoardRef("DHA", listOf(2021)))),
        )
        val d = CqImportDraftAdapter.toDraft(q, known)
        assertEquals(listOf("নটর ডেম কলেজ"), d.unresolvedBoards)
        assertEquals(listOf(BoardTag("DHA", 2021)), d.draft.stimulusBoards)
        assertTrue(d.draft.boards[2].isEmpty())
        assertFalse(d.canAdd)
    }

    @Test fun decidingOnANewBoardIsARebuildWithADifferentResolver() {
        val q = question(listOf(sub(CqLabel.GA)), stimulus(boards = listOf(ImportBoardRef("নটর ডেম কলেজ", listOf(2022)))))
        assertFalse(CqImportDraftAdapter.toDraft(q, known).canAdd)
        val decided: (String) -> String? = { if (it == "নটর ডেম কলেজ") "নটর ডেম কলেজ" else known(it) }
        val d = CqImportDraftAdapter.toDraft(q, decided)
        assertEquals(listOf(BoardTag("নটর ডেম কলেজ", 2022)), d.draft.stimulusBoards)
        assertTrue(d.canAdd)
    }

    // ------------------------------------------------------------------ errors that already exist stay blocking

    @Test fun aParserErrorStillBlocksAdding() {
        val q = question(listOf(sub(CqLabel.GA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "ছবি ফোল্ডারে নেই: a.png")))
        assertFalse(CqImportDraftAdapter.toDraft(q, known).canAdd)
    }

    @Test fun aParserWarningDoesNotBlockAdding() {
        val q = question(listOf(sub(CqLabel.GA)), issues = listOf(ImportIssue(ImportSeverity.WARNING, "সতর্কতা")))
        assertTrue(CqImportDraftAdapter.toDraft(q, known).canAdd)
    }

    // ------------------------------------------------------------------ pending pictures and the save input

    @Test fun toGroupInputRefusesAPictureThatIsNotImportedYet() {
        val q = question(listOf(sub(CqLabel.GA)), stimulus(images = listOf(ImportImageRef("a.png", ImagePlacement.TOP))))
        val draft = CqImportDraftAdapter.toDraft(q, known).draft
        assertTrue(CqImportDraftAdapter.hasPendingImages(draft))
        try {
            CqImportDraftAdapter.toGroupInput("topic-1", draft)
            fail("expected a refusal")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains(FolderImageMatcher.key("a.png")))
        }
    }

    @Test fun importedPicturesReplacePendingIdsEverywhere() {
        val q = question(
            listOf(sub(CqLabel.GA, solution = listOf(ImportSolutionPart.Text("ক"), ImportSolutionPart.Image("s.png")))),
            stimulus(images = listOf(ImportImageRef("a.png", ImagePlacement.TOP), ImportImageRef("b.png", ImagePlacement.BOTTOM))),
        )
        val draft = CqImportDraftAdapter.toDraft(q, known).draft
        val swapped = CqImportDraftAdapter.withImportedImages(
            draft,
            mapOf("a.png" to "img-A", "b.png" to "img-B", "s.png" to "img-S"),
        )
        assertNotNull(swapped)
        assertFalse(CqImportDraftAdapter.hasPendingImages(swapped!!))
        assertEquals(listOf("img-A", "img-B"), swapped.stimulusImages!!.map { it.imageId })
        assertEquals(listOf("TOP", "BOTTOM"), swapped.stimulusImages!!.map { it.placement })
        assertEquals("img-S", swapped.solutionPartsByLabel!![CqLabel.GA.ordinal][1].imageId)
    }

    @Test fun aPictureThatWasNotImportedStopsTheSwap() {
        val q = question(listOf(sub(CqLabel.GA)), stimulus(images = listOf(ImportImageRef("a.png", ImagePlacement.TOP), ImportImageRef("b.png", ImagePlacement.TOP))))
        val draft = CqImportDraftAdapter.toDraft(q, known).draft
        assertNull(CqImportDraftAdapter.withImportedImages(draft, mapOf("a.png" to "img-A")))
    }

    @Test fun theSaveInputMatchesWhatTheEditorBuilds() {
        val q = question(
            listOf(
                sub(CqLabel.KA, answer = "উ", boards = listOf(ImportBoardRef("DHA", listOf(2020)))),
                sub(CqLabel.GA, marks = 2.0, solution = listOf(ImportSolutionPart.Text("সমাধান"), ImportSolutionPart.Image("s.png"))),
            ),
            stimulus(
                text = "উদ্দীপক",
                reference = "বই, পৃষ্ঠা ১",
                boards = listOf(ImportBoardRef("RAJ", listOf(2021))),
                images = listOf(ImportImageRef("a.png", ImagePlacement.BOTTOM)),
            ),
        )
        val draft = CqImportDraftAdapter.withImportedImages(
            CqImportDraftAdapter.toDraft(q, known).draft,
            mapOf("a.png" to "img-A", "s.png" to "img-S"),
        )!!
        val input = CqImportDraftAdapter.toGroupInput("topic-1", draft, editorDraftKey = null)

        assertEquals("topic-1", input.topicId)
        assertEquals("উদ্দীপক", input.stimulusText)
        assertEquals("বই, পৃষ্ঠা ১", input.referenceText)
        assertEquals(CqLabel.entries, input.subQuestions.map { it.label })
        assertEquals(listOf("প্রশ্ন ক", "", "প্রশ্ন গ", ""), input.subQuestions.map { it.text })
        assertEquals(listOf(1.0, 2.0, 2.0, 4.0), input.subQuestions.map { it.marks })
        assertEquals(listOf("সমাধান"), input.subQuestions[2].solutionParts)
        assertNull(input.ratings!!.stimulus)
        assertTrue(input.ratings!!.byLabel.values.all { it == null })
        assertEquals(listOf(BoardTag("RAJ", 2021)), input.boards!!.stimulus)
        assertEquals(listOf(BoardTag("DHA", 2020)), input.boards!!.byLabel[CqLabel.KA])
        assertEquals(listOf("img-A"), input.stimulusImages.map { it.imageId })
        assertEquals("BOTTOM", input.stimulusImages.single().placement)
        assertEquals(listOf("TEXT", "IMAGE"), input.solutionPartsByLabel[CqLabel.GA]!!.map { it.partType })
        assertEquals("img-S", input.solutionPartsByLabel[CqLabel.GA]!![1].imageId)
        assertTrue(input.categoriesByLabel.values.all { it.isEmpty() })
        assertTrue(input.stimulusCategoryIds.isEmpty())
        assertNull(input.editorDraftKey)
    }

    // ------------------------------------------------------------------ the shipped AI sample, end to end

    @Test fun theAiSampleConvertsInFullAndKeepsItsPictureOrder() {
        val text = javaClass.classLoader!!.getResourceAsStream("AI_Instruction_Sample.json")!!.readBytes().toString(Charsets.UTF_8)
        val doc = (CqImportParser.parse(text) as ImportParseResult.Success).document
        val ok: (String) -> String? = { name -> if (name == "নটর ডেম কলেজ") null else known(name) }
        val q1 = CqImportDraftAdapter.toDraft(doc.questions[0], ok)
        val q2 = CqImportDraftAdapter.toDraft(doc.questions[1], ok)

        // q01: two stimulus pictures (TOP, BOTTOM) and one picture in each of গ and ঘ solutions, in reading order.
        assertEquals(
            listOf("q01_stim_top_1.png", "q01_stim_bottom_1.png", "q01_ga_sol_1.png", "q01_gha_sol_1.png"),
            q1.pendingImageKeys,
        )
        assertEquals(listOf("TOP", "BOTTOM"), q1.draft.stimulusImages!!.map { it.placement })
        assertEquals(listOf("TEXT", "IMAGE", "TEXT"), q1.draft.solutionPartsByLabel!![CqLabel.GA.ordinal].map { it.partType })
        assertEquals("পদার্থবিজ্ঞান, নবম-দশম শ্রেণি, পৃষ্ঠা ১২৩, প্রশ্ন নং ৫", q1.draft.referenceText)
        assertEquals(3.0, q1.draft.marks[CqLabel.GA.ordinal], 0.0)
        assertTrue(q1.droppedLabels.isEmpty())
        assertTrue(q1.canAdd)

        // q02 uses a board the app does not know yet: it is listed and the question waits for a decision.
        assertEquals(listOf("নটর ডেম কলেজ"), q2.unresolvedBoards)
        assertFalse(q2.canAdd)
        assertEquals("বস্তুটির ত্বরণ কত?", q2.draft.texts[CqLabel.GA.ordinal])
        assertEquals("ঘরে বসে অনুশীলন, পৃষ্ঠা ৪৫, প্রশ্ন ২", q2.draft.referenceText)
        assertTrue(q2.draft.stimulusBoards.isEmpty())
        // After the person decides (here: add the board under its own name) the same question can be added.
        val decided = CqImportDraftAdapter.toDraft(doc.questions[1]) { name -> if (name == "নটর ডেম কলেজ") name else known(name) }
        assertEquals(listOf(BoardTag("নটর ডেম কলেজ", 2022)), decided.draft.stimulusBoards)
        assertTrue(decided.canAdd)
    }
}
