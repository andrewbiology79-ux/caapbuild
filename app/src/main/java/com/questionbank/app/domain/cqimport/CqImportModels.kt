package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.CqLabel

/**
 * What the "ফোল্ডার থেকে প্রশ্ন তৈরি কর" JSON turns into (plan 2026-11-29, parts 3 and 5). Plain data, no Android, no database.
 * Nothing here is saved: it is the in-memory draft that the preview shows and the later steps convert into a QuestionGroupInput.
 */
enum class ImportSeverity { ERROR, WARNING }

/** One thing wrong (ERROR: the question is not created) or doubtful (WARNING: the question is created, the person looks). */
data class ImportIssue(val severity: ImportSeverity, val message: String)

enum class ImagePlacement { TOP, BOTTOM }

/** A board name or code exactly as written in the file. Matching it to the board catalog is a later step (plan part 13.2). */
data class ImportBoardRef(val board: String, val years: List<Int>)

data class ImportImageRef(val file: String, val placement: ImagePlacement)

sealed interface ImportSolutionPart {
    data class Text(val value: String) : ImportSolutionPart
    data class Image(val file: String) : ImportSolutionPart
}

data class ImportStimulus(
    val text: String,
    /** The reference as one line (plain text, or the object joined as: source, পৃষ্ঠা …, প্রশ্ন নং …, note). Null when there is none. */
    val reference: String?,
    val boards: List<ImportBoardRef>,
    /** Display order = list order. */
    val images: List<ImportImageRef>,
)

data class ImportSub(
    val label: CqLabel,
    val text: String,
    val answer: String,
    /** Null = the default marks of the label (ক 1, খ 2, গ 3, ঘ 4). */
    val marks: Double?,
    val boards: List<ImportBoardRef>,
    val solution: List<ImportSolutionPart>,
)

/** One part of a concept as written in the file. A picture is still only a file NAME. */
sealed interface ImportConceptPart {
    data class Heading(val text: String) : ImportConceptPart
    data class Text(val value: String) : ImportConceptPart
    data class Image(val file: String) : ImportConceptPart
}

/**
 * The "concept" of one question (plan ফ২). A concept is taken whole or not at all: when anything is wrong, [parts] is empty and
 * [issues] says why. A concept problem is never a reason to block the question.
 *
 * @property mentionedFiles every picture name written in the concept, also of a dropped one, so those pictures are not
 *   reported as "used by nobody".
 */
data class ImportConcept(
    val parts: List<ImportConceptPart>,
    val issues: List<String> = emptyList(),
    val mentionedFiles: List<String> = emptyList(),
) {
    val dropped: Boolean get() = issues.isNotEmpty()
}

data class ImportQuestion(
    /** 1-based position in the file (shown when the id is blank). */
    val index: Int,
    val id: String,
    val stimulus: ImportStimulus?,
    /** Only the labels present in the file, in the order ক খ গ ঘ. */
    val subs: List<ImportSub>,
    val issues: List<ImportIssue>,
    /** Null = the file gives no concept (missing, null, [] or only empty parts). */
    val concept: ImportConcept? = null,
) {
    val hasErrors: Boolean get() = issues.any { it.severity == ImportSeverity.ERROR }
    val hasWarnings: Boolean get() = issues.any { it.severity == ImportSeverity.WARNING }

    /** The name used in messages: the id, or "প্রশ্ন ৩" when the id is blank. */
    val displayName: String get() = id.ifBlank { "প্রশ্ন #$index" }

    /** Picture names of the concept that will be used; kept apart from [imageFiles], whose problems block the question. */
    val conceptImageFiles: List<String>
        get() = concept?.parts.orEmpty().filterIsInstance<ImportConceptPart.Image>().map { it.file }

    /** Every image file name this question uses (stimulus and solutions), in reading order, duplicates kept. */
    val imageFiles: List<String>
        get() = buildList {
            stimulus?.images?.forEach { add(it.file) }
            subs.forEach { sub -> sub.solution.forEach { if (it is ImportSolutionPart.Image) add(it.file) } }
        }
}

data class ImportDocument(
    val questions: List<ImportQuestion>,
    /** Warnings about the file as a whole (unknown keys on the top level, an unused _images_needed name, ...). */
    val fileIssues: List<ImportIssue>,
    /** The AI's own notes from "_issues", shown in the preview as they are. */
    val aiNotes: List<String>,
    /** The AI's "_images_needed" list: file name -> where the picture comes from. */
    val imagesNeeded: Map<String, String>,
) {
    val errorCount: Int get() = questions.count { it.hasErrors }
    val warningCount: Int get() = questions.count { !it.hasErrors && it.hasWarnings }

    /** Findings 2026-11-29, issue 3: warnings about the file as a whole are counted apart from the question warnings. */
    val fileWarningCount: Int get() = fileIssues.count { it.severity == ImportSeverity.WARNING }

    /** Every image file name used by the file's questions, lower-cased and de-duplicated (folder matching ignores case, plan part 4). */
    val allImageFilesLower: Set<String> get() = questions.flatMap { it.imageFiles }.map { it.lowercase() }.toSet()
}

sealed interface ImportParseResult {
    data class Success(val document: ImportDocument) : ImportParseResult

    /** The whole file cannot be used: no question is created. [message] says why, in Bengali. */
    data class Failure(val message: String) : ImportParseResult
}
