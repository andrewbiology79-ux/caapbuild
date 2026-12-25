package com.questionbank.app.ui.mcq

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.mcq.McqAttempt
import com.questionbank.app.domain.mcq.McqQuestion
import com.questionbank.app.domain.saved.SavedQuestion
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.question.RichLatexText
import com.questionbank.app.ui.theme.LocalDarkTheme
import java.text.DateFormat
import java.util.Date

private val OPTION_LABELS = listOf("ক", "খ", "গ", "ঘ")

/** Fixed green/red for answer feedback: the app theme's tertiary and error containers are both pink in light mode. */
private class AnswerColors(val correct: Color, val correctBox: Color, val wrong: Color, val wrongBox: Color)

@Composable
private fun answerColors(): AnswerColors = if (LocalDarkTheme.current) {
    AnswerColors(Color(0xFF4ADE80), Color(0xFF14532D), Color(0xFFF87171), Color(0xFF450A0A))
} else {
    AnswerColors(Color(0xFF15803D), Color(0xFFDCFCE7), Color(0xFFB91C1C), Color(0xFFFEE2E2))
}

/** MCQ text with $inline$ and $$display$$ formulas, in the current theme's text colour. */
@Composable
private fun McqText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    RichLatexText(text, modifier, color = MaterialTheme.colorScheme.onSurface, fontSize = style.fontSize, fontWeight = fontWeight)
}

