package com.questionbank.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icons of the Profile hub rows. Drawn with Canvas (no emoji, no icon library), like the icons in AppIcons.kt. */
enum class SectionIcon { CATEGORY, REFERENCE, MEDIA, BACKUP, SETTINGS }

@Composable
fun SectionGlyph(icon: SectionIcon, color: Color, modifier: Modifier = Modifier, iconSize: Dp = 22.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = this.size.width
        val sw = w * 0.085f
        val line = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (icon) {
            SectionIcon.CATEGORY -> {
                val s = w * 0.32f
                val r = CornerRadius(w * 0.07f)
                for (x in listOf(0.12f, 0.56f)) for (y in listOf(0.12f, 0.56f)) {
                    drawRoundRect(color = color, topLeft = Offset(w * x, w * y), size = Size(s, s), cornerRadius = r, style = line)
                }
            }
            SectionIcon.REFERENCE -> {
                for (i in 0..2) {
                    val y = w * (0.22f + 0.28f * i)
                    drawCircle(color = color, radius = w * 0.055f, center = Offset(w * 0.15f, y))
                    drawLine(color = color, start = Offset(w * 0.34f, y), end = Offset(w * 0.9f, y), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
            SectionIcon.MEDIA -> {
                drawRoundRect(color = color, topLeft = Offset(w * 0.08f, w * 0.14f), size = Size(w * 0.84f, w * 0.72f), cornerRadius = CornerRadius(w * 0.1f), style = line)
                drawCircle(color = color, radius = w * 0.07f, center = Offset(w * 0.32f, w * 0.36f))
                val hills = Path().apply {
                    moveTo(w * 0.16f, w * 0.78f)
                    lineTo(w * 0.42f, w * 0.52f)
                    lineTo(w * 0.58f, w * 0.68f)
                    lineTo(w * 0.7f, w * 0.56f)
                    lineTo(w * 0.86f, w * 0.76f)
                }
                drawPath(path = hills, color = color, style = line)
            }
            SectionIcon.BACKUP -> {
                val tray = Path().apply {
                    moveTo(w * 0.16f, w * 0.62f)
                    lineTo(w * 0.16f, w * 0.84f)
                    lineTo(w * 0.84f, w * 0.84f)
                    lineTo(w * 0.84f, w * 0.62f)
                }
                drawPath(path = tray, color = color, style = line)
                drawLine(color = color, start = Offset(w * 0.5f, w * 0.68f), end = Offset(w * 0.5f, w * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
                val head = Path().apply {
                    moveTo(w * 0.3f, w * 0.36f)
                    lineTo(w * 0.5f, w * 0.16f)
                    lineTo(w * 0.7f, w * 0.36f)
                }
                drawPath(path = head, color = color, style = line)
            }
            SectionIcon.SETTINGS -> {
                val knobs = listOf(0.64f, 0.34f, 0.7f)
                for (i in 0..2) {
                    val y = w * (0.2f + 0.3f * i)
                    drawLine(color = color, start = Offset(w * 0.1f, y), end = Offset(w * 0.9f, y), strokeWidth = sw, cap = StrokeCap.Round)
                    drawCircle(color = color, radius = w * 0.1f, center = Offset(w * knobs[i], y))
                }
            }
        }
    }
}
