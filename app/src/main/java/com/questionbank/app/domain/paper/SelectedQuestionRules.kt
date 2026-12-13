package com.questionbank.app.domain.paper

/**
 * One selected question for a new paper: one full CQ card, i.e. the stimulus with all its parts (ক/খ/গ/ঘ).
 * [scope] is [SelectedQuestions.SCOPE_TYPE_CQ] or [SelectedQuestions.SCOPE_CHAPTER_CQ]; [key] names the card inside that scope
 * ("s-<stimulusId>" for a card with a stimulus, "q-<questionId>" for a single question without one, the same form as QuestionGroupKey).
 * The scope is kept with the key so a Type CQ id and a Chapter CQ id can never collide.
 */
data class SelectedQuestionRef(val scope: String, val key: String)

/**
 * Plan 2026-11-30, step D: the global question selection of the Create window (pure Kotlin).
 * The list keeps the order in which the person selected the cards; step E turns it into paper items in that order.
 */
object SelectedQuestions {
    const val SCOPE_TYPE_CQ = "TYPE_CQ"
    const val SCOPE_CHAPTER_CQ = "CHAPTER_CQ"

    /** The key of a card: by its stimulus when it has one, otherwise by its first (only) question. Null when there is nothing to name. */
    fun groupKey(stimulusId: String?, firstQuestionId: String?): String? = when {
        !stimulusId.isNullOrBlank() -> "s-$stimulusId"
        !firstQuestionId.isNullOrBlank() -> "q-$firstQuestionId"
        else -> null
    }

    private fun isScope(scope: String) = scope == SCOPE_TYPE_CQ || scope == SCOPE_CHAPTER_CQ
    private fun isKey(key: String) = (key.startsWith("s-") || key.startsWith("q-")) && key.length > 2

    /** Adds [ref] when it is not selected, removes it when it is. */
    fun toggle(selected: List<SelectedQuestionRef>, ref: SelectedQuestionRef): List<SelectedQuestionRef> =
        if (ref in selected) selected.filter { it != ref } else selected + ref

    /** Selects or unselects [ref] (no change when it is already in that state). */
    fun set(selected: List<SelectedQuestionRef>, ref: SelectedQuestionRef, on: Boolean): List<SelectedQuestionRef> =
        if (on) (if (ref in selected) selected else selected + ref) else selected.filter { it != ref }

    /** Adds the missing refs at the end, in the given order; what was selected earlier keeps its place. */
    fun addAll(selected: List<SelectedQuestionRef>, refs: Collection<SelectedQuestionRef>): List<SelectedQuestionRef> =
        (selected + refs).distinct()

    fun removeAll(selected: List<SelectedQuestionRef>, refs: Collection<SelectedQuestionRef>): List<SelectedQuestionRef> {
        val drop = refs.toSet()
        return selected.filter { it !in drop }
    }

    /** True when [refs] is not empty and every one of them is selected. */
    fun allSelected(selected: List<SelectedQuestionRef>, refs: Collection<SelectedQuestionRef>): Boolean =
        refs.isNotEmpty() && selected.toSet().containsAll(refs)

    /** The keys selected in one scope (for the card checkboxes of that list). */
    fun keysOf(selected: List<SelectedQuestionRef>, scope: String): Set<String> =
        selected.asSequence().filter { it.scope == scope }.map { it.key }.toSet()

    /** Keeps what the stored list had first, then what was selected in the meantime (used when the saved list arrives late). */
    fun merge(stored: List<SelectedQuestionRef>, current: List<SelectedQuestionRef>): List<SelectedQuestionRef> =
        (stored + current).distinct()

    /**
     * Drops the cards that no longer exist. [alive] maps a scope to the keys that still exist; a scope that is missing from the map
     * is left alone (nothing was checked for it), so a failed check never empties the selection.
     */
    fun prune(selected: List<SelectedQuestionRef>, alive: Map<String, Set<String>>): List<SelectedQuestionRef> =
        selected.filter { ref -> alive[ref.scope]?.contains(ref.key) ?: true }

    // ---- saving (one text, one line per card: "SCOPE|key")

    fun encode(selected: List<SelectedQuestionRef>): String = selected.joinToString("\n") { "${it.scope}|${it.key}" }

    /** Reads what [encode] wrote. Unknown scopes, bad keys, blank and repeated lines are skipped; a damaged text gives what can be read. */
    fun decode(text: String?): List<SelectedQuestionRef> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lineSequence()
            .map { it.trim() }
            .mapNotNull { line ->
                val at = line.indexOf('|')
                if (at <= 0) return@mapNotNull null
                val scope = line.substring(0, at)
                val key = line.substring(at + 1)
                if (isScope(scope) && isKey(key)) SelectedQuestionRef(scope, key) else null
            }
            .distinct()
            .toList()
    }
}

/** Bengali texts of the selected-questions banner on the Create window (legacy wording). */
object SelectedQuestionTexts {
    private fun bn(n: Int): String {
        val out = StringBuilder()
        for (c in n.toString()) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }

    const val NONE_TITLE = "কোনো প্রশ্ন নির্বাচন করা হয়নি"
    const val NONE_HINT = "কালেকশন ট্যাবে গিয়ে প্রশ্ন নির্বাচন করুন"
    const val GO_SELECT = "নির্বাচন করো"
    const val CREATE = "+ তৈরি করো"
    const val DESELECT_ALL = "সব বাদ দিন"
    const val DESELECT_TITLE = "নির্বাচন বাদ দেবেন?"
    const val DESELECT_CONFIRM = "বাদ দিন"
    const val DESELECT_CANCEL = "থাক"

    /** Text of the confirm dialog of "সব বাদ দিন". */
    fun deselectMessage(n: Int) = "${bn(n)} টি নির্বাচিত প্রশ্নই নির্বাচন থেকে বাদ যাবে। প্রশ্নগুলো মুছবে না।"

    fun title(n: Int) = if (n <= 0) NONE_TITLE else "${bn(n)} টি প্রশ্ন নির্বাচিত আছে"
    fun hint(n: Int) = if (n <= 0) NONE_HINT else "আরও প্রশ্ন বাছতে কালেকশন ট্যাবে যান"
}
