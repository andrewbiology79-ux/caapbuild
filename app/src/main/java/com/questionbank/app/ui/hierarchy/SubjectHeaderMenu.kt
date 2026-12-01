package com.questionbank.app.ui.hierarchy

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.questionbank.app.ui.components.NotYetMenuItem

/**
 * Three-dot menu in the header of the Type CQ subject list (plan v3 step 1). "ক্রম পরিবর্তন" works ([canReorder] false = shown
 * but disabled, for example while the order is already being edited or there is only one subject). "JSON পেস্ট করে অধ্যায়-টপিক যোগ"
 * works when [onPasteJson] is given (step 3), else it stays grey; the other options are grey until their steps are built.
 */
@Composable
fun SubjectHeaderMenu(canReorder: Boolean, onReorder: () -> Unit, onPasteJson: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            subjectHeaderMenuLabels().forEachIndexed { index, label ->
                if (index == SUBJECT_MENU_JSON_INDEX && onPasteJson != null) {
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            open = false
                            onPasteJson()
                        },
                    )
                } else if (index == SUBJECT_MENU_REORDER_INDEX) {
                    DropdownMenuItem(
                        text = { Text(label) },
                        enabled = canReorder,
                        onClick = {
                            open = false
                            onReorder()
                        },
                    )
                } else {
                    NotYetMenuItem(label)
                }
            }
        }
    }
}
