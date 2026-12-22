package com.questionbank.app.domain.concept

import com.questionbank.app.domain.question.QuestionGroupKey

/**
 * One row of the card order of a container, as the card list reads it: the card of a question is its stimulus, or the
 * question itself when it has none. Only ids, no text (step C4: the all-concepts page needs the card number, not the card).
 */
data class ConceptCardOrder(val stimulusId: String?, val questionId: String)

/** One stored concept of a container with its category and ordered parts, as the all-concepts page reads it. */
data class ConceptPageConcept(
    val conceptId: String,
    /** "s-<stimulusId>", "q-<questionId>", or "t-<topicId>" / "c-<chapterId>" (QuestionGroupKey form). */
    val groupKey: String,
    val categoryId: String?,
    val categoryName: String?,
    /** The category colour, archived categories included; null without a category. */
    val color: String?,
    val parts: List<ConceptPart>,
)

/**
 * One row of the all-concepts page (plan §1.5). [number] is the card's position in the container's card list in its
 * default order (the "প্রশ্ন N" of the list), or [ConceptPageRules.CONTAINER_NUMBER] for the concept of the topic /
 * chapter itself, which is not a card; [headings] are what a closed row shows next to the number and the colour.
 */
data class ConceptPageCard(
    val groupKey: String,
    val number: Int,
    val conceptId: String,
    val categoryId: String?,
    val categoryName: String?,
    val color: String?,
    val headings: List<ConceptHeading>,
    val parts: List<ConceptPart>,
    /**
     * Only set by the Profile concept window, where rows of many containers are listed together: the subject of the card, its
     * container (the topic for Type CQ, the chapter for Chapter CQ) and the path to show above the row ("বিষয় › অধ্যায় › টপিক").
     * [number] is still the card's number inside its own container.
     */
    val subjectId: String? = null,
    val containerId: String? = null,
    val containerTitle: String? = null,
)

/** Pure rules of the all-concepts page (step C4), shared by both scopes. */
object ConceptPageRules {
    /** The "number" of the topic's / chapter's own concept: below every card number, so it sorts above all cards. */
    const val CONTAINER_NUMBER = 0

    fun cardKey(row: ConceptCardOrder): String = row.stimulusId?.let { "s-$it" } ?: "q-${row.questionId}"

    /**
     * Card key -> 1-based number. Rows arrive in the list's order (the order of the questions); a card takes the place of
     * its FIRST row, exactly as the card list groups them, so the number here equals the "প্রশ্ন N" of the list.
     */
    fun numbers(order: List<ConceptCardOrder>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        for (row in order) {
            result.getOrPut(cardKey(row)) { result.size + 1 }
        }
        return result
    }

    /**
     * The rows of the page: the topic's / chapter's own concept first (it needs no card, plan T5), then only cards that still
     * exist (a concept whose card is not in [order] is left out), in card order. A card without a concept never appears (plan §1.5, §5-৬).
     */
    fun build(order: List<ConceptCardOrder>, concepts: List<ConceptPageConcept>): List<ConceptPageCard> {
        val numbers = numbers(order)
        return concepts
            .mapNotNull { concept ->
                val number = if (QuestionGroupKey.isContainer(concept.groupKey)) {
                    CONTAINER_NUMBER
                } else {
                    numbers[concept.groupKey] ?: return@mapNotNull null
                }
                ConceptPageCard(
                    groupKey = concept.groupKey,
                    number = number,
                    conceptId = concept.conceptId,
                    categoryId = concept.categoryId,
                    categoryName = concept.categoryName,
                    color = concept.color,
                    headings = ConceptView.headings(concept.parts),
                    parts = concept.parts,
                )
            }
            .sortedBy { it.number }
    }
}

/**
 * Which rows of the all-concepts page are open. Every row starts closed (plan §1.5). Immutable: each change returns a new
 * value, so the screen can keep it in saved state and a test can check it without a screen.
 */
data class ConceptPageOpen(val keys: Set<String> = emptySet()) {
    fun isOpen(groupKey: String): Boolean = groupKey in keys

    fun toggle(groupKey: String): ConceptPageOpen =
        ConceptPageOpen(if (groupKey in keys) keys - groupKey else keys + groupKey)

    fun open(groupKey: String): ConceptPageOpen = if (groupKey in keys) this else ConceptPageOpen(keys + groupKey)

    fun openAll(cards: List<ConceptPageCard>): ConceptPageOpen = ConceptPageOpen(cards.mapTo(LinkedHashSet()) { it.groupKey })

    fun closeAll(): ConceptPageOpen = if (keys.isEmpty()) this else ConceptPageOpen()

    /** True when there is at least one row and every row is open (the top option then reads "সব বন্ধ করুন"). */
    fun allOpen(cards: List<ConceptPageCard>): Boolean = cards.isNotEmpty() && cards.all { it.groupKey in keys }

    /** Drops keys of rows that are gone (a concept or its card was deleted while the page was open). */
    fun keepOnly(cards: List<ConceptPageCard>): ConceptPageOpen {
        val live = cards.mapTo(HashSet()) { it.groupKey }
        return if (keys.all { it in live }) this else ConceptPageOpen(keys.filterTo(LinkedHashSet()) { it in live })
    }
}
