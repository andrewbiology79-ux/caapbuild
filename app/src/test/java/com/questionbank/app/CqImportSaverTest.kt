package com.questionbank.app

import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.domain.cqimport.CqImportDuplicates
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.DuplicateKind
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImagePlacement
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportImageRef
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSaveReport
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.ImportSolutionPart
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.ui.question.importFailureLines
import com.questionbank.app.ui.question.importResultLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Step 7, part 1 of the plan 2026-11-30 (v8): the save orchestration and the duplicate check, run with fakes. Pure JVM. */
class CqImportSaverTest {
    private val known: (String) -> BoardResolution = { name -> if (name == "DHA") BoardResolution.Code("DHA") else BoardResolution.Unresolved }

    private fun sub(label: CqLabel, text: String = "প্রশ্ন ${label.letter}", solution: List<ImportSolutionPart> = emptyList()) =
        ImportSub(label, text, "", null, emptyList(), solution)

    private fun stim(text: String = "উদ্দীপক", images: List<ImportImageRef> = emptyList(), boards: List<ImportBoardRef> = emptyList()) =
        ImportStimulus(text, null, boards, images)

    private fun item(index: Int, subs: List<ImportSub>, stimulus: ImportStimulus? = stim(), issues: List<ImportIssue> = emptyList()): PreviewItem =
        CqImportPreview.build(ImportQuestion(index, "q$index", stimulus, subs, issues), known)

    private fun top(file: String) = ImportImageRef(file, ImagePlacement.TOP)

    private class Fakes(
        val catalog: Set<String> = setOf("DHA"),
        val imageFails: Set<String> = emptySet(),
        val saveResult: (QuestionGroupInput) -> SaveResult = { SaveResult.Saved("s", listOf("q1")) },
    ) {
        val imported = ArrayList<String>()
        val saved = ArrayList<QuestionGroupInput>()
        var catalogCalls = 0

        fun saver() = CqImportSaver(
            topicId = "topic-1",
            catalogCodes = { catalogCalls++; catalog },
            importImage = { key ->
                if (key in imageFails) throw IllegalStateException("ছবি নষ্ট")
                imported += key
                "img_$key"
            },
            conceptSaver = PlainCqImportConceptSaver(save = { input -> saved += input; saveResult(input) }),
        )

        /** Plan P4: the saver with the Chapter wording for a container that is gone. */
        fun chapterSaver() = CqImportSaver(
            topicId = "chapter-1",
            catalogCodes = { catalog },
            importImage = { key -> imported += key; "img_$key" },
            conceptSaver = PlainCqImportConceptSaver(save = { input -> saved += input; saveResult(input) }),
            containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
        )
    }

    private fun run(fakes: Fakes, vararg items: PreviewItem): ImportSaveReport = runBlocking { fakes.saver().run(items.toList()) }

