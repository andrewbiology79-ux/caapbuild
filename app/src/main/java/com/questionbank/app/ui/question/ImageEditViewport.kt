package com.questionbank.app.ui.question

import android.graphics.Bitmap
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/** What a single finger does on the picture: move / zoom it, draw on it, or pick a colour from it. Two fingers always zoom and move. */
internal enum class PointerRole { MOVE, DRAW, PICK }

/** What the picture needs to let a finger draw: the strokes to show, and what to do when a stroke starts, moves, ends or is cancelled. */
internal class InkInput(
    val strokes: List<InkStroke>,
    val live: InkStroke?,
    val onStart: (InkPoint) -> Unit,
    val onMove: (InkPoint) -> Unit,
    val onEnd: () -> Unit,
    val onCancel: () -> Unit,
)

/** The picture's rectangle inside the window for the given zoom / move (window pixels). */
private fun pictureRect(width: Float, height: Float, aspect: Float, t: ViewTransform): RectF {
    val fit = fitSize(width, height, aspect)
    val w = fit.width * t.zoom
    val h = fit.height * t.zoom
    val left = width / 2f + t.panX - w / 2f
    val top = height / 2f + t.panY - h / 2f
    return RectF(left, top, left + w, top + h)
}

/**
 * The fixed picture window of the editor: the (rotated + filtered) picture, the drawing on top, and the crop shading,
 * all drawn with the same zoom and move. The picture bitmap is drawn at its full size, so zooming in shows real pixels.
 * One finger draws / picks / moves according to [role]; two fingers always pinch-zoom and move.
 */
@Composable
internal fun EditViewport(
    base: Bitmap,
    top: Float,
    bottom: Float,
    left: Float,
    right: Float,
    transform: ViewTransform,
    role: PointerRole,
    ink: InkInput,
    onViewSize: (Float, Float) -> Unit,
    onTransform: (zoomFactor: Float, focusX: Float, focusY: Float, panDx: Float, panDy: Float) -> Unit,
    onPick: (InkPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val aspect = base.width.toFloat() / base.height.toFloat().coerceAtLeast(1f)
    val roleNow by rememberUpdatedState(role)
    val inkNow by rememberUpdatedState(ink)
    val transformNow by rememberUpdatedState(transform)
    val aspectNow by rememberUpdatedState(aspect)
    val onTransformNow by rememberUpdatedState(onTransform)
    val onPickNow by rememberUpdatedState(onPick)
    val paint = remember { AndroidPaint().apply { isAntiAlias = true } }
    var viewReady by remember { mutableStateOf(false) }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { onViewSize(it.width.toFloat(), it.height.toFloat()); viewReady = true }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val viewW = size.width.toFloat()
                    val viewH = size.height.toFloat()
                    fun norm(x: Float, y: Float): InkPoint =
                        viewToPicture(x, y, transformNow, viewW, viewH, fitSize(viewW, viewH, aspectNow))
                    val role0 = roleNow
                    var transforming = role0 == PointerRole.MOVE
                    var acting = false
                    var lastPick: InkPoint? = null
                    if (!transforming) {
                        acting = true
                        val p = norm(down.position.x, down.position.y)
                        if (role0 == PointerRole.DRAW) inkNow.onStart(p) else lastPick = p
                    }
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (acting && pressedCount >= 2) {
                            // A second finger: this is a zoom / move, not a stroke. The half-drawn stroke is dropped.
                            if (role0 == PointerRole.DRAW) inkNow.onCancel()
                            acting = false
                            lastPick = null
                            transforming = true
                        }
                        if (transforming) {
                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (centroid != Offset.Unspecified && (zoomChange != 1f || pan != Offset.Zero)) {
                                onTransformNow(zoomChange, centroid.x - viewW / 2f, centroid.y - viewH / 2f, pan.x, pan.y)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (acting) {
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                            if (change.positionChanged()) {
                                val p = norm(change.position.x, change.position.y)
                                if (role0 == PointerRole.DRAW) inkNow.onMove(p) else lastPick = p
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (acting) {
                        if (role0 == PointerRole.DRAW) inkNow.onEnd() else lastPick?.let { onPickNow(it) }
                    }
                }
            },
    ) {
        if (viewReady) {
            // 1. the picture
            Canvas(Modifier.fillMaxSize()) {
                val r = pictureRect(size.width, size.height, aspect, transform)
                // Zoomed far in, show crisp pixels (so a colour can be picked exactly); otherwise smooth.
                paint.isFilterBitmap = r.width() < base.width * 3f
                drawIntoCanvas { it.nativeCanvas.drawBitmap(base, null, r, paint) }
            }
            // 2. the drawing, in its own layer so the eraser only cuts the drawing and not the picture below
            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                val r = pictureRect(size.width, size.height, aspect, transform)
                drawInkStrokesIn(ink.strokes, ink.live, r.left, r.top, r.width(), r.height())
            }
            // 3. the crop shading: the part that will be cut off is dark, the part that stays has a frame
            Canvas(Modifier.fillMaxSize()) {
                drawCropShade(pictureRect(size.width, size.height, aspect, transform), top, bottom, left, right, accent)
            }
        }
    }
}

private fun DrawScope.drawCropShade(r: RectF, top: Float, bottom: Float, left: Float, right: Float, accent: Color) {
    val w = r.width()
    val h = r.height()
    val x0 = r.left + (w * left / 100f).coerceIn(0f, w)
    val x1 = (r.left + w * (1f - right / 100f)).coerceIn(x0, r.right)
    val y0 = r.top + (h * top / 100f).coerceIn(0f, h)
    val y1 = (r.top + h * (1f - bottom / 100f)).coerceIn(y0, r.bottom)
    val shade = Color.Black.copy(alpha = 0.55f)
    drawRect(shade, Offset(r.left, r.top), Size(w, y0 - r.top))
    drawRect(shade, Offset(r.left, y1), Size(w, r.bottom - y1))
    drawRect(shade, Offset(r.left, y0), Size(x0 - r.left, y1 - y0))
    drawRect(shade, Offset(x1, y0), Size(r.right - x1, y1 - y0))
    drawRect(accent, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(width = 2.dp.toPx()))
}
