package com.questionbank.app

import com.questionbank.app.domain.mcq.McqQuestion
import com.questionbank.app.domain.mcq.McqQuestionRules
import com.questionbank.app.domain.mcq.McqScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McqQuestionRulesTest {
    private val options = listOf("এক", "দুই", "তিন", "চার")

    @Test fun validFourOptionQuestionPasses() {
        assertNull(McqQuestionRules.validate("পদার্থবিজ্ঞান", "প্রশ্ন", options, 2))
    }

    @Test fun subjectAndQuestionAreRequired() {
        assertEquals("বিষয়ের নাম লিখুন।", McqQuestionRules.validate(" ", "প্রশ্ন", options, 0))
        assertEquals("প্রশ্নটি লিখুন।", McqQuestionRules.validate("বিষয়", "", options, 0))
    }

    @Test fun exactlyFourFilledAndDistinctOptionsAreRequired() {
        assertEquals("চারটি অপশন দিতে হবে।", McqQuestionRules.validate("বিষয়", "প্রশ্ন", options.take(3), 0))
        assertEquals("চারটি অপশনই পূরণ করুন।", McqQuestionRules.validate("বিষয়", "প্রশ্ন", listOf("এক", "দুই", "", "চার"), 0))
        assertEquals("প্রতিটি অপশনের লেখা আলাদা হতে হবে।", McqQuestionRules.validate("বিষয়", "প্রশ্ন", listOf("এক", "দুই", "এক", "চার"), 0))
    }

    @Test fun correctOptionMustBeExplicitlySelectedWithinFourChoices() {
        assertEquals("সঠিক উত্তর নির্বাচন করুন।", McqQuestionRules.validate("বিষয়", "প্রশ্ন", options, -1))
        assertEquals("সঠিক উত্তর নির্বাচন করুন।", McqQuestionRules.validate("বিষয়", "প্রশ্ন", options, 4))
    }

    @Test fun scoreCountsCorrectWrongAndSkippedAnswersWithoutInflatingPercentage() {
        val questions = listOf(
            question("q1", 0),
            question("q2", 2),
            question("q3", 1),
            question("q4", 3),
        )
        val result = McqScore.calculate(
            questions = questions,
            responses = listOf(0, 1, null, 3),
            checked = listOf(true, true, true, true),
            elapsedSeconds = 74,
        )
        assertEquals(4, result.total)
        assertEquals(2, result.correct)
        assertEquals(1, result.wrong)
        assertEquals(1, result.skipped)
        assertEquals(50, result.percentage)
        assertEquals(74L, result.elapsedSeconds)
    }


    @Test fun scoreRejectsMismatchedQuestionAndResponseStateLengths() {
        val questions = listOf(question("q1", 0), question("q2", 1))
        val error = runCatching {
            McqScore.calculate(
                questions = questions,
                responses = listOf(0),
                checked = listOf(true, true),
                elapsedSeconds = 5,
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test fun emptyQuizDoesNotDivideByZero() {
        val result = McqScore.calculate(emptyList(), emptyList(), emptyList(), -5)
        assertEquals(0, result.percentage)
        assertEquals(0, result.total)
        assertEquals(0L, result.elapsedSeconds)
    }

    private fun question(id: String, answer: Int) = McqQuestion(
        id = id,
        subject = "বিষয়",
        chapter = "",
        text = "প্রশ্ন $id",
        options = options,
        correctOption = answer,
        explanation = "",
        createdAt = 1,
        updatedAt = 1,
    )
}
