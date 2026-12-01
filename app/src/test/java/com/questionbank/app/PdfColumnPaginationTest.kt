package com.questionbank.app

import com.questionbank.app.domain.paper.PdfColumnPagination
import com.questionbank.app.domain.paper.PdfColumnPlacement
import com.questionbank.app.domain.paper.PdfGroup
import com.questionbank.app.domain.paper.PdfKeepRules
import com.questionbank.app.domain.paper.PdfSlice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-02, step J: the two-column break rule of the PDF. */
class PdfColumnPaginationTest {
    /** A text block of [lines] lines (10 high each) with the keep flags the writer sets. */
    private fun text(lines: Int, keepLast: Boolean = false, gap: Float = 0f): List<PdfSlice> {
        val keeps = PdfKeepRules.keepWithNext(lines, keepLast)
        return List(lines) { i -> PdfSlice(10f, if (i == lines - 1) gap else 0f, keeps[i]) }
    }

    private fun group(vararg blocks: List<PdfSlice>) = PdfGroup(blocks.toList().flatten())

    private fun at(p: List<PdfColumnPlacement>, group: Int, slice: Int) = p.single { it.groupIndex == group && it.sliceIndex == slice }

    @Test fun questionsFillTheLeftColumnThenTheRightThenTheNextPage() {
        val groups = List(6) { group(text(3, gap = 5f)) } // 30 high + 5 gap each
        val p = PdfColumnPagination.paginate(groups, firstPageHeight = 70f, columnHeight = 70f)
        // 70 high: two questions (30 + 5 + 30 = 65) per column
        assertEquals(0, at(p, 0, 0).column)
        assertEquals(0, at(p, 1, 0).column)
        assertEquals(35f, at(p, 1, 0).y, 0.001f)
        assertEquals(1, at(p, 2, 0).column)
        assertEquals(0f, at(p, 2, 0).y, 0.001f)
        assertEquals(1, at(p, 3, 0).column)
        assertEquals(1, at(p, 4, 0).page)
        assertEquals(0, at(p, 4, 0).column)
        assertEquals(2, PdfColumnPagination.pageCount(p))
    }

    @Test fun theFirstPageHasShorterColumnsBecauseOfTheHeader() {
        val groups = List(4) { group(text(3, gap = 0f)) } // 30 high each
        val p = PdfColumnPagination.paginate(groups, firstPageHeight = 40f, columnHeight = 100f)
        assertEquals(0, at(p, 0, 0).page)
        assertEquals(1, at(p, 1, 0).column) // 30 + 30 > 40: second question to the right column
        assertEquals(1, at(p, 2, 0).page) // both first-page columns hold one question each
        assertEquals(0, at(p, 2, 0).column)
        assertEquals(30f, at(p, 3, 0).y, 0.001f)
    }

    @Test fun aQuestionMayContinueInTheNextColumnWhenEnoughLinesStayOnEachSide() {
        // a 10-line stimulus (100 high) and a 20-high part, in a 70-high column: 7 lines fit, 3 go over
        val q = group(text(10, keepLast = true), text(2))
        val p = PdfColumnPagination.paginate(listOf(q), firstPageHeight = 70f, columnHeight = 70f)
        assertEquals(0, at(p, 0, 6).column)
        assertEquals(1, at(p, 0, 7).column)
        assertEquals(0f, at(p, 0, 7).y, 0.001f)
    }

    @Test fun lessThanTwoLinesAtTheBottomMoveTheWholeQuestionToTheNextColumn() {
        val first = group(text(5)) // 50 high in a 60-high column: room for one more line only
        val second = group(text(6, keepLast = true), text(2))
        val p = PdfColumnPagination.paginate(listOf(first, second), firstPageHeight = 60f, columnHeight = 60f)
        // nothing of the second question stays under the first one: its number line goes to the top of the right column
        assertTrue(p.filter { it.page == 0 && it.column == 0 }.all { it.groupIndex == 0 })
        assertEquals(1, at(p, 1, 0).column)
        assertEquals(0f, at(p, 1, 0).y, 0.001f)
    }

    @Test fun aSingleLineIsNeverLeftAloneAtTheTopOfTheNextColumn() {
        // 8 lines in a 70-high column: seven would fit, but that leaves one line over, so six stay and two move
        val q = group(text(8))
        val p = PdfColumnPagination.paginate(listOf(q), firstPageHeight = 70f, columnHeight = 70f)
        val inLeft = p.count { it.column == 0 }
        val inRight = p.count { it.column == 1 }
        assertEquals(6, inLeft)
        assertEquals(2, inRight)
    }

