package com.questionbank.app

import com.questionbank.app.domain.paper.PaperLabelRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Plan 2026-11-30, step A: short name = category name + "-" + Bengali running number (the risk named in part 8 of the plan: Bengali digits). */
class PaperLabelRulesTest {
    private val cat = "মডেল টেস্ট"

    @Test fun firstLabelIsOne() {
        assertEquals("মডেল টেস্ট-১", PaperLabelRules.nextLabel(cat, emptyList()))
    }

    @Test fun numberContinuesAfterTheHighest() {
        assertEquals("মডেল টেস্ট-৪", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-১", "মডেল টেস্ট-৩", "মডেল টেস্ট-২")))
    }

    @Test fun tenAfterNineAndElevenAfterTen() {
        assertEquals("মডেল টেস্ট-১০", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-৯")))
        assertEquals("মডেল টেস্ট-১১", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-৯", "মডেল টেস্ট-১০")))
    }

    @Test fun twoDigitNumberIsNotComparedAsText() {
        // as text "৯" > "১০"; as numbers 10 is higher
        assertEquals("মডেল টেস্ট-১১", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-১০", "মডেল টেস্ট-৯")))
    }

    @Test fun gapsAreNotFilled() {
        assertEquals("মডেল টেস্ট-৮", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-১", "মডেল টেস্ট-৭")))
    }

    @Test fun latinDigitsAreReadToo() {
        assertEquals(12L, PaperLabelRules.labelNumber("মডেল টেস্ট-12", cat))
        assertEquals("মডেল টেস্ট-১৩", PaperLabelRules.nextLabel(cat, listOf("মডেল টেস্ট-12")))
    }

    @Test fun otherNamesAreIgnored() {
        assertNull(PaperLabelRules.labelNumber("", cat))
        assertNull(PaperLabelRules.labelNumber("মডেল টেস্ট-", cat))
        assertNull(PaperLabelRules.labelNumber("মডেল টেস্ট-১ক", cat))
        assertNull(PaperLabelRules.labelNumber("মডেল টেস্ট-১-২", cat))
        assertNull(PaperLabelRules.labelNumber("মডেল টেস্ট ১", cat))
        assertNull(PaperLabelRules.labelNumber("অন্য ক্যাটাগরি-৫", cat))
        assertEquals("মডেল টেস্ট-১", PaperLabelRules.nextLabel(cat, listOf("হাতে লেখা নাম", "অন্য ক্যাটাগরি-৫", "")))
    }

    @Test fun surroundingSpacesAreIgnored() {
        assertEquals(3L, PaperLabelRules.labelNumber("  মডেল টেস্ট-৩ ", " $cat "))
        assertEquals("মডেল টেস্ট-৪", PaperLabelRules.nextLabel(" $cat ", listOf("মডেল টেস্ট-৩")))
    }

    @Test fun blankCategoryNameNeverMatches() {
        assertNull(PaperLabelRules.labelNumber("-৫", ""))
        assertNull(PaperLabelRules.labelNumber("-৫", "   "))
    }

    @Test fun categoryNameWithADashStillWorks() {
        val dashed = "পদার্থ-মডেল"
        assertEquals(2L, PaperLabelRules.labelNumber("পদার্থ-মডেল-২", dashed))
        assertNull(PaperLabelRules.labelNumber("পদার্থ-মডেল-২", "পদার্থ"))
        assertEquals("পদার্থ-মডেল-৩", PaperLabelRules.nextLabel(dashed, listOf("পদার্থ-মডেল-২")))
    }

    @Test fun hugeNumberIsIgnoredNotACrash() {
        val huge = "মডেল টেস্ট-" + "৯".repeat(18)
        assertNull(PaperLabelRules.labelNumber(huge, cat))
        assertEquals("মডেল টেস্ট-১", PaperLabelRules.nextLabel(cat, listOf(huge)))
    }

    @Test fun renameKeepsTheNumber() {
        assertEquals("নতুন নাম-৫", PaperLabelRules.relabelForRename("মডেল টেস্ট-৫", cat, "নতুন নাম"))
    }

    @Test fun renameLeavesOtherNamesAlone() {
        assertEquals("হাতে লেখা", PaperLabelRules.relabelForRename("হাতে লেখা", cat, "নতুন নাম"))
        assertEquals("", PaperLabelRules.relabelForRename("", cat, "নতুন নাম"))
    }

    @Test fun categoryNameIsTrimmedInTheLabel() {
        assertEquals("মডেল টেস্ট-১", PaperLabelRules.format("  মডেল টেস্ট ", 1))
    }
}
