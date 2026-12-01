package com.questionbank.app.ui.paper

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import io.ratex.RaTeXView

/** One formula ready for the PDF: [bitmap] drawn at [widthPt] x [heightPt] points. */
internal class PdfFormula(val bitmap: Bitmap, val widthPt: Float, val heightPt: Float)

/**
 * Plan 2026-12-01, step H-1: draws a LaTeX formula for the PDF with the same renderer the screens use (RaTeX), so a formula looks
 * in the PDF as it does in the preview.
 *
 * The formula is drawn off screen into a bitmap with [PX_PER_PT] pixels per PDF point (288 dpi) and the bitmap is then placed on the
 * PDF page. This does not depend on how the RaTeX view draws itself, only on the view drawing into an ordinary Canvas. The view is
 * created with a font scale of 1, so the size it takes in the preview (the number is passed through unchanged there, too) is the
 * size in points here: the formula's font size is [fontPt], like the body text next to it.
 *
 * A formula the renderer cannot read gives null; the caller prints the source text in its place.
 */
internal object PdfFormulaRenderer {
    const val PX_PER_PT = 4f

    /** The most pixels a formula bitmap may have in one direction (a runaway formula must not exhaust the memory). */
    private const val MAX_SIDE_PX = 8192

    fun render(
        context: Context,
        latex: String,
        fontPt: Float,
        displayMode: Boolean,
        color: Int = Color.BLACK,
        maxWidthPt: Float? = null,
    ): PdfFormula? {
        if (latex.isBlank() || fontPt <= 0f) return null
        return try {
            val config = Configuration(context.resources.configuration).apply { fontScale = 1f }
            val renderContext = context.createConfigurationContext(config)
            val density = renderContext.resources.displayMetrics.density
            val view = RaTeXView(renderContext)
            view.latex = latex
            // one view unit is `density` pixels; PX_PER_PT pixels make one point
            view.fontSize = fontPt * PX_PER_PT / density
            view.displayMode = displayMode
            view.color = color
            view.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val width = view.measuredWidth
            val height = view.measuredHeight
            if (width <= 0 || height <= 0 || width > MAX_SIDE_PX || height > MAX_SIDE_PX) return null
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
            PdfFormula(bitmap, widthPt, heightPt)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
}
