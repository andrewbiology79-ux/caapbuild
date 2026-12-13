package com.questionbank.app

import com.questionbank.app.ui.question.FormulaSpec
import com.questionbank.app.ui.question.formulaSizeKey
import com.questionbank.app.ui.question.formulaSpecsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaPrefetchTest {
    @Test fun textWithoutFormulaGivesNothing() {
        assertTrue(formulaSpecsOf("সাধারণ লেখা").isEmpty())
        assertTrue(formulaSpecsOf("").isEmpty())
    }

    @Test fun inlineAndDisplayFormulasKeepTheirMode() {
        val specs = formulaSpecsOf("মান ${'$'}x^2${'$'} এবং ${'$'}${'$'}\\frac{a}{b}${'$'}${'$'} শেষ")
        assertEquals(listOf(FormulaSpec("x^2", false), FormulaSpec("\\frac{a}{b}", true)), specs)
    }

    @Test fun sizeKeyIgnoresColorButNotSizeOrDensity() {
        val base = formulaSizeKey("x^2", 16f, false, 2.5f, 1f)
        assertEquals(base, formulaSizeKey("x^2", 16f, false, 2.5f, 1f))
        assertNotEquals(base, formulaSizeKey("x^2", 18f, false, 2.5f, 1f))
        assertNotEquals(base, formulaSizeKey("x^2", 16f, true, 2.5f, 1f))
        assertNotEquals(base, formulaSizeKey("x^2", 16f, false, 3f, 1f))
        assertNotEquals(base, formulaSizeKey("x^2", 16f, false, 2.5f, 1.3f))
    }
}
