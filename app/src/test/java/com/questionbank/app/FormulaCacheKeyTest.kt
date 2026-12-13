package com.questionbank.app

import com.questionbank.app.ui.question.formulaCacheKey
import com.questionbank.app.ui.question.formulaFontSizeDp
import com.questionbank.app.ui.question.estimateFormulaHeightDp
import com.questionbank.app.ui.question.isFormulaBitmapSizeSafe
import com.questionbank.app.ui.question.boundedStimulusImageAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaCacheKeyTest {
    private fun key(
        f: String = "x^2", size: Float = 16f, display: Boolean = false, color: Int = 0xFF000000.toInt(),
        density: Float = 2.5f, fontScale: Float = 1f,
    ) = formulaCacheKey(f, size, display, color, density, fontScale)

    @Test fun sameInputsGiveSameKey() = assertEquals(key(), key())

    @Test fun formulaFontUsesSystemFontScaleAndRaTeXDpUnits() {
        assertEquals(16f, formulaFontSizeDp(16f, 1f), 0.001f)
        assertEquals(20.8f, formulaFontSizeDp(16f, 1.3f), 0.001f)
    }

    @Test fun placeholderIsUsefulAndComplexFormulasReserveMoreSpace() {
        val simple = estimateFormulaHeightDp("x^2", 16f, false)
        val complex = estimateFormulaHeightDp("\\frac{a}{b}", 16f, false)
        val display = estimateFormulaHeightDp("\\sum_{i=1}^n", 16f, true)
        assertTrue(simple >= 16f)
        assertTrue(complex > simple)
        assertTrue(display > simple)
    }

    @Test fun bitmapMemoryBudgetRejectsHugeDimensions() {
        assertTrue(isFormulaBitmapSizeSafe(1500, 1000))
        assertTrue(isFormulaBitmapSizeSafe(4096, 300))
        assertFalse(isFormulaBitmapSizeSafe(4096, 400))
        assertFalse(isFormulaBitmapSizeSafe(4096, 4096))
        assertFalse(isFormulaBitmapSizeSafe(0, 100))
    }

    @Test fun boundedStimulusAspectRatioIsStableForExtremeImages() {
        assertEquals(2f, boundedStimulusImageAspectRatio(1600, 800)!!, 0.001f)
        assertEquals(12f, boundedStimulusImageAspectRatio(20000, 500)!!, 0.001f)
        assertEquals(0.08f, boundedStimulusImageAspectRatio(500, 20000)!!, 0.001f)
        assertEquals(null, boundedStimulusImageAspectRatio(0, 200))
    }

    @Test fun everythingThatChangesThePictureChangesTheKey() {
        val base = key()
        assertNotEquals(base, key(f = "x^3"))
        assertNotEquals(base, key(size = 18f))
        assertNotEquals(base, key(display = true))
        assertNotEquals(base, key(color = 0xFFFFFFFF.toInt()))
        assertNotEquals(base, key(density = 3f))
        assertNotEquals(base, key(fontScale = 1.3f))
    }
}
