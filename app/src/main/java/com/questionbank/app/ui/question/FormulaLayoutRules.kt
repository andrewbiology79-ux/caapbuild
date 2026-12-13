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

/** The real size, in pixels, of a formula that was drawn once (what its bitmap measured). */
internal data class FormulaSizePx(val width: Int, val height: Int)

/** What to reserve in the layout while a formula bitmap is not on the screen yet. [widthDp] null = the caller's modifier decides the width. */
internal class FormulaPlaceholder(val widthDp: Float?, val heightDp: Float, val exact: Boolean)

/**
 * A rough width for an inline formula that has never been drawn: visible glyphs x about 0.55 of the font size. Layout commands that draw
 * nothing by themselves are not counted; other commands (\alpha, \times ...) count as one glyph. It is only a first-frame guess, so the
 * line does not start with a zero-width hole; the exact size is used once the formula has been drawn.
 */
internal fun estimateFormulaWidthDp(formula: String, fontSizeDp: Float): Float {
    val silent = Regex("\\\\(left|right|frac|dfrac|tfrac|sqrt|text|mathrm|mathbf|begin|end|displaystyle|quad|qquad)(?![A-Za-z])")
    var rest = formula.replace(silent, "")
    rest = rest.replace(Regex("\\\\[A-Za-z]+"), "x")
    rest = rest.replace(Regex("[\\s{}^_&$]|\\\\[,;:! ]|\\\\\\\\"), "")
    val glyphs = rest.length.coerceAtLeast(1)
    return (glyphs * 0.55f * fontSizeDp).coerceIn(fontSizeDp * 0.6f, fontSizeDp * 30f)
}

/**
 * First-frame size of an undrawn formula. If its real size is known ([knownWidthPx]/[knownHeightPx], recorded when it was drawn before)
 * the reservation is exact, so nothing moves when the picture arrives. A display formula never gets a width: it fills the line.
 */
internal fun formulaPlaceholder(
    knownWidthPx: Int?,
    knownHeightPx: Int?,
    density: Float,
    formula: String,
    fontSizeDp: Float,
    displayMode: Boolean,
): FormulaPlaceholder {
    val exact = knownWidthPx != null && knownHeightPx != null && knownWidthPx > 0 && knownHeightPx > 0 && density > 0f
    return if (exact) {
        FormulaPlaceholder(
            widthDp = if (displayMode) null else knownWidthPx!! / density,
            heightDp = knownHeightPx!! / density,
            exact = true,
        )
    } else {
        FormulaPlaceholder(
            widthDp = if (displayMode) null else estimateFormulaWidthDp(formula, fontSizeDp),
            heightDp = estimateFormulaHeightDp(formula, fontSizeDp, displayMode),
            exact = false,
        )
    }
}

/**
 * The ratio of the frame that holds a stimulus image. The stored width/height (what the placeholder uses) wins, so the loading frame and
 * the finished picture have exactly the same height. The decoded bitmap's ratio is used only when the stored size is missing, or differs
 * from it by more than [STIMULUS_RATIO_TOLERANCE] (stale metadata: then a wrong frame would shrink the picture).
 */
internal const val STIMULUS_RATIO_TOLERANCE = 0.05f

internal fun stimulusImageFrameRatio(storedWidth: Long, storedHeight: Long, decodedWidth: Long, decodedHeight: Long): Float? {
    val stored = boundedStimulusImageAspectRatio(storedWidth, storedHeight)
    val decoded = boundedStimulusImageAspectRatio(decodedWidth, decodedHeight)
    if (stored == null) return decoded
    if (decoded == null) return stored
    return if (kotlin.math.abs(stored / decoded - 1f) <= STIMULUS_RATIO_TOLERANCE) stored else decoded
}