@Composable
fun McqHomeScreen(
    viewModel: McqViewModel,
    onAddQuestion: () -> Unit,
    onEditQuestion: (String) -> Unit,
    onPractice: () -> Unit,
    onHistory: () -> Unit,
    savedQuestionIds: Set<String> = emptySet(),
    onToggleSaved: (McqQuestion) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<McqQuestion?>(null) }
    val filtered = remember(state.questions, state.searchQuery) {
        val query = state.searchQuery.trim()
        if (query.isEmpty()) state.questions else state.questions.filter {
            it.text.contains(query, ignoreCase = true) ||
                it.subject.contains(query, ignoreCase = true) ||
                it.chapter.contains(query, ignoreCase = true) ||
                it.questionType.contains(query, ignoreCase = true) ||
                it.options.any { option -> option.contains(query, ignoreCase = true) }
        }
    }
    var browseMode by rememberSaveable { mutableStateOf("chapter") }
    val grouped = remember(filtered, browseMode) {
        if (browseMode == "type") {
            filtered.groupBy { it.questionType.trim().ifBlank { "ধরন নির্ধারণ করা হয়নি" } }.toSortedMap()
        } else {
            filtered.groupBy { "${it.subject} • ${it.chapter.ifBlank { "অধ্যায় দেওয়া হয়নি" }}" }.toSortedMap()
        }
    }

    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader(title = "MCQ", subtitle = "প্রশ্নব্যাংক • অনুশীলন • ফলাফল")
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
            McqStatsCard(
                totalQuestions = state.questionCount,
                subjects = state.subjectCount,
                attempts = state.attempts.size,
            )
            }

            item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("আজকের অনুশীলন", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "নিজের MCQ থেকে পরীক্ষা দিন, সঙ্গে সঙ্গে উত্তর ও ব্যাখ্যা দেখুন, শেষে স্কোর সংরক্ষণ করুন।",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onPractice, modifier = Modifier.fillMaxWidth()) {
                        Text("অনুশীলন শুরু করুন  →", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            }

            item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onAddQuestion, modifier = Modifier.weight(1f)) {
                    Text("＋ প্রশ্ন যোগ")
                }
                OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f)) {
                    Text("ফলাফল / History")
                }
            }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("type" to "টাইপ অনুযায়ী", "chapter" to "অধ্যায় অনুযায়ী").forEach { (key, label) ->
                        val selected = browseMode == key
                        Surface(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { browseMode = key },
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(label, modifier = Modifier.padding(vertical = 11.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }

            item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (browseMode == "type") "টাইপ অনুযায়ী প্রশ্ন" else "অধ্যায় অনুযায়ী প্রশ্ন", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${state.questionCount.toBengali()}টি", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
            item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("প্রশ্ন, বিষয় বা অধ্যায় খুঁজুন") },
                leadingIcon = { Text("⌕", fontSize = 23.sp) },
            )

            }
            state.errorMessage?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            if (state.loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (filtered.isEmpty()) {
                item {
                    EmptyMcqCard(
                        title = if (state.questions.isEmpty()) "এখনো কোনো MCQ যোগ করা হয়নি" else "কোনো মিল পাওয়া যায়নি",
                        message = if (state.questions.isEmpty()) {
                            "প্রথম প্রশ্নটি যোগ করুন। বিষয়, অধ্যায়, চারটি অপশন, সঠিক উত্তর ও ব্যাখ্যা সংরক্ষণ করতে পারবেন।"
                        } else {
                            "অন্য শব্দ দিয়ে খুঁজে দেখুন অথবা সার্চ মুছে দিন।"
                        },
                        actionLabel = if (state.questions.isEmpty()) "প্রথম MCQ যোগ করুন" else null,
                        onAction = if (state.questions.isEmpty()) onAddQuestion else null,
                    )
                }
            } else {
                grouped.forEach { (section, sectionQuestions) ->
                    item(key = "section-$section") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(section, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${sectionQuestions.size.toBengali()}টি", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(sectionQuestions, key = { it.id }) { question ->
                        McqQuestionListCard(
                            question = question,
                            isSaved = "mcq:${question.id}:MCQ" in savedQuestionIds,
                            onToggleSaved = { onToggleSaved(question) },
                            onEdit = { onEditQuestion(question.id) },
                            onDelete = { deleteTarget = question },
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { question ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("প্রশ্নটি মুছে ফেলবেন?") },
            text = { Text("‘${question.text.take(70)}’ প্রশ্নটি স্থায়ীভাবে মুছে যাবে এবং আর অনুশীলনে আসবে না।") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteQuestion(question.id)
                    deleteTarget = null
                }) { Text("মুছে ফেলুন", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("বাতিল") } },
        )
    }
}

@Composable
private fun McqStatsCard(totalQuestions: Int, subjects: Int, attempts: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 15.dp, horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            McqStat("মোট MCQ", totalQuestions.toBengali())
            McqStat("বিষয়", subjects.toBengali())
            McqStat("সাম্প্রতিক", attempts.toBengali())
        }
    }
}

