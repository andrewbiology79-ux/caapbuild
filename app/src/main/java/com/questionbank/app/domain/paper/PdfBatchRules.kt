package com.questionbank.app.domain.paper

import kotlinx.coroutines.CancellationException

/** One paper of a PDF run: its id and the name shown in the progress and result lists. */
data class PdfBatchTarget(val paperId: String, val label: String)

/** What happened to one paper. [Saved] holds the folder and the file name (plain texts, so this file stays pure Kotlin). */
sealed interface PdfBatchOutcome {
    data class Saved(val folderPath: String, val fileName: String) : PdfBatchOutcome

    /** [reason] is a Bengali sentence. [needsAccess] = the all-files permission is missing (the screen offers the Settings page). */
    data class Failed(val reason: String, val needsAccess: Boolean = false) : PdfBatchOutcome
}

/** A saved file as a result row shows it: the paper's [label], the [fileName], and the full [path] that the open button uses. */
data class PdfSavedFile(val label: String, val fileName: String, val path: String)

data class PdfBatchEntry(val target: PdfBatchTarget, val outcome: PdfBatchOutcome)

/**
 * The state of a running batch: [done] papers are finished (saved or failed), [current] is the one being drawn now (null when
 * nothing runs), [entries] are the finished ones in order.
 */
data class PdfBatchProgress(
    val total: Int,
    val done: Int,
    val current: PdfBatchTarget?,
    val entries: List<PdfBatchEntry>,
)

/** The finished batch, split for the result dialog. */
data class PdfBatchSummary(
    val saved: List<PdfBatchEntry>,
    val failed: List<PdfBatchEntry>,
    /** How many papers were never started because the run was cancelled. */
    val notStarted: Int,
)

/**
 * Plan 2026-12-01, step H-2: the rules of saving several papers as PDFs one after the other (the Create list's [PDF] button).
 * One paper failing never stops the others; a cancellation does (and the papers finished before it stay saved). Pure Kotlin:
 * the real saving is a lambda, so a JVM test covers all of this.
 */
object PdfBatchRules {
    /** Fallback text when a paper's save throws something with no message. */
    const val UNKNOWN_FAILURE = "PDF সেভ করা যায়নি"

    /** The type the viewer is asked for when a saved file is opened. */
    const val PDF_MIME = "application/pdf"

    /** The name of a paper in the lists: "<short name> - <title>", whichever of the two exist. */
    fun labelOf(shortName: String, title: String): String {
        val parts = listOf(shortName.trim(), title.trim()).filter { it.isNotEmpty() }
        return if (parts.isEmpty()) PdfExportFolder.FALLBACK_NAME else parts.joinToString(" - ")
    }

    /**
     * Saves [targets] one by one with [save]. [onProgress] is called before each paper starts (with it as `current`) and after
     * it finishes. An exception of one paper (not a cancellation) becomes a failed entry and the run goes on. The finished
     * entries are returned in the order of [targets].
     */
    suspend fun run(
        targets: List<PdfBatchTarget>,
        save: suspend (PdfBatchTarget) -> PdfBatchOutcome,
        onProgress: (PdfBatchProgress) -> Unit = {},
    ): List<PdfBatchEntry> {
        val entries = ArrayList<PdfBatchEntry>(targets.size)
        onProgress(PdfBatchProgress(targets.size, 0, targets.firstOrNull(), emptyList()))
        for ((index, target) in targets.withIndex()) {
            val outcome: PdfBatchOutcome = try {
                save(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PdfBatchOutcome.Failed(failureText(e.message))
            } catch (e: LinkageError) {
                PdfBatchOutcome.Failed(failureText(e.toString()))
            }
            entries += PdfBatchEntry(target, outcome)
            onProgress(PdfBatchProgress(targets.size, entries.size, targets.getOrNull(index + 1), entries.toList()))
        }
        return entries
    }

    private fun failureText(message: String?): String =
        if (message.isNullOrBlank()) UNKNOWN_FAILURE else "$UNKNOWN_FAILURE: $message"

    fun summarize(entries: List<PdfBatchEntry>, total: Int = entries.size): PdfBatchSummary = PdfBatchSummary(
        saved = entries.filter { it.outcome is PdfBatchOutcome.Saved },
        failed = entries.filter { it.outcome is PdfBatchOutcome.Failed },
        notStarted = (total - entries.size).coerceAtLeast(0),
    )

    /** True when the run stopped before it began because the permission is missing (every paper failed for that one reason). */
    fun isNoAccess(entries: List<PdfBatchEntry>): Boolean =
        entries.isNotEmpty() && entries.all { (it.outcome as? PdfBatchOutcome.Failed)?.needsAccess == true }

    /** The saved files of a run in order: the name shown on the row and the full path the "খুলুন" button opens. */
    fun savedFiles(entries: List<PdfBatchEntry>): List<PdfSavedFile> = entries.mapNotNull { entry ->
        (entry.outcome as? PdfBatchOutcome.Saved)?.let { PdfSavedFile(entry.target.label, it.fileName, "${it.folderPath}/${it.fileName}") }
    }

    /** The folders the saved files went to, each once, in the order they were first used. */
    fun savedFolders(entries: List<PdfBatchEntry>): List<String> =
        entries.mapNotNull { (it.outcome as? PdfBatchOutcome.Saved)?.folderPath }.distinct()
}

/** The Bengali texts of the PDF dialogs (options, progress, result). */
object PdfBatchTexts {
    private fun bn(n: Int): String {
        val out = StringBuilder()
        for (c in n.toString()) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }

