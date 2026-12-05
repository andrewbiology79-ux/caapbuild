package com.questionbank.app

import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.PaperPreviewTexts
import com.questionbank.app.domain.paper.PreviewCard
import com.questionbank.app.domain.paper.PreviewHeader
import com.questionbank.app.domain.paper.PreviewPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step G: the pure rules of the A4 preview (text size, numbering, marks printing, header lines). */
class PaperPreviewRulesTest {
    private val parts = listOf(
        PreviewPart("ক", "ক প্রশ্ন", 1.0),
        PreviewPart("খ", "খ প্রশ্ন", 2.0),
        PreviewPart("গ", "গ প্রশ্ন", 3.0),
        PreviewPart("ঘ", "ঘ প্রশ্ন", 4.0),
    )

    private fun card(marks: Double = 10.0, override: String? = null, cardParts: List<PreviewPart> = parts) =
        PreviewCard("i1", "উদ্দীপক", cardParts, override, marks)

    private fun header(
        title: String = "মডেল টেস্ট-১",
        subject: String = "রসায়ন",
        duration: String = "২ ঘণ্টা ৩০ মিনিট",
        note: String = "সব প্রশ্নের উত্তর দাও",
        total: Double? = 50.0,
    ) = PreviewHeader(title, subject, duration, note, total)

    // ---- text size

    @Test fun theSheetStartsAtOneHundredPercent() {
        assertEquals(100, PaperPreviewRules.DEFAULT_ZOOM)
        assertTrue(PaperPreviewRules.DEFAULT_ZOOM in PaperPreviewRules.ZOOM_STEPS)
        assertEquals(PaperPreviewRules.BASE_FONT_SP, PaperPreviewRules.fontSizeSp(100), 0.0001f)
    }

    @Test fun zoomInAndOutWalkTheStepsInOrder() {
        assertEquals(115, PaperPreviewRules.zoomIn(100))
        assertEquals(130, PaperPreviewRules.zoomIn(115))
        assertEquals(90, PaperPreviewRules.zoomOut(100))
        assertEquals(80, PaperPreviewRules.zoomOut(90))
    }

    @Test fun zoomStopsAtBothEnds() {
        val smallest = PaperPreviewRules.ZOOM_STEPS.first()
        val largest = PaperPreviewRules.ZOOM_STEPS.last()
        assertEquals(smallest, PaperPreviewRules.zoomOut(smallest))
        assertEquals(largest, PaperPreviewRules.zoomIn(largest))
        assertFalse(PaperPreviewRules.canZoomOut(smallest))
        assertFalse(PaperPreviewRules.canZoomIn(largest))
        assertTrue(PaperPreviewRules.canZoomOut(100))
        assertTrue(PaperPreviewRules.canZoomIn(100))
    }

    @Test fun aValueOutsideTheStepsIsPulledIn() {
        assertEquals(80, PaperPreviewRules.snap(10))
        assertEquals(175, PaperPreviewRules.snap(999))
        assertEquals(100, PaperPreviewRules.snap(101))
        assertEquals(115, PaperPreviewRules.zoomIn(101))
    }

    @Test fun textSizeFollowsThePercent() {
        assertEquals(PaperPreviewRules.BASE_FONT_SP * 1.5f, PaperPreviewRules.fontSizeSp(150), 0.0001f)
        assertEquals(PaperPreviewRules.BASE_FONT_SP * 0.8f, PaperPreviewRules.fontSizeSp(80), 0.0001f)
        assertEquals(20f, PaperPreviewRules.fontSizeSp(100, base = 20f), 0.0001f)
    }

    @Test fun theZoomLabelUsesBengaliDigits() {
        assertEquals("১০০%", PaperPreviewRules.zoomLabel(100))
        assertEquals("৮০%", PaperPreviewRules.zoomLabel(80))
        assertEquals("১৭৫%", PaperPreviewRules.zoomLabel(175))
    }

    // ---- numbering and labels

    @Test fun questionNumbersAreBengaliWithTheBengaliFullStop() {
        assertEquals("১।", PaperPreviewRules.numberLabel(0))
        assertEquals("৯।", PaperPreviewRules.numberLabel(8))
        assertEquals("১০।", PaperPreviewRules.numberLabel(9))
        assertEquals("২৫।", PaperPreviewRules.numberLabel(24))
    }

