package com.questionbank.app.ui.question

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** What "back" does on a folder import preview. */
internal enum class ImportLeave { GO, ASK, WAIT }

/**
 * The person's changes on a preview live in memory only, so leaving the page loses them.
 * [changed]: a question was removed, edited or picked and is not added yet. [boardDecided]: a new-board decision was made.
 * [allAdded]: something was added and no question is left on the page. [saving]: "যুক্ত করুন" is running.
 */
internal fun importLeave(changed: Boolean, boardDecided: Boolean, allAdded: Boolean, saving: Boolean): ImportLeave = when {
    saving -> ImportLeave.WAIT
    (changed || boardDecided) && !allAdded -> ImportLeave.ASK
    else -> ImportLeave.GO
}

@Composable
internal fun ImportLeaveDialog(onStay: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text("বের হয়ে যাবেন?") },
        text = { Text("এই পাতায় আপনার করা পরিবর্তন (সম্পাদনা, বাদ দেওয়া, বাছাই ও বোর্ডের সিদ্ধান্ত) হারিয়ে যাবে।") },
        confirmButton = { TextButton(onClick = onLeave) { Text("বের হোন") } },
        dismissButton = { TextButton(onClick = onStay) { Text("থাকুন") } },
    )
}
