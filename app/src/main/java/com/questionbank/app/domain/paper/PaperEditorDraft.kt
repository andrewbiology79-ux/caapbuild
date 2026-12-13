package com.questionbank.app.domain.paper

/**
 * One card of the editor's draft. [marksText] is what the card's marks box shows now (the person may type anything);
 * [sectionId] is only used so a card never moves into another section.
 */
data class DraftCard(
    val itemId: String,
    val sectionId: String?,
    val marksText: String,
)

/**
 * Plan 2026-12-01, step F (part 2): the editor's whole draft as ONE immutable value. Every change of the screen returns a new
 * draft; nothing touches the database until the person saves, and then [toRequest] gives the one request for
 * `PaperRepository.savePaperEdits`. So "leave with unsaved changes?" can be asked and nothing is half-saved.
 *
 * Built on the rules of [PaperEditor] (part 1). No Android classes: a JVM test covers it.
 *
 * @property savedInfo the paper's details as saved; [info] what the boxes show now
 * @property savedOrder the card ids in the saved order (cards added from the collection are appended: they are saved already)
 * @property savedMarks each card's marks as saved
 * @property cards the cards that stay, in the draft's order
 * @property removed the cards taken out in this draft (still in the database until the save)
 * @property overrides the paper-only edits typed in this draft (the bank's questions are never changed)
 */