    @Test fun partLabelGetsABracketAndAnEmptyLabelStaysEmpty() {
        assertEquals("ক)", PaperPreviewRules.partLabel("ক"))
        assertEquals("ঘ)", PaperPreviewRules.partLabel("  ঘ "))
        assertEquals("", PaperPreviewRules.partLabel(""))
        assertEquals("", PaperPreviewRules.partLabel("   "))
    }

    // ---- marks

    @Test fun partMarksAreShownWhenThePartsAddUpToTheCardMarks() {
        assertTrue(PaperPreviewRules.showPartMarks(card(marks = 10.0)))
        assertTrue(PaperPreviewRules.showPartMarks(card(marks = 10.004)))
    }

    @Test fun partMarksAreHiddenWhenTheCardMarksWereChanged() {
        assertFalse(PaperPreviewRules.showPartMarks(card(marks = 12.0)))
        assertFalse(PaperPreviewRules.showPartMarks(card(marks = 7.5)))
    }

    @Test fun partMarksAreHiddenForAPaperOnlyQuestionTextOrWithoutParts() {
        assertFalse(PaperPreviewRules.showPartMarks(card(override = "নতুন প্রশ্ন")))
        assertFalse(PaperPreviewRules.showPartMarks(card(cardParts = emptyList())))
    }

    @Test fun marksTextsUseBengaliDigitsAndDecimals() {
        assertEquals("৪", PaperPreviewRules.partMarksText(4.0))
        assertEquals("২.৫", PaperPreviewRules.partMarksText(2.5))
        assertEquals("মোট নম্বর: ১২", PaperPreviewRules.cardTotalText(card(marks = 12.0)))
        assertEquals("মোট নম্বর: ৭.৫", PaperPreviewRules.cardTotalText(card(marks = 7.5)))
    }

    @Test fun theFooterTotalIsTheSumOfTheCards() {
        val cards = listOf(card(marks = 10.0), card(marks = 12.5), card(marks = 7.5))
        assertEquals(30.0, PaperPreviewRules.totalMarks(cards), 0.0)
        assertEquals("প্রশ্নগুলোর মোট নম্বর: ৩০", PaperPreviewRules.footerText(cards))
        assertEquals(0.0, PaperPreviewRules.totalMarks(emptyList()), 0.0)
    }

    @Test fun anEmptyPaperHasNoFooter() {
        assertEquals("", PaperPreviewRules.footerText(emptyList()))
    }

    // ---- the head of the sheet

    @Test fun theHeadLinesAreBuiltFromTheDetails() {
        val h = header()
        assertEquals("মডেল টেস্ট-১", PaperPreviewRules.titleText(h))
        assertEquals("সময়: ২ ঘণ্টা ৩০ মিনিট", PaperPreviewRules.durationLine(h))
        assertEquals("পূর্ণমান: ৫০", PaperPreviewRules.fullMarksLine(h))
        assertEquals("সব প্রশ্নের উত্তর দাও", PaperPreviewRules.noteLine(h))
    }

    @Test fun emptyDetailsPrintNothing() {
        val h = header(duration = "  ", note = "", total = null)
        assertEquals("", PaperPreviewRules.durationLine(h))
        assertEquals("", PaperPreviewRules.fullMarksLine(h))
        assertEquals("", PaperPreviewRules.noteLine(h))
    }

    @Test fun aDeclaredTotalOfZeroIsStillPrintedAndADecimalKeepsItsPoint() {
        assertEquals("পূর্ণমান: ০", PaperPreviewRules.fullMarksLine(header(total = 0.0)))
        assertEquals("পূর্ণমান: ২৫.৫", PaperPreviewRules.fullMarksLine(header(total = 25.5)))
    }

    @Test fun aBlankTitleFallsBackToTheDefault() {
        assertEquals("প্রশ্নপত্র", PaperPreviewRules.titleText(header(title = "   ")))
        assertEquals("প্রশ্নপত্র", PaperPreviewRules.titleText(header(title = "")))
    }

    @Test fun theTextsAreBengaliAndTheFailureTextsKeepTheReason() {
        assertEquals("প্রশ্নপত্র মোছা যায়নি", PaperPreviewTexts.deleteFailed(null))
        assertEquals("প্রশ্নপত্র মোছা যায়নি: ডিস্ক পূর্ণ", PaperPreviewTexts.deleteFailed("ডিস্ক পূর্ণ"))
        assertEquals("প্রশ্নপত্র খোলা যায়নি", PaperPreviewTexts.loadFailed(" "))
        assertEquals("প্রশ্নপত্র খোলা যায়নি: ত্রুটি", PaperPreviewTexts.loadFailed("ত্রুটি"))
    }
}
