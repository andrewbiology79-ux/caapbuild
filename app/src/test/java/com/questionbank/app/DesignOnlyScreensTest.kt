package com.questionbank.app

import com.questionbank.app.data.local.SeedData
import com.questionbank.app.ui.paper.CREATE_MENU_PASTE
import com.questionbank.app.ui.paper.CREATE_MENU_SELECT
import com.questionbank.app.ui.paper.CREATE_GREY_NOTICE
import com.questionbank.app.ui.paper.createDesignActionBarLabels
import com.questionbank.app.ui.paper.createFormFields
import com.questionbank.app.ui.paper.createDesignMenuLabels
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

/** Create window texts and the design-only Filter window (no function): the option texts follow the legacy caapbuild app. Pure JVM. */
class DesignOnlyScreensTest {
    @Test
    fun createMenuKeepsOnlyTheSyncOptionGreyAndTheWorkingEntriesAreSeparate() {
        // Step C: "প্রশ্নপত্র নির্বাচন করুন" and "পেস্ট করুন" work now, so only the folder-sync option is still grey.
        assertEquals(listOf("ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন"), createDesignMenuLabels)
        // Step I: the old "open the current paper builder" menu item is gone; the notice names only the folder sync as grey.
        assertTrue("ফোল্ডার সিঙ্ক" in CREATE_GREY_NOTICE)
        assertFalse(createDesignMenuLabels.any { "নির্মাতা" in it })
        assertEquals("প্রশ্নপত্র নির্বাচন করুন", CREATE_MENU_SELECT)
        assertEquals("পেস্ট করুন", CREATE_MENU_PASTE)
    }

    @Test
    fun createActionBarHasFiveButtonsInLegacyOrder() {
        assertEquals(listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট"), createDesignActionBarLabels)
    }

    @Test
    fun createFormHasSixBoxesAndTheFirstTwoAreRequired() {
        // Step E: the form is real now; these are its labels and hints (legacy texts).
        assertEquals(6, createFormFields.size)
        assertTrue(createFormFields[0].first.endsWith("*"))
        assertTrue(createFormFields[1].first.endsWith("*"))
    }

    @Test
    fun filterDropdownButtonsAreTenInLegacyOrder() {
        assertEquals(
            listOf("উৎস", "বিষয়", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান"),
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
