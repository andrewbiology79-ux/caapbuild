package com.questionbank.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.cq.CategoryPalette
import com.questionbank.app.ui.format.toBengali

/** Compose colour of a stored category colour; null for "no colour". */
fun categoryColorOrNull(color: String?): Color? =
    CategoryPalette.rgb(color)?.let { Color(0xFF000000L or (it.toLong() and 0xFFFFFFL)) }

/** Small filled dot showing a category colour (a hollow ring when the category has none). */
@Composable
fun CategoryColorDot(color: String?, modifier: Modifier = Modifier, size: Int = 12) {
    val c = categoryColorOrNull(color)
    Box(
        modifier.size(size.dp).then(
            if (c != null) Modifier.background(c, CircleShape)
            else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ),
    )
}

/**
 * Colour chooser for a category: a "no colour" choice plus the palette. [selected] is the stored colour
 * ("" = none); [onSelect] gets the new stored colour.
 */
@Composable
fun CategoryColorPicker(selected: String, onSelect: (String) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val current = CategoryPalette.canonical(selected).orEmpty()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("রং", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val options = listOf("") + CategoryPalette.colors
        options.withIndex().chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { (index, hex) ->
                    val chosen = hex.equals(current, ignoreCase = true)
                    val fill = categoryColorOrNull(hex)
                    Box(
                        Modifier.size(34.dp)
                            .border(2.dp, if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface, CircleShape)
                            .border(5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .background(fill ?: MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .clickable(enabled = enabled) { onSelect(hex) }
                            .semantics {
                                contentDescription = if (hex.isEmpty()) "রং ছাড়া" else "রং ${index.toBengali()}"
                                this.selected = chosen
                            }
                            .testTag("category_color_$index"),
                        contentAlignment = Alignment.Center,
                    ) { if (hex.isEmpty()) Text("∅", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}
