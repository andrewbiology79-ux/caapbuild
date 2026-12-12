package com.questionbank.app.ui.question

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** One formula found in a card's text, with the mode it will be drawn in. */
internal data class FormulaSpec(val latex: String, val displayMode: Boolean)

/** The formulas [RichLatexText] will draw for [text], in the same split and modes (inline / display) it uses. */
internal fun formulaSpecsOf(text: String): List<FormulaSpec> {
    if (text.isBlank() || !text.contains('$')) return emptyList()
    val out = ArrayList<FormulaSpec>()
    buildRenderRuns(tokenizeLatexText(text)).forEach { run ->
        when (run) {
            is LatexRenderRun.Block -> out += FormulaSpec(run.formula, true)
            is LatexRenderRun.Inline -> run.lines.forEach { line ->
                line.forEach { if (it.math) out += FormulaSpec(it.content, false) }
            }
        }
    }
    return out
}

/**
 * Draws the formulas of the cards just below the screen before they are scrolled to, into [FormulaBitmapCache] (and their sizes into
 * [FormulaSizeIndex]), so the card is complete in its first frame. The keys are built exactly as [RichLatexText] builds them.
 *
 * A drawing that has started is never cancelled halfway: a visible card may be waiting for the same drawing, and a cancelled one would
 * send it to the slower live view. Cancellation takes effect between two formulas.
 */
internal suspend fun prefetchFormulas(
    context: Context,
    texts: List<String>,
    fontSizeSp: Float,
    colorArgb: Int,
    density: Float,
    fontScale: Float,
    isScrolling: () -> Boolean = { false },
) {
    val fontSizeDp = formulaFontSizeDp(fontSizeSp, fontScale)
    // splitting the texts is plain CPU work: keep it off the main thread
    val specs = withContext(Dispatchers.Default) { texts.flatMap { formulaSpecsOf(it) } }
    for (spec in specs) {
        currentCoroutineContext().ensureActive()
        // a drawing runs on the main thread, so never start one while the finger or a fling is moving the list
        while (isScrolling()) delay(100)
        val key = formulaCacheKey(spec.latex, fontSizeDp, spec.displayMode, colorArgb, density, fontScale)
        if (FormulaBitmapCache.get(key) != null) continue
        val sizeKey = formulaSizeKey(spec.latex, fontSizeDp, spec.displayMode, density, fontScale)
        withContext(NonCancellable) {
            FormulaBitmapRenderer.render(context, spec.latex, fontSizeDp, spec.displayMode, colorArgb, key, sizeKey)
        }
        // a few frames of room between two drawings
        delay(PREFETCH_GAP_MS)
    }
}

private const val PREFETCH_GAP_MS = 48L
