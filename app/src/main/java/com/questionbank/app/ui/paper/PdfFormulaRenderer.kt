package com.questionbank.app.ui.paper

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import io.ratex.RaTeXView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One formula ready for the PDF: [bitmap] drawn at [widthPt] x [heightPt] points. */
internal class PdfFormula(val bitmap: Bitmap, val widthPt: Float, val heightPt: Float)

/** The result of [PdfFormulaRenderer.renderDetailed]: the formula, or null with the [reason] it could not be drawn. */
internal class PdfFormulaOutcome(val formula: PdfFormula?, val reason: String?)

/**
 * Plan 2026-12-01, step H-1: draws a LaTeX formula for the PDF with the same renderer the screens use (RaTeX), so a formula looks
 * in the PDF as it does in the preview.
 *
 * The formula is drawn off screen into a bitmap with [PX_PER_PT] pixels per PDF point (288 dpi) and the bitmap is then placed on the
 * PDF page. This does not depend on how the RaTeX view draws itself, only on the view drawing into an ordinary Canvas. The view is
 * created with a font scale of 1, so the size it takes in the preview (the number is passed through unchanged there, too) is the
 * size in points here: the formula's font size is [fontPt], like the body text next to it.
 *
 * The first test run (H-1a, CI 1) showed that the view gave no size when it was created on a background thread without waiting.
 * So the view is now created and measured on the MAIN thread (like on the screen), and when its size is still 0 the renderer waits
 * a little and measures again (a view may finish its formula a moment after the text is set). This is why [render] is a suspend
 * function. A formula the renderer cannot read gives null; the caller prints the source text in its place. [renderDetailed] also
 * says why, which the tests and the log use.
 */
internal object PdfFormulaRenderer {
    const val PX_PER_PT = 4f

    /** The most pixels a formula bitmap may have in one direction (a runaway formula must not exhaust the memory). */
    private const val MAX_SIDE_PX = 8192

    private const val WAIT_STEP_MS = 50L
    private const val MAX_WAIT_STEPS = 12

    suspend fun render(
        context: Context,
        latex: String,
        fontPt: Float,
        displayMode: Boolean,
        color: Int = Color.BLACK,
        maxWidthPt: Float? = null,
    ): PdfFormula? = renderDetailed(context, latex, fontPt, displayMode, color, maxWidthPt).formula

    suspend fun renderDetailed(
        context: Context,
        latex: String,
        fontPt: Float,
        displayMode: Boolean,
        color: Int = Color.BLACK,
        maxWidthPt: Float? = null,
    ): PdfFormulaOutcome {
        if (latex.isBlank()) return PdfFormulaOutcome(null, "empty formula")
        if (fontPt <= 0f) return PdfFormulaOutcome(null, "font size must be positive")
        return withContext(Dispatchers.Main) {
            try {
                val config = Configuration(context.resources.configuration).apply { fontScale = 1f }
                val renderContext = context.createConfigurationContext(config)
                val density = renderContext.resources.displayMetrics.density
                val view = RaTeXView(renderContext)
                view.latex = latex
                // one view unit is `density` pixels; PX_PER_PT pixels make one point
                view.fontSize = fontPt * PX_PER_PT / density
                view.displayMode = displayMode
                view.color = color
                var width = 0
                var height = 0
                var waited = 0
                while (true) {
                    view.measure(
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    )
                    width = view.measuredWidth
                    height = view.measuredHeight
                    if (width > 0 && height > 0) break
                    if (waited >= MAX_WAIT_STEPS) {
                        return@withContext PdfFormulaOutcome(null, "the view stayed ${width}x$height px after ${waited * WAIT_STEP_MS} ms")
                    }
                    waited++
                    delay(WAIT_STEP_MS)
                }
                if (width > MAX_SIDE_PX || height > MAX_SIDE_PX) {
                    return@withContext PdfFormulaOutcome(null, "the formula is too big: ${width}x$height px")
                }
                view.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                var widthPt = width / PX_PER_PT
                var heightPt = height / PX_PER_PT
                if (maxWidthPt != null && maxWidthPt > 0f && widthPt > maxWidthPt) {
                    // a printed page cannot scroll sideways: a too wide formula is made smaller to fit
                    val factor = maxWidthPt / widthPt
                    widthPt *= factor
                    heightPt *= factor
                }
                PdfFormulaOutcome(PdfFormula(bitmap, widthPt, heightPt), null)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                PdfFormulaOutcome(null, e.toString())
            } catch (e: LinkageError) {
                PdfFormulaOutcome(null, e.toString())
            }
        }
    }
}
