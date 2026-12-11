package com.questionbank.app.ui.hierarchy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.hierarchy.HierarchyJsonImport
import com.questionbank.app.domain.hierarchy.HierarchyJsonPreview

/**
 * "JSON পেস্ট করে অধ্যায়-টপিক যোগ" (Type CQ subject list, plan v3 step 3): a big text box, a button that pastes the clipboard,
 * the preview (what will be created, which names get a number, or what is wrong) and "যোগ করুন". [saving] disables everything
 * while the single save runs.
 */
@Composable
fun HierarchyJsonDialog(
    text: String,
    onTextChange: (String) -> Unit,
    preview: HierarchyJsonPreview,
    additionalWarnings: List<String> = emptyList(),
    saving: Boolean,
    onPaste: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("JSON পেস্ট করে যোগ") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    enabled = !saving,
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("এখানে JSON পেস্ট করুন") },
                )
                Row { TextButton(onClick = onPaste, enabled = !saving) { Text("ক্লিপবোর্ড থেকে পেস্ট") } }
                when (preview) {
                    HierarchyJsonPreview.Empty -> Unit
                    is HierarchyJsonPreview.Invalid -> Text(preview.message, color = MaterialTheme.colorScheme.error)
                    is HierarchyJsonPreview.Ready -> {
                        Text(preview.plan.summary(), style = MaterialTheme.typography.bodyMedium)
                        HierarchyJsonImport.limited(preview.plan.renameLines()).forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HierarchyJsonImport.prioritizedPreviewWarnings(additionalWarnings, preview.warnings).forEach {
                            Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = preview is HierarchyJsonPreview.Ready && !saving) {
                Text(if (saving) "যোগ হচ্ছে..." else "যোগ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("বাতিল") } },
    )
}
