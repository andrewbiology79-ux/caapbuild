package com.questionbank.app.domain.paper

/**
 * Plan 2026-12-01, step H-1: the fixed numbers of the PDF page and the text sizes that follow the preview's zoom steps
 * ([PaperPreviewRules.ZOOM_STEPS]). Pure Kotlin. Sizes are in PDF points (1/72 inch); the page is A4.
 */
object PdfLayoutRules {
    const val PAGE_WIDTH_PT = 595
    const val PAGE_HEIGHT_PT = 842
    const val MARGIN_PT = 42f

    /** Text size at 100 %; the zoom steps scale it like the preview does. */
    const val BASE_FONT_PT = 12f

    /** Line height as a multiple of the font size (Bengali needs room for the matras above and below the line). */
    const val LINE_SPACING = 1.4f

    const val CONTENT_WIDTH_PT = PAGE_WIDTH_PT - 2 * MARGIN_PT
    const val CONTENT_HEIGHT_PT = PAGE_HEIGHT_PT - 2 * MARGIN_PT

    /** The body text size for a zoom [percent]; a value outside the steps is pulled to the nearest step. */
    fun fontPt(percent: Int): Float = BASE_FONT_PT * PaperPreviewRules.snap(percent) / 100f

    fun lineHeightPt(fontPt: Float): Float = fontPt * LINE_SPACING

    /** The paper title is bigger than the body text. */
    fun titleFontPt(percent: Int): Float = fontPt(percent) * 1.5f

    /** Space between two paragraphs of one question. */
    fun paragraphGapPt(percent: Int): Float = fontPt(percent) * 0.5f

    /** Space between two questions. */
    fun questionGapPt(percent: Int): Float = fontPt(percent) * 1.1f
}