    @Test fun theLastLinesOfAStimulusStayWithTheFirstPart() {
        // stimulus 4 lines (keep last), part 2 lines; the column holds the stimulus and one line of the part only
        val q = group(text(4, keepLast = true), text(2))
        val p = PdfColumnPagination.paginate(listOf(q), firstPageHeight = 50f, columnHeight = 50f)
        // lines 2 and 3 of the stimulus are tied to the part, so only lines 0 and 1 may stay behind; they have 2 lines, so the cut is after line 1
        assertEquals(0, at(p, 0, 0).column)
        assertEquals(0, at(p, 0, 1).column)
        assertEquals(1, at(p, 0, 2).column)
        assertEquals(1, at(p, 0, 5).column)
    }

    @Test fun aShortPartIsNotCutAndMovesAsAWhole() {
        val a = group(text(5)) // 50 high
        val b = group(text(3)) // 30 high: does not fit in the 20 left of 70, and three lines are never cut
        val p = PdfColumnPagination.paginate(listOf(a, b), firstPageHeight = 70f, columnHeight = 70f)
        assertEquals(1, at(p, 1, 0).column)
        assertEquals(0f, at(p, 1, 0).y, 0.001f)
        assertEquals(1, at(p, 1, 2).column)
    }

    @Test fun aLongerPartIsCutOnlyWithTwoLinesOnEachSide() {
        // 30 high is left under the first question: three lines of the next part would fit, but that leaves one line over
        val p = PdfColumnPagination.paginate(listOf(group(text(5)), group(text(4), text(4))), firstPageHeight = 80f, columnHeight = 80f)
        assertEquals(2, p.count { it.groupIndex == 1 && it.column == 0 })
        assertEquals(6, p.count { it.groupIndex == 1 && it.column == 1 })
    }

    @Test fun aUnitTallerThanAColumnIsCutBetweenSlicesWhereTheColumnEnds() {
        val q = PdfGroup(List(10) { PdfSlice(10f, 0f, keepWithNext = true) }) // all tied, 100 high, column 40
        val p = PdfColumnPagination.paginate(listOf(q), firstPageHeight = 40f, columnHeight = 40f)
        assertEquals(10, p.size)
        assertEquals(4, p.count { it.page == 0 && it.column == 0 })
        assertEquals(4, p.count { it.page == 0 && it.column == 1 })
        assertEquals(2, p.count { it.page == 1 })
    }

    @Test fun aSliceTallerThanAColumnStandsAtTheTopOfAColumn() {
        val q = group(text(1), listOf(PdfSlice(500f)))
        val p = PdfColumnPagination.paginate(listOf(q), firstPageHeight = 100f, columnHeight = 100f)
        assertEquals(1, at(p, 0, 1).column)
        assertEquals(0f, at(p, 0, 1).y, 0.001f)
    }

    @Test fun theGapUnderTheLastSliceOfAColumnIsDroppedAndANewColumnStartsAtZero() {
        val groups = listOf(group(text(2, gap = 50f)), group(text(2)))
        val p = PdfColumnPagination.paginate(groups, firstPageHeight = 60f, columnHeight = 60f)
        assertEquals(1, at(p, 1, 0).column)
        assertEquals(0f, at(p, 1, 0).y, 0.001f)
    }

    @Test fun anEmptyPaperIsOnePage() {
        assertEquals(1, PdfColumnPagination.pageCount(PdfColumnPagination.paginate(emptyList(), 100f, 100f)))
        assertEquals(1, PdfColumnPagination.pageCount(PdfColumnPagination.paginate(listOf(PdfGroup(emptyList())), 100f, 100f)))
    }

    @Test fun aHeaderThatFillsThePageStillPlacesTheQuestions() {
        val p = PdfColumnPagination.paginate(listOf(group(text(2))), firstPageHeight = 0f, columnHeight = 100f)
        assertEquals(2, p.size)
    }

    @Test fun everySliceIsPlacedExactlyOnceInOrder() {
        val groups = List(30) { group(text(1 + it % 7, keepLast = it % 2 == 0, gap = 6f), text(2, gap = 6f)) }
        val p = PdfColumnPagination.paginate(groups, firstPageHeight = 150f, columnHeight = 220f)
        assertEquals(groups.sumOf { it.slices.size }, p.size)
        var lastKey = -1L
        p.forEach { pl ->
            val key = pl.page * 1_000_000L + pl.column * 100_000L + pl.y.toLong()
            assertTrue("placements go forward", key >= lastKey)
            lastKey = key
            val limit = if (pl.page == 0) 150f else 220f
            assertTrue("a slice stays inside its column", pl.y + 10f <= limit + 0.01f)
        }
    }
}
