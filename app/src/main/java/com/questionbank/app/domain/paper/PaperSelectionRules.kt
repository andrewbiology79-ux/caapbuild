package com.questionbank.app.domain.paper

/**
 * Plan 2026-11-30, step C: selection of papers in the Create list (pure Kotlin). The ids keep the order in which the person
 * selected them, so a copy / cut keeps that order too.
 */
object PaperSelectionRules {
    /** Adds [id] when it is not selected, removes it when it is. */
    fun toggle(selected: List<String>, id: String): List<String> =
        if (id in selected) selected.filter { it != id } else selected + id

    /** Every shown paper selected (the order of [visibleIds]); papers selected earlier but not shown now stay selected, in front. */
    fun selectAll(selected: List<String>, visibleIds: List<String>): List<String> =
        (selected + visibleIds).distinct()

    /** True when every shown paper is selected (and at least one is shown). */
    fun allSelected(selected: List<String>, visibleIds: List<String>): Boolean =
        visibleIds.isNotEmpty() && visibleIds.all { it in selected }

    /** Drops ids of papers that no longer exist. */
    fun prune(selected: List<String>, existingIds: Set<String>): List<String> = selected.filter { it in existingIds }

    /** The papers that really change category when moved to [targetCategoryId] (those already there are left alone). */
    fun idsToMove(ids: List<String>, categoryOfPaper: Map<String, String>, targetCategoryId: String): List<String> =
        ids.filter { categoryOfPaper[it] != null && categoryOfPaper[it] != targetCategoryId }
}

/** The Bengali messages of the Create list actions (legacy wording). */
object CreateActionTexts {
    private fun bn(n: Int): String {
        val out = StringBuilder()
        for (c in n.toString()) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }

    fun selectedTitle(n: Int) = "${bn(n)} টি নির্বাচিত"
    fun selectedQuestions(n: Int) = "${bn(n)} টি প্রশ্ন নির্বাচিত আছে"

    fun clipboardBanner(clipboard: PaperClipboard): String {
        val verb = if (clipboard.mode == PaperClipboardMode.COPY) "কপি" else "কাট"
        return "${bn(clipboard.paperIds.size)}টি প্রশ্নপত্র $verb করা আছে"
    }

    fun copied(n: Int) = "${bn(n)}টি প্রশ্নপত্র কপি করা হয়েছে"
    fun cut(n: Int) = "${bn(n)}টি প্রশ্নপত্র কাট করা হয়েছে"
    fun pasted(mode: PaperClipboardMode, n: Int) =
        if (mode == PaperClipboardMode.COPY) "${bn(n)}টি প্রশ্নপত্র পেস্ট করা হয়েছে" else "${bn(n)}টি প্রশ্নপত্র সরানো হয়েছে"
    fun moved(n: Int) = "${bn(n)}টি প্রশ্নপত্র সরানো হয়েছে"
    fun deleted(n: Int) = "${bn(n)}টি প্রশ্নপত্র মোছা হয়েছে"
    const val NOTHING_TO_MOVE = "প্রশ্নপত্রগুলো আগে থেকেই এই ক্যাটাগরিতে আছে"
    const val NOTHING_TO_PASTE = "পেস্ট করার মতো প্রশ্নপত্র আর নেই"
    fun failed(reason: String?) = "কাজটি করা যায়নি" + if (reason.isNullOrBlank()) "" else ": $reason"
    fun deleteTitle(n: Int) = "${bn(n)}টি প্রশ্নপত্র মুছবেন?"
    const val DELETE_BODY = "প্রশ্নপত্র ও তার প্রশ্নের তালিকা মুছে যাবে। মূল প্রশ্নব্যাংকের প্রশ্ন মুছবে না।"
}
