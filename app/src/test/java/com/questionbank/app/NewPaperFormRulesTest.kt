package com.questionbank.app

import com.questionbank.app.domain.paper.NewPaperForm
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.NewPaperTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-30, step E: the pure rules of the new-paper form. */
class NewPaperFormRulesTest {
    private fun filled(
        title: String = "মডেল টেস্ট",
        categoryId: String? = "c1",
        marks: String = "৫০",
    ) = NewPaperFormInput(title = title, categoryId = categoryId, marksText = marks)

    @Test
    fun theFormOpensWithLastTimesTextsAndKeepsTheOldStartForABoxWithNothingRemembered() {
        val history = mapOf(
            com.questionbank.app.domain.paper.NewPaperField.TITLE to listOf("নতুন", "পুরনো"),
            com.questionbank.app.domain.paper.NewPaperField.SUBJECT to listOf("বিষয়"),
            com.questionbank.app.domain.paper.NewPaperField.MARKS to listOf("৬০"),
        )
        val start = NewPaperForm.initial("সেটিংস শিরোনাম", "সেটিংস নোট", null, history)
        assertEquals("নতুন", start.title)
        assertEquals("বিষয়", start.subjectLine)
        assertEquals("৬০", start.marksText)
        assertEquals("সেটিংস নোট", start.noteText)
        assertEquals("২ ঘণ্টা ৩০ মিনিট", start.durationText)
        assertNull(start.categoryId)
    }

    @Test
    fun totalMarksTextUsesBengaliDigitsAndNoPointForWholeNumbers() {
        assertEquals("মোট মান: ৫০", NewPaperTexts.totalMarks(50.0))
        assertEquals("মোট মান: ০", NewPaperTexts.totalMarks(0.0))
        assertEquals("মোট মান: ২.৫", NewPaperTexts.totalMarks(2.5))
    }

    @Test
    fun theFormOpensWithTheSettingsTitleAndNoteAndTheDefaultTimeAndMarks() {
        val start = NewPaperForm.initial("শিরোনাম", "দ্রষ্টব্য", "c9")
        assertEquals("শিরোনাম", start.title)
        assertEquals("দ্রষ্টব্য", start.noteText)
        assertEquals("c9", start.categoryId)
        assertEquals("২ ঘণ্টা ৩০ মিনিট", start.durationText)
        assertEquals("৫০", start.marksText)
        assertEquals("", start.subjectLine)
        // the "সব" chip means no category yet
        assertNull(NewPaperForm.initial("t", "n", null).categoryId)
    }

    @Test
    fun marksAcceptBengaliAndLatinDigitsAndADecimalPoint() {
        assertEquals(50.0, NewPaperForm.parseMarks("৫০")!!, 0.0)
        assertEquals(50.0, NewPaperForm.parseMarks("50")!!, 0.0)
        assertEquals(37.5, NewPaperForm.parseMarks(" ৩৭.৫ ")!!, 0.0)
        assertEquals(37.5, NewPaperForm.parseMarks("37,5")!!, 0.0)
        assertEquals(0.0, NewPaperForm.parseMarks("0")!!, 0.0)
    }

    @Test
    fun badMarksAreRefused() {
        listOf("", "  ", "abc", "-5", "5-", "1.2.3", ".", "1e3", "৫ ০", "100001", "∞").forEach {
            assertNull("\"$it\" should be refused", NewPaperForm.parseMarks(it))
        }
    }

    @Test
    fun titleAndCategoryAreRequiredAndMarksMayBeEmpty() {
        val ok = NewPaperForm.validate(filled())
        assertFalse(ok.any)

        val noTitle = NewPaperForm.validate(filled(title = "   "))
        assertEquals(NewPaperForm.ERR_TITLE, noTitle.title)
        assertNull(noTitle.category)

        val noCategory = NewPaperForm.validate(filled(categoryId = null))
        assertEquals(NewPaperForm.ERR_CATEGORY, noCategory.category)
        assertEquals(NewPaperForm.ERR_CATEGORY, NewPaperForm.validate(filled(categoryId = " ")).category)

        // an empty marks box = no total declared, not an error
        assertFalse(NewPaperForm.validate(filled(marks = "")).any)
        assertEquals(NewPaperForm.ERR_MARKS, NewPaperForm.validate(filled(marks = "xx")).marks)
    }

    @Test
    fun requestIsCleanedAndNullWhileThereIsAnError() {
        val request = NewPaperForm.toRequest(
            NewPaperFormInput(
                title = "  মডেল টেস্ট  ",
                categoryId = "c1",
                subjectLine = " বিষয় ",
                noteText = " দ্রষ্টব্য ",
                durationText = " ২ ঘণ্টা ",
                marksText = "৬০",
            )
        )
        assertNotNull(request)
        assertEquals("মডেল টেস্ট", request!!.title)
        assertEquals("c1", request.categoryId)
        assertEquals("বিষয়", request.subjectLine)
        assertEquals("দ্রষ্টব্য", request.noteText)
        assertEquals("২ ঘণ্টা", request.durationText)
        assertEquals(60.0, request.totalMarks!!, 0.0)

        assertNull(NewPaperForm.toRequest(filled(title = "")))
        assertNull(NewPaperForm.toRequest(filled(categoryId = null)))
        assertNull(NewPaperForm.toRequest(filled(marks = "abc")))
        assertNull(NewPaperForm.toRequest(filled(marks = "")) ?.totalMarks)
    }

    @Test
    fun longTextsAreCutToTheirLimits() {
        val request = NewPaperForm.toRequest(
            NewPaperFormInput(
                title = "অ".repeat(500), categoryId = "c1", subjectLine = "ব".repeat(500),
                noteText = "ন".repeat(2000), durationText = "স".repeat(500), marksText = "১",
            )
        )!!
        assertEquals(NewPaperForm.MAX_TITLE, request.title.length)
        assertEquals(NewPaperForm.MAX_SUBJECT, request.subjectLine.length)
        assertEquals(NewPaperForm.MAX_NOTE, request.noteText.length)
        assertEquals(NewPaperForm.MAX_DURATION, request.durationText.length)
    }

    @Test
    fun bengaliTexts() {
        assertEquals("ফাঁকা প্রশ্নপত্র তৈরি হয়েছে", NewPaperTexts.withQuestions(0))
        assertEquals("প্রশ্নপত্র তৈরি হয়েছে (১২ টি প্রশ্ন)", NewPaperTexts.withQuestions(12))
        assertEquals("৩ টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে", NewPaperTexts.willAdd(3))
        assertEquals("প্রশ্নপত্র তৈরি করা যায়নি", NewPaperTexts.failed(null))
        assertTrue(NewPaperTexts.failed("কারণ").endsWith(": কারণ"))
    }
}
