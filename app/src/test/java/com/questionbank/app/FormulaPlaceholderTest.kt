package com.questionbank.app

import com.questionbank.app.ui.question.estimateFormulaHeightDp
import com.questionbank.app.ui.question.estimateFormulaWidthDp
import com.questionbank.app.ui.question.formulaPlaceholder
import com.questionbank.app.ui.question.stimulusImageFrameRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaPlaceholderTest {
    @Test fun knownSizeIsReservedExactlyInDp() {
        val p = formulaPlaceholder(300, 90, 3f, "x^2", 16f, displayMode = false)
        assertTrue(p.exact)
        assertEquals(100f, p.widthDp!!, 0.001f)
        assertEquals(30f, p.heightDp, 0.001f)
    }

    @Test fun displayFormulaNeverGetsAWidth() {
        val known = formulaPlaceholder(300, 90, 3f, "x^2", 16f, displayMode = true)
        assertTrue(known.exact)
        assertNull(known.widthDp)
        assertEquals(30f, known.heightDp, 0.001f)
        val unknown = formulaPlaceholder(null, null, 3f, "x^2", 16f, displayMode = true)
        assertFalse(unknown.exact)
        assertNull(unknown.widthDp)
        assertEquals(estimateFormulaHeightDp("x^2", 16f, true), unknown.heightDp, 0.001f)
    }

    @Test fun unknownInlineFormulaStillReservesAWidthAndHeight() {
        val p = formulaPlaceholder(null, null, 3f, "a+b=c", 16f, displayMode = false)
        assertFalse(p.exact)
        assertNotNull(p.widthDp)
        assertTrue(p.widthDp!! > 0f)
        assertEquals(estimateFormulaHeightDp("a+b=c", 16f, false), p.heightDp, 0.001f)
    }

    @Test fun halfKnownOrZeroSizeIsNotTreatedAsExact() {
        assertFalse(formulaPlaceholder(120, null, 3f, "x", 16f, false).exact)
        assertFalse(formulaPlaceholder(null, 40, 3f, "x", 16f, false).exact)
        assertFalse(formulaPlaceholder(0, 40, 3f, "x", 16f, false).exact)
        assertFalse(formulaPlaceholder(120, 40, 0f, "x", 16f, false).exact)
    }

    @Test fun widthEstimateGrowsWithTheFormulaAndIgnoresLayoutCommands() {
        val short = estimateFormulaWidthDp("x", 16f)
        val long = estimateFormulaWidthDp("a+b+c+d+e+f", 16f)
        assertTrue(long > short)
        // braces, spaces and the silent command \frac draw nothing by themselves
        assertEquals(estimateFormulaWidthDp("ab", 16f), estimateFormulaWidthDp("\\frac{ a }{ b }", 16f), 0.001f)
        // another command counts as one glyph
        assertEquals(estimateFormulaWidthDp("xy", 16f), estimateFormulaWidthDp("\\alpha y", 16f), 0.001f)
    }

    @Test fun widthEstimateIsBounded() {
        val tiny = estimateFormulaWidthDp("", 16f)
        assertTrue(tiny >= 16f * 0.6f)
        val huge = estimateFormulaWidthDp("x".repeat(5000), 16f)
        assertEquals(16f * 30f, huge, 0.001f)
    }

    @Test fun storedImageSizeDecidesTheFrameWhenItMatchesTheDecodedPicture() {
        // 1000x333 decoded with sample size 4 is 250x83: the ratio differs by well under 5%
        val ratio = stimulusImageFrameRatio(1000, 333, 250, 83)!!
        assertEquals(1000f / 333f, ratio, 0.0001f)
    }

    @Test fun decodedSizeIsUsedWhenStoredSizeIsMissingOrStale() {
        assertEquals(2f, stimulusImageFrameRatio(0, 0, 400, 200)!!, 0.0001f)
        assertEquals(2f, stimulusImageFrameRatio(1000, 1000, 400, 200)!!, 0.0001f)
    }

    @Test fun frameRatioIsStillBoundedAndNullWhenNothingIsKnown() {
        assertEquals(12f, stimulusImageFrameRatio(20000, 500, 0, 0)!!, 0.0001f)
        assertNull(stimulusImageFrameRatio(0, 0, 0, 0))
        assertEquals(1600f / 800f, stimulusImageFrameRatio(1600, 800, 0, 0)!!, 0.0001f)
    }
}
