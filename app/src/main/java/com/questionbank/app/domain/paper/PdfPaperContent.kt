package com.questionbank.app.domain.paper

/** How a block of text is drawn on the PDF page. */
enum class PdfTextStyle {
    TITLE,

    /** The small word under the title of a teacher copy ("উত্তরমালা" / "সমাধান"). */
    TEACHER_TAG,
    BODY,
    BOLD,

    /** "বিষয়: ..." under the title: bold, centred. */
    SUBTITLE,

    /** One header line: the text at the left edge and [PdfBlock.Text.right] at the right edge (time and full marks). */
    HEADER_ROW,

    /** The stimulus: plain text on the page (no box); its [PdfBlock.Text.label] is the question number. */
    STIMULUS,

    /** "উত্তর: ..." of a short answer. */
    ANSWER,

    /** The word "সমাধান" above a solution. */
    SOLUTION_HEADING,

    /** The solution text. */
    SOLUTION,

    /** The note (দ্রষ্টব্য) line: upright (Bengali has no real italic), centred. */
    NOTE,

    /** "— সমাপ্ত —" after the last question: centred. */
    END_MARK,
}

/**
 * One block of the PDF: a text (may hold $formulas$), a picture of the paper (by its paper_image_id) or a horizontal rule.
 *
 * A text may have a [Text.label] (bold, printed at the left edge of the first line; the following lines hang under the text, not
 * under the label: "১।", "ক)" or "২। ক)") and a [Text.right] (bold, printed at the right edge of the first line: the marks of a
 * part, or the full marks in the header row). Both are kept out of [Text.text] so the writer can place them.
 */
sealed interface PdfBlock {
    data class Text(val text: String, val style: PdfTextStyle, val label: String = "", val right: String = "") : PdfBlock
    /** [label] is the question number when the picture opens the question (a picture above the stimulus); empty otherwise. */
    data class Image(val imageId: String, val label: String = "") : PdfBlock

    /** A full-width line; [heavy] is the thick one under the header. */
    data class Rule(val heavy: Boolean) : PdfBlock
}

/** A solution text of a card: [label] is the part (ক, খ ...) or empty for a solution of the whole question. */
data class PdfSolutionText(val label: String, val text: String)

/**
 * One card (a full CQ) with everything a PDF of any mode may print. [partAnswers] has one entry per part of [card] (empty =
 * that part has no short answer); [answerOverride] is a paper-only short answer for the whole question and replaces the part answers.
 */
data class PdfCardInput(
    val card: PreviewCard,
    /** Stimulus pictures placed BELOW the stimulus text (placement STIMULUS_BOTTOM; also any picture without a top placement). */
    val stimulusImageIds: List<String>,
    val partAnswers: List<String>,
    val answerOverride: String?,
    val solutions: List<PdfSolutionText>,
    val solutionImageIds: List<String>,
    /** Stimulus pictures placed ABOVE the stimulus text (placement STIMULUS_TOP). The question number is printed with the first one. */
    val stimulusTopImageIds: List<String> = emptyList(),
)

/** A whole paper as the PDF reads it. */
data class PdfPaperInput(
    val header: PreviewHeader,
    val shortName: String,
    val categoryName: String,
    val cards: List<PdfCardInput>,
)