    // ---- options dialog
    const val OPTIONS_TITLE = "PDF সেভ করুন"
    const val MODE_HEADING = "কোন কপি?"
    const val SIZE_HEADING = "লেখার মাপ"
    const val BTN_SAVE = "সেভ করুন"
    const val BTN_CANCEL = "বাতিল"
    const val BTN_OK = "ঠিক আছে"
    const val BTN_STOP = "থামান"

    fun modeLabel(mode: PdfAnswerMode): String = when (mode) {
        PdfAnswerMode.QUESTIONS_ONLY -> "শুধু প্রশ্ন"
        PdfAnswerMode.SHORT_ANSWERS -> "প্রশ্ন + সংক্ষিপ্ত উত্তর"
        PdfAnswerMode.FULL_SOLUTIONS -> "প্রশ্ন + পূর্ণ সমাধান"
    }

    /** The line under the options title: which paper(s) will be saved. */
    fun optionsSubject(count: Int, singleLabel: String? = null): String =
        if (count == 1 && !singleLabel.isNullOrBlank()) singleLabel else "${bn(count)}টি প্রশ্নপত্র সেভ হবে (সবগুলোতে একই কপি ও মাপ)"

    // ---- progress
    const val PROGRESS_TITLE = "PDF সেভ হচ্ছে"

    /** "২ / ৫": finished papers of all papers. */
    fun progressLine(done: Int, total: Int): String = "${bn(done)} / ${bn(total)}"

    fun currentLine(label: String): String = "এখন: $label"

    // ---- result
    const val RESULT_TITLE = "PDF সেভের ফল"
    const val SINGLE_SAVED_TITLE = "PDF সেভ হয়েছে"
    const val SINGLE_FAILED_TITLE = "PDF সেভ হয়নি"
    const val OPEN_SETTINGS = "সেটিংস খুলুন"
    const val SETTINGS_HINT = "\"সব ফাইলের অ্যাক্সেস\" চালু করে ফিরে এসে আবার চেষ্টা করুন।"
    const val SETTINGS_FAILED = "সেটিংস খোলা যায়নি; ফোনের সেটিংস থেকে এই অ্যাপের \"সব ফাইলের অ্যাক্সেস\" চালু করুন"
    const val FOLDER_HEADING = "সেভ হয়েছে এই ফোল্ডারে:"
    const val FAILED_HEADING = "যেগুলো সেভ হয়নি:"

    // ---- opening a saved file in another app (view only)
    const val BTN_OPEN = "খুলুন"
    const val FILES_HEADING = "সেভ হওয়া ফাইল (চাপলে অন্য অ্যাপে খুলবে):"
    const val OPEN_NO_APP = "PDF দেখার মতো কোনো অ্যাপ পাওয়া যায়নি"
    const val OPEN_MISSING = "ফাইলটি আর পাওয়া যাচ্ছে না"
    const val OPEN_FAILED = "ফাইল খোলা যায়নি"

    fun savedPathLine(folderPath: String, fileName: String): String = "$folderPath/$fileName"

    fun failureLine(label: String, reason: String): String = "$label — $reason"

    /** "৩টি সেভ হয়েছে" / "৩টি সেভ হয়েছে, ১টি হয়নি" / "একটিও সেভ হয়নি"; a stopped run also says how many were left. */
    fun summaryLine(summary: PdfBatchSummary): String {
        val saved = summary.saved.size
        val failed = summary.failed.size
        val base = when {
            saved == 0 && failed == 0 -> "কিছুই সেভ হয়নি"
            saved == 0 -> "একটিও সেভ হয়নি"
            failed == 0 -> "${bn(saved)}টি সেভ হয়েছে"
            else -> "${bn(saved)}টি সেভ হয়েছে, ${bn(failed)}টি হয়নি"
        }
        return if (summary.notStarted > 0) "$base; থামানোর কারণে ${bn(summary.notStarted)}টি শুরু হয়নি" else base
    }
}
