package com.questionbank.app

import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.ImagePlacement
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportImageRef
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.ImportSolutionPart
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.ui.question.importSummaryLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 5 of the plan 2026-11-29: the preview model (import draft -> the existing card shape, reasons, counts). Pure JVM. */
class CqImportPreviewTest {
    private val known: (String) -> BoardResolution = { name -> if (name == "DHA") BoardResolution.Code("DHA") else BoardResolution.Unresolved }

    private fun sub(label: CqLabel, text: String = "প্রশ্ন ${label.letter}", boards: List<ImportBoardRef> = emptyList(), solution: List<ImportSolutionPart> = emptyList(), marks: Double? = null) =
        ImportSub(label, text, "", marks, boards, solution)

    private fun question(subs: List<ImportSub>, stimulus: ImportStimulus? = null, issues: List<ImportIssue> = emptyList(), index: Int = 1) =
        ImportQuestion(index, "q$index", stimulus, subs, issues)

    private fun stimulus(text: String = "উদ্দীপক", reference: String? = null, images: List<ImportImageRef> = emptyList(), boards: List<ImportBoardRef> = emptyList()) =
        ImportStimulus(text, reference, boards, images)

    @Test fun aStimulusGroupIsOneCardWithAllBlocksInOrder() {
        val item = CqImportPreview.build(
            question(
                listOf(sub(CqLabel.KA), sub(CqLabel.GA, marks = 5.0), sub(CqLabel.GHA)),
                stimulus(reference = "বই, পৃষ্ঠা ১২", boards = listOf(ImportBoardRef("DHA", listOf(2022)))),
            ),
            known,
        )
        assertTrue(item.canAdd)
        val card = item.cards.single()
        assertEquals("import:1", card.stimulusId)
        assertEquals("উদ্দীপক", card.stimulusText)
        assertEquals("বই, পৃষ্ঠা ১২", card.referenceText)
        assertEquals(listOf(BoardTag("DHA", 2022)), card.stimulusBoards)
        assertEquals(listOf(CqLabel.KA, CqLabel.GA, CqLabel.GHA), card.subQuestions.map { it.label })
        assertEquals(listOf(1.0, 5.0, 4.0), card.subQuestions.map { it.marks })
        assertNull(card.stimulusRating)
        assertTrue(card.subQuestions.all { it.rating == null })
    }

    @Test fun withoutAStimulusEachBlockIsItsOwnSingleCard() {
        val item = CqImportPreview.build(question(listOf(sub(CqLabel.KA), sub(CqLabel.KHA))), known)
        assertEquals(2, item.cards.size)
        assertTrue(item.cards.all { it.stimulusId == null && it.stimulusText.isEmpty() && it.subQuestions.size == 1 })
        assertEquals(listOf(CqLabel.KA, CqLabel.KHA), item.cards.map { it.subQuestions.single().label })
    }

    @Test fun aReferenceOnlyOrPictureOnlyStimulusStillMakesAStimulusCard() {
        val refOnly = CqImportPreview.build(question(listOf(sub(CqLabel.GA)), stimulus(text = "", reference = "উৎস")), known)
        assertEquals("import:1", refOnly.cards.single().stimulusId)
        val picOnly = CqImportPreview.build(
            question(listOf(sub(CqLabel.GA)), stimulus(text = "", images = listOf(ImportImageRef("a.png", ImagePlacement.TOP)))),
            known,
        )
        val card = picOnly.cards.single()
        assertEquals("import:1", card.stimulusId)
        assertEquals(listOf(CqImportDraftAdapter.pendingImageId("a.png")), card.stimulusImages.map { it.imageId })
        assertEquals(listOf("TOP"), card.stimulusImages.map { it.placement })
    }

