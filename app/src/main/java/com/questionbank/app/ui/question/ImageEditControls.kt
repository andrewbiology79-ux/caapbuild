package com.questionbank.app.ui.question

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Small building blocks of the picture editor window: the full-width folding bar, the round-knob slider,
 * the − / + button that keeps going while it is held, and the "slider + − + typed box + +" row.
 */

/** A full-width bar with the title at the left and the open / close button at the right end. The body shows only while [expanded]. */
@Composable
internal fun EditorBar(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.55f)),
    ) {
        Row(
            Modifier.fillMaxWidth().height(46.dp)
                .clickable(onClick = onToggle)
                .padding(start = 14.dp, end = 8.dp)
                .semantics { contentDescription = title + (if (expanded) " বন্ধ করুন" else " খুলুন") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (expanded) "▴" else "▾", color = cs.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/** A small rounded text button; [selected] shows it as pressed in (used as an on / off switch). */
@Composable
internal fun ToolChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.height(34.dp)
            .clip(shape)
            .background(if (selected) cs.primary else cs.primaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
            .border(1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) cs.onPrimary else if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.35f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** A small square icon-only button (no text); [selected] shows it as pressed in (an on / off switch). */
@Composable
internal fun IconChip(symbol: String, description: String, selected: Boolean, enabled: Boolean = true, size: Int = 32, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(size.dp)
            .clip(shape)
            .background(if (selected) cs.primary else cs.primaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
            .border(1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (selected) cs.onPrimary else if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.35f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A button that acts once when pressed and, while it stays pressed, keeps acting at a steady pace:
 * the first repeat comes after [REPEAT_FIRST_MS], then one every [REPEAT_EVERY_MS]. It never speeds up,
 * and every repeat is the same size, so holding the button moves the value by the same amount each time.
 * [onStep] gets 0 for the first press and 1, 2, 3 ... for each repeat (the caller must NOT make the step bigger for a higher count).
 */
@Composable
internal fun RepeatStepButton(symbol: String, enabled: Boolean, description: String = symbol, size: Int = 30, onStep: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val stepNow by rememberUpdatedState(onStep)
    Box(
        Modifier.size(size.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) cs.primaryContainer else cs.surfaceVariant)
            .semantics { contentDescription = description }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var count = 0
                    stepNow(count++)
                    var nextAt = System.currentTimeMillis() + REPEAT_FIRST_MS
                    while (true) {
                        val wait = (nextAt - System.currentTimeMillis()).coerceAtLeast(1L)
                        val event = withTimeoutOrNull(wait) { awaitPointerEvent() }
                        if (event == null) {
                            // Still held: repeat at the same pace and the same size every time.
                            stepNow(count++)
                            nextAt = System.currentTimeMillis() + REPEAT_EVERY_MS
                        } else {
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.3f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Holding − / +: the first repeat after this many ms ... */
internal const val REPEAT_FIRST_MS = 400L
/** ... then one repeat every this many ms, always the same size (no speeding up). */
internal const val REPEAT_EVERY_MS = 90L

/**
 * A slider whose handle is a round knob. Hold the knob and drag it left or right; the value follows the finger
 * without jumping (touching the bar away from the knob does nothing, so scrolling the window past it is safe).
 */
@Composable
internal fun RoundKnobSlider(value: Float, min: Float, max: Float, enabled: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val changeNow by rememberUpdatedState(onChange)
    val valueNow by rememberUpdatedState(value)
    val span = (max - min).coerceAtLeast(0.0001f)
    val fraction = ((value - min) / span).coerceIn(0f, 1f)
    val trackColor = cs.surfaceVariant
    val fillColor = if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.25f)
    val knobColor = if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.3f)
    Box(
        modifier.height(40.dp).pointerInput(enabled, min, max) {
            if (!enabled) return@pointerInput
            val knobPx = 26.dp.toPx()
            val travel = (size.width - knobPx).coerceAtLeast(1f)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val f0 = ((valueNow - min) / span).coerceIn(0f, 1f)
                val knobCentre = knobPx / 2f + f0 * travel
                // Only a touch on (or very near) the knob grabs it.
                if (abs(down.position.x - knobCentre) > knobPx * 1.3f) return@awaitEachGesture
                down.consume()
                val grabOffset = down.position.x - knobCentre
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { change ->
                        if (change.positionChanged()) {
                            val f = ((change.position.x - grabOffset - knobPx / 2f) / travel).coerceIn(0f, 1f)
                            changeNow(min + f * span)
                            change.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val knobPx = 26.dp.toPx()
            val travel = (size.width - knobPx).coerceAtLeast(1f)
            val y = size.height / 2f
            val x0 = knobPx / 2f
            val x1 = x0 + travel
            val knobX = x0 + fraction * travel
            val barWidth = 6.dp.toPx()
            drawLine(trackColor, Offset(x0, y), Offset(x1, y), strokeWidth = barWidth, cap = StrokeCap.Round)
            drawLine(fillColor, Offset(x0, y), Offset(knobX, y), strokeWidth = barWidth, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = knobPx / 2f + 1.5.dp.toPx(), center = Offset(knobX, y))
            drawCircle(knobColor, radius = knobPx / 2f, center = Offset(knobX, y))
        }
    }
}

internal fun valueText(v: Float): String =
    String.format(java.util.Locale.US, "%.2f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }.let { if (it == "-0") "0" else it }

/** Rounds to hundredths so repeated steps never collect float dust (0.1 + 0.2 stays 0.3). */
internal fun roundHundredths(v: Float): Float = (v * 100f).roundToInt() / 100f

/**
 * One adjustable number: a round-knob slider, − and + buttons (hold = keeps going at a steady pace), and a box to type an exact value.
 * [step] is what one tap moves, [snap] is the smallest step of the slider. With [stacked] the label sits above the row (long names).
 */
@Composable
internal fun ValueRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    enabled: Boolean,
    unit: String,
    onChange: (Float) -> Unit,
    snap: Float = 0.01f,
    stacked: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(valueText(value)) }
    // Follow outside changes (slider, rotate reset, undo) without fighting the user's typing ("12." stays "12.").
    LaunchedEffect(value) {
        val parsed = text.toFloatOrNull()
        if (parsed != null && abs(parsed - value) > 0.0001f) text = valueText(value)
    }
    fun commit(raw: Float) = onChange(roundHundredths(raw).coerceIn(min, max))
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        if (stacked) Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!stacked) Text(label, modifier = Modifier.width(34.dp), style = MaterialTheme.typography.bodySmall)
            RoundKnobSlider(
                value = value.coerceIn(min, max),
                min = min,
                max = max,
                enabled = enabled,
                onChange = { commit((it / snap).roundToInt() * snap) },
                modifier = Modifier.weight(1f),
            )
            RepeatStepButton("−", enabled && value > min, description = "$label কমান") { _ ->
                commit(value - step)
            }
            Box(
                Modifier.width(54.dp).height(30.dp)
                    .border(1.dp, cs.outline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { raw ->
                        val clean = raw.filterIndexed { i, c -> c.isDigit() || c == '.' || (c == '-' && i == 0 && min < 0f) }.take(7)
                        if (clean.count { it == '.' } <= 1) {
                            text = clean
                            clean.toFloatOrNull()?.let { typed -> commit(typed) }
                        }
                    },
                    enabled = enabled,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 12.sp, textAlign = TextAlign.End),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            RepeatStepButton("+", enabled && value < max, description = "$label বাড়ান") { _ ->
                commit(value + step)
            }
            Text(unit, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(if (unit.length > 1) 18.dp else 12.dp))
        }
    }
}

/** A round colour swatch for the pen palette. */
@Composable
internal fun ColorSwatch(color: Int, picked: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(30.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(if (picked) 3.dp else 1.dp, if (picked) cs.primary else cs.outline, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "রং" },
    )
}
