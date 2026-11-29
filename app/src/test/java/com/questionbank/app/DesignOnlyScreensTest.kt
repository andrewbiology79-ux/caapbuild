package com.questionbank.app

import com.questionbank.app.data.local.SeedData
import com.questionbank.app.ui.paper.CREATE_OPEN_CURRENT_LABEL
import com.questionbank.app.ui.paper.createDesignActionBarLabels
import com.questionbank.app.ui.paper.createDesignCategoryChips
import com.questionbank.app.ui.paper.createDesignFormFields
import com.questionbank.app.ui.paper.createDesignMenuLabels
import com.questionbank.app.ui.paper.createDesignPapers
import com.questionbank.app.ui.question.FILTER_OPEN_CURRENT_LABEL
import com.questionbank.app.ui.question.filterDesignBoardLabels
import com.questionbank.app.ui.question.filterDesignDropdownLabels
import com.questionbank.app.ui.question.filterDesignMarks
import com.questionbank.app.ui.question.filterDesignMenuLabels
import com.questionbank.app.ui.question.filterDesignQuestionTypes
import com.questionbank.app.ui.question.filterDesignRatings
import com.questionbank.app.ui.question.filterDesignSheetSectionTitles
import com.questionbank.app.ui.question.filterDesignSortLabels
import com.questionbank.app.ui.question.filterDesignYears
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Design-only Create and Filter windows (no function): the option texts follow the legacy caapbuild app. Pure JVM. */
class DesignOnlyScreensTest {
    @Test
    fun createMenuHasTheThreeLegacyOptionsAndTheWorkingEntryIsSeparate() {
        assertEquals(
            listOf("ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন", "প্রশ্নপত্র নির্বাচন করুন", "পেস্ট করুন"),
            createDesignMenuLabels,
        )
        assertFalse(CREATE_OPEN_CURRENT_LABEL in createDesignMenuLabels)
    }

    @Test
    fun createActionBarHasFiveButtonsInLegacyOrder() {
        assertEquals(listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট"), createDesignActionBarLabels)
    }

    @Test
    fun createSamplesAreConsistent() {
        assertEquals(3, createDesignPapers.size)
        assertEquals("সব (৩)", createDesignCategoryChips.first())
        assertEquals(6, createDesignFormFields.size)
        assertTrue(createDesignFormFields.first().first.endsWith("*"))
    }

    @Test
    fun filterDropdownButtonsAreNineInLegacyOrder() {
        assertEquals(
            listOf("উৎস", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান"),
            filterDesignDropdownLabels,
        )
    }

    @Test
    fun filterMenuHasTwelveGreyOptionsAndTheWorkingEntryIsSeparate() {
        assertEquals(12, filterDesignMenuLabels.size)
        assertEquals("প্রশ্ন সার্চ", filterDesignMenuLabels.first())
        assertEquals("ডিলিট করুন", filterDesignMenuLabels.last())
        assertFalse(FILTER_OPEN_CURRENT_LABEL in filterDesignMenuLabels)
    }

    @Test
    fun filterSheetOptionsMatchTheLegacyLists() {
        assertEquals(5, filterDesignSortLabels.size)
        assertEquals(listOf("ক", "খ", "গ", "ঘ"), filterDesignQuestionTypes)
        assertEquals(listOf("★★★★★", "★★★★", "★★★", "★★", "★"), filterDesignRatings)
        assertEquals(listOf("১", "২", "৩", "৪"), filterDesignMarks)
        assertEquals("২০২৬", filterDesignYears.first())
        assertEquals(14, filterDesignSheetSectionTitles.size)
        assertEquals("উৎস", filterDesignSheetSectionTitles.first())
        assertEquals("সমাধান", filterDesignSheetSectionTitles.last())
    }

    @Test
    fun filterSheetBoardsAreTheRealBuiltInBoards() {
        assertEquals(11, filterDesignBoardLabels().size)
        assertEquals(SeedData.builtinBoards.map { it.name }, filterDesignBoardLabels())
    }
}
