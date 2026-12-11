package com.questionbank.app.ui.question

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The red "i" button of "ফোল্ডার থেকে প্রশ্ন তৈরি কর": it shows the AI's notes for ONE question in a small info popover next to the
 * button (not a full dialog). Used in the preview card row and in the import-only editor header. Draws nothing when [notes] is empty.
 */
@Composable
fun AiNoteInfoButton(notes: List<String>, modifier: Modifier = Modifier, size: Int = 28) {
    if (notes.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(Color(0xFFD32F2F), CircleShape)
                .clickable { open = true }
                .semantics { contentDescription = "এই প্রশ্নের এআই নোট" },
            contentAlignment = Alignment.Center,
        ) {
            Text("i", color = Color.White, fontSize = (size * 0.6f).sp, fontWeight = FontWeight.Bold)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(
                Modifier
                    .widthIn(max = 280.dp)
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("এআই-এর নোট:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFD32F2F))
                notes.forEach { Text("• $it", fontSize = 12.sp) }
            }
        }
    }
}
