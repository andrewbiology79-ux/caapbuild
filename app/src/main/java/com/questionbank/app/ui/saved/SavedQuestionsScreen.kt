package com.questionbank.app.ui.saved

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.question.SavedCqPart
import com.questionbank.app.domain.saved.SavedQuestion
import com.questionbank.app.domain.saved.SavedQuestionScope
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.question.RichLatexText
import com.questionbank.app.ui.format.toBengali

private data class SavedEntry(
    val key: String,
    val scope: String,
    val typeName: String,
    val subjectName: String,
    val chapterName: String,
    val partLabel: String,
    val questionText: String,
    val stimulusText: String,
    val savedAt: Long,
    val cqPart: SavedCqPart? = null,
    val mcq: SavedQuestion? = null,
)

/** One Saved library for CQ ক/খ bookmarks and complete MCQ snapshots. */
@Composable
fun SavedQuestionsScreen(
    cqParts: List<SavedCqPart>,
    mcqQuestions: List<SavedQuestion>,
    onOpenCq: (SavedCqPart) -> Unit,
    onRemoveCq: (SavedCqPart) -> Unit,
    onRemoveMcq: (String) -> Unit,
    onClearCq: () -> Unit,
    onClearMcq: () -> Unit,
) {
    var browseMode by rememberSaveable { mutableStateOf("type") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }
    var showClearConfirmation by rememberSaveable { mutableStateOf(false) }

    val allEntries = remember(cqParts, mcqQuestions) {
        buildList {
            cqParts.forEach { item ->
                add(
                    SavedEntry(
                        key = "cq:${item.key}",
                        scope = item.scope,
                        typeName = item.typeName,
                        subjectName = item.subjectName,
                        chapterName = item.chapterName.ifBlank { item.containerName },
                        partLabel = item.label,
                        questionText = item.questionText,
                        stimulusText = item.stimulusText,
                        savedAt = item.savedAt,
                        cqPart = item,
                    )
                )
            }
            mcqQuestions.forEach { item ->
                add(
                    SavedEntry(
                        key = item.bookmarkId,
                        scope = SavedQuestionScope.MCQ,
                        typeName = item.typeName,
                        subjectName = item.subjectName,
                        chapterName = item.chapterName,
                        partLabel = "MCQ",
                        questionText = item.questionText,
                        stimulusText = "",
                        savedAt = item.savedAt,
                        mcq = item,
                    )
                )
            }
        }
    }
    val filtered = remember(allEntries, filter, query) {
        allEntries.filter { item ->
            val filterMatches = when (filter) {
                "ka" -> item.scope != SavedQuestionScope.MCQ && item.partLabel == "ক"
                "kha" -> item.scope != SavedQuestionScope.MCQ && item.partLabel == "খ"
                "mcq" -> item.scope == SavedQuestionScope.MCQ
                else -> true
            }
            val searchable = listOf(
                item.questionText, item.stimulusText, item.subjectName, item.chapterName,
                item.typeName, item.partLabel,
            ).joinToString(" ")
            filterMatches && (query.isBlank() || searchable.contains(query.trim(), ignoreCase = true))
        }.sortedByDescending { it.savedAt }
    }
    val groups = remember(filtered, browseMode) {
        if (browseMode == "type") {
            filtered.groupBy { item ->
                when (item.scope) {
                    SavedQuestionScope.MCQ -> item.typeName.ifBlank { "MCQ · ধরন নির্ধারণ করা হয়নি" }
                    SavedCqPart.TYPE_CQ, SavedCqPart.CHAPTER_CQ -> item.typeName.ifBlank { "CQ · ধরন নির্ধারণ করা হয়নি" }
                    else -> "অন্যান্য"
                }
            }.toSortedMap()
        } else {
            filtered.groupBy { item ->
                listOf(
                    item.subjectName.ifBlank { "বিষয় অনির্ধারিত" },
                    item.chapterName.ifBlank { "অধ্যায় অনির্ধারিত" },
                ).joinToString(" · ")
            }.toSortedMap()
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppHeader(title = "Saved", subtitle = "ক, খ ও সম্পূর্ণ MCQ • আপনার সংগ্রহ")
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = browseMode == "type", onClick = { browseMode = "type" }, label = { Text("টাইপ অনুযায়ী") })
                    FilterChip(selected = browseMode == "chapter", onClick = { browseMode = "chapter" }, label = { Text("অধ্যায় অনুযায়ী") })
                    Spacer(Modifier.weight(1f))
                    Text("${filtered.size.toBengali()}টি", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "সব", "ka" to "ক", "kha" to "খ", "mcq" to "MCQ").forEach { (value, label) ->
                        FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(label) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("সেভ করা প্রশ্ন খুঁজুন") },
                    singleLine = true,
                )
            }
            if (allEntries.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { showClearConfirmation = true }) { Text("সব সরান") }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                if (allEntries.isEmpty()) "এখনো কোনো প্রশ্ন সেভ করা হয়নি" else "কোনো প্রশ্ন পাওয়া যায়নি",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "CQ-তে ক/খ দাগের পাশে ☆ এবং MCQ কার্ডে ☆ সেভ ব্যবহার করুন।",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                groups.forEach { (groupName, entries) ->
                    item(key = "saved-group:$groupName") {
                        Text(
                            groupName,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(entries, key = { it.key }) { item ->
                        SavedEntryCard(
                            item = item,
                            onOpen = { item.cqPart?.let(onOpenCq) },
                            onRemove = {
                                item.cqPart?.let(onRemoveCq)
                                item.mcq?.let { onRemoveMcq(it.bookmarkId) }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("সব Saved প্রশ্ন সরাবেন?") },
            text = { Text("CQ-এর ক/খ এবং Saved MCQ—সব বুকমার্ক মুছে যাবে। এই কাজটি ফিরিয়ে আনা যাবে না।") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirmation = false
                    onClearCq()
                    onClearMcq()
                }) { Text("সব সরান", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) { Text("বাতিল") }
            },
        )
    }
}

@Composable
private fun SavedEntryCard(item: SavedEntry, onOpen: () -> Unit, onRemove: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (item.scope == SavedQuestionScope.MCQ) "MCQ" else "${item.partLabel} দাগ",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    when (item.scope) {
                        SavedQuestionScope.MCQ -> "  সম্পূর্ণ MCQ"
                        SavedCqPart.TYPE_CQ -> "  Type CQ"
                        else -> "  Chapter CQ"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.weight(1f))
                Text("★", color = MaterialTheme.colorScheme.primary, fontSize = 17.sp)
            }
            Text(
                listOf(item.subjectName, item.chapterName).filter(String::isNotBlank).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RichLatexText(item.questionText, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface)
            item.mcq?.let { question ->
                val labels = listOf("ক", "খ", "গ", "ঘ")
                val options = listOf(question.optionA, question.optionB, question.optionC, question.optionD)
                options.forEachIndexed { index, option ->
                    if (option.isNotBlank()) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("${labels[index]}.", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            RichLatexText(option, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                if (question.correctOption in 0..3) {
                    Text("সঠিক উত্তর: ${labels[question.correctOption]}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                if (question.explanation.isNotBlank()) {
                    Text("ব্যাখ্যা", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    RichLatexText(question.explanation, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item.cqPart?.let { saved ->
                if (saved.stimulusText.isNotBlank()) {
                    Text("উদ্দীপক", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    RichLatexText(saved.stimulusText, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (item.cqPart != null) {
                    OutlinedButton(onClick = onOpen, modifier = Modifier.weight(1f)) { Text("মূল প্রশ্ন খুলুন") }
                }
                OutlinedButton(onClick = onRemove, modifier = if (item.cqPart == null) Modifier.fillMaxWidth() else Modifier) { Text("সরান") }
            }
        }
    }
}
