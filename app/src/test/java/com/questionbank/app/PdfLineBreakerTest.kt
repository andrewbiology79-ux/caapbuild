package com.questionbank.app

import com.questionbank.app.domain.paper.PdfAtom
import com.questionbank.app.domain.paper.PdfLine
import com.questionbank.app.domain.paper.PdfLineBreaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step H-1b: the line-breaking rule of the PDF. */
class PdfLineBreakerTest {
    private fun word(w: Float) = PdfAtom(w)
    private fun space(w: Float = 1f) = PdfAtom(w, isSpace = true)
    private val brk = PdfAtom(0f, isBreak = true)

    @Test fun emptyInputGivesNoLines() {
        assertTrue(PdfLineBreaker.breakLines(emptyList(), 100f).isEmpty())
    }

    @Test fun wordsThatFitStayOnOneLine() {
        val atoms = listOf(word(30f), space(), word(30f), space(), word(30f))
        assertEquals(listOf(PdfLine(0, 5, 92f)), PdfLineBreaker.breakLines(atoms, 100f))
    }

    @Test fun theFirstWordThatDoesNotFitStartsTheNextLine() {
        val atoms = listOf(word(40f), space(), word(40f), space(), word(40f))
        val lines = PdfLineBreaker.breakLines(atoms, 100f)
        assertEquals(2, lines.size)
        assertEquals(PdfLine(0, 3, 81f), lines[0]) // the space before the wrapped word is not part of the line
        assertEquals(PdfLine(4, 5, 40f), lines[1])
    }

    @Test fun spacesAtTheStartAndEndOfALineAreDropped() {
        val atoms = listOf(space(), space(), word(10f), space(), space())
        assertEquals(listOf(PdfLine(2, 3, 10f)), PdfLineBreaker.breakLines(atoms, 100f))
    }

    @Test fun aWordWiderThanTheLineStandsAloneOnItsOwnLine() {
        val atoms = listOf(word(10f), space(), word(150f), space(), word(10f))
        val lines = PdfLineBreaker.breakLines(atoms, 100f)
        assertEquals(3, lines.size)
        assertEquals(PdfLine(2, 3, 150f), lines[1])
    }

    @Test fun aForcedBreakEndsTheLine() {
        val atoms = listOf(word(10f), brk, word(10f))
        assertEquals(listOf(PdfLine(0, 1, 10f), PdfLine(2, 3, 10f)), PdfLineBreaker.breakLines(atoms, 100f))
    }

    @Test fun twoForcedBreaksInARowMakeABlankLine() {
        val atoms = listOf(word(10f), brk, brk, word(10f))
        val lines = PdfLineBreaker.breakLines(atoms, 100f)
        assertEquals(3, lines.size)
        assertEquals(0f, lines[1].width, 0.001f)
        assertEquals(lines[1].from, lines[1].to)
    }

    @Test fun aBreakAtTheVeryEndAddsNoTrailingLine() {
        assertEquals(1, PdfLineBreaker.breakLines(listOf(word(10f), brk), 100f).size)
    }

    @Test fun aWordThatJustFitsStaysOnTheLine() {
        val atoms = listOf(word(50f), space(), word(49f))
        assertEquals(1, PdfLineBreaker.breakLines(atoms, 100f).size)
    }

    @Test(expected = IllegalArgumentException::class) fun aNonPositiveWidthIsRefused() {
        PdfLineBreaker.breakLines(listOf(word(1f)), 0f)
    }
}
