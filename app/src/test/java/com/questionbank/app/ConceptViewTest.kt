package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptButtonState
import com.questionbank.app.domain.concept.ConceptHeading
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConceptViewTest {
    @Test
    fun headingIndexListsOnlyHeadingsWithTheirPartPosition() {
        val parts = listOf(
            ConceptPart(ConceptPartKind.TEXT, "ভূমিকা"),
            ConceptPart(ConceptPartKind.HEADING, "প্রথম"),
            ConceptPart(ConceptPartKind.IMAGE, imageId = "img"),
            ConceptPart(ConceptPartKind.HEADING, "   "),
            ConceptPart(ConceptPartKind.TEXT, "লেখা"),
            ConceptPart(ConceptPartKind.HEADING, " দ্বিতীয় "),
        )
        assertEquals(
            listOf(ConceptHeading(1, "প্রথম"), ConceptHeading(5, "দ্বিতীয়")),
            ConceptView.headings(parts),
        )
    }

    @Test
    fun noPartsOrNoHeadingGivesAnEmptyIndex() {
        assertTrue(ConceptView.headings(emptyList()).isEmpty())
        assertTrue(ConceptView.headings(listOf(ConceptPart(ConceptPartKind.TEXT, "শুধু লেখা"))).isEmpty())
    }

    @Test
    fun buttonStateFollowsTheBadge() {
        assertEquals(ConceptButtonState.NONE, ConceptView.buttonState(null))
        assertEquals(ConceptButtonState.COLORED, ConceptView.buttonState(ConceptBadge("c", "cat", "#2E7D32")))
        // a concept without a category (or one whose category was deleted) is grey, but it is still "there"
        assertEquals(ConceptButtonState.UNCATEGORIZED, ConceptView.buttonState(ConceptBadge("c", null, null)))
        // a colour outside the palette reads as grey (plan §3.3)
        assertEquals(ConceptButtonState.UNCATEGORIZED, ConceptView.buttonState(ConceptBadge("c", "cat", "#123456")))
    }

    @Test
    fun colourParsingAcceptsOnlyPaletteColours() {
        assertEquals(0x2E7D32, ConceptView.parseRgb("#2E7D32"))
        assertEquals(0x2E7D32, ConceptView.parseRgb(" #2e7d32 "))
        assertNull(ConceptView.parseRgb(null))
        assertNull(ConceptView.parseRgb("#FFFFFF"))
        assertNull(ConceptView.parseRgb("green"))
    }

    @Test
    fun onlyYellowAndOliveGetBlackText() {
        val dark = ConceptPalette.colors.filter { ConceptView.useDarkTextOn(ConceptView.parseRgb(it)!!) }
        assertEquals(listOf("#F9A825", "#9E9D24"), dark)
        assertFalse(ConceptView.useDarkTextOn(0x000000))
        assertTrue(ConceptView.useDarkTextOn(0xFFFFFF))
    }
}
