package com.questionbank.app

import com.questionbank.app.domain.paper.PdfGroup
import com.questionbank.app.domain.paper.PdfPagination
import com.questionbank.app.domain.paper.PdfPlacement
import com.questionbank.app.domain.paper.PdfSlice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step H-1: the page-break rule of the PDF. */
class PdfPaginationTest {
    private fun group(vararg heights: Float, gap: Float = 0f) = PdfGroup(heights.map { PdfSlice(it, gap) })

    private fun List<PdfPlacement>.at(group: Int, slice: Int) = first { it.groupIndex == group && it.sliceIndex == slice }

    @Test fun noGroupsGivesNoPlacementsAndOnePage() {
        val placements = PdfPagination.paginate(emptyList(), 100f)
        assertTrue(placements.isEmpty())
        assertEquals(1, PdfPagination.pageCount(placements))
    }

    @Test fun groupHeightCountsGapsBetweenSlicesButNotTheLastOne() {
        assertEquals(65f, PdfPagination.groupHeight(group(30f, 30f, gap = 5f)), 0.001f)
        assertEquals(0f, PdfPagination.groupHeight(PdfGroup(emptyList())), 0.001f)
        assertEquals(30f, PdfPagination.groupHeight(group(30f, gap = 9f)), 0.001f)
    }

    @Test fun everythingThatFitsStaysOnOnePage() {
        val placements = PdfPagination.paginate(listOf(group(30f, 30f, gap = 5f), group(20f)), 200f)
        assertEquals(3, placements.size)
        assertTrue(placements.all { it.page == 0 })
        assertEquals(0f, placements.at(0, 0).y, 0.001f)
        assertEquals(35f, placements.at(0, 1).y, 0.001f)
        // the gap under the last slice of group 0 is kept between the two questions
        assertEquals(70f, placements.at(1, 0).y, 0.001f)
        assertEquals(1, PdfPagination.pageCount(placements))
    }

    @Test fun aQuestionThatDoesNotFitTheRestOfThePageMovesWholeToTheNextPage() {
        val placements = PdfPagination.paginate(
            listOf(group(30f, 30f, gap = 5f), group(20f, 20f), group(60f)),
            100f,
        )
        // group 0 ends at y = 70; group 1 needs 40 -> does not fit -> page 1
        assertEquals(0, placements.at(0, 1).page)
        assertEquals(1, placements.at(1, 0).page)
        assertEquals(0f, placements.at(1, 0).y, 0.001f)
        assertEquals(20f, placements.at(1, 1).y, 0.001f)
        // group 2 (60) fits exactly under group 1 (40): 40 + 60 = 100
        assertEquals(1, placements.at(2, 0).page)
        assertEquals(40f, placements.at(2, 0).y, 0.001f)
        assertEquals(2, PdfPagination.pageCount(placements))
    }

    @Test fun exactFitIsAllowed() {
        val placements = PdfPagination.paginate(listOf(group(50f), group(50f)), 100f)
        assertTrue(placements.all { it.page == 0 })
        assertEquals(50f, placements.at(1, 0).y, 0.001f)
    }

    @Test fun aQuestionTallerThanAPageIsCutOnlyBetweenSlices() {
        val placements = PdfPagination.paginate(listOf(group(30f), group(30f, 30f, 30f, 30f)), 100f)
        // group 1 needs 120 > 100: it starts where it is (y = 30) and flows, cut only between two slices
        assertEquals(0, placements.at(1, 0).page)
        assertEquals(30f, placements.at(1, 0).y, 0.001f)
        assertEquals(0, placements.at(1, 1).page)
        assertEquals(60f, placements.at(1, 1).y, 0.001f)
        assertEquals(1, placements.at(1, 2).page)
        assertEquals(0f, placements.at(1, 2).y, 0.001f)
        assertEquals(1, placements.at(1, 3).page)
        assertEquals(30f, placements.at(1, 3).y, 0.001f)
    }

    @Test fun aSliceTallerThanAPageSitsAtTheTopOfAPageAndTheNextOneStartsAnotherPage() {
        val placements = PdfPagination.paginate(listOf(group(10f), group(150f), group(20f)), 100f)
        assertEquals(1, placements.at(1, 0).page)
        assertEquals(0f, placements.at(1, 0).y, 0.001f)
        assertEquals(2, placements.at(2, 0).page)
        assertEquals(0f, placements.at(2, 0).y, 0.001f)
    }

    @Test fun aNewPageAlwaysStartsAtZeroEvenAfterAGap() {
        val placements = PdfPagination.paginate(listOf(group(90f, gap = 8f), group(30f)), 100f)
        assertEquals(1, placements.at(1, 0).page)
        assertEquals(0f, placements.at(1, 0).y, 0.001f)
    }

    @Test fun emptyGroupsAreSkippedAndOrderIsKept() {
        val placements = PdfPagination.paginate(listOf(PdfGroup(emptyList()), group(10f, 10f), PdfGroup(emptyList()), group(10f)), 100f)
        assertEquals(listOf(1 to 0, 1 to 1, 3 to 0), placements.map { it.groupIndex to it.sliceIndex })
        assertTrue(placements.zipWithNext().all { (a, b) -> b.page > a.page || (b.page == a.page && b.y > a.y) })
    }

    @Test(expected = IllegalArgumentException::class) fun pageHeightMustBePositive() {
        PdfPagination.paginate(listOf(group(10f)), 0f)
    }
}