    @Test fun solutionPicturesStayPendingFileReferencesInReadingOrder() {
        val item = CqImportPreview.build(
            question(
                listOf(
                    sub(
                        CqLabel.GA,
                        solution = listOf(
                            ImportSolutionPart.Image("s1.png"), ImportSolutionPart.Text("লেখা"), ImportSolutionPart.Image("s2.png"),
                        ),
                    ),
                ),
                stimulus(),
            ),
            known,
        )
        val parts = item.cards.single().subQuestions.single().orderedSolutionParts
        assertEquals(listOf("IMAGE", "TEXT", "IMAGE"), parts.map { it.partType })
        assertEquals(listOf(0L, 1L, 2L), parts.map { it.position })
        assertTrue(CqImportDraftAdapter.isPending(parts[0].imageId))
        assertEquals("লেখা", parts[1].textContent)
        assertEquals(CqImportDraftAdapter.pendingKey(parts[2].imageId!!), CqImportDraftAdapter.pendingKey(CqImportDraftAdapter.pendingImageId("s2.png")))
    }

    @Test fun anUnknownBoardBlocksTheQuestionAndSaysWhich() {
        val item = CqImportPreview.build(
            question(listOf(sub(CqLabel.KA, boards = listOf(ImportBoardRef("নটর ডেম কলেজ", listOf(2022))))), stimulus()),
            known,
        )
        assertFalse(item.canAdd)
        assertEquals(1, item.errors.size)
        assertTrue(item.errors.single().contains("নটর ডেম কলেজ"))
        // The card is still drawn so the person can see the question; the unknown board is simply not a tag yet.
        assertTrue(item.cards.single().subQuestions.single().boards.isEmpty())
    }

    @Test fun parserErrorsAndWarningsAreSplitByKind() {
        val item = CqImportPreview.build(
            question(
                listOf(sub(CqLabel.KA)),
                stimulus(),
                issues = listOf(ImportIssue(ImportSeverity.ERROR, "ছবি নেই"), ImportIssue(ImportSeverity.WARNING, "অব্যবহৃত")),
            ),
            known,
        )
        assertFalse(item.canAdd)
        assertEquals(listOf("ছবি নেই"), item.errors)
        assertEquals(listOf("অব্যবহৃত"), item.warnings)
    }

    @Test fun aQuestionWithNoTextAnywhereHasNoCardsAndAnError() {
        val item = CqImportPreview.build(question(listOf(sub(CqLabel.KA, text = " ")), stimulus()), known)
        assertFalse(item.canAdd)
        // The stimulus alone still draws (the page shows why it is not added); the blank block is not a card.
        assertTrue(item.cards.single().subQuestions.isEmpty())
        assertTrue(item.errors.any { it.contains("লেখা নেই") })
        val none = CqImportPreview.build(question(emptyList()), known)
        assertTrue(none.cards.isEmpty())
        assertFalse(none.canAdd)
    }

