package com.questionbank.app.ui.paper

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Small vector symbols for Create UI controls; avoids introducing an icon dependency. */
@Composable
internal fun CreateGlyph(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = size.minDimension * 0.095f
        fun point(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = stroke) {
            drawLine(color, point(x1, y1), point(x2, y2), strokeWidth = width)
        }
        fun outline(x: Float, y: Float, width: Float, height: Float, radius: Float = 2.5f) {
            drawRoundRect(
                color = color,
                topLeft = point(x, y),
                size = Size(w * width, h * height),
                cornerRadius = CornerRadius(radius.dp.toPx()),
                style = Stroke(stroke),
            )
        }
        when (name) {
            "add" -> {
                line(0.50f, 0.16f, 0.50f, 0.84f, stroke * 1.2f)
                line(0.16f, 0.50f, 0.84f, 0.50f, stroke * 1.2f)
            }
            "chevron_right" -> {
                line(0.34f, 0.16f, 0.68f, 0.50f)
                line(0.68f, 0.50f, 0.34f, 0.84f)
            }
            "category" -> {
                val unitW = w * 0.34f
                val unitH = h * 0.34f
                listOf(point(0.12f, 0.12f), point(0.54f, 0.12f), point(0.12f, 0.54f), point(0.54f, 0.54f))
                    .forEach { top ->
                        drawRoundRect(
                            color = color,
                            topLeft = top,
                            size = Size(unitW, unitH),
                            cornerRadius = CornerRadius(stroke),
                        )
                    }
            }
            "copy" -> {
                outline(0.27f, 0.12f, 0.56f, 0.62f)
                drawRoundRect(
                    color = color,
                    topLeft = point(0.12f, 0.30f),
                    size = Size(w * 0.56f, h * 0.58f),
                    cornerRadius = CornerRadius(stroke),
                    style = Stroke(stroke),
                )
            }
            "cut" -> {
                drawCircle(color, radius = size.minDimension * 0.12f, center = point(0.22f, 0.72f), style = Stroke(stroke))
                drawCircle(color, radius = size.minDimension * 0.12f, center = point(0.22f, 0.28f), style = Stroke(stroke))
                line(0.32f, 0.35f, 0.84f, 0.82f)
                line(0.32f, 0.65f, 0.84f, 0.18f)
            }
            "pdf", "document", "paper" -> {
                outline(0.20f, 0.08f, 0.60f, 0.84f, 3f)
                line(0.32f, 0.35f, 0.68f, 0.35f)
                line(0.32f, 0.51f, 0.68f, 0.51f)
                line(0.32f, 0.67f, 0.58f, 0.67f)
            }
            "delete" -> {
                line(0.20f, 0.25f, 0.80f, 0.25f)
                line(0.38f, 0.14f, 0.62f, 0.14f)
                drawRoundRect(
                    color = color,
                    topLeft = point(0.27f, 0.33f),
                    size = Size(w * 0.46f, h * 0.54f),
                    cornerRadius = CornerRadius(stroke),
                    style = Stroke(stroke),
                )
                line(0.43f, 0.43f, 0.43f, 0.75f)
                line(0.57f, 0.43f, 0.57f, 0.75f)
            }
            "clock" -> {
                drawCircle(color, radius = size.minDimension * 0.39f, center = point(0.5f, 0.5f), style = Stroke(stroke))
                line(0.5f, 0.5f, 0.5f, 0.26f)
                line(0.5f, 0.5f, 0.70f, 0.60f)
            }
            "check" -> {
                line(0.16f, 0.52f, 0.40f, 0.76f, stroke * 1.35f)
                line(0.40f, 0.76f, 0.86f, 0.22f, stroke * 1.35f)
            }
            "more" -> {
                listOf(0.22f, 0.50f, 0.78f).forEach { y -> drawCircle(color, radius = stroke * 1.5f, center = point(0.5f, y)) }
            }
            "chevron" -> {
                line(0.22f, 0.37f, 0.50f, 0.64f)
                line(0.50f, 0.64f, 0.78f, 0.37f)
            }
        }
    }
}
