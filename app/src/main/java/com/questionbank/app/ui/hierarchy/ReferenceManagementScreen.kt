package com.questionbank.app.ui.hierarchy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.CategoryColorDot
import com.questionbank.app.ui.components.CategoryColorPicker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class ReferenceRow(val id: String, val title: String, val code: String = "", val archived: Boolean = false, val color: String = "", val builtIn: Boolean = false)

@Composable
fun ReferenceHomeScreen(onQuestionTypes: () -> Unit, onBoards: () -> Unit, onCategories: () -> Unit, onChapterCategories: () -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { AppHeader("রেফারেন্স ডেটা", "প্রশ্নের শ্রেণি, বোর্ড ও ক্যাটাগরি", onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onQuestionTypes, modifier = Modifier.fillMaxWidth()) { Text("Question Type ব্যবস্থাপনা") }
            Button(onClick = onBoards, modifier = Modifier.fillMaxWidth()) { Text("Board ও Year ব্যবস্থাপনা") }
            Button(onClick = onCategories, modifier = Modifier.fillMaxWidth()) { Text("Type Wise Category ব্যবস্থাপনা") }
            Button(onClick = onChapterCategories, modifier = Modifier.fillMaxWidth()) { Text("Chapter Wise Category ব্যবস্থাপনা") }
            Text("বোর্ড আর্কাইভ করলে পুরোনো প্রশ্নের ট্যাগ মুছে যায় না; নতুন প্রশ্নে আর্কাইভ করা বোর্ড নির্বাচন করা যাবে না।", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ReferenceCatalogScreen(
    title: String,
    rowsFlow: Flow<List<ReferenceRow>>,
    supportsCode: Boolean,
    allowAdd: Boolean = true,
    allowArchive: Boolean = true,
    onAdd: suspend (code: String, title: String) -> Boolean,
    onRename: suspend (id: String, title: String) -> Boolean,
    onArchive: suspend (id: String, archived: Boolean) -> Boolean,
    onReassign: (suspend (sourceId: String, targetId: String) -> Boolean)? = null,
    /** Non-null turns on colours: the add dialog gets a colour picker and every row a "রং" button. */
    onAddColored: (suspend (title: String, color: String) -> Boolean)? = null,
    onSetColor: (suspend (id: String, color: String) -> Boolean)? = null,
    /** Non-null (boards) turns "rename" into an edit of code and name. Returns the error to show, or null when saved. */
    onEditCodeAndName: (suspend (id: String, code: String, title: String) -> String?)? = null,
    /** Non-null (boards) gives every row that is not built in a delete button. */
    onDelete: (suspend (id: String) -> Boolean)? = null,
    onBack: () -> Unit,
) {
    var rows by remember { mutableStateOf<List<ReferenceRow>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    LaunchedEffect(rowsFlow) {
        try { rowsFlow.collect { rows = it; loadError = false } }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { rows = emptyList(); loadError = true }
    }
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ReferenceRow?>(null) }
    var reassign by remember { mutableStateOf<ReferenceRow?>(null) }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pickedColor by remember { mutableStateOf("") }
    var colorEdit by remember { mutableStateOf<ReferenceRow?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var editError by remember { mutableStateOf<String?>(null) }
    var delete by remember { mutableStateOf<ReferenceRow?>(null) }
    Scaffold(topBar = { AppHeader(title, "সক্রিয় ও আর্কাইভ করা আইটেম", onBack) }, floatingActionButton = {
        if (allowAdd) Button(onClick = { code = ""; name = ""; pickedColor = ""; showAdd = true }) { Text("নতুন যোগ করুন") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(12.dp)) {
            notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when {
                rows == null -> CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                loadError -> Text("তথ্য লোড করা যায়নি। আবার ফিরে এসে চেষ্টা করুন।", color = MaterialTheme.colorScheme.error)
                rows!!.isEmpty() -> Text("কোনো তথ্য পাওয়া যায়নি।", modifier = Modifier.padding(24.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows.orEmpty(), key = { it.id }) { row ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onSetColor != null) CategoryColorDot(row.color, size = 16)
                                Text(row.title, style = MaterialTheme.typography.titleMedium)
                            }
                            if (row.code.isNotBlank()) Text(row.code, style = MaterialTheme.typography.labelSmall)
                            Text(if (row.archived) "আর্কাইভ" else "সক্রিয়", style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { edit = row; name = row.title; code = row.code; editError = null }) { Text(if (onEditCodeAndName != null) "সম্পাদনা" else "নাম পরিবর্তন") }
                                if (onDelete != null && !row.builtIn) TextButton(onClick = { delete = row }) { Text("ডিলিট") }
                                if (onSetColor != null && !row.archived) TextButton(onClick = { colorEdit = row; pickedColor = row.color }) { Text("রং") }
                                if (allowArchive) TextButton(onClick = {
                                    scope.launch { val ok = onArchive(row.id, !row.archived); notice = if (ok) "অবস্থা আপডেট হয়েছে।" else "আপডেট করা যায়নি।" }
                                }) { Text(if (row.archived) "পুনরায় সক্রিয়" else "আর্কাইভ") }
                                if (onReassign != null && !row.archived) {
                                    TextButton(onClick = { reassign = row }) { Text("স্থানান্তর") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showAdd && allowAdd) AlertDialog(onDismissRequest = { showAdd = false }, title = { Text("নতুন যোগ করুন") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (supportsCode) OutlinedTextField(code, { code = it }, label = { Text("Code") }, singleLine = true)
            OutlinedTextField(name, { name = it }, label = { Text("নাম") }, singleLine = true)
            if (onAddColored != null) CategoryColorPicker(pickedColor, { pickedColor = it })
        }
    }, confirmButton = { TextButton(onClick = { scope.launch { val ok = if (onAddColored != null) onAddColored(name, pickedColor) else onAdd(code, name); notice = if (ok) "যোগ হয়েছে।" else "তথ্যটি যোগ করা যায়নি; নাম/কোড পরীক্ষা করুন।"; if (ok) showAdd = false } }) { Text("সংরক্ষণ") } }, dismissButton = { TextButton(onClick = { showAdd = false }) { Text("বাতিল") } })
    colorEdit?.let { row -> AlertDialog(
        onDismissRequest = { colorEdit = null },
        title = { Text("${row.title} — রং") },
        text = { CategoryColorPicker(pickedColor, { pickedColor = it }) },
        confirmButton = { TextButton(onClick = { scope.launch {
            val ok = onSetColor?.invoke(row.id, pickedColor) == true
            notice = if (ok) "রং আপডেট হয়েছে।" else "রং আপডেট করা যায়নি।"
            if (ok) colorEdit = null
        } }) { Text("সংরক্ষণ") } },
        dismissButton = { TextButton(onClick = { colorEdit = null }) { Text("বাতিল") } },
    ) }
    reassign?.let { source -> AlertDialog(
        onDismissRequest = { reassign = null },
        title = { Text("ক্যাটাগরি স্থানান্তর") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${source.title} ক্যাটাগরির প্রশ্নগুলো কোন ক্যাটাগরিতে নেবেন? স্থানান্তরের পর পুরোনো ক্যাটাগরি আর্কাইভ হবে।")
            val targets = rows.orEmpty().filter { !it.archived && it.id != source.id }
            if (targets.isEmpty()) Text("স্থানান্তরের জন্য অন্য কোনো সক্রিয় ক্যাটাগরি নেই। আগে একটি নতুন ক্যাটাগরি যোগ করুন।", color = MaterialTheme.colorScheme.error)
            targets.forEach { target ->
                TextButton(onClick = { scope.launch { val ok = onReassign?.invoke(source.id, target.id) == true; notice = if(ok) "প্রশ্নগুলো স্থানান্তর করে পুরোনো ক্যাটাগরি আর্কাইভ করা হয়েছে।" else "স্থানান্তর করা যায়নি।"; if(ok) reassign = null } }) { Text(target.title) }
            }
        } },
        confirmButton = { TextButton(onClick = { reassign = null }) { Text("বন্ধ") } }
    ) }
    delete?.let { row -> AlertDialog(
        onDismissRequest = { delete = null },
        title = { Text("নিশ্চিত?") },
        text = { Text("\"${row.title}\" বোর্ডের সব ট্যাগ সব কার্ড থেকে মুছে যাবে। এটি ফেরানো যাবে না।") },
        confirmButton = { TextButton(onClick = {
            delete = null
            scope.launch { notice = if (onDelete?.invoke(row.id) == true) "বোর্ড ডিলিট হয়েছে।" else "ডিলিট করা যায়নি।" }
        }) { Text("ডিলিট করুন") } },
        dismissButton = { TextButton(onClick = { delete = null }) { Text("বাতিল") } },
    ) }
    if (onEditCodeAndName != null) edit?.let { row -> AlertDialog(
        onDismissRequest = { edit = null },
        title = { Text("বোর্ড সম্পাদনা") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(code, { code = it; editError = null }, label = { Text("Code") }, singleLine = true)
            OutlinedTextField(name, { name = it; editError = null }, label = { Text("নাম") }, singleLine = true)
            editError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = { scope.launch {
            editError = onEditCodeAndName.invoke(row.id, code, name)
            if (editError == null) { notice = "বোর্ড আপডেট হয়েছে।"; edit = null }
        } }) { Text("সংরক্ষণ") } },
        dismissButton = { TextButton(onClick = { edit = null }) { Text("বাতিল") } },
    ) }
    if (onEditCodeAndName == null) edit?.let { row -> AlertDialog(onDismissRequest = { edit = null }, title = { Text("নাম পরিবর্তন") }, text = { OutlinedTextField(name, { name = it }, label = { Text("নাম") }) }, confirmButton = { TextButton(onClick = { scope.launch { val ok = onRename(row.id, name); notice = if (ok) "নাম পরিবর্তন হয়েছে।" else "নাম পরিবর্তন করা যায়নি।"; if (ok) edit = null } }) { Text("সংরক্ষণ") } }, dismissButton = { TextButton(onClick = { edit = null }) { Text("বাতিল") } }) }
}

