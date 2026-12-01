package com.questionbank.app.domain.paper

/** How a block of text is drawn on the PDF page. */
enum class PdfTextStyle {
    TITLE,

    /** The small word under the title of a teacher copy ("উত্তরমালা" / "সমাধান"). */
    TEACHER_TAG,
    BODY,
    BOLD,

    /** The stimulus: drawn on a light grey box, so a stimulus of several lines looks like one box. */
    STIMULUS,

    /** "উত্তর: ..." of a short answer. */
    ANSWER,

    /** The word "সমাধান" above a solution. */
    SOLUTION_HEADING,

    /** The solution text. */
    SOLUTION,
    NOTE,
}

/** One block of the PDF: a text (may hold $formulas$) or a picture of the paper (by its paper_image_id). */
sealed interface PdfBlock {
    data class Text(val text: String, val style: PdfTextStyle) : PdfBlock
    data class Image(val imageId: String) : PdfBlock
}

/** A solution text of a card: [label] is the part (ক, খ ...) or empty for a solution of the whole question. */
data class PdfSolutionText(val label: String, val text: String)

/**
 * One card (a full CQ) with everything a PDF of any mode may print. [partAnswers] has one entry per part of [card] (empty =
 * that part has no short answer); [answerOverride] is a paper-only short answer for the whole question and replaces the part answers.
 */
data class PdfCardInput(
    val card: PreviewCard,
    val stimulusImageIds: List<String>,
    val partAnswers: List<String>,
    val answerOverride: String?,
    val solutions: List<PdfSolutionText>,
    val solutionImageIds: List<String>,
)

/** A whole paper as the PDF reads it. */
data class PdfPaperInput(
    val header: PreviewHeader,
    val shortName: String,
    val categoryName: String,
    val cards: List<PdfCardInput>,
)

/** What the PDF prints: the paper's top block, then one block list per question (a question is never cut in the middle, see [PdfPagination]). */
data class PdfContent(
    val top: List<PdfBlock>,
    val questions: List<List<PdfBlock>>,
    val footer: List<PdfBlock>,
)

/**
 * Plan 2026-12-01, step H-1b: the rule of WHAT is printed for each of the three copies. Pure Kotlin, no Android classes, so a JVM
 * test covers it. It reuses the preview's rules ([PaperPreviewRules]) for numbering, part marks and header lines, so the PDF prints
 * the same paper as the preview.
 *
 *  - [PdfAnswerMode.QUESTIONS_ONLY]: the paper as the preview shows it.
 *  - [PdfAnswerMode.SHORT_ANSWERS]: under each part "উত্তর: ..." (only where there is an answer).
 *  - [PdfAnswerMode.FULL_SOLUTIONS]: under each question "সমাধান" with the solution texts and pictures.
 * A teacher copy prints its word ("উত্তরমালা" / "সমাধান") under the title.
 */
object PdfPaperContent {
    const val ANSWER_PREFIX = "উত্তর: "
    const val SOLUTION_WORD = "সমাধান"

    fun build(input: PdfPaperInput, mode: PdfAnswerMode): PdfContent {
        val top = ArrayList<PdfBlock>()
        val header = input.header
        top += PdfBlock.Text(PaperPreviewRules.titleText(header), PdfTextStyle.TITLE)
        if (mode.fileSuffix.isNotEmpty()) top += PdfBlock.Text(mode.fileSuffix, PdfTextStyle.TEACHER_TAG)
        if (header.subjectLine.isNotBlank()) top += PdfBlock.Text(header.subjectLine.trim(), PdfTextStyle.BOLD)
        val timeAndMarks = listOf(PaperPreviewRules.durationLine(header), PaperPreviewRules.fullMarksLine(header))
            .filter { it.isNotEmpty() }.joinToString("      ")
        if (timeAndMarks.isNotEmpty()) top += PdfBlock.Text(timeAndMarks, PdfTextStyle.BODY)
        val note = PaperPreviewRules.noteLine(header)
        if (note.isNotEmpty()) top += PdfBlock.Text("দ্রষ্টব্য: $note", PdfTextStyle.NOTE)

        val questions = input.cards.mapIndexed { index, card -> questionBlocks(index, card, mode) }
        val footer = footerBlocks(input.cards)
        return PdfContent(top, questions, footer)
    }

