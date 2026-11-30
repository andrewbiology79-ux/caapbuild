package com.questionbank.app.domain.paper

/** Validation and numeric parsing for the Create window's six-field new-paper form (step E). */
object CreatePaperFormRules {
    /** Accepts either Bengali or Latin digits; one decimal separator is allowed. Blank means no declared total. */
    fun parseTotalMarks(raw: String): Double? {
        if (raw.isBlank()) return null
        val normalized = raw.trim().map { char ->
            when (char) {
                in '\u09E6'..'\u09EF' -> ('0'.code + (char.code - '\u09E6'.code)).toChar()
                else -> char
            }
        }.joinToString("")
        if (!normalized.matches(Regex("\\d+(\\.\\d+)?"))) return null
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    /** Returns the first Bengali validation message, or null when the form can be submitted. */
    fun validationError(
        title: String,
        categoryId: String?,
        selectedQuestionCount: Int,
        totalMarksInput: String,
    ): String? = when {
        title.isBlank() -> "প্রশ্নপত্রের শিরোনাম লিখুন"
        categoryId.isNullOrBlank() -> "ক্যাটাগরি বাছাই করুন"
        selectedQuestionCount <= 0 -> "অন্তত একটি প্রশ্ন নির্বাচন করুন"
        totalMarksInput.isNotBlank() && parseTotalMarks(totalMarksInput) == null -> "পূর্ণমান সঠিকভাবে লিখুন"
        else -> null
    }
}
