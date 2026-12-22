package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptCardOrder
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPageConcept
import com.questionbank.app.domain.concept.ConceptPageOpen
import com.questionbank.app.domain.concept.ConceptPageRules
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C4-ক: card numbers, the rows of the all-concepts page and which rows are open. */
class ConceptPageRulesTest {
    private fun concept(key: String, vararg parts: ConceptPart, color: String? = null) =
        ConceptPageConcept("c-$key", key, if (color == null) null else "cat", if (color == null) null else "কঠিন", color, parts.toList())

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)

    @Test
    fun aCardTakesTheNumberOfItsFirstRow() {
        // Two sub-questions of stimulus a come first and last: the card keeps place 1, the single question is 2.
        val order = listOf(
            ConceptCardOrder("a", "q1"),
            ConceptCardOrder(null, "q2"),
            ConceptCardOrder("a", "q3"),
            ConceptCardOrder("b", "q4"),
        )
        assertEquals(mapOf("s-a" to 1, "q-q2" to 2, "s-b" to 3), ConceptPageRules.numbers(order))
    }

    @Test
    fun theRowsAreInCardOrderWhateverOrderTheConceptsComeIn() {
        val order = listOf(ConceptCardOrder("a", "q1"), ConceptCardOrder(null, "q2"), ConceptCardOrder("b", "q3"))
        val rows = ConceptPageRules.build(
            order,
            listOf(concept("s-b", heading("খ")), concept("s-a", heading("ক"), body("লেখা"), color = "#C62828")),
        )
        assertEquals(listOf("s-a", "s-b"), rows.map { it.groupKey })
        assertEquals(listOf(1, 3), rows.map { it.number })
        assertEquals("#C62828", rows[0].color)
        assertEquals("কঠিন", rows[0].categoryName)
        assertEquals(null, rows[1].color)
    }

    @Test
    fun aCardWithoutAConceptIsNotListedAndAConceptWithoutACardIsDropped() {
        val order = listOf(ConceptCardOrder("a", "q1"), ConceptCardOrder(null, "q2"))
        val rows = ConceptPageRules.build(order, listOf(concept("q-q2", body("এক")), concept("s-gone", body("নেই"))))
        assertEquals(listOf("q-q2"), rows.map { it.groupKey })
        assertEquals(2, rows.single().number)
        assertTrue(ConceptPageRules.build(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun aClosedRowShowsTheHeadingsWithTheirPlaceInTheParts() {
        val rows = ConceptPageRules.build(
            listOf(ConceptCardOrder("a", "q1")),
            listOf(concept("s-a", body("শুরু"), heading("প্রথম"), body("লেখা"), heading("  "), heading("দ্বিতীয়"))),
        )
        val headings = rows.single().headings
        assertEquals(listOf("প্রথম", "দ্বিতীয়"), headings.map { it.title })
        assertEquals(listOf(1, 4), headings.map { it.partIndex })
        assertEquals(5, rows.single().parts.size)
    }

    private fun cards(vararg keys: String): List<ConceptPageCard> = keys.mapIndexed { index, key ->
        ConceptPageCard(key, index + 1, "c-$key", null, null, null, emptyList(), emptyList())
    }

    @Test
    fun everyRowStartsClosedAndTogglesOneByOne() {
        val state = ConceptPageOpen()
        assertFalse(state.isOpen("s-a"))
        val opened = state.toggle("s-a")
        assertTrue(opened.isOpen("s-a"))
        assertFalse(opened.toggle("s-a").isOpen("s-a"))
        assertSame(opened, opened.open("s-a"))
    }

    @Test
    fun openAllAndCloseAllWorkOnTheWholePage() {
        val page = cards("s-a", "q-b", "s-c")
        val all = ConceptPageOpen().openAll(page)
        assertTrue(all.allOpen(page))
        assertFalse(all.toggle("q-b").allOpen(page))
        assertEquals(emptySet<String>(), all.closeAll().keys)
        // An empty page is never "all open", so the top option stays "সব খুলুন".
        assertFalse(ConceptPageOpen().openAll(emptyList()).allOpen(emptyList()))
    }

    @Test
    fun theTopicOrChapterConceptIsAboveEveryCardAndNeedsNone() {
        val order = listOf(ConceptCardOrder("a", "q1"))
        for (key in listOf("t-topic", "c-chapter")) {
            val rows = ConceptPageRules.build(order, listOf(concept("s-a", body("ক")), concept(key, body("খ"))))
            assertEquals(listOf(key, "s-a"), rows.map { it.groupKey })
            assertEquals(listOf(ConceptPageRules.CONTAINER_NUMBER, 1), rows.map { it.number })
            assertEquals(listOf(key), ConceptPageRules.build(emptyList(), listOf(concept(key, body("খ")))).map { it.groupKey })
        }
    }

    @Test
    fun rowsThatAreGoneDropOutOfTheOpenSet() {
        val state = ConceptPageOpen(setOf("s-a", "q-b"))
        assertEquals(setOf("s-a"), state.keepOnly(cards("s-a", "s-c")).keys)
        assertSame(state, state.keepOnly(cards("s-a", "q-b")))
    }
}
