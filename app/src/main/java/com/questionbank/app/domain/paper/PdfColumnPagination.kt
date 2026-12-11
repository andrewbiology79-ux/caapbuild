package com.questionbank.app.domain.paper

/** Where one slice goes: [page] counts from 0, [column] from 0 (left), [y] is measured from the top of that column's area. */
data class PdfColumnPlacement(val groupIndex: Int, val sliceIndex: Int, val page: Int, val column: Int, val y: Float)

/**
 * Plan 2026-12-02, step J: the column and page break rule of the two-column PDF. Pure Kotlin, no Android classes, so a JVM test
 * covers it.
 *
 * Questions (groups) flow down the left column, then the right column, then on to the next page. A question MAY continue in the
 * next column or page, but only between two slices (a text line, a formula, a picture) and never where a slice has
 * [PdfSlice.keepWithNext]. Slices tied by that flag form a unit, and a unit is never cut: when it does not fit in the rest of the
 * column the whole unit goes to the top of the next column. The caller sets the flags (see [PdfKeepRules]) so that a break leaves
 * at least two lines of a paragraph on each side, the question number never stands alone at the bottom, and the last lines of a
 * stimulus stay with the first part under it.
 *
 * A unit taller than a whole column cannot be kept together: it is cut between its slices where the column ends. A single slice
 * taller than a column is placed at the top of a column as it is (the drawer clips it). The space under the last slice of a column
 * is dropped, and a new column always starts at y = 0. The first page's columns are shorter ([firstPageHeight]) because the
 * paper's header takes the top of that page.
 */
object PdfColumnPagination {
    fun paginate(groups: List<PdfGroup>, firstPageHeight: Float, columnHeight: Float, columns: Int = 2): List<PdfColumnPlacement> {
        require(columnHeight > 0f) { "columnHeight must be positive" }
        require(columns >= 1) { "columns must be at least 1" }
        val firstHeight = if (firstPageHeight > 0f) firstPageHeight else MIN_HEIGHT
        val out = ArrayList<PdfColumnPlacement>()
        var page = 0
        var column = 0
        var y = 0f
        var atTop = true

        fun heightOf(p: Int): Float = if (p == 0) firstHeight else columnHeight
        fun nextColumnHeight(): Float = if (column + 1 < columns) heightOf(page) else heightOf(page + 1)
        fun advance() {
            column++
            if (column >= columns) {
                column = 0
                page++
            }
            y = 0f
            atTop = true
        }

        groups.forEachIndexed { groupIndex, group ->
            val slices = group.slices
            var start = 0
            while (start < slices.size) {
                var end = start
                while (end < slices.lastIndex && slices[end].keepWithNext) end++
                val need = unitHeight(slices, start, end)
                if (!atTop && y + need > heightOf(page) + EPS && need <= nextColumnHeight() + EPS) advance()
                for (k in start..end) {
                    val slice = slices[k]
                    if (!atTop && y + slice.height > heightOf(page) + EPS) advance()
                    out += PdfColumnPlacement(groupIndex, k, page, column, y)
                    y += slice.height + slice.gapAfter
                    atTop = false
                }
                start = end + 1
            }
        }
        return out
    }

    /** The height of slices [from]..[to] (inclusive) with the gaps between them; the gap under the last one is not needed to fit. */
    fun unitHeight(slices: List<PdfSlice>, from: Int, to: Int): Float {
        var total = 0f
        for (k in from..to) {
            total += slices[k].height
            if (k < to) total += slices[k].gapAfter
        }
        return total
    }

    /** How many pages the placements fill; at least 1 (an empty paper still prints its one page). */
    fun pageCount(placements: List<PdfColumnPlacement>): Int = (placements.maxOfOrNull { it.page } ?: 0) + 1

    private const val EPS = 0.001f
    private const val MIN_HEIGHT = 1f
}
