package com.questionbank.app

import com.questionbank.app.domain.paper.PaperClipboard
import com.questionbank.app.domain.paper.PaperClipboardMode
import com.questionbank.app.domain.paper.PaperClipboardRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-30, step A: copy / cut / paste state of question papers. */
class PaperClipboardRulesTest {
    @Test fun nothingSelectedGivesNoClipboard() {
        assertNull(PaperClipboardRules.create(PaperClipboardMode.COPY, emptyList()))
    }

    @Test fun orderIsKeptAndDuplicatesDropped() {
        val clip = PaperClipboardRules.create(PaperClipboardMode.CUT, listOf("p3", "p1", "p3", "p2"))!!
        assertEquals(PaperClipboardMode.CUT, clip.mode)
        assertEquals(listOf("p3", "p1", "p2"), clip.paperIds)
    }

    @Test fun pruneDropsMissingPapers() {
        val clip = PaperClipboard(PaperClipboardMode.COPY, listOf("a", "b", "c"))
        assertEquals(listOf("a", "c"), PaperClipboardRules.prune(clip, setOf("a", "c", "z"))!!.paperIds)
    }

    @Test fun pruneKeepsTheSameObjectWhenNothingIsMissing() {
        val clip = PaperClipboard(PaperClipboardMode.COPY, listOf("a", "b"))
        assertSame(clip, PaperClipboardRules.prune(clip, setOf("a", "b", "c")))
    }

    @Test fun pruneToNothingClearsTheClipboard() {
        val clip = PaperClipboard(PaperClipboardMode.CUT, listOf("a"))
        assertNull(PaperClipboardRules.prune(clip, emptySet()))
        assertNull(PaperClipboardRules.prune(null, setOf("a")))
    }

    @Test fun cutIsSpentAfterPasteCopyStays() {
        val cut = PaperClipboard(PaperClipboardMode.CUT, listOf("a"))
        val copy = PaperClipboard(PaperClipboardMode.COPY, listOf("a"))
        assertNull(PaperClipboardRules.afterPaste(cut))
        assertSame(copy, PaperClipboardRules.afterPaste(copy))
    }

    @Test fun copyCanAlwaysBePasted() {
        val copy = PaperClipboard(PaperClipboardMode.COPY, listOf("a"))
        assertTrue(PaperClipboardRules.canPaste(copy, "c1", mapOf("a" to "c1")))
    }

    @Test fun cutIntoTheSameCategoryChangesNothing() {
        val cut = PaperClipboard(PaperClipboardMode.CUT, listOf("a", "b"))
        assertFalse(PaperClipboardRules.canPaste(cut, "c1", mapOf("a" to "c1", "b" to "c1")))
        assertTrue(PaperClipboardRules.canPaste(cut, "c1", mapOf("a" to "c1", "b" to "c2")))
    }

    @Test fun cutOfPapersThatAreGoneCannotBePasted() {
        val cut = PaperClipboard(PaperClipboardMode.CUT, listOf("a"))
        assertFalse(PaperClipboardRules.canPaste(cut, "c1", emptyMap()))
        assertFalse(PaperClipboardRules.canPaste(null, "c1", emptyMap()))
    }
}
