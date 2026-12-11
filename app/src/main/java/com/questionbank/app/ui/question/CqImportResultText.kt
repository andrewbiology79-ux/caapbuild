package com.questionbank.app.ui.question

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
    }
}

/** One line per question that failed: its name and why. Questions that are not tried already show their reasons on their cards. */
internal fun importFailureLines(report: ImportSaveReport): List<String> =
    report.outcomes.filterIsInstance<ImportItemOutcome.Failed>().map { "${it.name}: ${it.reason}" }
