package com.questionbank.app.domain.paper

/** One question card of the paper as the editor shows it. [marks] = the marks now counted (own edit, else the card's marks). */
data class EditorCard(
    val itemId: String,
    /** The section the item lives in; moving is allowed only inside one section (a new paper has just one). */
    val sectionId: String?,
    val marks: Double,
)

/** What the owner typed for one card's paper-only edit (the bank question is never changed). Null field = keep the snapshot's text. */
data class EditorOverride(
    val questionText: String?,
    val stimulusText: String?,
    val shortAnswer: String?,
    val solutionJson: String?,
)

/** The paper-info boxes of the editor's "প্রশ্নপত্রের তথ্য" panel. [marksText] empty = no total declared. */
data class EditorInfo(
    val title: String,
    val subjectLine: String,
    val durationText: String,
    val noteText: String,
    val marksText: String,
)

/** Everything the editor wants saved, in ONE request: the repository applies it all or nothing. */
data class PaperEditRequest(
    val title: String,
    val subjectLine: String,
    val durationText: String,
    val noteText: String,
    /** Null = no total declared. */
    val totalMarks: Double?,
    /** The cards that stay, in their new order. */
    val keptItemIds: List<String>,
    /** The cards taken out of the paper. [keptItemIds] + [removedItemIds] must be exactly the paper's cards. */
    val removedItemIds: Set<String>,
    /** Marks typed per kept card; a card not listed keeps whatever it has. Null value = back to the card's own marks. */
    val marksByItem: Map<String, Double?>,
    val overridesByItem: Map<String, EditorOverride>,
)

/** A paper that already uses a question (shown as the "আগে ব্যবহৃত" warning). */
data class PaperUse(val paperId: String, val shortName: String, val title: String)

/**
 * Plan 2026-12-01, step F (part 1): the pure rules of the question-paper editor. The editor works on a DRAFT in memory and writes it
 * with one save, so leaving with unsaved changes can be asked about (nothing is half-saved). No Android classes: a JVM test covers it.
 */
object PaperEditor {
    const val MAX_CARD_MARKS = 1_000.0

    const val ERR_TITLE = "প্রশ্নপত্রের শিরোনাম লিখুন"
    const val ERR_TOTAL = "পূর্ণমান একটি সংখ্যা হতে হবে (যেমন ৫০)"
    const val ERR_CARD_MARKS = "নম্বর একটি সংখ্যা হতে হবে"
    const val ERR_OVERRIDE_JSON = "সমাধানের JSON সঠিক নয়"
    const val ERR_QUESTION_BLANK = "প্রশ্নের লেখা ফাঁকা রাখা যাবে না"
    const val CHANGED_ELSEWHERE = "প্রশ্নপত্রটি অন্য জায়গায় বদলেছে; আবার খুলে চেষ্টা করুন"

    /** A card's marks box: a Bengali or Latin number, a decimal point allowed. Null when it is not a valid number from 0 up. */
    fun parseCardMarks(text: String): Double? {
        val value = NewPaperForm.parseMarks(text) ?: return null
        return value.takeIf { it <= MAX_CARD_MARKS }
    }

    /** The sum of the cards that stay (a removed card does not count). */
    fun totalOf(cards: List<EditorCard>): Double = cards.sumOf { it.marks }

    /**
     * The warning for a total that does not match the declared full marks - a WARNING only, never a blocker (old app behaviour).
     * Null when nothing is declared or they match (a difference up to 0.01 is the same number).
     */
    fun marksWarning(cards: List<EditorCard>, declaredTotal: Double?): String? {
        if (declaredTotal == null) return null
        val sum = totalOf(cards)
        if (kotlin.math.abs(sum - declaredTotal) <= 0.01) return null
        return "প্রশ্নগুলোর নম্বরের যোগফল ${bn(sum)}, কিন্তু পূর্ণমান ${bn(declaredTotal)}"
    }

    /** Index of the card after a move up (-1) or down (+1), or null when it cannot move (edge, or the next card is in another section). */
    fun moveTarget(cards: List<EditorCard>, itemId: String, direction: Int): Int? {
        if (direction != -1 && direction != 1) return null
        val index = cards.indexOfFirst { it.itemId == itemId }
        if (index < 0) return null
        val target = index + direction
        if (target !in cards.indices) return null
        if (cards[target].sectionId != cards[index].sectionId) return null
        return target
    }

