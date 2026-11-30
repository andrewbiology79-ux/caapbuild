package com.questionbank.app.domain.paper

import java.io.File

/** Which copy of the paper is printed (step H): the file name of a teacher copy ends with the old app's word. */
enum class PdfAnswerMode(val fileSuffix: String) {
    QUESTIONS_ONLY(""),
    SHORT_ANSWERS("উত্তরমালা"),
    FULL_SOLUTIONS("সমাধান"),
}

/**
 * Plan 2026-11-30, decision 3 and step H: where PDFs are saved and how folders and files are named. Pure Kotlin (java.io.File only).
 *
 *     /storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs/<category name>/<short name> - <title>[ - উত্তরমালা].pdf
 *
 * The path lives here, like the import folder in `CqImportFolder.DEFAULT_PATH`, so it is easy to change later.
 * File names and the " (২)" rule are the plan's own assumption (part 7 of the plan).
 */
object PdfExportFolder {
    const val DEFAULT_PATH = "/storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs"
    const val FALLBACK_NAME = "প্রশ্নপত্র"
    private const val FORBIDDEN = "/\\:*?\"<>|"
    private const val MAX_NAME_BYTES = 180
    private const val BENGALI_ZERO = '\u09E6'

    fun rootFolder(): File = File(DEFAULT_PATH)

    /** The folder of one category: the root plus the category name made safe. */
    fun categoryFolder(categoryName: String, root: File = rootFolder()): File = File(root, safeName(categoryName))

    /**
     * [raw] with every character a file system refuses (/ \ : * ? " < > | and control characters) turned into "-", spaces
     * squeezed, no leading or trailing spaces or dots, cut to a safe length. The result is as close to the original as possible.
     */
    fun safeName(raw: String, fallback: String = FALLBACK_NAME): String {
        val replaced = StringBuilder(raw.length)
        for (c in raw) replaced.append(if (c in FORBIDDEN || c.isISOControl()) '-' else c)
        var name = replaced.toString().replace(Regex("\\s+"), " ").trim().trim('.', ' ')
        name = truncateUtf8(name, MAX_NAME_BYTES).trim().trim('.', ' ')
        return if (name.isEmpty()) fallback else name
    }

    /** "<short name> - <title>" plus " - <word>" for a teacher copy; ".pdf" is added by [uniqueFileName]. */
    fun baseName(shortName: String, title: String, mode: PdfAnswerMode = PdfAnswerMode.QUESTIONS_ONLY): String {
        val parts = listOf(shortName.trim(), title.trim()).filter { it.isNotEmpty() }
        val main = if (parts.isEmpty()) FALLBACK_NAME else parts.joinToString(" - ")
        val full = if (mode.fileSuffix.isEmpty()) main else "$main - ${mode.fileSuffix}"
        return safeName(full)
    }

    /**
     * "<base>.pdf" when no file of that name exists in [existingFileNames] (compared ignoring case), otherwise
     * "<base> (২).pdf", "<base> (৩).pdf" ... with Bengali digits; an existing file is never replaced.
     */
    fun uniqueFileName(base: String, existingFileNames: Collection<String>): String {
        val taken = existingFileNames.map { it.lowercase() }.toHashSet()
        val first = "$base.pdf"
        if (first.lowercase() !in taken) return first
        var n = 2
        while (true) {
            val candidate = "$base (${bengali(n)}).pdf"
            if (candidate.lowercase() !in taken) return candidate
            n++
        }
    }

    private fun bengali(n: Int): String {
        val text = n.toString()
        val out = StringBuilder(text.length)
        for (c in text) out.append(BENGALI_ZERO + (c - '0'))
        return out.toString()
    }

    private fun truncateUtf8(text: String, maxBytes: Int): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val cp = text.codePointAt(end)
            val size = when {
                cp < 0x80 -> 1
                cp < 0x800 -> 2
                cp < 0x10000 -> 3
                else -> 4
            }
            if (bytes + size > maxBytes) break
            bytes += size
            end += Character.charCount(cp)
        }
        return text.substring(0, end)
    }
}
