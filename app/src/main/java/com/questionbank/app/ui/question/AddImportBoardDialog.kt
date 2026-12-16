package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.ui.format.toBengali
import java.util.Calendar

/** Name, code and years of a board that the import is about to add. Used by the single-topic and the multi-topic page. */
@Composable
internal fun AddImportBoardDialog(
    board: NewBoard,
    onDismiss: () -> Unit,
    onConfirm: (code: String, name: String, years: List<Int>) -> Unit,
) {
    val start = remember(board.key) { BoardRules.cleanName(board.name) ?: board.name }
    var name by remember(board.key) { mutableStateOf(start) }
    var code by remember(board.key) { mutableStateOf(start) }
    var picked by remember(board.key) { mutableStateOf(board.years.toSet()) }
    var extra by remember(board.key) { mutableStateOf(emptySet<Int>()) }
    var otherYear by remember(board.key) { mutableStateOf("") }
    val current = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val years = ((2010..current).toSet() + board.years + extra).sortedDescending()
    // The same range the database accepts.
    val typed = otherYear.trim().toIntOrNull()?.takeIf { it in 1900..2200 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন বোর্ড যোগ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    // The code follows the name until the person changes the code.
                    onValueChange = { if (code == name) code = it; name = it },
                    label = { Text("নাম") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("কোড") }, modifier = Modifier.fillMaxWidth())
                Text("সাল (অন্তত একটি)", fontSize = 13.sp)
                years.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { year ->
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = year in picked, onCheckedChange = { on -> picked = if (on) picked + year else picked - year })
                                Text(year.toBengali(), fontSize = 13.sp)
                            }
                        }
                        repeat(3 - row.size) { Column(Modifier.weight(1f)) {} }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = otherYear, onValueChange = { otherYear = it }, label = { Text("অন্য সাল") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = typed != null,
                        onClick = { typed?.let { extra = extra + it; picked = picked + it; otherYear = "" } },
                    ) { Text("সাল যোগ") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && code.isNotBlank() && picked.isNotEmpty(),
                onClick = { onConfirm(code, name, picked.sorted()) },
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}