@Composable
private fun McqStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun McqQuestionListCard(
    question: McqQuestion,
    isSaved: Boolean,
    onToggleSaved: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                McqTag(question.subject)
                if (question.chapter.isNotBlank()) McqTag(question.chapter)
                if (question.questionType.isNotBlank()) McqTag(question.questionType)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onToggleSaved) { Text(if (isSaved) "★ সেভড" else "☆ সেভ", color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            McqText(question.text, fontWeight = FontWeight.SemiBold)
            Text(
                "সঠিক উত্তর: ${OPTION_LABELS.getOrNull(question.correctOption) ?: "—"}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("সম্পাদনা") }
                TextButton(onClick = onDelete) { Text("মুছুন", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun McqTag(value: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(50)) {
        Text(
            value,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyMcqCard(title: String, message: String, actionLabel: String?, onAction: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier.size(54.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Text("?", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun McqEditorScreen(
    viewModel: McqViewModel,
    questionId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editing = questionId != "new"
    val question = state.questions.firstOrNull { it.id == questionId }
    var initialized by rememberSaveable(questionId) { mutableStateOf(!editing) }
    var subject by rememberSaveable(questionId) { mutableStateOf("") }
    var chapter by rememberSaveable(questionId) { mutableStateOf("") }
    var questionType by rememberSaveable(questionId) { mutableStateOf("") }
    var text by rememberSaveable(questionId) { mutableStateOf("") }
    var optionA by rememberSaveable(questionId) { mutableStateOf("") }
    var optionB by rememberSaveable(questionId) { mutableStateOf("") }
    var optionC by rememberSaveable(questionId) { mutableStateOf("") }
    var optionD by rememberSaveable(questionId) { mutableStateOf("") }
    // No answer key is preselected for a new question; the owner must explicitly choose one.
    var correctOption by rememberSaveable(questionId) { mutableIntStateOf(-1) }
    var explanation by rememberSaveable(questionId) { mutableStateOf("") }
    var error by rememberSaveable(questionId) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(question, state.loading, questionId) {
        if (editing && !initialized && question != null) {
            subject = question.subject
            chapter = question.chapter
            questionType = question.questionType
            text = question.text
            optionA = question.options.getOrElse(0) { "" }
            optionB = question.options.getOrElse(1) { "" }
            optionC = question.options.getOrElse(2) { "" }
            optionD = question.options.getOrElse(3) { "" }
            correctOption = question.correctOption
            explanation = question.explanation
            initialized = true
        }
    }

    val typed = listOf(subject, chapter, questionType, text, optionA, optionB, optionC, optionD, explanation)
    val dirty = if (!editing) {
        typed.any { it.isNotBlank() } || correctOption != -1
    } else {
        initialized && question != null && (
            typed != listOf(question.subject, question.chapter, question.questionType, question.text) + question.options + question.explanation ||
                correctOption != question.correctOption
            )
    }
    var showDiscardDialog by rememberSaveable(questionId) { mutableStateOf(false) }
    fun leave() {
        if (saving) return
        if (dirty) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = dirty || saving) { leave() }
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("সংরক্ষণ না করেই বের হবেন?") },
            text = { Text("যা লিখেছেন বা বদলেছেন তা হারিয়ে যাবে।") },
            confirmButton = { TextButton(onClick = { showDiscardDialog = false; onBack() }) { Text("বের হই") } },
            dismissButton = { TextButton(onClick = { showDiscardDialog = false }) { Text("লিখতে থাকি") } },
        )
    }

    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader(title = if (editing) "MCQ সম্পাদনা" else "নতুন MCQ", subtitle = "চারটি অপশন • একটি সঠিক উত্তর", onBack = { leave() })
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            if (editing && state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else if (editing && question == null) {
                EmptyMcqCard("প্রশ্নটি পাওয়া যায়নি", "প্রশ্নটি হয়তো মুছে ফেলা হয়েছে। MCQ তালিকায় ফিরে যান।", null, null)
            } else {
                OutlinedTextField(subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("বিষয় *") }, singleLine = true)
                OutlinedTextField(chapter, { chapter = it }, Modifier.fillMaxWidth(), label = { Text("অধ্যায় (ঐচ্ছিক)") }, singleLine = true)
                OutlinedTextField(questionType, { questionType = it }, Modifier.fillMaxWidth(), label = { Text("প্রশ্নের টাইপ / টপিক (ঐচ্ছিক)") }, singleLine = true)
                OutlinedTextField(
                    text,
                    { text = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("প্রশ্ন *") },
                    minLines = 3,
                )
                Text("অপশন লিখুন এবং সঠিক উত্তর নির্বাচন করুন", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val optionValues = listOf(optionA, optionB, optionC, optionD)
                optionValues.forEachIndexed { index, value ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RadioButton(
                            selected = correctOption == index,
                            onClick = { correctOption = index },
                            modifier = Modifier.semantics { contentDescription = "${OPTION_LABELS[index]} সঠিক উত্তর" },
                        )
                        OutlinedTextField(
                            value = value,
                            onValueChange = { updated ->
                                when (index) {
                                    0 -> optionA = updated
                                    1 -> optionB = updated
                                    2 -> optionC = updated
                                    else -> optionD = updated
                                }
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("অপশন ${OPTION_LABELS[index]} *") },
                            singleLine = false,
                        )
                    }
                }
                Text("সঠিক উত্তরটি গোল বাটনে বাছুন। সূত্র লিখতে \$...\$ ব্যবহার করুন।", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    explanation,
                    { explanation = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("ব্যাখ্যা / সমাধান (ঐচ্ছিক)") },
                    minLines = 3,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
        }
        Surface(shadowElevation = 4.dp, color = MaterialTheme.colorScheme.surface) {
            Button(
                onClick = {
                    saving = true
                    viewModel.saveQuestion(
                        id = questionId.takeUnless { it == "new" },
                        subject = subject,
                        chapter = chapter,
                        questionType = questionType,
                        questionText = text,
                        options = listOf(optionA, optionB, optionC, optionD),
                        correctOption = correctOption,
                        explanation = explanation,
                    ) { problem ->
                        saving = false
                        if (problem == null) onSaved() else error = problem
                    }
                },
                enabled = !saving && (!editing || question != null),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(50.dp),
            ) { Text(if (saving) "সংরক্ষণ হচ্ছে…" else if (editing) "পরিবর্তন সংরক্ষণ করুন" else "MCQ সংরক্ষণ করুন") }
        }
    }
}

@Composable
fun McqPracticeSetupScreen(viewModel: McqViewModel, onBack: () -> Unit, onStarted: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedLimit by rememberSaveable { mutableIntStateOf(10) }
    var starting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader("অনুশীলন প্রস্তুতি", "প্রশ্নের সংখ্যা নির্বাচন করুন", onBack = onBack)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            McqStatsCard(state.questionCount, state.subjectCount, state.attempts.size)
            Text("কতটি প্রশ্নে পরীক্ষা দেবেন?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            listOf(5, 10, 20, -1).forEach { limit ->
                val enabled = state.questionCount > 0
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { selectedLimit = limit },
                    border = BorderStroke(if (selectedLimit == limit) 2.dp else 1.dp, if (selectedLimit == limit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = if (selectedLimit == limit) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedLimit == limit, onClick = { selectedLimit = limit }, enabled = enabled)
                        Column(Modifier.weight(1f)) {
                            Text(if (limit == -1) "সব প্রশ্ন" else "সর্বোচ্চ ${limit.toBengali()}টি প্রশ্ন", fontWeight = FontWeight.SemiBold)
                            Text(if (limit == -1) "ব্যাংকের সব MCQ থেকে র‍্যান্ডম ক্রমে" else "প্রশ্ন কম থাকলে যতগুলো আছে, ততগুলোই দেখানো হবে", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (state.questionCount == 0) {
                Text("প্রথমে MCQ ট্যাব থেকে প্রশ্ন যোগ করুন।", color = MaterialTheme.colorScheme.error)
            } else {
                Text("প্রশ্নগুলো প্রতিবার এলোমেলো ক্রমে দেখানো হবে। উত্তর যাচাই করার পর সঠিক উত্তর ও ব্যাখ্যা দেখা যাবে।", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
            Button(
                onClick = {
                    starting = true
                    // -1 is the explicit all-questions sentinel handled by the repository's unbounded DAO query.
                    viewModel.startPractice(selectedLimit) { started ->
                        starting = false
                        if (started) onStarted()
                    }
                },
                enabled = state.questionCount > 0 && !starting,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).height(52.dp),
            ) { Text(if (starting) "প্রস্তুত হচ্ছে…" else "পরীক্ষা শুরু করুন  →") }
    }
}

@Composable
fun McqPracticeScreen(viewModel: McqViewModel, onExit: () -> Unit, onFinished: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val quiz = state.quiz
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.latestResult, quiz) {
        if (state.latestResult != null && quiz == null) onFinished()
    }
    BackHandler(enabled = true) { showExitDialog = true }

    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader(
            title = "MCQ পরীক্ষা",
            subtitle = if (quiz != null) "প্রশ্ন ${ (quiz.currentIndex + 1).toBengali() } / ${quiz.questions.size.toBengali()}" else "অনুশীলন চলছে",
            onBack = { showExitDialog = true },
        )
        if (quiz == null) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (state.latestResult != null) "ফলাফল প্রস্তুত হচ্ছে…" else "অসমাপ্ত অনুশীলনটি এই সেশনে পুনরুদ্ধার করা যায়নি।",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.latestResult == null) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onExit) { Text("MCQ হোমে ফিরুন") }
                }
            }
        } else {
            val question = quiz.currentQuestion
            if (question != null) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("প্রগতি", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(quiz.currentIndex + 1).toBengali()} / ${quiz.questions.size.toBengali()}", fontWeight = FontWeight.SemiBold)
                    }
                    LinearProgressIndicator(
                        progress = { (quiz.currentIndex + 1).toFloat() / quiz.questions.size.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        McqTag(question.subject)
                        if (question.chapter.isNotBlank()) McqTag(question.chapter)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        McqText(
                            question.text,
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text("সঠিক উত্তর নির্বাচন করুন", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val answers = answerColors()
                    question.options.forEachIndexed { index, option ->
                        val isChecked = quiz.checked[quiz.currentIndex]
                        val isCorrect = index == question.correctOption
                        val selected = if (isChecked) quiz.responses[quiz.currentIndex] == index else quiz.selectedOption == index
                        val background = when {
                            isChecked && isCorrect -> answers.correctBox
                            isChecked && selected && !isCorrect -> answers.wrongBox
                            selected -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                        val borderColor = when {
                            isChecked && isCorrect -> answers.correct
                            isChecked && selected && !isCorrect -> answers.wrong
                            selected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !isChecked) { viewModel.selectOption(index) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = background, contentColor = MaterialTheme.colorScheme.onSurface),
                            border = BorderStroke(if (selected || (isChecked && isCorrect)) 1.5.dp else 1.dp, borderColor),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { viewModel.selectOption(index) },
                                    enabled = !isChecked,
                                )
                                val letterColor = if (selected || (isChecked && isCorrect)) borderColor else MaterialTheme.colorScheme.onSurfaceVariant
                                Text(OPTION_LABELS[index], fontWeight = FontWeight.Bold, color = letterColor)
                                McqText(option, modifier = Modifier.weight(1f))
                                if (isChecked && isCorrect) Text("✓", color = answers.correct, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                                if (isChecked && selected && !isCorrect) Text("✕", color = answers.wrong, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            }
                        }
                    }
                    if (quiz.checked[quiz.currentIndex]) {
                        val selected = quiz.responses[quiz.currentIndex]
                        val correct = selected == question.correctOption
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected == null) MaterialTheme.colorScheme.surfaceVariant else if (correct) answers.correctBox else answers.wrongBox,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    when {
                                        selected == null -> "প্রশ্নটি এড়িয়ে গেছেন"
                                        correct -> "সঠিক উত্তর!"
                                        else -> "উত্তরটি সঠিক নয়"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else if (correct) answers.correct else answers.wrong,
                                )
                                McqText("সঠিক উত্তর: ${OPTION_LABELS[question.correctOption]} — ${question.options[question.correctOption]}", style = MaterialTheme.typography.bodyMedium)
                                if (question.explanation.isNotBlank()) {
                                    Text("ব্যাখ্যা", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    McqText(question.explanation, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Surface(shadowElevation = 4.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!quiz.checked[quiz.currentIndex]) {
                            OutlinedButton(
                                onClick = viewModel::skipQuestion,
                                modifier = Modifier.weight(1f).height(50.dp),
                            ) { Text("এড়িয়ে যান") }
                            Button(
                                onClick = viewModel::checkAnswer,
                                enabled = quiz.selectedOption != null,
                                modifier = Modifier.weight(1.25f).height(50.dp),
                            ) { Text("উত্তর যাচাই") }
                        } else {
                            Button(
                                onClick = viewModel::nextQuestion,
                                enabled = !quiz.isFinishing,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) { Text(if (quiz.isFinishing) "ফলাফল সংরক্ষণ হচ্ছে…" else if (quiz.isLastQuestion) "ফলাফল দেখুন" else "পরের প্রশ্ন  →") }
                        }
                    }
                }
            }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("অনুশীলন বন্ধ করবেন?") },
            text = { Text("এখন বের হলে অসমাপ্ত পরীক্ষার স্কোর attempt history-তে সংরক্ষিত হবে না।") },
            confirmButton = { TextButton(onClick = onExit) { Text("বের হই") } },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("চালিয়ে যাই") } },
        )
    }
}

@Composable
fun McqResultScreen(viewModel: McqViewModel, onHome: () -> Unit, onPracticeAgain: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val score = state.latestResult
    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader("পরীক্ষার ফলাফল", "আপনার MCQ অনুশীলনের সারাংশ")
        if (score == null) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("ফলাফল পাওয়া যায়নি। পরীক্ষাটি হয়তো সম্পন্ন হওয়ার আগে অ্যাপ বন্ধ হয়েছে।", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onHome) { Text("MCQ হোমে ফিরুন") }
            }
        } else {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(154.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${score.percentage.toBengali()}%", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("স্কোর", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(
                    when {
                        score.percentage >= 80 -> "দারুণ করেছেন!"
                        score.percentage >= 50 -> "ভালো চেষ্টা!"
                        else -> "চর্চা চালিয়ে যান"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        McqResultRow("মোট প্রশ্ন", score.total)
                        McqResultRow("সঠিক উত্তর", score.correct, answerColors().correct)
                        McqResultRow("ভুল উত্তর", score.wrong, MaterialTheme.colorScheme.error)
                        McqResultRow("এড়িয়ে গেছেন", score.skipped, MaterialTheme.colorScheme.onSurfaceVariant)
                        McqResultRow("সময়", (score.elapsedSeconds / 60).toInt().toBengali() + " মিনিট " + (score.elapsedSeconds % 60).toInt().toBengali() + " সেকেন্ড")
                    }
                }
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(onClick = onPracticeAgain, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("আবার অনুশীলন করুন") }
                OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("MCQ হোমে ফিরুন") }
            }
        }
    }
}

