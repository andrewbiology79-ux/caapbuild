package com.questionbank.app

import com.questionbank.app.domain.paper.PdfKeepRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-02, step J: no lone line is left behind when a block is cut. */
class PdfKeepRulesTest {
    private fun cutsAllowed(lineCount: Int) = PdfKeepRules.keepWithNext(lineCount, false).dropLast(1).withIndex().filter { !it.value }.map { it.index }

    @Test fun aBlockOfFewerThanFourLinesIsNeverCut() {
        assertTrue(cutsAllowed(1).isEmpty())
        assertTrue(cutsAllowed(2).isEmpty())
        assertTrue(cutsAllowed(3).isEmpty())
    }

    @Test fun aBlockOfFourLinesMayBeCutOnlyInTheMiddle() {
        assertEquals(listOf(1), cutsAllowed(4)) // two lines above the cut, two below
    }

    @Test fun everyAllowedCutLeavesAtLeastTwoLinesOnEachSide() {
        for (n in 1..12) {
            cutsAllowed(n).forEach { after ->
                assertTrue("n=$n cut after line $after", after + 1 >= 2 && n - (after + 1) >= 2)
            }
        }
        assertEquals(listOf(1, 2, 3), cutsAllowed(6))
    }

    @Test fun theLastLineFollowsTheKeepLastFlag() {
        assertTrue(PdfKeepRules.keepWithNext(5, true).last())
        assertEquals(false, PdfKeepRules.keepWithNext(5, false).last())
        assertEquals(listOf(true), PdfKeepRules.keepWithNext(1, true))
        assertEquals(listOf(false), PdfKeepRules.keepWithNext(1, false))
    }

    @Test fun anEmptyBlockHasNoFlags() {
        assertTrue(PdfKeepRules.keepWithNext(0, true).isEmpty())
    }
}
