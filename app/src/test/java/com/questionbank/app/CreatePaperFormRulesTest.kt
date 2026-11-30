package com.questionbank.app

import com.questionbank.app.domain.paper.CreatePaperFormRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Step E: validation and Bengali/Latin numeric input for the new-paper form. */
class CreatePaperFormRulesTest {
    @Test
    fun parsesLatinAndBengaliTotalMarks() {
        assertEquals(50.0, CreatePaperFormRules.parseTotalMarks("50")!!, 0.0)
        assertEquals(50.5, CreatePaperFormRules.parseTotalMarks("৫০.৫")!!, 0.0)
        assertEquals(0.0, CreatePaperFormRules.parseTotalMarks("০")!!, 0.0)
    }

    @Test
    fun blankTotalMarksMeansNoDeclaredTotal() {
        assertNull(CreatePaperFormRules.parseTotalMarks("  "))
    }

    @Test
    fun rejectsMalformedNegativeAndNonFiniteMarks() {
        assertNull(CreatePaperFormRules.parseTotalMarks("-2"))
        assertNull(CreatePaperFormRules.parseTotalMarks("5..0"))
        assertNull(CreatePaperFormRules.parseTotalMarks("NaN"))
        assertNull(CreatePaperFormRules.parseTotalMarks("∞"))
    }

    @Test
    fun validatesRequiredTitleCategoryAndAtLeastOneQuestion() {
        assertEquals("প্রশ্নপত্রের শিরোনাম লিখুন", CreatePaperFormRules.validationError(" ", "cat", 1, "50"))
        assertEquals("ক্যাটাগরি বাছাই করুন", CreatePaperFormRules.validationError("পরীক্ষা", null, 1, "50"))
        assertEquals("অন্তত একটি প্রশ্ন নির্বাচন করুন", CreatePaperFormRules.validationError("পরীক্ষা", "cat", 0, "50"))
        assertEquals("পূর্ণমান সঠিকভাবে লিখুন", CreatePaperFormRules.validationError("পরীক্ষা", "cat", 1, "5..0"))
        assertNull(CreatePaperFormRules.validationError("পরীক্ষা", "cat", 2, "৫০"))
    }
}
