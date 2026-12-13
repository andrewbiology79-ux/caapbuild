package com.questionbank.app.domain.hierarchy

import com.questionbank.app.ui.format.toBengali

/** Result of the save of a pasted JSON (plan v3, step 3). [Done.plan] holds the names as they were really written. */
sealed interface HierarchyImportResult {
    data class Done(val plan: HierarchyPlan, val warnings: List<String> = emptyList()) : HierarchyImportResult

    /** Nothing was written (the whole save is one transaction). */
    data class Failed(val reason: String) : HierarchyImportResult
}

/** What the paste dialog shows for the text typed or pasted so far. */
sealed interface HierarchyJsonPreview {
    /** Nothing typed yet. */
    data object Empty : HierarchyJsonPreview

    /** The text cannot be saved; [message] says why (Bengali). */
    data class Invalid(val message: String) : HierarchyJsonPreview

    /** Can be saved. [plan] has the names the save will use if the database stays as it is now. */
    data class Ready(val subjects: List<JsonSubject>, val plan: HierarchyPlan, val warnings: List<String>) : HierarchyJsonPreview
}

/** Pure glue of the paste dialog: reads the text ([HierarchyJsonParser]) and numbers the names ([HierarchyNumbering]). */
object HierarchyJsonImport {
    /** A longer text is refused (keeps the screen and the single transaction small). */
    const val MAX_CHARS = 200_000

    /** At most this many rename lines / warnings are listed in the dialog; the rest are only counted. */
    const val MAX_LISTED = 6

    fun preview(text: String, existingSubjectNames: Set<String>): HierarchyJsonPreview {
        if (text.isBlank()) return HierarchyJsonPreview.Empty
        if (text.length > MAX_CHARS) {
            return HierarchyJsonPreview.Invalid("লেখা অনেক বড় (সর্বোচ্চ ${MAX_CHARS.toBengali()} অক্ষর)। ভাগ করে আলাদা আলাদা যোগ করুন।")
        }
        return when (val r = HierarchyJsonParser.parse(text)) {
            is HierarchyJsonResult.Failure -> HierarchyJsonPreview.Invalid(r.message)
            is HierarchyJsonResult.Success ->
                HierarchyJsonPreview.Ready(r.subjects, HierarchyNumbering.plan(r.subjects, existingSubjectNames), r.warnings)
        }
    }

    /** Warn before confirmation when the destination hierarchy does not support JSON topics. */
    fun topicsDiscardedWarning(subjects: List<JsonSubject>, destination: String): String? {
        val topicCount = subjects.sumOf { subject -> subject.chapters.sumOf { chapter -> chapter.topics.size } }
        if (topicCount == 0) return null
        return "$destination-তে টপিক স্তর নেই; ${topicCount.toBengali()} টি টপিক আমদানি হবে না।"
    }

    /** Put destination-specific data-loss warnings before parser warnings, then bound the preview list. */
    fun prioritizedPreviewWarnings(additionalWarnings: List<String>, parserWarnings: List<String>): List<String> =
        limited((additionalWarnings + parserWarnings).distinct())

    /** The first [MAX_LISTED] of [lines], plus "… আরও N টি" when there are more. */
    fun limited(lines: List<String>): List<String> =
        if (lines.size <= MAX_LISTED) lines else lines.take(MAX_LISTED) + "… আরও ${(lines.size - MAX_LISTED).toBengali()} টি"
}
