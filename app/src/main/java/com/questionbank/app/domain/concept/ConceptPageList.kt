package com.questionbank.app.domain.concept

/**
 * One item of the lazy list of the all-concepts page (step C4-খ). A row is flattened into items so that the list is lazy
 * INSIDE an open row too: a closed row is a single [Header]; an open row is its [Header] followed by one [Part] per part.
 * A part is only composed (and a formula only drawn) while it is on screen, and only for open rows (plan §7).
 */
sealed interface ConceptPageItem {
    /** Stable list key; never changes for the same row / part, so a row keeps its place when another row opens. */
    val key: String

    data class Header(val card: ConceptPageCard, val open: Boolean) : ConceptPageItem {
        override val key: String get() = ConceptPageList.headerKey(card.groupKey)
    }

    data class Part(val card: ConceptPageCard, val partIndex: Int) : ConceptPageItem {
        override val key: String get() = ConceptPageList.partKey(card.groupKey, partIndex)
        val part: ConceptPart get() = card.parts[partIndex]
    }
}

/** Pure rules that turn the rows and the open state into the list the screen draws (step C4-খ), shared by both scopes. */
object ConceptPageList {
    fun headerKey(groupKey: String): String = "h-$groupKey"

    fun partKey(groupKey: String, partIndex: Int): String = "p-$groupKey-$partIndex"

    /** Every row in card order; the parts of a row follow its header only while the row is open. */
    fun flatten(cards: List<ConceptPageCard>, open: ConceptPageOpen): List<ConceptPageItem> {
        val items = ArrayList<ConceptPageItem>(cards.size)
        for (card in cards) {
            val isOpen = open.isOpen(card.groupKey)
            items += ConceptPageItem.Header(card, isOpen)
            if (isOpen) {
                for (index in card.parts.indices) items += ConceptPageItem.Part(card, index)
            }
        }
        return items
    }

    /**
     * The list position of one part, for "tap a heading and the page scrolls exactly there". -1 when the row is closed,
     * gone, or has no such part.
     */
    fun indexOfPart(items: List<ConceptPageItem>, groupKey: String, partIndex: Int): Int =
        items.indexOfFirst { it is ConceptPageItem.Part && it.card.groupKey == groupKey && it.partIndex == partIndex }

    /** The list position of a row's header (used to keep a row in view). -1 when the row is not in [items]. */
    fun indexOfHeader(items: List<ConceptPageItem>, groupKey: String): Int =
        items.indexOfFirst { it is ConceptPageItem.Header && it.card.groupKey == groupKey }

    /**
     * What a CLOSED row shows after the number: the headings as plain text joined by " • ". No formula is drawn here, so a
     * long page of closed rows stays cheap. Empty when the concept has no heading.
     */
    fun closedSummary(headings: List<ConceptHeading>): String = headings.joinToString(" • ") { it.title }
}
