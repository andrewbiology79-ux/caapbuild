package com.questionbank.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.ui.theme.LocalDarkTheme

/*
 * Design-only parts (Create and Filter windows, "DesignOnly" package).
 *
 * Rule of the owner: a part that is drawn only to show the design, with NO function behind it, is always grey, so it is clear at a
 * glance that it does nothing. Grey text uses the same grey as the menu options without function ([noFunctionColor]). A part
 * that works keeps the normal colours. These parts have no click handler at all: a tap does nothing.
 */

/** Fill of a grey part. [strong] is the slightly darker grey of a "selected" chip, segment or filled button. */
@Composable
fun designOnlyFill(strong: Boolean = false): Color {
    val dark = LocalDarkTheme.current
    return when {
        dark && strong -> Color(0xFF3A3A3A)
        dark -> Color(0xFF262626)
        strong -> Color(0xFFDADADA)
        else -> Color(0xFFEEEEEE)
    }
}

/** Border of a grey part. */
@Composable
fun designOnlyBorder(): Color = if (LocalDarkTheme.current) Color(0xFF4A4A4A) else Color(0xFFC9C9C9)

/** Text colour of a grey part that is "selected" (a little darker than [noFunctionColor], still clearly grey). */
@Composable
fun designOnlyStrongText(): Color = if (LocalDarkTheme.current) Color(0xFF9A9A9A) else Color(0xFF757575)

/** The one-line strip at the top of a design-only window that says what the grey colour means. */
@Composable
fun DesignOnlyNotice(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(designOnlyFill())
            .border(1.dp, designOnlyBorder(), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        color = noFunctionColor(),
        fontSize = 11.sp,
    )
}

/**
 * A grey chip. [count] > 0 adds "· N" like the legacy dropdown buttons; [showArrow] adds the small drop-down arrow;
 * [compact] is the smaller size (the legacy "উৎস" button).
 */
@Composable
fun DesignOnlyChip(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    compact: Boolean = false,
    showArrow: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .semantics { disabled(); contentDescription = "$label (এখনো কাজ করে না)" }
            .heightIn(min = if (compact) 30.dp else 36.dp)
            .clip(shape)
            .background(designOnlyFill(strong = selected))
            .border(1.dp, designOnlyBorder(), shape)
            .padding(horizontal = if (compact) 9.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            label,
            color = if (selected) designOnlyStrongText() else noFunctionColor(),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        if (showArrow) Text("▾", color = noFunctionColor(), fontSize = 11.sp)
    }
}

/** A grey button. [filled] is the solid grey of a primary button; otherwise only the grey outline. */
@Composable
fun DesignOnlyButton(label: String, modifier: Modifier = Modifier, filled: Boolean = true) {
    val shape = RoundedCornerShape(12.dp)
    val dark = LocalDarkTheme.current
    Box(
        modifier = modifier
            .semantics { disabled(); contentDescription = "$label (এখনো কাজ করে না)" }
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (filled) (if (dark) Color(0xFF3F3F3F) else Color(0xFFB8B8B8)) else designOnlyFill())
            .border(1.dp, designOnlyBorder(), shape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (filled) (if (dark) Color(0xFF8A8A8A) else Color(0xFFF5F5F5)) else noFunctionColor(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** A titled row of equal grey segments (for example "সব / এসেছে / আসেনি"); the segment at [selectedIndex] is the darker grey. */
@Composable
fun DesignOnlySegmented(title: String, options: List<String>, selectedIndex: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesignOnlySectionTitle(title)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, designOnlyBorder(), shape),
        ) {
            options.forEachIndexed { index, option ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .semantics { disabled(); contentDescription = "$title: $option (এখনো কাজ করে না)" }
                        .heightIn(min = 38.dp)
                        .background(designOnlyFill(strong = index == selectedIndex)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        color = if (index == selectedIndex) designOnlyStrongText() else noFunctionColor(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A titled section of wrapping grey chips (the legacy filter window sections). [selected] holds the indexes drawn as selected. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignOnlyChipSection(
    title: String,
    labels: List<String>,
    modifier: Modifier = Modifier,
    selected: Set<Int> = emptySet(),
    hint: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesignOnlySectionTitle(title, hint)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { index, label -> DesignOnlyChip(label, selected = index in selected) }
        }
    }
}

/** Small section heading in grey, with an optional hint on the right ("নমুনা", a count). */
@Composable
fun DesignOnlySectionTitle(title: String, hint: String? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (hint != null) Text(hint, color = noFunctionColor(), fontSize = 11.sp)
    }
}

/** A grey read-only input box (a text field that cannot be typed into): [text] is the placeholder or sample, [label] the title above it. */
@Composable
fun DesignOnlyField(label: String?, text: String, modifier: Modifier = Modifier, minHeight: Int = 44) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) Text(label, color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { disabled(); contentDescription = "${label ?: text} (এখনো কাজ করে না)" }
                .heightIn(min = minHeight.dp)
                .clip(shape)
                .background(designOnlyFill())
                .border(1.dp, designOnlyBorder(), shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text, color = noFunctionColor(), fontSize = 12.sp)
        }
    }
}
