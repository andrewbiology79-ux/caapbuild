package com.questionbank.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.questionbank.app.ui.theme.LocalDarkTheme

/** Grey of a menu option that is shown but has no function yet (ReviewFix10). The same grey is used in every menu, so it is easy to recognise. */
@Composable
fun noFunctionColor(): Color = if (LocalDarkTheme.current) Color(0xFF7C7C7C) else Color(0xFF9E9E9E)

/**
 * A grey, disabled menu option (a tap is ignored and the menu stays open). Without a [reason] it has no function yet: it gets a
 * lock and "এখনো চালু হয়নি". With a [reason] it works, but not right now.
 */
@Composable
fun NotYetMenuItem(label: String, icon: ImageVector? = null, reason: String? = null) {
    val grey = noFunctionColor()
    DropdownMenuItem(
        text = {
            Column {
                Text(label, color = grey)
                Text(reason ?: "এখনো চালু হয়নি", color = grey, fontSize = 11.sp)
            }
        },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(22.dp), tint = grey) } },
        trailingIcon = if (reason != null) null else {
            { Icon(MenuIcons.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = grey) }
        },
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
