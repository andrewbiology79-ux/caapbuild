package com.questionbank.app.ui.question

import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportSaveReport
import com.questionbank.app.ui.format.toBengali

/**
 * Step 7, part 1 of the plan 2026-11-30 (v8): the sentences the page shows after "যুক্ত করুন". Pure Kotlin (like [importSummaryLine]),
 * so the unit tests check the words. Part 2 puts them on the screen.
 */
internal fun importResultLine(report: ImportSaveReport): String {
    if (report.outcomes.isEmpty()) return "যুক্ত করার মতো কোনো প্রশ্ন নেই।"
    return buildString {
        append("${report.added.toBengali()}টি প্রশ্ন যুক্ত হয়েছে")
        if (report.failed > 0) append(" · ${report.failed.toBengali()}টি যুক্ত করা যায়নি")
        if (report.notTried > 0) append(" · ${report.notTried.toBengali()}টি ভুলের কারণে বাকি আছে")
        append(conceptCountText(report.conceptsWritten, report.conceptsSkipped))
    }
}

/** Plan ফ৪-ক-২: the concept counts of a summary line; empty when the file gave no concept. */
internal fun conceptCountText(written: Int, skipped: Int): String = buildString {
    if (written > 0) append(" · ${written.toBengali()}টিতে কনসেপ্টসহ")
    if (skipped > 0) append(" · ${skipped.toBengali()}টিতে কনসেপ্ট যোগ হয়নি")
}

/** One line per ADDED question about its concept. Nothing at all when no question of the run had a concept in the file. */
internal fun importConceptLines(report: ImportSaveReport): List<String> {
    if (report.conceptsWritten + report.conceptsSkipped == 0) return emptyList()
    return report.outcomes.filterIsInstance<ImportItemOutcome.Added>().map { added ->
        val what = when (val c = added.concept) {
            is ConceptWrite.Written -> "প্রশ্ন ও কনসেপ্ট যোগ হয়েছে (${c.partCount.toBengali()}টি অংশ, ${c.imageCount.toBengali()}টি ছবি)"
            ConceptWrite.None -> "প্রশ্ন যোগ হয়েছে, কনসেপ্ট ছিল না"
            is ConceptWrite.Skipped -> "প্রশ্ন যোগ হয়েছে, কনসেপ্ট যোগ হয়নি: ${c.reason}"
        }
        "${added.name}: $what"
    }
}

/** One line per question that failed: its name and why. Questions that are not tried already show their reasons on their cards. */
internal fun importFailureLines(report: ImportSaveReport): List<String> =
    report.outcomes.filterIsInstance<ImportItemOutcome.Failed>().map { "${it.name}: ${it.reason}" }
