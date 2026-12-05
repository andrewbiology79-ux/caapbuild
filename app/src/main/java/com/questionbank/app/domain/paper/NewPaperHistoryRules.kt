package com.questionbank.app.domain.paper

/** The five boxes of the new-paper form that remember what was typed before (the category is never remembered). */
enum class NewPaperField(val storageKey: String) {
    TITLE("title"),
    SUBJECT("subject"),
    NOTE("note"),
    DURATION("duration"),
    MARKS("marks"),
}

/** For every box, its remembered texts, newest first. A box that has none is simply missing from the map. */
typealias NewPaperHistoryMap = Map<NewPaperField, List<String>>

/**
 * Create window, "remembered texts" of the new-paper form (pure Kotlin, no Android classes).
 * Rules: only a saved form is remembered; a blank text is never kept; the same text is kept once; a new or re-used text goes to the
 * top; a box keeps at most [MAX_ENTRIES] texts and the oldest one drops out when there are more.
 */
object NewPaperHistory {
    const val MAX_ENTRIES = 10

    /** Separates the texts inside the one saved string (a control character no one types; it is removed from texts). */
    private const val SEPARATOR = '\u001F'

    private fun clean(text: String): String = text.replace(SEPARATOR, ' ').trim()

    /** [list] with [text] at the top (the old copy of the same text removed); [list] itself when [text] is blank. */
    fun remember(list: List<String>, text: String, maxEntries: Int = MAX_ENTRIES): List<String> {
        val value = clean(text)
        if (value.isEmpty()) return list
        return (listOf(value) + list.filter { it != value }).take(maxEntries)
    }

    fun remove(list: List<String>, text: String): List<String> = list.filter { it != text }

    /** The text a box opens with: the newest remembered one, or null when nothing is remembered. */
    fun latest(list: List<String>?): String? = list?.firstOrNull()

    fun encode(list: List<String>): String = list.joinToString(SEPARATOR.toString())

    /** Reads what [encode] wrote; blank and repeated texts are skipped and at most [MAX_ENTRIES] are kept. */
    fun decode(saved: String?): List<String> {
        if (saved.isNullOrEmpty()) return emptyList()
        return saved.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ENTRIES)
    }

    /** Remembers the saved form: every box that is not blank goes to the top of its own list. */
    fun rememberForm(history: NewPaperHistoryMap, input: NewPaperFormInput): NewPaperHistoryMap {
        val texts = mapOf(
            NewPaperField.TITLE to input.title,
            NewPaperField.SUBJECT to input.subjectLine,
            NewPaperField.NOTE to input.noteText,
            NewPaperField.DURATION to input.durationText,
            NewPaperField.MARKS to input.marksText,
        )
        val out = history.toMutableMap()
        texts.forEach { (field, text) ->
            val before = out[field].orEmpty()
            val after = remember(before, text)
            if (after.isNotEmpty()) out[field] = after
        }
        return out
    }

    fun removeFrom(history: NewPaperHistoryMap, field: NewPaperField, text: String): NewPaperHistoryMap {
        val after = remove(history[field].orEmpty(), text)
        return if (after.isEmpty()) history - field else history + (field to after)
    }
}