    private fun footerBlocks(cards: List<PdfCardInput>): List<PdfBlock> {
        val text = PaperPreviewRules.footerText(cards.map { it.card })
        return if (text.isEmpty()) emptyList() else listOf(PdfBlock.Text(text, PdfTextStyle.BOLD))
    }

    private fun questionBlocks(index: Int, input: PdfCardInput, mode: PdfAnswerMode): List<PdfBlock> {
        val card = input.card
        val number = PaperPreviewRules.numberLabel(index)
        val blocks = ArrayList<PdfBlock>()
        var numberUsed = false
        fun withNumber(text: String): String {
            if (numberUsed) return text
            numberUsed = true
            return "$number $text"
        }

        if (card.stimulus.isNotBlank()) {
            blocks += PdfBlock.Text(withNumber(card.stimulus.trim()), PdfTextStyle.STIMULUS)
        }
        input.stimulusImageIds.forEach { blocks += PdfBlock.Image(it) }

        val override = card.questionOverride
        if (override != null) {
            // a paper-only question text is printed as one block in place of the parts, like in the preview
            blocks += PdfBlock.Text(withNumber(override.trim()), PdfTextStyle.BODY)
            blocks += PdfBlock.Text(PaperPreviewRules.cardTotalText(card), PdfTextStyle.BODY)
            if (mode == PdfAnswerMode.SHORT_ANSWERS) answerFor(input.answerOverride ?: input.partAnswers.firstOrNull { it.isNotBlank() })?.let { blocks += it }
        } else {
            val showPartMarks = PaperPreviewRules.showPartMarks(card)
            val overrideAnswer = input.answerOverride?.takeIf { it.isNotBlank() }
            card.parts.forEachIndexed { partIndex, part ->
                val label = PaperPreviewRules.partLabel(part.label)
                val body = listOf(label, part.text.trim()).filter { it.isNotEmpty() }.joinToString(" ")
                val marks = if (showPartMarks) "  [" + PaperPreviewRules.partMarksText(part.marks) + "]" else ""
                blocks += PdfBlock.Text(withNumber(body + marks), PdfTextStyle.BODY)
                if (mode == PdfAnswerMode.SHORT_ANSWERS && overrideAnswer == null) {
                    answerFor(input.partAnswers.getOrNull(partIndex))?.let { blocks += it }
                }
            }
            if (!showPartMarks) blocks += PdfBlock.Text(PaperPreviewRules.cardTotalText(card), PdfTextStyle.BODY)
            if (mode == PdfAnswerMode.SHORT_ANSWERS && overrideAnswer != null) answerFor(overrideAnswer)?.let { blocks += it }
        }

        if (mode == PdfAnswerMode.FULL_SOLUTIONS) {
            val texts = input.solutions.filter { it.text.isNotBlank() }
            if (texts.isNotEmpty() || input.solutionImageIds.isNotEmpty()) {
                blocks += PdfBlock.Text(SOLUTION_WORD, PdfTextStyle.SOLUTION_HEADING)
                texts.forEach { solution ->
                    val label = PaperPreviewRules.partLabel(solution.label)
                    val text = if (label.isEmpty()) solution.text.trim() else "$label ${solution.text.trim()}"
                    blocks += PdfBlock.Text(text, PdfTextStyle.SOLUTION)
                }
                input.solutionImageIds.forEach { blocks += PdfBlock.Image(it) }
            }
        }
        return blocks
    }

    private fun answerFor(answer: String?): PdfBlock? =
        answer?.trim()?.takeIf { it.isNotEmpty() }?.let { PdfBlock.Text(ANSWER_PREFIX + it, PdfTextStyle.ANSWER) }
}
