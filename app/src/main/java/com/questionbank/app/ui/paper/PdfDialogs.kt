package com.questionbank.app.ui.paper

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBatchEntry
import com.questionbank.app.domain.paper.PdfBatchOutcome
import com.questionbank.app.domain.paper.PdfBatchProgress
import com.questionbank.app.domain.paper.PdfBatchRules
import com.questionbank.app.domain.paper.PdfBatchTexts
import com.questionbank.app.ui.question.ImportStorageAccess

/**
 * Plan 2026-12-01, step H-2: the dialogs of the PDF buttons, shared by the preview (one paper) and the Create list's selection bar
 * (one or many papers): which copy and text size to print, the progress ("X / Y"), and the result (what was saved and where, what
 * failed and why; a missing all-files permission offers the Settings page).
 */

/**
 * Asks which copy to print (শুধু প্রশ্ন / প্রশ্ন + সংক্ষিপ্ত উত্তর / প্রশ্ন + পূর্ণ সমাধান) and the text size (the preview's zoom steps).
 * [subject] says what will be saved; [initialZoom] is where the size starts (the preview passes the zoom it is showing).
 */
@Composable
fun PdfOptionsDialog(
    subject: String,
    initialZoom: Int,
    onConfirm: (PdfAnswerMode, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var modeName by rememberSaveable { mutableStateOf(PdfAnswerMode.QUESTIONS_ONLY.name) }
    var zoom by rememberSaveable { mutableStateOf(PaperPreviewRules.snap(initialZoom)) }
    val mode = PdfAnswerMode.entries.firstOrNull { it.name == modeName } ?: PdfAnswerMode.QUESTIONS_ONLY
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PdfBatchTexts.OPTIONS_TITLE) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(subject, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(PdfBatchTexts.MODE_HEADING, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                PdfAnswerMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == mode, role = Role.RadioButton, onClick = { modeName = option.name }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == mode, onClick = null)
                        Text(PdfBatchTexts.modeLabel(option), fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(PdfBatchTexts.SIZE_HEADING, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    TextButton(
                        enabled = PaperPreviewRules.canZoomOut(zoom),
                        onClick = { zoom = PaperPreviewRules.zoomOut(zoom) },
                        modifier = Modifier.semantics { contentDescription = "লেখা ছোট করো" },
                    ) { Text("A−", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    Text(
                        PaperPreviewRules.zoomLabel(zoom),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        enabled = PaperPreviewRules.canZoomIn(zoom),
                        onClick = { zoom = PaperPreviewRules.zoomIn(zoom) },
                        modifier = Modifier.semantics { contentDescription = "লেখা বড় করো" },
                    ) { Text("A+", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(mode, zoom) }) { Text(PdfBatchTexts.BTN_SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(PdfBatchTexts.BTN_CANCEL) } },
    )
}

/** The progress of a run of one or more papers: "X / Y", a bar, and the paper being drawn. [onStop] stops after the paper in hand is cancelled. */
@Composable
fun PdfProgressDialog(progress: PdfBatchProgress, onStop: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(PdfBatchTexts.PROGRESS_TITLE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(PdfBatchTexts.progressLine(progress.done, progress.total), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                val fraction = if (progress.total <= 0) 0f else (progress.done.toFloat() / progress.total).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                progress.current?.let { Text(PdfBatchTexts.currentLine(it.label), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = { TextButton(onClick = onStop) { Text(PdfBatchTexts.BTN_STOP) } },
    )
}

/** The result of a run of papers: the summary line, the folder(s), the failures with their reasons. */
@Composable
fun PdfBatchResultDialog(entries: List<PdfBatchEntry>, total: Int, onClose: () -> Unit) {
    val summary = PdfBatchRules.summarize(entries, total)
    val needsAccess = PdfBatchRules.isNoAccess(entries)
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(PdfBatchTexts.RESULT_TITLE) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PdfBatchTexts.summaryLine(summary), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                val folders = PdfBatchRules.savedFolders(entries)
                if (folders.isNotEmpty()) {
                    Text(PdfBatchTexts.FOLDER_HEADING, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    folders.forEach { Text(it, fontSize = 12.sp) }
                }
                val files = PdfBatchRules.savedFiles(entries)
                if (files.isNotEmpty()) {
                    Text(PdfBatchTexts.FILES_HEADING, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    files.forEach { file ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(file.fileName, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { PdfOpener.openWithMessage(context, file.path) }) { Text(PdfBatchTexts.BTN_OPEN) }
                        }
                    }
                }
                if (summary.failed.isNotEmpty()) {
                    if (needsAccess) {
                        Text((summary.failed.first().outcome as PdfBatchOutcome.Failed).reason, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        Text(PdfBatchTexts.SETTINGS_HINT, fontSize = 12.sp)
                    } else {
                        Text(PdfBatchTexts.FAILED_HEADING, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        summary.failed.forEach { entry ->
                            val reason = (entry.outcome as PdfBatchOutcome.Failed).reason
                            Text(PdfBatchTexts.failureLine(entry.target.label, reason), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(PdfBatchTexts.BTN_OK) } },
        dismissButton = if (needsAccess) {
            { TextButton(onClick = { openAllFilesSettings(context) }) { Text(PdfBatchTexts.OPEN_SETTINGS) } }
        } else null,
    )
}

/** The result of saving ONE paper (the preview's button): the file's full path, or the reason. */
@Composable
fun PdfSingleResultDialog(result: PdfSaveResult, onClose: () -> Unit) {
    val context = LocalContext.current
    val failed = result as? PdfSaveResult.Failed
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (result is PdfSaveResult.Saved) PdfBatchTexts.SINGLE_SAVED_TITLE else PdfBatchTexts.SINGLE_FAILED_TITLE) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (result) {
                    is PdfSaveResult.Saved -> {
                        Text(PdfBatchTexts.FOLDER_HEADING, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(result.file.absolutePath, fontSize = 13.sp)
                    }
                    is PdfSaveResult.Failed -> {
                        Text(result.reason, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        if (result.needsAccess) Text(PdfBatchTexts.SETTINGS_HINT, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(PdfBatchTexts.BTN_OK) } },
        dismissButton = when {
            result is PdfSaveResult.Saved -> {
                { TextButton(onClick = { PdfOpener.openWithMessage(context, result.file.absolutePath) }) { Text(PdfBatchTexts.BTN_OPEN) } }
            }
            failed?.needsAccess == true -> {
                { TextButton(onClick = { openAllFilesSettings(context) }) { Text(PdfBatchTexts.OPEN_SETTINGS) } }
            }
            else -> null
        },
    )
}

private fun openAllFilesSettings(context: android.content.Context) {
    if (!ImportStorageAccess.openSettings(context)) {
        Toast.makeText(context, PdfBatchTexts.SETTINGS_FAILED, Toast.LENGTH_LONG).show()
    }
}
