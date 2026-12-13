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

/** Option texts of the ⋮ menu in the header of the Type CQ topic list, in order. Pure, so a JVM unit test can check them. */
fun topicHeaderMenuLabels(): List<String> = listOf(
    "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর",
)

/** Index of "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" in [topicHeaderMenuLabels]. */
const val TOPIC_MENU_MULTI_CREATE_INDEX = 0

/**
 * ⋮ menu of the Type CQ topic list header. It holds the multi-topic import ("Multi Create / অধ্যায় / টপিক"), which adds questions to
 * many topics of this chapter at once. The single-topic "ফোল্ডার থেকে প্রশ্ন তৈরি কর" inside a topic is not part of this menu and is not changed.
 */
@Composable
fun TopicHeaderMenu(onMultiCreate: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            topicHeaderMenuLabels().forEachIndexed { index, label ->
                if (index == TOPIC_MENU_MULTI_CREATE_INDEX) {
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            open = false
                            onMultiCreate()
                        },
                    )
                }
            }
        }
    }
}