    /** The cards after moving [itemId]; the same list when it cannot move. */
    fun move(cards: List<EditorCard>, itemId: String, direction: Int): List<EditorCard> {
        val target = moveTarget(cards, itemId, direction) ?: return cards
        val index = cards.indexOfFirst { it.itemId == itemId }
        return cards.toMutableList().apply { add(target, removeAt(index)) }
    }

    fun remove(cards: List<EditorCard>, itemId: String): List<EditorCard> = cards.filterNot { it.itemId == itemId }

    /** True when the draft differs from what is saved: order, removed cards, marks, paper-only edits or the info boxes. */
    fun isDirty(
        savedOrder: List<String>,
        draftOrder: List<String>,
        savedMarks: Map<String, Double>,
        draftMarks: Map<String, Double>,
        draftOverrides: Map<String, EditorOverride>,
        savedInfo: EditorInfo,
        draftInfo: EditorInfo,
    ): Boolean = savedOrder != draftOrder ||
        draftOrder.any { id -> (draftMarks[id] ?: 0.0) != (savedMarks[id] ?: 0.0) } ||
        draftOverrides.isNotEmpty() ||
        normalized(savedInfo) != normalized(draftInfo)

    private fun normalized(info: EditorInfo) = EditorInfo(
        info.title.trim(), info.subjectLine.trim(), info.durationText.trim(), info.noteText.trim(), info.marksText.trim(),
    )

    /** First problem that must stop the save (title, declared total), or null. A marks mismatch is NOT one. */
    fun blockingError(info: EditorInfo): String? = when {
        info.title.isBlank() -> ERR_TITLE
        info.marksText.isNotBlank() && NewPaperForm.parseMarks(info.marksText) == null -> ERR_TOTAL
        else -> null
    }

    /** Problem with a paper-only edit, or null. The question text may not be empty; solution JSON, when given, must be JSON. */
    fun overrideError(override: EditorOverride, jsonIsValid: (String) -> Boolean): String? = when {
        override.questionText != null && override.questionText.isBlank() -> ERR_QUESTION_BLANK
        !override.solutionJson.isNullOrBlank() && !jsonIsValid(override.solutionJson) -> ERR_OVERRIDE_JSON
        else -> null
    }

    /**
     * The request for the repository, or null while [blockingError] finds a problem. [cards] are the cards that stay, in order;
     * [removed] the ones taken out; [savedMarks] each card's marks as saved (a card whose marks did not change is not written again).
     */
    fun toRequest(
        info: EditorInfo,
        cards: List<EditorCard>,
        removed: Set<String>,
        savedMarks: Map<String, Double>,
        draftOverrides: Map<String, EditorOverride>,
    ): PaperEditRequest? {
        if (blockingError(info) != null) return null
        val changedMarks = LinkedHashMap<String, Double?>()
        cards.forEach { card ->
            if (card.marks != (savedMarks[card.itemId] ?: card.marks)) changedMarks[card.itemId] = card.marks
        }
        return PaperEditRequest(
            title = info.title.trim().take(NewPaperForm.MAX_TITLE),
            subjectLine = info.subjectLine.trim().take(NewPaperForm.MAX_SUBJECT),
            durationText = info.durationText.trim().take(NewPaperForm.MAX_DURATION),
            noteText = info.noteText.trim().take(NewPaperForm.MAX_NOTE),
            totalMarks = if (info.marksText.isBlank()) null else NewPaperForm.parseMarks(info.marksText),
            keptItemIds = cards.map { it.itemId },
            removedItemIds = removed,
            marksByItem = changedMarks,
            overridesByItem = draftOverrides.filterKeys { id -> cards.any { it.itemId == id } },
        )
    }

    /** The "আগে ব্যবহৃত" warning text for a card, or null when no other paper uses it. [currentPaperId] itself is never listed. */
    fun usedBeforeText(uses: List<PaperUse>, currentPaperId: String): String? {
        val others = uses.filter { it.paperId != currentPaperId }.distinctBy { it.paperId }
        if (others.isEmpty()) return null
        val names = others.take(3).joinToString(", ") { use -> use.shortName.ifBlank { use.title } }
        val more = if (others.size > 3) " ও আরও ${bn(others.size - 3.0)}টি" else ""
        return "এই প্রশ্ন আগে ব্যবহৃত: $names$more"
    }

    /** A number as the editor shows it: Bengali digits, whole numbers without a decimal point. */
    internal fun bn(value: Double): String {
        val text = if (value == kotlin.math.floor(value) && value < 1e9) value.toLong().toString() else "%.2f".format(java.util.Locale.ROOT, value).trimEnd('0').trimEnd('.')
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else if (c == '.') '.' else c)
        return out.toString()
    }
}
