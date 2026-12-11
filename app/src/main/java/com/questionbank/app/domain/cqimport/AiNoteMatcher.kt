package com.questionbank.app.domain.cqimport

/**
 * Picks the AI notes (the file's "_issues" lines) that belong to one question. A note belongs to a question when it starts with the
 * question's id followed by a separator, e.g. "q03 | formula | pdf page 2 | ..." or "q01 ga: solution unreadable" for the id "q03" / "q01".
 * The id must end there: "q1" does not own "q10 | ...". The match ignores case and leading blanks. A blank id owns nothing.
 */
object AiNoteMatcher {
    fun notesFor(id: String, notes: List<String>): List<String> {
        val key = id.trim()
        if (key.isEmpty()) return emptyList()
        return notes.filter { owns(key, it) }
    }

    private fun owns(key: String, note: String): Boolean {
        val text = note.trimStart()
        if (!text.startsWith(key, ignoreCase = true)) return false
        val next = text.getOrNull(key.length) ?: return true
        return !next.isLetterOrDigit() && next != '_'
    }
}
