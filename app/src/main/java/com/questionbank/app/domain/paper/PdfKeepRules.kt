package com.questionbank.app.domain.paper

/**
 * Plan 2026-12-02, step J: which breaks of a text block are forbidden, so [PdfColumnPagination] never leaves a lone line behind.
 * Pure Kotlin.
 *
 * A block of [lineCount] lines may be cut only where at least [MIN_LINES] lines stay above the cut and at least [MIN_LINES] go
 * below it. So a block of fewer than four lines is never cut, and the first line of a question (which holds its number) never
 * stands alone at the bottom of a column. [keepLast] ties the block's last line to whatever comes next (the first part under a
 * stimulus, a solution word above its text).
 */
object PdfKeepRules {
    const val MIN_LINES = 2

    /** Entry i = true: no break right after line i. */
    fun keepWithNext(lineCount: Int, keepLast: Boolean): List<Boolean> =
        List(lineCount) { i ->
            if (i == lineCount - 1) keepLast else !(i >= MIN_LINES - 1 && i <= lineCount - MIN_LINES - 1)
        }
}
