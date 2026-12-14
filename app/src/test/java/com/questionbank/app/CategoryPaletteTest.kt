package com.questionbank.app

import com.questionbank.app.domain.cq.CategoryPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryPaletteTest {
    @Test fun blankMeansNoColour() {
        assertEquals("", CategoryPalette.canonical(""))
        assertEquals("", CategoryPalette.canonical("  "))
        assertNull(CategoryPalette.rgb(""))
        assertNull(CategoryPalette.rgb(null))
    }

    @Test fun paletteColoursAreAcceptedCaseInsensitively() {
        assertEquals("#C62828", CategoryPalette.canonical("#c62828"))
        assertEquals(0xC62828, CategoryPalette.rgb("#c62828"))
    }

    @Test fun unknownColourIsRejected() {
        assertNull(CategoryPalette.canonical("#123456"))
        assertNull(CategoryPalette.canonical("red"))
        assertNull(CategoryPalette.rgb("red"))
    }

    @Test fun textContrastFollowsBrightness() {
        assertTrue(CategoryPalette.useDarkTextOn(0xF9A825))
        assertFalse(CategoryPalette.useDarkTextOn(0x283593))
    }
}
