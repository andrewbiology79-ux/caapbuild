package com.questionbank.app.ui.question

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
import com.questionbank.app.ui.format.toBengali

/** The option texts of the header three-dot menu, in the order of the legacy app (ReviewFix10). Pure, so a JVM unit test can check them. */
fun typeCqHeaderMenuLabels(selectedCount: Int): List<String> {
    val n = selectedCount.toBengali()
    return listOf(
        "JSON পেস্ট করে প্রশ্ন যোগ",
        "সব নির্বাচন করুন",
        "নির্বাচিত কপি করুন (${n}টি)",
        "নির্বাচিত কাট করুন (${n}টি)",
        "পেস্ট করুন",
        "নির্বাচিত ডিলিট করুন (${n}টি)",
        "ফোল্ডার থেকে প্রশ্ন তৈরি কর",
        "অ্যাপ থেকে ফোল্ডারে সিঙ্ক করুন",
    )
}

/** Index of the "ফোল্ডার থেকে প্রশ্ন তৈরি কর" option in [typeCqHeaderMenuLabels] (plan 2026-11-29, step 1). */
const val CREATE_FROM_FOLDER_MENU_INDEX = 6

/**
 * Three-dot menu of the Type CQ list header (ReviewFix10, plan D1-D6). Every option is only listed for now: grey, disabled, no function,
 * except "ফোল্ডার থেকে প্রশ্ন তৈরি কর", which works as soon as [onCreateFromFolder] is given (plan 2026-11-29, step 1; the window itself
 * is built in the later steps). While it is null the option stays grey like the others.
 * [selectedCount] is the number of selected cards, shown in the options that will work on the selection.
 */
@Composable
fun TypeCqHeaderMenu(selectedCount: Int, onCreateFromFolder: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            typeCqHeaderMenuLabels(selectedCount).forEachIndexed { index, label ->
                if (index == CREATE_FROM_FOLDER_MENU_INDEX && onCreateFromFolder != null) {
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            open = false
                            onCreateFromFolder()
                        },
                    )
                } else {
                    NotYetMenuItem(label)
                }
            }
        }
    }
}
