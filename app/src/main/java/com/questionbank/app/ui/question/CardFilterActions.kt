package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.ui.format.toBengali

/** A confirmed-before-writing action on the selected cards. */
internal data class FilterAction(val delete: Boolean, val cards: List<FilterCard>, val hidden: Int = 0)

@Composable
internal fun FilterActionDialog(action: FilterAction, onRate: (Int) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val count = action.cards.size.toBengali()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (action.delete) "ডিলিট করুন" else "রেটিং বদলান") },
        text = {
            Column {
                if (action.hidden > 0) Text("নির্বাচিত ${action.hidden.toBengali()}টি কার্ড এই ফিল্টারে নেই; সেগুলো বদলাবে না।")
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

/** Copy / cut waiting for the person: which scope (when both are selected) and, for a cut, a confirmation. */
internal data class FilterClip(val cut: Boolean, val cards: List<FilterCard>, val hidden: Int = 0)

/** Clipboard entries of one scope only: a paste never takes Type CQ and Chapter CQ cards together. */
internal fun clipboardEntries(cards: List<FilterCard>, scope: FilterScope): List<CardClipboard.Entry> =
    cards.filter { it.scope == scope }.map {
        CardClipboard.Entry(
            if (scope == FilterScope.TYPE_CQ) CqScopeSpec.TYPE_CQ else CqScopeSpec.CHAPTER_CQ,
            it.containerId,
            it.groupKey,
        )
    }

@Composable
internal fun FilterClipDialog(clip: FilterClip, onChoose: (FilterScope) -> Unit, onDismiss: () -> Unit) {
    val scopes = FilterScope.entries.filter { scope -> clip.cards.any { it.scope == scope } }
    val verb = if (clip.cut) "কাট" else "কপি"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$verb করুন") },
        text = {
            Column {
                if (clip.hidden > 0) Text("নির্বাচিত ${clip.hidden.toBengali()}টি কার্ড এই ফিল্টারে নেই; সেগুলো নেওয়া হবে না।")
                if (scopes.size > 1) Text("Type Wise ও Chapter Wise একসাথে পেস্ট করা যায় না। কোনটি $verb করবেন?")
                if (clip.cut) Text("পেস্ট করলে কার্ডগুলো আগের জায়গা থেকে সরে যাবে।")
                scopes.forEach { scope ->
                    val name = if (scope == FilterScope.TYPE_CQ) "Type Wise" else "Chapter Wise"
                    val count = clip.cards.count { it.scope == scope }.toBengali()
                    TextButton(onClick = { onChoose(scope) }) { Text("$name: ${count}টি কার্ড $verb করুন") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}
