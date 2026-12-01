package com.questionbank.app

import com.questionbank.app.domain.paper.PdfLayoutRules
import com.questionbank.app.domain.paper.PaperPreviewRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step H-1: the page size and the text sizes of the PDF. */
class PdfLayoutRulesTest {
    @Test fun pageIsA4InPoints() {
        assertEquals(595, PdfLayoutRules.PAGE_WIDTH_PT)
        assertEquals(842, PdfLayoutRules.PAGE_HEIGHT_PT)
        assertEquals(511f, PdfLayoutRules.CONTENT_WIDTH_PT, 0.001f)
        assertEquals(758f, PdfLayoutRules.CONTENT_HEIGHT_PT, 0.001f)
    }

    @Test fun fontFollowsThePreviewZoomSteps() {
        assertEquals(12f, PdfLayoutRules.fontPt(100), 0.001f)
        assertEquals(18f, PdfLayoutRules.fontPt(150), 0.001f)
        assertEquals(9.6f, PdfLayoutRules.fontPt(80), 0.001f)
        PaperPreviewRules.ZOOM_STEPS.forEach {
            assertEquals(PdfLayoutRules.BASE_FONT_PT * it / 100f, PdfLayoutRules.fontPt(it), 0.001f)
        }
    }

    @Test fun aValueOutsideTheStepsIsPulledToTheNearestStep() {
        assertEquals(PdfLayoutRules.fontPt(100), PdfLayoutRules.fontPt(101), 0.001f)
        assertEquals(PdfLayoutRules.fontPt(175), PdfLayoutRules.fontPt(999), 0.001f)
        assertEquals(PdfLayoutRules.fontPt(80), PdfLayoutRules.fontPt(0), 0.001f)
    }

    @Test fun lineAndGapSizesGrowWithTheFont() {
        assertTrue(PdfLayoutRules.lineHeightPt(12f) > 12f)
        assertTrue(PdfLayoutRules.titleFontPt(100) > PdfLayoutRules.fontPt(100))
        assertTrue(PdfLayoutRules.questionGapPt(100) > PdfLayoutRules.paragraphGapPt(100))
        assertTrue(PdfLayoutRules.questionGapPt(150) > PdfLayoutRules.questionGapPt(100))
    }

    @Test fun twoColumnsFillTheContentWidthWithAGapBetween() {
        assertEquals(2, PdfLayoutRules.COLUMN_COUNT)
        assertEquals(245.5f, PdfLayoutRules.COLUMN_WIDTH_PT, 0.001f)
        assertEquals(
            PdfLayoutRules.CONTENT_WIDTH_PT,
            PdfLayoutRules.COLUMN_COUNT * PdfLayoutRules.COLUMN_WIDTH_PT + PdfLayoutRules.COLUMN_GAP_PT,
            0.001f,
        )
    }

    @Test fun columnTextIsSmallerThanSingleColumnTextAndStillFollowsTheZoomSteps() {
        assertEquals(10.2f, PdfLayoutRules.columnFontPt(100), 0.001f)
        PaperPreviewRules.ZOOM_STEPS.forEach {
            assertTrue(PdfLayoutRules.columnFontPt(it) < PdfLayoutRules.fontPt(it))
        }
        assertTrue(PdfLayoutRules.columnFontPt(130) > PdfLayoutRules.columnFontPt(100))
    }

    @Test fun pageNumberAndEndTextUseBengaliDigitsLikeTheSamplePaper() {
        assertEquals("— পৃষ্ঠা ১ / ৬ —", PdfLayoutRules.pageFooterText(1, 6))
        assertEquals("— পৃষ্ঠা ১২ / ১২ —", PdfLayoutRules.pageFooterText(12, 12))
        assertEquals("— সমাপ্ত —", PdfLayoutRules.END_TEXT)
    }

    @Test fun marksGutterGrowsWithTheFont() {
        assertTrue(PdfLayoutRules.marksGutterPt(12f) > PdfLayoutRules.marksGutterPt(10f))
    }
}
