package com.questionbank.app.ui.question

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import io.ratex.RaTeXView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One formula already drawn at the size it has on the screen: [bitmap] is [bitmap].width x [bitmap].height pixels. */
internal class FormulaBitmap(val bitmap: Bitmap)

/**
 * The key of a drawn formula. Everything that changes the picture is in it: the text, the font size, the display mode, the colour, and the
 * screen density and font scale (the view turns the size into pixels with them).
 */
internal fun formulaCacheKey(formula: String, fontSize: Float, displayMode: Boolean, colorArgb: Int, density: Float, fontScale: Float): String =
    "$formula\u0000$fontSize|$displayMode|$colorArgb|$density|$fontScale"

/**
 * Process-wide cache of drawn formulas. A list item that leaves the screen is thrown away by LazyColumn; without this cache every
 * formula was built and drawn again when the item came back (first frame empty, then the text moved when the formula got its size).
 * With it a formula that was drawn once is shown at once, at its final size. Bitmaps are never recycled: Compose may still be drawing them.
 */
internal object FormulaBitmapCache {
    private val cache = object : LruCache<String, FormulaBitmap>(budgetBytes()) {
        override fun sizeOf(key: String, value: FormulaBitmap): Int = value.bitmap.allocationByteCount
    }

    fun get(key: String): FormulaBitmap? = cache.get(key)

    fun put(key: String, value: FormulaBitmap) {
        cache.put(key, value)
    }

    private fun budgetBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 16L).coerceIn(4L * 1024L * 1024L, 24L * 1024L * 1024L).toInt()
}

/**
 * Draws one formula into a bitmap with the same RaTeX view and the same settings the screen uses ([RichLatexText]), so the picture looks
 * as the live view did. The method is the one the PDF export already uses (PdfFormulaRenderer): the view sits in a HorizontalScrollView
 * host, is measured on the main thread, measured again after a short wait while it still has no size, and then drawn into a Canvas.
 * Gives null when the formula cannot be drawn this way; the caller then falls back to the live view.
 */
internal object FormulaBitmapRenderer {
    private const val MAX_SIDE_PX = 4096
    private const val WAIT_STEP_MS = 50L
    private const val MAX_WAIT_STEPS = 12

    suspend fun render(context: Context, latex: String, fontSize: Float, displayMode: Boolean, colorArgb: Int): FormulaBitmap? {
        if (latex.isBlank() || fontSize <= 0f) return null
        return withContext(Dispatchers.Main) {
            try {
                val view = RaTeXView(context)
                view.latex = latex
                view.fontSize = fontSize
                view.displayMode = displayMode
                view.color = colorArgb
                val host = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    isVerticalScrollBarEnabled = false
                    addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                val atMost = View.MeasureSpec.makeMeasureSpec(MAX_SIDE_PX, View.MeasureSpec.AT_MOST)
                var width: Int
                var height: Int
                var waited = 0
                while (true) {
                    host.measure(atMost, atMost)
                    width = view.measuredWidth
                    height = view.measuredHeight
                    if (width <= 0 || height <= 0) {
                        view.measure(atMost, atMost)
                        width = view.measuredWidth
                        height = view.measuredHeight
                    }
                    if (width > 0 && height > 0) break
                    if (waited >= MAX_WAIT_STEPS) return@withContext null
                    waited++
                    delay(WAIT_STEP_MS)
                }
                if (width > MAX_SIDE_PX || height > MAX_SIDE_PX) return@withContext null
                view.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                FormulaBitmap(bitmap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }
}
