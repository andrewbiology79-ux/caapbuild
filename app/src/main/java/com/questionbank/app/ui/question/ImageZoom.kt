package com.questionbank.app.ui.question

import kotlin.math.max
import kotlin.math.min

/**
 * Zoom and move of the picture inside the picture editor's fixed window (pure maths, no Android classes).
 *
 * The window ("viewport") shows the whole picture fitted inside it at zoom 1. [ViewTransform.zoom] enlarges the picture around the
 * window's centre and [ViewTransform.panX] / [ViewTransform.panY] move it (in window pixels). The real picture is never changed:
 * zoom is only how it is shown, so the saved picture keeps its full quality.
 */
internal const val ZOOM_MIN = 1f
internal const val ZOOM_MAX = 40f

/** One tap on the zoom in / zoom out button. */
internal const val ZOOM_TAP_FACTOR = 1.5f

/** Each repeat while the zoom button is held down. */
internal const val ZOOM_HOLD_FACTOR = 1.06f

internal data class ViewTransform(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f)

/** The size, in window pixels, of the picture at zoom 1. */
internal data class FitSize(val width: Float, val height: Float)

/** The biggest size with the picture's shape ([aspect] = width / height) that fits inside a window of [viewW] x [viewH]. */
internal fun fitSize(viewW: Float, viewH: Float, aspect: Float): FitSize {
    if (viewW <= 0f || viewH <= 0f || aspect <= 0f) return FitSize(0f, 0f)
    val w = min(viewW, viewH * aspect)
    return FitSize(w, w / aspect)
}

internal fun clampZoom(zoom: Float): Float = zoom.coerceIn(ZOOM_MIN, ZOOM_MAX)

/** How far (in window pixels) the picture may be moved from the centre along one axis. At zoom 1 it cannot move at all. */
internal fun panLimit(zoom: Float, picture: Float, view: Float): Float {
    if (zoom <= ZOOM_MIN + 0.0001f) return 0f
    return max(0f, (zoom * picture - view) / 2f) + view * 0.15f
}

/**
 * Applies a pinch / button zoom of [zoomFactor] around the point ([focusX], [focusY]) (measured from the window's centre),
 * then moves the picture by ([panDx], [panDy]). The picture point under the focus stays under it.
 */
internal fun transformView(
    t: ViewTransform,
    zoomFactor: Float,
    focusX: Float,
    focusY: Float,
    panDx: Float,
    panDy: Float,
    viewW: Float,
    viewH: Float,
    pic: FitSize,
): ViewTransform {
    val newZoom = clampZoom(t.zoom * zoomFactor)
    val k = newZoom / t.zoom
    val px = focusX - k * (focusX - t.panX) + panDx
    val py = focusY - k * (focusY - t.panY) + panDy
    val limitX = panLimit(newZoom, pic.width, viewW)
    val limitY = panLimit(newZoom, pic.height, viewH)
    return ViewTransform(newZoom, px.coerceIn(-limitX, limitX), py.coerceIn(-limitY, limitY))
}

/** A touch at window position ([x], [y]) as a point of the picture itself: 0..1 of its width and height. */
internal fun viewToPicture(x: Float, y: Float, t: ViewTransform, viewW: Float, viewH: Float, pic: FitSize): InkPoint {
    val w = pic.width * t.zoom
    val h = pic.height * t.zoom
    if (w <= 0f || h <= 0f) return InkPoint(0f, 0f)
    val left = viewW / 2f + t.panX - w / 2f
    val top = viewH / 2f + t.panY - h / 2f
    return InkPoint(((x - left) / w).coerceIn(0f, 1f), ((y - top) / h).coerceIn(0f, 1f))
}
