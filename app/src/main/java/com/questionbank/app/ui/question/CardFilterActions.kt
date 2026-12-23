package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.questionbank.app.domain.search.FilterCard

/** A confirmed-before-writing action on the selected cards. */
internal data class FilterAction(val delete: Boolean, val cards: List<FilterCard>)

@Composable
internal fun FilterActionDialog(action: FilterAction, onRate: (Int) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val count = action.cards.size.toBengali()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (action.delete) "ডিলিট করুন" else "রেটিং বদলান") },
        text = {
            Column {
                Text(
                    if (action.delete) "${count}টি কার্ড স্থায়ীভাবে মুছে যাবে।"
                    else "${count}টি কার্ডের নতুন রেটিং বাছুন।",
                )
                if (!action.delete) (5 downTo 1).forEach { rating ->
                    TextButton(onClick = { onRate(rating) }) { Text("★".repeat(rating)) }
                }
            }
        },
        confirmButton = { if (action.delete) TextButton(onClick = onDelete) { Text("মুছে ফেলুন") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}
