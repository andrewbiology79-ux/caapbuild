package com.questionbank.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