@Composable
private fun McqResultRow(label: String, value: Int, color: Color = MaterialTheme.colorScheme.onSurface) {
    McqResultRow(label, value.toBengali(), color)
}

@Composable
private fun McqResultRow(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun McqHistoryScreen(viewModel: McqViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        AppHeader("Attempt History", "সর্বশেষ ৫০টি সম্পন্ন পরীক্ষা", onBack = onBack)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.attempts.isEmpty()) {
                EmptyMcqCard("এখনো কোনো ফলাফল নেই", "একটি MCQ অনুশীলন সম্পন্ন করলে এখানে স্কোর ও সঠিক/ভুল উত্তরের হিসাব দেখা যাবে।", null, null)
            } else {
                state.attempts.forEach { attempt -> McqAttemptCard(attempt) }
            }
        }
    }
}

@Composable
private fun McqAttemptCard(attempt: McqAttempt) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${attempt.percentage.toInt().toBengali()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(10.dp))
                Text("${attempt.correctAnswers.toBengali()} / ${attempt.totalQuestions.toBengali()} সঠিক", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${(attempt.elapsedSeconds / 60).toInt().toBengali()}মি", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "সঠিক ${attempt.correctAnswers.toBengali()}  •  ভুল ${attempt.wrongAnswers.toBengali()}  •  বাদ ${attempt.skippedQuestions.toBengali()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(attempt.completedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
