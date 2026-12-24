package com.questionbank.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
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
fun NotYetMenuItem(label: String, icon: ImageVector? = null) {
    DropdownMenuItem(
        text = { Text(label, color = noFunctionColor()) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(22.dp), tint = noFunctionColor()) } },
        onClick = {},
        enabled = false,
    )
}

/** A working menu option with its icon. [tint] colours icon and text together (red for delete). */
@Composable
fun IconMenuItem(label: String, icon: ImageVector, tint: Color = Color.Unspecified, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = tint) },
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint.takeOrElse { LocalContentColor.current })
        },
        onClick = onClick,
    )
}
