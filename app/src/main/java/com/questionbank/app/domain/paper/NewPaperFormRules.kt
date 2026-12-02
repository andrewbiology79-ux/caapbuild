package com.questionbank.app.domain.paper

/** What the repository needs to create a paper (already cleaned and checked by [NewPaperForm]). */
data class NewPaperRequest(
    val title: String,
    val categoryId: String,
    val subjectLine: String,
    val durationText: String,
    val noteText: String,
    /** Null = no total declared (the box was left empty). */
    val totalMarks: Double?,
)

/** The texts typed in the form. [categoryId] is null until a category is chosen. */
data class NewPaperFormInput(
    val title: String = "",
    val categoryId: String? = null,
    val subjectLine: String = "",
    val noteText: String = "",
    val durationText: String = NewPaperForm.DEFAULT_DURATION,
    val marksText: String = NewPaperForm.DEFAULT_MARKS_TEXT,
)

/** Error texts of the form; null = that box is fine. */
data class NewPaperFormErrors(
    val title: String? = null,
    val category: String? = null,
    val marks: String? = null,
) {
    val any: Boolean get() = title != null || category != null || marks != null
}

/**
 * Plan 2026-11-30, step E: the pure rules of the "new question paper" form of the Create window (no Android classes, so a JVM
 * test covers all of it). Six boxes as in the old app: title*, category*, subject line, note, time, full marks.
 * Defaults: the title and note come from the settings, time "২ ঘণ্টা ৩০ মিনিট", full marks 50.
 */
object NewPaperForm {
    const val DEFAULT_DURATION = "২ ঘণ্টা ৩০ মিনিট"
    const val DEFAULT_MARKS_TEXT = "৫০"
    const val MAX_TITLE = 200
    const val MAX_SUBJECT = 200
    const val MAX_DURATION = 60
    const val MAX_NOTE = 500
    const val MAX_MARKS = 100_000.0
    const val MAX_MARKS_TEXT = 8

    const val ERR_TITLE = "প্রশ্নপত্রের শিরোনাম লিখুন"
    const val ERR_CATEGORY = "ক্যাটাগরি বাছাই করুন"
    const val ERR_MARKS = "পূর্ণমান একটি সংখ্যা হতে হবে (যেমন ৫০)"

    /** The form as it opens: the settings' title and note, the default time and marks, and the chip's category when one is chosen. */
    fun initial(
        defaultTitle: String,
        defaultNote: String,
        categoryId: String?,
        history: NewPaperHistoryMap = emptyMap(),
    ): NewPaperFormInput {
        // a box opens with the text saved last time; with nothing remembered it keeps the old start (settings title / note, default time and marks)
        fun last(field: NewPaperField) = NewPaperHistory.latest(history[field])
        return NewPaperFormInput(
            title = (last(NewPaperField.TITLE) ?: defaultTitle).take(MAX_TITLE),
            categoryId = categoryId,
            subjectLine = (last(NewPaperField.SUBJECT) ?: "").take(MAX_SUBJECT),
            noteText = (last(NewPaperField.NOTE) ?: defaultNote).take(MAX_NOTE),
            durationText = (last(NewPaperField.DURATION) ?: DEFAULT_DURATION).take(MAX_DURATION),
            marksText = (last(NewPaperField.MARKS) ?: DEFAULT_MARKS_TEXT).take(MAX_MARKS_TEXT),
        )
    }

    /** The marks of a box: a Bengali or Latin number, a decimal point (. or ,) allowed. Null when it is not a valid non-negative number. */
    fun parseMarks(text: String): Double? {
        val latin = toLatinDigits(text.trim()).replace(',', '.')
        if (latin.isEmpty()) return null
        if (latin.any { it !in '0'..'9' && it != '.' }) return null
        if (latin.count { it == '.' } > 1 || latin == ".") return null
        val value = latin.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value < 0.0 || value > MAX_MARKS) return null
        return value
    }

    fun validate(input: NewPaperFormInput): NewPaperFormErrors = NewPaperFormErrors(
        title = if (input.title.isBlank()) ERR_TITLE else null,
        category = if (input.categoryId.isNullOrBlank()) ERR_CATEGORY else null,
        // an empty box is allowed (no total declared); a filled one must be a number
        marks = if (input.marksText.isNotBlank() && parseMarks(input.marksText) == null) ERR_MARKS else null,
    )

    /** The request for the repository, or null while [validate] finds an error. */
    fun toRequest(input: NewPaperFormInput): NewPaperRequest? {
        if (validate(input).any) return null
        return NewPaperRequest(
            title = input.title.trim().take(MAX_TITLE),
            categoryId = input.categoryId!!,
            subjectLine = input.subjectLine.trim().take(MAX_SUBJECT),
            durationText = input.durationText.trim().take(MAX_DURATION),
            noteText = input.noteText.trim().take(MAX_NOTE),
            totalMarks = if (input.marksText.isBlank()) null else parseMarks(input.marksText),
        )
    }

    private fun toLatinDigits(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '\u09E6'..'\u09EF') '0' + (c - '\u09E6') else c)
        return out.toString()
    }
}

/** Bengali texts of the create-paper action (legacy wording). */
object NewPaperTexts {
    private fun bn(n: Int): String {
        val out = StringBuilder()
        for (c in n.toString()) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }

    const val FORM_TITLE = "নতুন প্রশ্নপত্র তৈরি"
    const val NEW_BUTTON = "+ নতুন প্রশ্নপত্র"
    const val SAVE = "সংরক্ষণ করুন"
    const val CANCEL = "বাতিল"
    const val QUESTION_MISSING = "একটি নির্বাচিত প্রশ্ন আর পাওয়া যায়নি। নির্বাচন হালনাগাদ হয়েছে; আবার চেষ্টা করুন।"

    /** "মোট মান: ৫০" (the sum of the marks of the selected questions; whole numbers without a decimal point). */
    fun totalMarks(total: Double): String {
        val rounded = Math.round(total * 100.0) / 100.0
        val text = if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
        val out = StringBuilder()
        for (c in text) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return "মোট মান: $out"
    }

    fun willAdd(n: Int) = "${bn(n)} টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে"
    fun withQuestions(n: Int) = if (n <= 0) "ফাঁকা প্রশ্নপত্র তৈরি হয়েছে" else "প্রশ্নপত্র তৈরি হয়েছে (${bn(n)} টি প্রশ্ন)"
    fun failed(reason: String?) = if (reason.isNullOrBlank()) "প্রশ্নপত্র তৈরি করা যায়নি" else "প্রশ্নপত্র তৈরি করা যায়নি: $reason"
}