    @Test fun aQuestionThatIsNotAddableIsNotTriedAndNothingIsSaved() {
        val blocked = item(1, listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "ভুল")))
        val fakes = Fakes()
        val report = run(fakes, blocked)
        assertEquals(listOf(ImportItemOutcome.NotTried(1, "q1")), report.outcomes)
        assertTrue(fakes.saved.isEmpty())
        assertTrue(fakes.imported.isEmpty())
        assertEquals(0, fakes.catalogCalls)
    }

    @Test fun aGoodQuestionImportsItsPicturesAndSavesTheExistingInputWithRealIds() {
        val q = item(
            1,
            listOf(sub(CqLabel.GA, solution = listOf(ImportSolutionPart.Text("ধাপ ১"), ImportSolutionPart.Image("sol.png")))),
            stim(images = listOf(top("a.png"), ImportImageRef("b.png", ImagePlacement.BOTTOM))),
        )
        val fakes = Fakes(saveResult = { SaveResult.Saved("s1", listOf("q-ga")) })
        val report = run(fakes, q)

        assertEquals(listOf(ImportItemOutcome.Added(1, "q1", 1)), report.outcomes)
        assertEquals(listOf("a.png", "b.png", "sol.png").map(FolderImageMatcher::key), fakes.imported)
        val input = fakes.saved.single()
        assertEquals("topic-1", input.topicId)
        assertEquals(listOf("img_${FolderImageMatcher.key("a.png")}", "img_${FolderImageMatcher.key("b.png")}"), input.stimulusImages.map { it.imageId })
        assertEquals(listOf("TOP", "BOTTOM"), input.stimulusImages.map { it.placement })
        val solution = input.solutionPartsByLabel.getValue(CqLabel.GA)
        assertEquals(listOf("TEXT", "IMAGE"), solution.map { it.partType })
        assertEquals("img_${FolderImageMatcher.key("sol.png")}", solution[1].imageId)
        assertFalse(input.stimulusImages.any { CqImportDraftAdapter.isPending(it.imageId) })
    }

    @Test fun aPictureUsedByTwoQuestionsIsImportedOnce() {
        val q1 = item(1, listOf(sub(CqLabel.KA)), stim(images = listOf(top("same.png"))))
        val q2 = item(2, listOf(sub(CqLabel.KHA)), stim(images = listOf(top("SAME.png"))))
        val fakes = Fakes()
        val report = run(fakes, q1, q2)
        assertEquals(2, report.added)
        assertEquals(listOf(FolderImageMatcher.key("same.png")), fakes.imported)
        assertEquals(fakes.saved[0].stimulusImages.single().imageId, fakes.saved[1].stimulusImages.single().imageId)
    }

    @Test fun aPictureThatCannotBeImportedFailsOnlyThatQuestion() {
        val bad = item(1, listOf(sub(CqLabel.KA)), stim(images = listOf(top("bad.png"))))
        val good = item(2, listOf(sub(CqLabel.KA)))
        val fakes = Fakes(imageFails = setOf(FolderImageMatcher.key("bad.png")))
        val report = run(fakes, bad, good)

        val failure = report.outcomes[0] as ImportItemOutcome.Failed
        assertTrue(failure.reason.contains("bad.png".lowercase()) || failure.reason.contains(FolderImageMatcher.key("bad.png")))
        assertTrue(failure.reason.contains("ছবি নষ্ট"))
        assertEquals(ImportItemOutcome.Added(2, "q2", 1), report.outcomes[1])
        assertEquals(1, fakes.saved.size)
        assertEquals(1, report.added)
        assertEquals(1, report.failed)
    }

    @Test fun aRefusedSaveIsReportedAndTheNextQuestionStillRuns() {
        var call = 0
        val fakes = Fakes(saveResult = { if (call++ == 0) SaveResult.Failed("database is locked") else SaveResult.Saved("s", listOf("x")) })
        val report = run(fakes, item(1, listOf(sub(CqLabel.KA))), item(2, listOf(sub(CqLabel.KA))))
        assertTrue(report.outcomes[0] is ImportItemOutcome.Failed)
        assertTrue((report.outcomes[0] as ImportItemOutcome.Failed).reason.contains("ব্যস্ত"))
        assertTrue(report.outcomes[1] is ImportItemOutcome.Added)
        assertEquals(setOf(2), report.addedIndexes)
    }

    @Test fun everyKindOfRefusalHasABengaliReason() {
        val results = listOf(
            SaveResult.Empty, SaveResult.MissingQuestionText(CqLabel.GA), SaveResult.TooLong("উদ্দীপক"), SaveResult.TopicMissing,
        )
        results.forEach { result ->
            val report = run(Fakes(saveResult = { result }), item(1, listOf(sub(CqLabel.KA))))
            val failure = report.outcomes.single() as ImportItemOutcome.Failed
            assertTrue(failure.reason.any { it in '\u0980'..'\u09FF' })
        }
    }

    @Test fun aMissingContainerSaysTopicForTypeAndChapterForChapter() {
        val fakes = Fakes(saveResult = { SaveResult.TopicMissing })
        val q = item(1, listOf(sub(CqLabel.KA)))
        val type = run(fakes, q).outcomes.single() as ImportItemOutcome.Failed
        assertEquals("টপিকটি আর পাওয়া যাচ্ছে না।", type.reason)

        val chapter = runBlocking { fakes.chapterSaver().run(listOf(q)) }.outcomes.single() as ImportItemOutcome.Failed
        assertEquals("অধ্যায়টি আর পাওয়া যাচ্ছে না।", chapter.reason)
    }

    @Test fun theSavedGroupCarriesTheContainerIdItWasGiven() {
        val fakes = Fakes()
        runBlocking { fakes.chapterSaver().run(listOf(item(1, listOf(sub(CqLabel.KA))))) }
        assertEquals(listOf("chapter-1"), fakes.saved.map { it.topicId })
    }

    @Test fun theDuplicateWarningNamesTheContainerButTypeKeepsItsText() {
        assertEquals(DuplicateKind.IN_TOPIC.message, DuplicateKind.IN_TOPIC.messageIn("টপিকে"))
        assertEquals("এই অধ্যায়ে একই লেখার প্রশ্ন আগে থেকেই আছে বলে মনে হচ্ছে।", DuplicateKind.IN_TOPIC.messageIn("অধ্যায়ে"))
        assertEquals(DuplicateKind.IN_FILE.message, DuplicateKind.IN_FILE.messageIn("অধ্যায়ে"))
    }

    @Test fun aBoardThatLeftTheCatalogFailsTheQuestionBeforeAnyPictureIsImported() {
        val q = item(
            1,
            listOf(sub(CqLabel.KA)),
            stim(images = listOf(top("a.png")), boards = listOf(ImportBoardRef("DHA", listOf(2022)))),
        )
        val fakes = Fakes(catalog = emptySet())
        val report = run(fakes, q)
        val failure = report.outcomes.single() as ImportItemOutcome.Failed
        assertTrue(failure.reason.contains("DHA"))
        assertTrue(fakes.imported.isEmpty())
        assertTrue(fakes.saved.isEmpty())
    }

    @Test fun theCatalogIsReadAgainForEveryQuestionThatIsTried() {
        val fakes = Fakes()
        val blocked = item(3, listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "ভুল")))
        run(fakes, item(1, listOf(sub(CqLabel.KA))), blocked, item(2, listOf(sub(CqLabel.KA))))
        assertEquals(2, fakes.catalogCalls)
    }

    @Test fun progressStartsAtZeroAndCountsOnlyTriedQuestions() {
        val seen = ArrayList<Pair<Int, Int>>()
        val blocked = item(2, listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "ভুল")))
        runBlocking { Fakes().saver().run(listOf(item(1, listOf(sub(CqLabel.KA))), blocked, item(3, listOf(sub(CqLabel.KA)))) ) { d, t -> seen += d to t } }
        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), seen)
    }

    @Test fun cancellationIsNotSwallowed() {
        val saver = CqImportSaver("t", { setOf("DHA") }, { throw CancellationException("stop") }, PlainCqImportConceptSaver(save = { SaveResult.Saved("s", listOf("q")) }))
        try {
            runBlocking { saver.run(listOf(item(1, listOf(sub(CqLabel.KA)), stim(images = listOf(top("a.png")))))) }
            fail("cancellation must propagate")
        } catch (expected: CancellationException) {
            // fine
        }
    }

    @Test fun anEmptyListGivesAnEmptyReport() {
        val report = run(Fakes())
        assertTrue(report.outcomes.isEmpty())
        assertEquals("যুক্ত করার মতো কোনো প্রশ্ন নেই।", importResultLine(report))
    }

    // ---- duplicates ----

    private fun saved(stimulusText: String?, vararg texts: Pair<CqLabel, String>, reference: String = ""): SavedGroup {
        val subs = texts.map { (label, text) ->
            SavedSubQuestion("id-${label.letter}", label, label.marks, text, "", null, emptyList(), label.typeId, emptyList(), emptyList())
        }
        return SavedGroup(stimulusId = if (stimulusText != null) "stim" else null, stimulusText = stimulusText.orEmpty(), subQuestions = subs, referenceText = reference)
    }

    @Test fun sameStimulusAndQuestionTextsInTheTopicIsAnInTopicDuplicate() {
        val existing = listOf(saved("উদ্দীপক", CqLabel.KA to "প্রশ্ন ক"))
        val dup = item(1, listOf(sub(CqLabel.KA)))
        val other = item(2, listOf(sub(CqLabel.KA, text = "অন্য প্রশ্ন")))
        val found = CqImportDuplicates.find(listOf(dup, other), existing)
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), found)
    }

    @Test fun spacesLineBreaksAndCaseDoNotHideADuplicate() {
        val existing = listOf(saved("  উদ্দীপক\n", CqLabel.KA to "প্রশ্ন   ক"))
        val dup = item(1, listOf(sub(CqLabel.KA, text = "প্রশ্ন ক ")))
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), CqImportDuplicates.find(listOf(dup), existing))
    }

    @Test fun aStimulusLessQuestionIsComparedByItsTextAlone() {
        val existing = listOf(saved(null, CqLabel.KA to "একক প্রশ্ন"))
        val dup = item(1, listOf(sub(CqLabel.KHA, text = "একক প্রশ্ন")), stimulus = null)
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), CqImportDuplicates.find(listOf(dup), existing))
    }

    @Test fun twoEqualQuestionsInTheFileAreMarkedOnTheSecondOnly() {
        val a = item(1, listOf(sub(CqLabel.KA)))
        val b = item(2, listOf(sub(CqLabel.KA)))
        assertEquals(mapOf(2 to DuplicateKind.IN_FILE), CqImportDuplicates.find(listOf(a, b), emptyList()))
    }

    @Test fun aNotAddableQuestionIsNeverMarkedAndDoesNotMakeALaterOneADuplicate() {
        val blocked = item(1, listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "ভুল")))
        val same = item(2, listOf(sub(CqLabel.KA)))
        assertTrue(CqImportDuplicates.find(listOf(blocked, same), emptyList()).isEmpty())
    }

    @Test fun aDifferentStimulusIsNotADuplicate() {
        val existing = listOf(saved("পুরনো উদ্দীপক", CqLabel.KA to "প্রশ্ন ক"))
        assertTrue(CqImportDuplicates.find(listOf(item(1, listOf(sub(CqLabel.KA)))), existing).isEmpty())
    }

    // ---- result text ----

    @Test fun theResultLineNamesAddedFailedAndWaitingQuestionsInBengaliDigits() {
        val report = ImportSaveReport(
            listOf(
                ImportItemOutcome.Added(1, "q1", 2),
                ImportItemOutcome.Added(2, "q2", 1),
                ImportItemOutcome.Failed(3, "q3", "ছবি নষ্ট"),
                ImportItemOutcome.NotTried(4, "q4"),
            ),
        )
        assertEquals("২টি প্রশ্ন যুক্ত হয়েছে · ১টি যুক্ত করা যায়নি · ১টি ভুলের কারণে বাকি আছে", importResultLine(report))
        assertEquals(listOf("q3: ছবি নষ্ট"), importFailureLines(report))
        assertEquals(setOf(1, 2), report.addedIndexes)
    }

    @Test fun whenEverythingWorksTheLineHasOnlyTheAddedPart() {
        val report = ImportSaveReport(listOf(ImportItemOutcome.Added(1, "q1", 1)))
        assertEquals("১টি প্রশ্ন যুক্ত হয়েছে", importResultLine(report))
        assertTrue(importFailureLines(report).isEmpty())
        assertNull(report.failedItems.firstOrNull())
    }
}
