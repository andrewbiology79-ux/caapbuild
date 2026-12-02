package com.questionbank.app.ui.question

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.max

/**
 * Drawing (pen) in the picture editor. A stroke is kept in the picture's own proportions, so it does not depend on the screen:
 * every point is 0..1 of the (rotated) picture's width / height, and the pen width is a fraction of the picture's longer side.
 * The strokes are drawn on top of the rotated + scan-mode picture, before the crop and the resize.
 */
internal data class InkPoint(val x: Float, val y: Float)

/** One finished (or being drawn) stroke. [erase] = the eraser: it only removes drawing, never the photo. */
internal data class InkStroke(
    val points: List<InkPoint>,
    val color: Int,
    /** Pen width as a fraction of the picture's longer side. */
    val widthFraction: Float,
    val erase: Boolean = false,
)

internal enum class InkTool { BRUSH, ERASER }

/** The colours offered by the pen (ARGB). */
internal val INK_COLORS: List<Int> = listOf(
    0xFFE53935.toInt(), // red
    0xFF000000.toInt(), // black
    0xFF1E63E9.toInt(), // blue
    0xFF2E9E4F.toInt(), // green
    0xFFFFC107.toInt(), // yellow
    0xFFFF7A00.toInt(), // orange
    0xFFFFFFFF.toInt(), // white
)

internal const val INK_MIN_SIZE = 0.002f
internal const val INK_MAX_SIZE = 0.03f
internal const val INK_DEFAULT_SIZE = 0.006f
/** The eraser is this many times wider than the pen setting, so it is easy to hit a line. */
internal const val INK_ERASER_FACTOR = 2.5f

/** The picture was turned 90° clockwise: a point (x, y) moves to (1 - y, x). */
internal fun rotateInkRight(strokes: List<InkStroke>): List<InkStroke> =
    strokes.map { s -> s.copy(points = s.points.map { InkPoint(1f - it.y, it.x) }) }

/** The picture was turned 90° counter-clockwise: a point (x, y) moves to (y, 1 - x). */
internal fun rotateInkLeft(strokes: List<InkStroke>): List<InkStroke> =
    strokes.map { s -> s.copy(points = s.points.map { InkPoint(it.y, 1f - it.x) }) }

/** Pen width in pixels for a picture of [width] x [height]; never thinner than one pixel. */
internal fun inkWidthPx(widthFraction: Float, width: Float, height: Float): Float =
    (widthFraction * max(width, height)).coerceAtLeast(1f)

/** Draws the strokes on a copy of [base] (the original is not touched). With no strokes [base] itself is returned. */
internal fun renderInk(base: Bitmap, strokes: List<InkStroke>): Bitmap {
    if (strokes.isEmpty()) return base
    val w = base.width.toFloat()
    val h = base.height.toFloat()
    // The strokes go on a see-through layer first, so the eraser can clear drawing without cutting a hole in the photo.
    val layer = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(layer)
    for (s in strokes) {
        if (s.points.isEmpty()) continue
        val width = inkWidthPx(s.widthFraction, w, h)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color
            if (s.erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        if (s.points.size == 1) {
            val p = s.points[0]
            canvas.drawCircle(p.x * w, p.y * h, width / 2f, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            val path = AndroidPath()
            path.moveTo(s.points[0].x * w, s.points[0].y * h)
            for (i in 1 until s.points.size) path.lineTo(s.points[i].x * w, s.points[i].y * h)
            canvas.drawPath(path, paint)
        }
    }
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    AndroidCanvas(out).drawBitmap(layer, 0f, 0f, null)
    layer.recycle()
    return out
}

/** Draws the strokes on the live preview (must be inside an offscreen layer so the eraser's Clear only cuts the drawing). */
internal fun DrawScope.drawInkStrokes(strokes: List<InkStroke>, live: InkStroke?) {
    val all = if (live != null) strokes + live else strokes
    for (s in all) {
        if (s.points.isEmpty()) continue
        val width = inkWidthPx(s.widthFraction, size.width, size.height)
        val color = Color(s.color)
        val blend = if (s.erase) BlendMode.Clear else BlendMode.SrcOver
        if (s.points.size == 1) {
            val p = s.points[0]
            drawCircle(color, radius = width / 2f, center = Offset(p.x * size.width, p.y * size.height), blendMode = blend)
        } else {
            val path = Path()
            path.moveTo(s.points[0].x * size.width, s.points[0].y * size.height)
            for (i in 1 until s.points.size) path.lineTo(s.points[i].x * size.width, s.points[i].y * size.height)
            drawPath(
                path, color,
                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                blendMode = blend,
            )
        }
    }
}