    @Test fun countsSeparateBlockedFromWarned() {
        val ok = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = 1), known)
        val warned = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.WARNING, "w")), index = 2), known)
        val blocked = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), issues = listOf(ImportIssue(ImportSeverity.ERROR, "e"), ImportIssue(ImportSeverity.WARNING, "w")), index = 3), known)
        assertEquals(PreviewCounts(total = 3, blocked = 1, warned = 1), CqImportPreview.counts(listOf(ok, warned, blocked)))
    }

    @Test fun theSummaryLineIsBengaliAndSkipsZeroParts() {
        assertEquals("১২টি প্রশ্ন · ৩টিতে ভুল · ২টিতে সতর্কতা", importSummaryLine(PreviewCounts(12, 3, 2)))
        assertEquals("৫টি প্রশ্ন", importSummaryLine(PreviewCounts(5, 0, 0)))
        assertEquals("৫টি প্রশ্ন · ১টিতে সতর্কতা", importSummaryLine(PreviewCounts(5, 0, 1)))
    }

    // --- Findings 2026-11-29, issue 3: file-level warnings are counted apart ---
    @Test fun fileWarningsAreCountedApartFromQuestionWarnings() {
        val ok = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = 1), known)
        assertEquals(PreviewCounts(total = 1, blocked = 0, warned = 0, fileWarnings = 2), CqImportPreview.counts(listOf(ok), fileWarnings = 2))
        assertEquals(PreviewCounts(1, 0, 0), CqImportPreview.counts(listOf(ok)))
    }

    @Test fun theSummaryLineShowsFileWarnings() {
        assertEquals("৫টি প্রশ্ন · ফাইলে ২টি সতর্কতা", importSummaryLine(PreviewCounts(5, 0, 0, 2)))
        assertEquals("৫টি প্রশ্ন · ১টিতে সতর্কতা · ফাইলে ১টি সতর্কতা", importSummaryLine(PreviewCounts(5, 0, 1, 1)))
    }

    // --- Step 6 (6.6): cards can be removed from the import and brought back ---
    @Test fun splitKeepsTheOrderAndSeparatesTheRemovedQuestions() {
        val all = listOf(1, 2, 3).map { CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = it), known) }
        val split = CqImportPreview.split(all, setOf(2))
        assertEquals(listOf(1, 3), split.kept.map { it.draft.source.index })
        assertEquals(listOf(2), split.removed.map { it.draft.source.index })
        assertEquals(3, CqImportPreview.counts(split.kept + split.removed).total)
        assertEquals(2, CqImportPreview.counts(split.kept).total)
    }

    @Test fun splitWithNothingRemovedKeepsEverything() {
        val all = listOf(1, 2).map { CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = it), known) }
        val split = CqImportPreview.split(all, emptySet())
        assertEquals(2, split.kept.size)
        assertTrue(split.removed.isEmpty())
        assertTrue(CqImportPreview.split(all, setOf(9)).removed.isEmpty())
    }

    // --- Step 6 (6.5): a question the person edited is judged again by the text rules ---
    private val blocked get() = CqImportPreview.build(
        question(listOf(sub(CqLabel.KA)), issues = listOf(com.questionbank.app.domain.cqimport.ImportIssue(com.questionbank.app.domain.cqimport.ImportSeverity.ERROR, "ভুল")), index = 4),
        known,
    )

    @Test fun anEditedQuestionDropsTheOldFileErrorsAndKeepsTheFileWarnings() {
        val item = blocked
        assertFalse(item.canAdd)
        val fixed = CqImportPreview.withEditedDraft(item, item.draft.draft.copy(texts = listOf("নতুন প্রশ্ন", "", "", "")), emptySet())
        assertTrue(fixed.canAdd)
        assertTrue(fixed.edited)
        assertTrue(fixed.errors.isEmpty())
        assertEquals(4, fixed.draft.source.index)
    }

    @Test fun anEditedQuestionWithoutAnyTextIsBlocked() {
        val item = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = 5), known)
        val empty = CqImportPreview.withEditedDraft(item, item.draft.draft.copy(texts = listOf("", "", "", "")), emptySet())
        assertFalse(empty.canAdd)
        assertTrue(empty.errors.isNotEmpty())
    }

    @Test fun anEditedQuestionNeedsEveryPictureItUsesToBeInTheFolder() {
        val item = CqImportPreview.build(question(listOf(sub(CqLabel.KA)), index = 6), known)
        val pending = com.questionbank.app.domain.cqimport.CqImportDraftAdapter.pendingImageId("a.png")
        val withImage = item.draft.draft.copy(stimulusImages = listOf(com.questionbank.app.domain.question.QuestionStimulusImage(pending)))
        val key = com.questionbank.app.domain.cqimport.CqImportDraftAdapter.pendingKey(pending)
        assertFalse(CqImportPreview.withEditedDraft(item, withImage, emptySet()).canAdd)
        assertTrue(CqImportPreview.withEditedDraft(item, withImage, setOf(key)).canAdd)
    }
}
