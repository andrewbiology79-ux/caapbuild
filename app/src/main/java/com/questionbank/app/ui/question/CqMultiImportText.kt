package com.questionbank.app.ui.question

import com.questionbank.app.domain.cqimport.MultiSaveReport
import com.questionbank.app.domain.cqimport.MultiSection
import com.questionbank.app.ui.format.toBengali

/** The one-line summary over all topics, e.g. "৩টি টপিক · ১২টি প্রশ্ন · ২টিতে ভুল". */
internal fun multiSummaryLine(sections: List<MultiSection>, totals: com.questionbank.app.domain.cqimport.PreviewCounts): String =
    "${sections.size.toBengali()}টি টপিক · ${importSummaryLine(totals)}"

/** The sentence after "যুক্ত করুন", over all topics. */
internal fun multiResultLine(report: MultiSaveReport): String {
    if (report.topics.all { it.report.outcomes.isEmpty() }) return "যুক্ত করার মতো কোনো প্রশ্ন নেই।"
    return buildString {
        append("মোট ${report.added.toBengali()}টি প্রশ্ন যুক্ত হয়েছে")
        if (report.failed > 0) append(" · ${report.failed.toBengali()}টি যুক্ত করা যায়নি")
        if (report.notTried > 0) append(" · ${report.notTried.toBengali()}টি ভুলের কারণে বাকি আছে")
        append(conceptCountText(report.topics.sumOf { it.report.conceptsWritten }, report.topics.sumOf { it.report.conceptsSkipped }))
    }
}

/** The concept of every added question, with its topic. */
internal fun multiConceptLines(report: MultiSaveReport): List<String> =
    report.topics.flatMap { t -> importConceptLines(t.report).map { "${t.topic.name} › $it" } }

/** The summary by topic: one line for every topic that had something to add, in the order of the page. */
internal fun multiResultTopicLines(report: MultiSaveReport): List<String> =
    report.topics.filter { it.report.outcomes.isNotEmpty() }.map { "${it.topic.name}: ${importResultLine(it.report)}" }

/** One line per question that failed: its topic, its name and why. */
internal fun multiFailureLines(report: MultiSaveReport): List<String> =
    report.topics.flatMap { t -> importFailureLines(t.report).map { "${t.topic.name} › $it" } }
