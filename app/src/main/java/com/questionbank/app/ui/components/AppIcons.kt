package com.questionbank.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.ui.format.toBengali

/*
 * ReviewFix10 (plan E1): vector icons drawn with Canvas, so no emoji / text glyph and no new library. Same shapes as the Material
 * "Search", "Close" and "Filter" icons; all draw in [color] (white on the blue header).
 */

/** Magnifying glass: a ring and a short handle. */
@Composable
fun SearchGlyph(modifier: Modifier = Modifier, color: Color = Color.White, iconSize: Dp = 22.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = this.size.width
        val stroke = w * 0.1f
        drawCircle(color = color, radius = w * 0.29f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(width = stroke))
        drawLine(color = color, start = Offset(w * 0.64f, w * 0.64f), end = Offset(w * 0.9f, w * 0.9f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** Cross used to clear the search text. */
@Composable
fun CloseGlyph(modifier: Modifier = Modifier, color: Color = Color.White, iconSize: Dp = 20.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = this.size.width
        val stroke = w * 0.11f
        drawLine(color = color, start = Offset(w * 0.2f, w * 0.2f), end = Offset(w * 0.8f, w * 0.8f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color = color, start = Offset(w * 0.8f, w * 0.2f), end = Offset(w * 0.2f, w * 0.8f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** Funnel: the filter icon. */
@Composable
fun FilterGlyph(modifier: Modifier = Modifier, color: Color = Color.White, iconSize: Dp = 22.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val funnel = Path().apply {
            moveTo(w * 0.08f, h * 0.14f)
            lineTo(w * 0.92f, h * 0.14f)
            lineTo(w * 0.58f, h * 0.52f)
            lineTo(w * 0.58f, h * 0.88f)
            lineTo(w * 0.42f, h * 0.78f)
            lineTo(w * 0.42f, h * 0.52f)
            close()
        }
        drawPath(path = funnel, color = color)
    }
}

/** Header Filter button: the funnel, with a small badge showing how many filters are on (no badge when none). */
@Composable
fun FilterHeaderButton(activeCount: Int, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = if (activeCount > 0) "ফিল্টার, ${activeCount.toBengali()} টি চালু" else "ফিল্টার"
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            FilterGlyph()
            if (activeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 9.dp, y = (-7).dp)
                        .size(16.dp)
                        .background(Color(0xFFFFC107), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(activeCount.toBengali(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
        }
    }
}
