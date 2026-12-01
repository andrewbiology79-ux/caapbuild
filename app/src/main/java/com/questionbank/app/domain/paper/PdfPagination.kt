package com.questionbank.app.domain.paper

/**
 * A piece that is never cut: one text line, one formula, one picture. [gapAfter] is the space left under it. [keepWithNext] = the
 * page/column break rule of the two-column PDF ([PdfColumnPagination]) never puts a break right after this piece. The old
 * single-column [PdfPagination] ignores it.
 */
data class PdfSlice(val height: Float, val gapAfter: Float = 0f, val keepWithNext: Boolean = false)

/** One question (or the paper's top block): its slices in order. A group is kept on one page when it fits on one. */
data class PdfGroup(val slices: List<PdfSlice>)

/** Where one slice goes: [page] counts from 0, [y] is measured from the top of the page's content area. */
data class PdfPlacement(val groupIndex: Int, val sliceIndex: Int, val page: Int, val y: Float)

/**
 * Plan 2026-12-01, step H-1: the page-break rule of the PDF. Pure Kotlin, no Android classes, so a JVM test covers it.
 *
 * A question never breaks in the middle: when it does not fit in the rest of the page, the whole question goes to the next page.
 * Only a question that is taller than a whole page is cut, and then only between two slices (a text line, a formula, a picture).
 * A slice that is taller than a whole page is placed at the top of a page as it is (the drawer clips it). The space under the last
 * slice of a page is dropped, and a new page always starts at y = 0.
 */
object PdfPagination {
    /** The height a group needs: its slices and the gaps between them (the gap under the last slice is not needed to fit). */
    fun groupHeight(group: PdfGroup): Float {
        if (group.slices.isEmpty()) return 0f
        var total = 0f
        group.slices.forEachIndexed { index, slice ->
            total += slice.height
            if (index < group.slices.lastIndex) total += slice.gapAfter
        }
        return total
    }

    fun paginate(groups: List<PdfGroup>, pageHeight: Float): List<PdfPlacement> {
        require(pageHeight > 0f) { "pageHeight must be positive" }
        val out = ArrayList<PdfPlacement>()
        var page = 0
        var y = 0f
        var atTop = true
        fun newPage() {
            page++
            y = 0f
            atTop = true
        }
        groups.forEachIndexed { groupIndex, group ->
            if (group.slices.isEmpty()) return@forEachIndexed
            val need = groupHeight(group)
            if (!atTop && y + need > pageHeight + EPS && need <= pageHeight + EPS) newPage()
            group.slices.forEachIndexed { sliceIndex, slice ->
                if (!atTop && y + slice.height > pageHeight + EPS) newPage()
                out += PdfPlacement(groupIndex, sliceIndex, page, y)
                y += slice.height + slice.gapAfter
                atTop = false
            }
        }
        return out
    }

    /** How many pages the placements fill; at least 1 (an empty paper still prints its one page). */
    fun pageCount(placements: List<PdfPlacement>): Int = (placements.maxOfOrNull { it.page } ?: 0) + 1

    private const val EPS = 0.001f
}
