package com.questionbank.app.ui.question

/** RaTeXView.fontSize is in dp, whereas Compose TextUnit.sp is a scaled-independent size. */
internal fun formulaFontSizeDp(fontSizeSp: Float, fontScale: Float): Float =
    (fontSizeSp * fontScale).coerceAtLeast(1f)

/** Stable first-frame reservation while an uncached formula is being rendered. */
internal fun estimateFormulaHeightDp(formula: String, fontSizeDp: Float, displayMode: Boolean): Float {
    val complex = listOf("\\frac", "\\dfrac", "\\tfrac", "\\sqrt", "\\sum", "\\int", "\\begin", "\\lim")
        .any(formula::contains)
    val multiplier = when {
        displayMode && complex -> 3.1f
        displayMode -> 2.35f
        complex -> 2.35f
        else -> 1.65f
    }
    return (fontSizeDp * multiplier).coerceIn(fontSizeDp * 1.4f, fontSizeDp * 3.4f)
}

/** Keep one off-screen ARGB_8888 formula bitmap below ~6 MiB, not only below a side-length cap. */
internal const val MAX_FORMULA_BITMAP_SIDE_PX = 4096
internal const val MAX_FORMULA_BITMAP_PIXELS = 1_500_000L

internal fun isFormulaBitmapSizeSafe(width: Int, height: Int): Boolean =
    width in 1..MAX_FORMULA_BITMAP_SIDE_PX &&
        height in 1..MAX_FORMULA_BITMAP_SIDE_PX &&
        width.toLong() * height.toLong() <= MAX_FORMULA_BITMAP_PIXELS

/** Same bounded ratio is used for a stimulus image placeholder and its decoded image. */
internal fun boundedStimulusImageAspectRatio(width: Long, height: Long): Float? {
    if (width <= 0L || height <= 0L) return null
    return (width.toDouble() / height.toDouble()).coerceIn(0.08, 12.0).toFloat()
}