/** What the PDF prints: the paper's top block (full width), then one block list per question and the footer (both flow in two columns, see [PdfColumnPagination]). */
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
    const val SUBJECT_WORD = "বিষয়"

    fun build(input: PdfPaperInput, mode: PdfAnswerMode): PdfContent {
        val top = ArrayList<PdfBlock>()
        val header = input.header
        top += PdfBlock.Text(PaperPreviewRules.titleText(header), PdfTextStyle.TITLE)
        if (mode.fileSuffix.isNotEmpty()) top += PdfBlock.Text(mode.fileSuffix, PdfTextStyle.TEACHER_TAG)
        val subject = header.subjectLine.trim()
        if (subject.isNotEmpty()) {
            top += PdfBlock.Text(if (subject.startsWith(SUBJECT_WORD)) subject else "$SUBJECT_WORD: $subject", PdfTextStyle.SUBTITLE)
        }
        val duration = PaperPreviewRules.durationLine(header)
        val fullMarks = PaperPreviewRules.fullMarksLine(header)
        if (duration.isNotEmpty() || fullMarks.isNotEmpty()) top += PdfBlock.Text(duration, PdfTextStyle.HEADER_ROW, right = fullMarks)
        val note = PaperPreviewRules.noteLine(header)
        if (note.isNotEmpty()) top += PdfBlock.Text(note, PdfTextStyle.NOTE)
        top += PdfBlock.Rule(heavy = true)

        val questions = input.cards.mapIndexed { index, card -> questionBlocks(index, card, mode) }
        val footer = footerBlocks(input.cards)
        return PdfContent(top, questions, footer)
    }

    /** The paper ends with "— সমাপ্ত —" only; the total of the question marks is not printed (the header has the full marks). */
    private fun footerBlocks(cards: List<PdfCardInput>): List<PdfBlock> =
        if (cards.isEmpty()) emptyList() else listOf(PdfBlock.Text(PdfLayoutRules.END_TEXT, PdfTextStyle.END_MARK))

    /** "ক." for a labelled part (the sample paper's form; the preview keeps "ক)"), empty for a part without a label. */
    private fun pdfPartLabel(label: String): String = label.trim().let { if (it.isEmpty()) "" else "$it." }

    private fun questionBlocks(index: Int, input: PdfCardInput, mode: PdfAnswerMode): List<PdfBlock> {
        val card = input.card
        val number = PaperPreviewRules.numberLabel(index)
        val blocks = ArrayList<PdfBlock>()
        var numberUsed = false

        /** The label of the next block: the question number goes in front of the first block only. */
        fun labelWith(partLabel: String): String {
            if (numberUsed) return partLabel
            numberUsed = true
            return listOf(number, partLabel).filter { it.isNotEmpty() }.joinToString(" ")
        }

        // pictures above the stimulus come first and the question number goes with the first of them (not with the text)
        input.stimulusTopImageIds.forEach { blocks += PdfBlock.Image(it, label = labelWith("")) }
        if (card.stimulus.isNotBlank()) {
            blocks += PdfBlock.Text(card.stimulus.trim(), PdfTextStyle.STIMULUS, label = labelWith(""))
        }
        input.stimulusImageIds.forEach { blocks += PdfBlock.Image(it) }

        val override = card.questionOverride
        if (override != null) {
            // a paper-only question text is printed as one block in place of the parts, like in the preview
            blocks += PdfBlock.Text(override.trim(), PdfTextStyle.BODY, label = labelWith(""))
            blocks += PdfBlock.Text(PaperPreviewRules.cardTotalText(card), PdfTextStyle.BODY)
            if (mode == PdfAnswerMode.SHORT_ANSWERS) answerFor(input.answerOverride ?: input.partAnswers.firstOrNull { it.isNotBlank() })?.let { blocks += it }
        } else {
            val showPartMarks = PaperPreviewRules.showPartMarks(card)
            val overrideAnswer = input.answerOverride?.takeIf { it.isNotBlank() }
            card.parts.forEachIndexed { partIndex, part ->
                val marks = if (showPartMarks) PaperPreviewRules.partMarksText(part.marks) else ""
                blocks += PdfBlock.Text(
                    part.text.trim(),
                    PdfTextStyle.BODY,
                    label = labelWith(pdfPartLabel(part.label)),
                    right = marks,
                )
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
                    blocks += PdfBlock.Text(solution.text.trim(), PdfTextStyle.SOLUTION, label = pdfPartLabel(solution.label))
                }
                input.solutionImageIds.forEach { blocks += PdfBlock.Image(it) }
            }
        }
        return blocks
    }

    private fun answerFor(answer: String?): PdfBlock? =
        answer?.trim()?.takeIf { it.isNotEmpty() }?.let { PdfBlock.Text(ANSWER_PREFIX + it, PdfTextStyle.ANSWER) }
}