data class PaperEditorDraft(
    val paperId: String,
    val savedInfo: EditorInfo,
    val info: EditorInfo,
    val savedOrder: List<String>,
    val savedMarks: Map<String, Double>,
    val cards: List<DraftCard>,
    val removed: Set<String> = emptySet(),
    val overrides: Map<String, EditorOverride> = emptyMap(),
) {
    /** The marks a card's box holds, or null when the text is not a valid number from 0 up. */
    fun marksOf(card: DraftCard): Double? = PaperEditor.parseCardMarks(card.marksText)

    /** The cards for the rules of [PaperEditor]; a box with a bad number counts the card's saved marks until it is fixed. */
    fun editorCards(): List<EditorCard> =
        cards.map { card -> EditorCard(card.itemId, card.sectionId, marksOf(card) ?: savedMarks[card.itemId] ?: 0.0) }

    /** The ids of the cards whose marks box does not hold a valid number. */
    fun invalidMarksIds(): Set<String> = cards.filter { marksOf(it) == null }.map { it.itemId }.toSet()

    /** The declared full marks, or null when the box is empty (or not a number: [blockingError] stops the save then). */
    fun declaredTotal(): Double? = if (info.marksText.isBlank()) null else NewPaperForm.parseMarks(info.marksText)

    /** The sum of the cards that stay. */
    fun total(): Double = PaperEditor.totalOf(editorCards())

    /** The warning for a sum that does not match the declared full marks - a warning only, never a blocker. */
    fun marksWarning(): String? = PaperEditor.marksWarning(editorCards(), declaredTotal())

    /** The first problem that must stop the save: the title, the declared full marks, or a card's marks box. */
    fun blockingError(): String? =
        PaperEditor.blockingError(info) ?: if (invalidMarksIds().isNotEmpty()) PaperEditor.ERR_CARD_MARKS else null

    /** True when the draft differs from what is saved (a box holding a bad number counts as a change too). */
    fun isDirty(): Boolean {
        val cardsNow = editorCards()
        return invalidMarksIds().isNotEmpty() || PaperEditor.isDirty(
            savedOrder = savedOrder,
            draftOrder = cards.map { it.itemId },
            savedMarks = savedMarks,
            draftMarks = cardsNow.associate { it.itemId to it.marks },
            draftOverrides = overrides,
            savedInfo = savedInfo,
            draftInfo = info,
        )
    }

    fun withInfo(newInfo: EditorInfo): PaperEditorDraft = copy(info = newInfo)

    fun withMarksText(itemId: String, text: String): PaperEditorDraft =
        copy(cards = cards.map { if (it.itemId == itemId) it.copy(marksText = text) else it })

    /** True when the card can move up (-1) or down (+1): not at the edge, and the next card is in the same section. */
    fun canMove(itemId: String, direction: Int): Boolean = PaperEditor.moveTarget(editorCards(), itemId, direction) != null

    /** The draft after moving a card one place; the same draft when it cannot move. */
    fun moved(itemId: String, direction: Int): PaperEditorDraft {
        val target = PaperEditor.moveTarget(editorCards(), itemId, direction) ?: return this
        val index = cards.indexOfFirst { it.itemId == itemId }
        if (index < 0) return this
        return copy(cards = cards.toMutableList().apply { add(target, removeAt(index)) })
    }

    /** The draft with the card taken out of the paper (its paper-only edit goes with it); it is deleted at the save. */
    fun withRemoved(itemId: String): PaperEditorDraft {
        if (cards.none { it.itemId == itemId }) return this
        return copy(cards = cards.filterNot { it.itemId == itemId }, removed = removed + itemId, overrides = overrides - itemId)
    }

    /** The draft with a paper-only edit for a card that stays. */
    fun withOverride(itemId: String, edit: EditorOverride): PaperEditorDraft {
        if (cards.none { it.itemId == itemId }) return this
        return copy(overrides = overrides + (itemId to edit))
    }

    /**
     * The draft after cards were added from the collection. They are written to the database at once (a separate, all-or-nothing
     * write), so they count as saved: they join the saved order and the saved marks. [marksById] = each new card's marks.
     */
    fun withAddedCards(added: List<DraftCard>, marksById: Map<String, Double>): PaperEditorDraft = copy(
        cards = cards + added,
        savedOrder = savedOrder + added.map { it.itemId },
        savedMarks = savedMarks + marksById,
    )

    /** The one request for the repository, or null while [blockingError] finds a problem. */
    fun toRequest(): PaperEditRequest? {
        if (blockingError() != null) return null
        return PaperEditor.toRequest(info, editorCards(), removed, savedMarks, overrides)
    }

    companion object {
        /** The info boxes for a saved paper; the full-marks box is empty when no total is declared. */
        fun infoOf(title: String, subjectLine: String, durationText: String, noteText: String, totalMarks: Double?): EditorInfo =
            EditorInfo(
                title = title,
                subjectLine = subjectLine,
                durationText = durationText,
                noteText = noteText,
                marksText = totalMarks?.let { PaperEditor.bn(it) } ?: "",
            )

        /** A card as it opens: the marks box shows the saved marks. */
        fun cardOf(itemId: String, sectionId: String?, marks: Double): DraftCard =
            DraftCard(itemId, sectionId, PaperEditor.bn(marks))

        /** The draft as the editor opens it: nothing changed yet. [cards] = (item id, section id, saved marks) in the saved order. */
        fun open(paperId: String, info: EditorInfo, cards: List<Triple<String, String?, Double>>): PaperEditorDraft =
            PaperEditorDraft(
                paperId = paperId,
                savedInfo = info,
                info = info,
                savedOrder = cards.map { it.first },
                savedMarks = cards.associate { it.first to it.third },
                cards = cards.map { cardOf(it.first, it.second, it.third) },
            )
    }
}

/** The Bengali texts of the editor screen (step F part 2), in one place so a JVM test can pin them. */
object PaperEditorTexts {
    private fun bn(n: Int): String {
        val out = StringBuilder()
        for (c in n.toString()) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }

    const val SCREEN_TITLE_FALLBACK = "প্রশ্নপত্র"
    const val SAVE = "সংরক্ষণ"
    const val SAVED = "প্রশ্নপত্র সংরক্ষিত হয়েছে"
    const val NOT_FOUND = "প্রশ্নপত্রটি পাওয়া যায়নি"
    const val EMPTY = "এই প্রশ্নপত্রে এখনো কোনো প্রশ্ন নেই"
    const val MENU_INFO = "প্রশ্নপত্রের তথ্য"
    const val INFO_TITLE_LABEL = "শিরোনাম *"
    const val INFO_SUBJECT_LABEL = "বিষয় লাইন"
    const val INFO_DURATION_LABEL = "সময়"
    const val INFO_NOTE_LABEL = "দ্রষ্টব্য"
    const val INFO_MARKS_LABEL = "পূর্ণমান (ফাঁকা = কোনো মোট ঘোষণা নেই)"
    const val OK = "ঠিক আছে"
    const val CANCEL = "বাতিল"
    const val MARKS_LABEL = "নম্বর"
    const val BTN_UP = "↑"
    const val BTN_DOWN = "↓"
    const val BTN_EDIT = "সম্পাদনা"
    const val BTN_SOLUTION_SHOW = "সমাধান দেখো"
    const val BTN_SOLUTION_HIDE = "সমাধান লুকাও"
    const val BTN_REMOVE = "বাদ দাও"
    const val NO_SOLUTION = "এই প্রশ্নে সমাধান নেই"
    const val EDIT_TITLE = "শুধু এই প্রশ্নপত্রের জন্য সম্পাদনা"
    const val EDIT_NOTE = "এই পরিবর্তন শুধু এই প্রশ্নপত্রে থাকবে; প্রশ্নব্যাংকের মূল প্রশ্ন বদলাবে না।"
    const val EDIT_QUESTION_LABEL = "প্রশ্ন (ক/খ/গ/ঘ সব অংশ)"
    const val EDIT_STIMULUS_LABEL = "উদ্দীপক"
    const val EDIT_ANSWER_LABEL = "সংক্ষিপ্ত উত্তর"
    const val EDIT_SOLUTION_LABEL = "সমাধানের JSON (ঐচ্ছিক)"
    const val LEAVE_TITLE = "অসংরক্ষিত পরিবর্তন আছে"
    const val LEAVE_BODY = "সংরক্ষণ না করে বের হলে পরিবর্তনগুলো হারিয়ে যাবে।"
    const val LEAVE_SAVE = "সংরক্ষণ করে বের হও"
    const val LEAVE_DISCARD = "সংরক্ষণ ছাড়া বের হও"
    const val LEAVE_STAY = "থাকো"
    const val REMOVE_TITLE = "প্রশ্নটি বাদ দেবেন?"
    const val REMOVE_BODY = "সংরক্ষণ করলে প্রশ্নটি এই প্রশ্নপত্র থেকে মুছে যাবে। প্রশ্নব্যাংকের মূল প্রশ্ন মুছবে না।"
    const val ADD_NONE_HINT = "প্রশ্ন সংগ্রহ ট্যাবে প্রশ্ন বেছে নিয়ে এখানে ফিরলে যোগ করা যাবে"
    const val ADD_GO_COLLECTION = "নির্বাচন করো"
    const val ADD_MISSING = "একটি নির্বাচিত প্রশ্ন আর পাওয়া যায়নি; নির্বাচন হালনাগাদ হয়েছে, আবার চেষ্টা করুন"

    fun addButton(selectedCount: Int) = "+ ${bn(selectedCount)} টি নির্বাচিত প্রশ্ন যোগ করো"
    fun added(count: Int) = "${bn(count)} টি প্রশ্ন যোগ হয়েছে"
    fun cardNumber(index: Int) = "${bn(index + 1)}."
    fun summary(cardCount: Int, total: String) = "প্রশ্ন: ${bn(cardCount)} টি · মোট নম্বর: $total"
    fun failed(reason: String?) = "সংরক্ষণ করা যায়নি" + if (reason.isNullOrBlank()) "" else ": $reason"
    fun addFailed(reason: String?) = "প্রশ্ন যোগ করা যায়নি" + if (reason.isNullOrBlank()) "" else ": $reason"
}
