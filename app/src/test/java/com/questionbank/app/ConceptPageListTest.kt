package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptHeading
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPageItem
import com.questionbank.app.domain.concept.ConceptPageList
import com.questionbank.app.domain.concept.ConceptPageOpen
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C4-খ: the flat list the all-concepts page draws, the scroll targets of its heading index and the closed-row text. */
class ConceptPageListTest {
    private fun card(key: String, number: Int, vararg parts: ConceptPart) = ConceptPageCard(
        groupKey = key,
        number = number,
        conceptId = "c-$key",
        categoryId = null,
        categoryName = null,
        color = null,
        headings = ConceptView.headings(parts.toList()),
        parts = parts.toList(),
    )

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)

    private val a = card("s-a", 1, heading("সূত্র"), body("লেখা"), heading("প্রমাণ"))
    private val b = card("q-b", 2, body("শুধু লেখা"))
    private val c = card("s-c", 3, heading("উদাহরণ"))

    @Test
    fun everyRowIsASingleClosedHeaderAtFirst() {
        val items = ConceptPageList.flatten(listOf(a, b, c), ConceptPageOpen())
        assertEquals(3, items.size)
        assertTrue(items.all { it is ConceptPageItem.Header && !it.open })
        assertEquals(listOf("h-s-a", "h-q-b", "h-s-c"), items.map { it.key })
    }

    @Test
    fun anOpenRowIsFollowedByItsPartsInOrderAndOnlyThatRow() {
        val items = ConceptPageList.flatten(listOf(a, b, c), ConceptPageOpen().open("s-a"))
        assertEquals(listOf("h-s-a", "p-s-a-0", "p-s-a-1", "p-s-a-2", "h-q-b", "h-s-c"), items.map { it.key })
        assertTrue((items[0] as ConceptPageItem.Header).open)
        assertEquals("লেখা", (items[2] as ConceptPageItem.Part).part.text)
    }

    @Test
    fun openAllListsEveryPartAndCloseAllGoesBackToHeadersOnly() {
        val cards = listOf(a, b, c)
        val all = ConceptPageList.flatten(cards, ConceptPageOpen().openAll(cards))
        assertEquals(3 + 3 + 1 + 1, all.size)
        val none = ConceptPageList.flatten(cards, ConceptPageOpen().openAll(cards).closeAll())
        assertEquals(3, none.size)
    }

    @Test
    fun theKeysStayTheSameWhenAnotherRowOpens() {
        val closed = ConceptPageList.flatten(listOf(a, b, c), ConceptPageOpen()).map { it.key }
        val withB = ConceptPageList.flatten(listOf(a, b, c), ConceptPageOpen().open("q-b")).map { it.key }
        // Every key of the closed list is still there, in the same order (so the lazy list keeps each row's place).
        assertEquals(closed, withB.filter { it in closed })
    }

    @Test
    fun aHeadingScrollsToItsOwnPartOfItsOwnRow() {
        val cards = listOf(a, b, c)
        val items = ConceptPageList.flatten(cards, ConceptPageOpen().open("s-a").open("s-c"))
        // Row a: header 0, parts 1..3; row b header 4; row c header 5, its only part 6.
        assertEquals(3, ConceptPageList.indexOfPart(items, "s-a", 2))
        assertEquals(6, ConceptPageList.indexOfPart(items, "s-c", 0))
        assertEquals(0, ConceptPageList.indexOfHeader(items, "s-a"))
        assertEquals(4, ConceptPageList.indexOfHeader(items, "q-b"))
    }

    @Test
    fun aClosedOrMissingRowHasNoPartToScrollTo() {
        val items = ConceptPageList.flatten(listOf(a, b), ConceptPageOpen().open("s-a"))
        assertEquals(-1, ConceptPageList.indexOfPart(items, "q-b", 0))
        assertEquals(-1, ConceptPageList.indexOfPart(items, "s-zzz", 0))
        assertEquals(-1, ConceptPageList.indexOfPart(items, "s-a", 9))
        assertEquals(-1, ConceptPageList.indexOfHeader(items, "s-zzz"))
    }

    @Test
    fun aClosedRowShowsItsHeadingsAsPlainTextJoinedByADot() {
        assertEquals("সূত্র • প্রমাণ", ConceptPageList.closedSummary(a.headings))
        assertEquals("", ConceptPageList.closedSummary(b.headings))
        assertEquals("", ConceptPageList.closedSummary(emptyList<ConceptHeading>()))
    }

    @Test
    fun noRowsGiveAnEmptyList() {
        assertTrue(ConceptPageList.flatten(emptyList(), ConceptPageOpen()).isEmpty())
    }
}
