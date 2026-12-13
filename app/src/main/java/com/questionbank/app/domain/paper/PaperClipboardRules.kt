package com.questionbank.app.domain.paper

enum class PaperClipboardMode { COPY, CUT }

/** The papers waiting to be pasted, in the order the person selected them. */
data class PaperClipboard(val mode: PaperClipboardMode, val paperIds: List<String>)

/**
 * Plan 2026-11-30, step A: copy / cut / paste state for question papers (pure Kotlin).
 * Same behaviour as the old app: a cut is moved when pasted and the clipboard is then empty; a copy can be pasted again.
 */
object PaperClipboardRules {
    /** A clipboard for the selected ids (duplicates dropped, order kept), or null when nothing is selected. */
    fun create(mode: PaperClipboardMode, selectedIds: Collection<String>): PaperClipboard? {
        val ids = selectedIds.distinct()
        return if (ids.isEmpty()) null else PaperClipboard(mode, ids)
    }

    /** Drops ids of papers that no longer exist; null when none is left. */
    fun prune(clipboard: PaperClipboard?, existingIds: Set<String>): PaperClipboard? {
        if (clipboard == null) return null
        val kept = clipboard.paperIds.filter { it in existingIds }
        return if (kept.isEmpty()) null else if (kept.size == clipboard.paperIds.size) clipboard else clipboard.copy(paperIds = kept)
    }

    /** The clipboard after a successful paste: a cut is spent, a copy stays for the next paste. */
    fun afterPaste(clipboard: PaperClipboard): PaperClipboard? =
        if (clipboard.mode == PaperClipboardMode.CUT) null else clipboard

    /**
     * Whether pasting into [targetCategoryId] would do anything. A cut whose papers all sit in the target category
     * changes nothing, so the paste button stays off; a copy can always be pasted (it makes new papers).
     */
    fun canPaste(clipboard: PaperClipboard?, targetCategoryId: String, categoryOfPaper: Map<String, String>): Boolean {
        if (clipboard == null) return false
        if (clipboard.mode == PaperClipboardMode.COPY) return true
        return clipboard.paperIds.any { categoryOfPaper[it] != null && categoryOfPaper[it] != targetCategoryId }
    }
}
