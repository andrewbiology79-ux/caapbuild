package com.questionbank.app.ui.components

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.questionbank.app.ui.theme.LocalDarkTheme

/** Grey of a menu option that is shown but has no function yet (ReviewFix10). The same grey is used in every menu, so it is easy to recognise. */
@Composable
fun noFunctionColor(): Color = if (LocalDarkTheme.current) Color(0xFF7C7C7C) else Color(0xFF9E9E9E)

/**
 * A menu option that is listed so the menu looks complete, but does nothing yet: grey text, disabled (a tap is ignored and the menu stays open).
 * Replace it with a normal [DropdownMenuItem] when the function is built (plan D1-D6).
 */
@Composable
fun NotYetMenuItem(label: String) {
    DropdownMenuItem(
        text = { Text(label, color = noFunctionColor()) },
        onClick = {},
        enabled = false,
    )
}
