package com.questionbank.app.domain.mcq

import kotlin.math.roundToInt

/** MCQ content is independent from Type CQ and Chapter CQ, but remains in the same local QuestionBank database. */
data class McqQuestion(
    val id: String,
    val subject: String,
    val chapter: String,
    val text: String,
    val options: List<String>,
    val correctOption: Int,
    val explanation: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Optional MCQ type/topic label; persisted in `question_type` (introduced by the v6 -> v7 migration). */
    val questionType: String = "",
)

data class McqAttempt(
    val id: String,
    val totalQuestions: Int,
    val correctAnswers: Int,
    val wrongAnswers: Int,
    val skippedQuestions: Int,
    val percentage: Double,
    val elapsedSeconds: Long,
    val completedAt: Long,
)

data class McqScore(
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val skipped: Int,
    val percentage: Int,
    val elapsedSeconds: Long,
) {
    companion object {
        fun calculate(
            questions: List<McqQuestion>,
            responses: List<Int?>,
            checked: List<Boolean>,
            elapsedSeconds: Long,
        ): McqScore {
            require(responses.size == questions.size && checked.size == questions.size) {
                "Question, response, and checked-state lists must have equal lengths"
            }
            val size = questions.size
            val completed = (0 until size).filter { checked[it] }
            val correct = completed.count { index -> responses[index] == questions[index].correctOption }
            val answered = completed.count { index -> responses[index] != null }
            val wrong = (answered - correct).coerceAtLeast(0)
            val skipped = (completed.size - answered).coerceAtLeast(0)
            val percentage = if (size == 0) 0 else (correct * 100.0 / size).roundToInt()
            return McqScore(
                total = size,
                correct = correct,
                wrong = wrong,
                skipped = skipped + (size - completed.size),
                percentage = percentage,
                elapsedSeconds = elapsedSeconds.coerceAtLeast(0),
            )
        }
    }
}

/** Validation shared by the editor and tests; option order is fixed as ক, খ, গ, ঘ. */
object McqQuestionRules {
    const val OPTION_COUNT = 4

    fun validate(
        subject: String,
        question: String,
        options: List<String>,
        correctOption: Int,
    ): String? {
        if (subject.isBlank()) return "বিষয়ের নাম লিখুন।"
        if (question.isBlank()) return "প্রশ্নটি লিখুন।"
        if (options.size != OPTION_COUNT) return "চারটি অপশন দিতে হবে।"
        if (options.any { it.isBlank() }) return "চারটি অপশনই পূরণ করুন।"
        if (options.map { it.trim().lowercase() }.distinct().size != OPTION_COUNT) {
            return "প্রতিটি অপশনের লেখা আলাদা হতে হবে।"
        }
        if (correctOption !in 0 until OPTION_COUNT) return "সঠিক উত্তর নির্বাচন করুন।"
        return null
    }
}
