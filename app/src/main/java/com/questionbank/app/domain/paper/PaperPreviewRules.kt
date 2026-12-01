package com.questionbank.app.domain.paper

/** One part (ক/খ/গ/ঘ) of a card as the A4 preview prints it. [label] is empty for a part without a label. */
data class PreviewPart(val label: String, val text: String, val marks: Double)

/** The paper's details printed at the top of the sheet. [declaredTotal] null = no full marks declared (nothing is printed for it). */
data class PreviewHeader(
    val title: String,
    val subjectLine: String,
    val durationText: String,
    val noteText: String,
    val declaredTotal: Double?,
)

/**
 * One question (a full CQ) as the preview prints it. [stimulus] and [parts] are what the paper holds now: a saved paper-only
 * edit already replaced the snapshot's text. [questionOverride] (a paper-only edit of the whole question text) is printed in
 * place of the parts. [marks] = the marks counted for the card (own edit, else the card's marks).
 */
data class PreviewCard(
    val itemId: String,
    val stimulus: String,
    val parts: List<PreviewPart>,
    val questionOverride: String?,
    val marks: Double,
)

/**
 * Plan 2026-12-01, step G: the pure rules of the A4-style preview of one question paper. No Android classes, so a JVM test
 * covers it. The preview only READS the paper; it writes nothing. Real page breaks come with the PDF (step H), because the
 * page size must be the same for both.
 */
object PaperPreviewRules {
    /** Text size steps in percent. The preview always starts at [DEFAULT_ZOOM] (the choice is not remembered). */
    val ZOOM_STEPS: List<Int> = listOf(80, 90, 100, 115, 130, 150, 175)
    const val DEFAULT_ZOOM = 100

    /** Base text size of the sheet at 100 %. */
    const val BASE_FONT_SP = 13f

    /** The step in [ZOOM_STEPS] nearest to [percent] (a value outside the list is pulled in). */
    fun snap(percent: Int): Int = ZOOM_STEPS.minByOrNull { kotlin.math.abs(it - percent) } ?: DEFAULT_ZOOM

    fun zoomIn(percent: Int): Int {
        val current = snap(percent)
        return ZOOM_STEPS.firstOrNull { it > current } ?: current
    }

    fun zoomOut(percent: Int): Int {
        val current = snap(percent)
        return ZOOM_STEPS.lastOrNull { it < current } ?: current
    }

    fun canZoomIn(percent: Int): Boolean = zoomIn(percent) != snap(percent)

    fun canZoomOut(percent: Int): Boolean = zoomOut(percent) != snap(percent)

    fun zoomLabel(percent: Int): String = PaperEditor.bn(snap(percent).toDouble()) + "%"

    /** Text size in sp for a zoom [percent]; [base] is the size at 100 %. */
    fun fontSizeSp(percent: Int, base: Float = BASE_FONT_SP): Float = base * snap(percent) / 100f

    /** The number printed before a question: Bengali digits and the Bengali full stop ("১।"). [index] starts at 0. */
    fun numberLabel(index: Int): String = PaperEditor.bn((index + 1).toDouble()) + "।"

    /** "ক)" for a labelled part, empty for a part without a label. */
    fun partLabel(label: String): String = label.trim().let { if (it.isEmpty()) "" else "$it)" }

    fun partMarksText(marks: Double): String = PaperEditor.bn(marks)

    /**
     * True when each part's own marks can be printed beside it: the parts add up to the card's marks (a difference up to 0.01 is
     * the same number). When the card's marks were changed in the editor so they no longer match the parts, the part marks would
     * be wrong, so only the card's total is printed (see [cardTotalText]). A paper-only question text has no parts at all.
     */
    fun showPartMarks(card: PreviewCard): Boolean {
        if (card.questionOverride != null || card.parts.isEmpty()) return false
        return kotlin.math.abs(card.parts.sumOf { it.marks } - card.marks) <= 0.01
    }

    /** "মোট নম্বর: ১০" under a question whose part marks are not printed. */
    fun cardTotalText(card: PreviewCard): String = "মোট নম্বর: " + PaperEditor.bn(card.marks)

    /** The sum of the cards' marks. */
    fun totalMarks(cards: List<PreviewCard>): Double = cards.sumOf { it.marks }

    /** The title line of the sheet; a blank title falls back to the screen's default. */
    fun titleText(header: PreviewHeader): String = header.title.trim().ifEmpty { PaperEditorTexts.SCREEN_TITLE_FALLBACK }

    /** "সময়: ২ ঘণ্টা ৩০ মিনিট", or empty when no time is set. */
    fun durationLine(header: PreviewHeader): String =
        header.durationText.trim().let { if (it.isEmpty()) "" else "সময়: $it" }

    /** "পূর্ণমান: ৫০", or empty when no total is declared. */
    fun fullMarksLine(header: PreviewHeader): String =
        header.declaredTotal?.let { "পূর্ণমান: " + PaperEditor.bn(it) } ?: ""

    /** The note (দ্রষ্টব্য) line, or empty when there is none. */
    fun noteLine(header: PreviewHeader): String = header.noteText.trim()

    /** The footer of the sheet: the total of the question marks. Empty for a paper without questions. */
    fun footerText(cards: List<PreviewCard>): String =
        if (cards.isEmpty()) "" else "প্রশ্নগুলোর মোট নম্বর: " + PaperEditor.bn(totalMarks(cards))
}

/** The preview screen's Bengali texts. */
object PaperPreviewTexts {
    const val BTN_EDIT = "সম্পাদনা"
    const val BTN_DELETE = "মুছুন"
    const val BTN_PDF = "PDF"
    const val ZOOM_SMALLER = "লেখা ছোট করো"
    const val ZOOM_LARGER = "লেখা বড় করো"
    const val NOT_FOUND = "প্রশ্নপত্রটি পাওয়া যায়নি"
    const val EMPTY = "এই প্রশ্নপত্রে এখনো কোনো প্রশ্ন নেই"
    const val UNREADABLE = "এই প্রশ্নের লেখা পড়া যায়নি"
    const val DELETE_TITLE = "প্রশ্নপত্র মুছবেন?"
    const val DELETE_BODY = "এই প্রশ্নপত্র ও এর সব প্রশ্ন মুছে যাবে। প্রশ্নব্যাংকের মূল প্রশ্ন মুছবে না।"
    const val DELETE_CONFIRM = "মুছুন"
    const val CANCEL = "বাতিল"
    const val DELETED = "প্রশ্নপত্র মুছে ফেলা হয়েছে"
    const val PDF_SOON = "PDF সেভ পরের ধাপে চালু হবে"

    fun deleteFailed(reason: String?): String =
        if (reason.isNullOrBlank()) "প্রশ্নপত্র মোছা যায়নি" else "প্রশ্নপত্র মোছা যায়নি: $reason"

    fun loadFailed(reason: String?): String =
        if (reason.isNullOrBlank()) "প্রশ্নপত্র খোলা যায়নি" else "প্রশ্নপত্র খোলা যায়নি: $reason"
}
