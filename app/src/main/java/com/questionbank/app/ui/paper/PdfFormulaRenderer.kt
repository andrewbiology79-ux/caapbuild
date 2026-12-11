package com.questionbank.app.ui.paper

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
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

    /** What the RaTeX view class offers (own methods and fields), for the failure reason: the library cannot be read here. */
    private fun describeView(view: View): String = try {
        val c = view.javaClass
        val methods = c.declaredMethods.map { it.name }.distinct().sorted().joinToString(",")
        val fields = c.declaredFields.map { it.name }.distinct().sorted().joinToString(",")
        "${c.name} super=${c.superclass?.name} methods=[$methods] fields=[$fields]"
    } catch (e: Exception) {
        "unknown ($e)"
    }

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
                // The screens put the view into a HorizontalScrollView with wrap-content (RichLatexText). The same host is used here,
                // because measuring the bare view with "unspecified" sizes gave 0 x 0 (CI 2 of step H-1a).
                val host = HorizontalScrollView(renderContext).apply {
                    isHorizontalScrollBarEnabled = false
                    isVerticalScrollBarEnabled = false
                    addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                val tries = StringBuilder()
                var width = 0
                var height = 0
                var waited = 0
                while (true) {
                    host.measure(
                        View.MeasureSpec.makeMeasureSpec(MAX_SIDE_PX, View.MeasureSpec.AT_MOST),
                        View.MeasureSpec.makeMeasureSpec(MAX_SIDE_PX, View.MeasureSpec.AT_MOST),
                    )
                    width = view.measuredWidth
                    height = view.measuredHeight
                    if (width <= 0 || height <= 0) {
                        // second way: the bare view with "at most" sizes
                        view.measure(
                            View.MeasureSpec.makeMeasureSpec(MAX_SIDE_PX, View.MeasureSpec.AT_MOST),
                            View.MeasureSpec.makeMeasureSpec(MAX_SIDE_PX, View.MeasureSpec.AT_MOST),
                        )
                        if (waited == 0) tries.append("host ${host.measuredWidth}x${host.measuredHeight}, bare at-most ${view.measuredWidth}x${view.measuredHeight}; ")
                        width = view.measuredWidth
                        height = view.measuredHeight
                    }
                    if (width > 0 && height > 0) break
                    if (waited >= MAX_WAIT_STEPS) {
                        return@withContext PdfFormulaOutcome(
                            null,
                            "the view stayed ${width}x$height px after ${waited * WAIT_STEP_MS} ms; $tries" +
                                "attached=${view.isAttachedToWindow}; class=${describeView(view)}",
                        )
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
