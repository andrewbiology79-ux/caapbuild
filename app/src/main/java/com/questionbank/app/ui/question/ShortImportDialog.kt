package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.cqimport.ShortCardPlan
import com.questionbank.app.domain.cqimport.ShortImportParser
import com.questionbank.app.domain.cqimport.ShortImportResult
import com.questionbank.app.domain.cqimport.planShortImport
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.ui.format.toBengali
import kotlinx.coroutines.launch

/** Paste the ক/খ JSON, see what will be added, then add. Each question goes to its own list (ক or খ). */
@Composable
fun ShortImportDialog(
    boards: List<BoardItem>,
    onAddBoard: suspend (String, String) -> AddBoardResult,
    failed: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onImport: (List<ShortCardPlan>) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val result = remember(text) { if (text.isBlank()) null else ShortImportParser.parse(text) }
    val plan = remember(result, boards) { (result as? ShortImportResult.Success)?.let { planShortImport(it.questions, boards) } }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("JSON থেকে ক-খ যোগ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(text, { text = it }, Modifier.heightIn(max = 180.dp), label = { Text("JSON পেস্ট করুন") })
                if (result is ShortImportResult.Failure) Text(result.message)
                if (plan != null) {
                    val ka = plan.cards.count { it.kind == "KA" }
                    Text("যোগ হবে: ক ${ka.toBengali()}টি, খ ${(plan.cards.size - ka).toBengali()}টি")
                    plan.unknownBoards.forEach { name ->
                        TextButton(onClick = { scope.launch { onAddBoard(name, name) } }) { Text("বোর্ড যোগ করুন: $name") }
                    }
                    plan.problems.forEach { Text("বাদ যাবে — $it") }
                    (result as ShortImportResult.Success).aiNotes.forEach { Text("AI নোট: $it") }
                }
                if (failed) Text("সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।")
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && plan != null && plan.cards.isNotEmpty(), onClick = { plan?.let { onImport(it.cards) } }) { Text("যুক্ত করুন") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("বাতিল") } },
    )
}
