package com.questionbank.app

import com.questionbank.app.domain.question.CardOrderRow
import com.questionbank.app.domain.question.CardOrderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardOrderRulesTest {
    // Three cards: s-a (two questions), q-b, s-c.
    private val rows = listOf(
        CardOrderRow("a1", "a"), CardOrderRow("a2", "a"), CardOrderRow("b", null), CardOrderRow("c1", "c"),
    )

    @Test
    fun movesACardBeforeAndAfterTheAnchor() {
        assertEquals(listOf("c1", "a1", "a2", "b"), CardOrderRules.place(rows, listOf("s-c"), "s-a", after = false))
        assertEquals(listOf("a1", "a2", "c1", "b"), CardOrderRules.place(rows, listOf("s-c"), "s-a", after = true))
        assertEquals(listOf("b", "c1", "a1", "a2"), CardOrderRules.place(rows, listOf("s-a"), "s-c", after = true))
    }

    @Test
    fun keepsTheOrderOfSeveralMovedCards() {
        assertEquals(listOf("c1", "a1", "a2", "b"), CardOrderRules.place(rows, listOf("s-c", "s-a"), "q-b", after = false))
    }

    @Test
    fun refusesBadRequests() {
        assertNull(CardOrderRules.place(rows, listOf("s-a"), "s-a", after = true))
        assertNull(CardOrderRules.place(rows, listOf("s-x"), "s-a", after = true))
        assertNull(CardOrderRules.place(rows, listOf("s-c"), "s-x", after = true))
        assertNull(CardOrderRules.place(rows, emptyList(), "s-a", after = true))
        assertNull(CardOrderRules.place(rows, listOf("s-c", "s-c"), "s-a", after = true))
    }
}
