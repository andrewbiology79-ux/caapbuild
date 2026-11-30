package com.questionbank.app.ui.paper

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.paper.CreatePaperFormRules
import com.questionbank.app.domain.paper.CreateCategory

data class NewPaperFormData(
    val title: String,
    val categoryId: String,
    val subjectLine: String,
    val noteText: String,
    val durationText: String,
    val totalMarks: Double?,
)

/** Six-field paper form. Its selected CQ list is snapshotted in order when the caller submits. */
@Composable
fun NewPaperFormDialog(
    categories: List<CreateCategory>,
    initialTitle: String,
    initialCategoryId: String?,
    initialSubjectLine: String = "",
    initialNote: String,
    initialDuration: String,
    initialTotalMarks: String,
    selectedQuestionCount: Int,
    saving: Boolean,
    onDismiss: () -> Unit,
    onCreateCategory: (String, (String) -> Unit) -> Unit,
    onSubmit: (NewPaperFormData) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var categoryId by rememberSaveable { mutableStateOf(initialCategoryId.orEmpty()) }
    var subjectLine by rememberSaveable { mutableStateOf(initialSubjectLine) }
    var note by rememberSaveable { mutableStateOf(initialNote) }
    var duration by rememberSaveable { mutableStateOf(initialDuration) }
    var totalMarks by rememberSaveable { mutableStateOf(initialTotalMarks) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var newCategoryVisible by remember { mutableStateOf(false) }
    var newCategoryName by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedCategory = categories.firstOrNull { it.categoryId == categoryId }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("নতুন প্রশ্নপত্র তৈরি") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("প্রশ্নপত্রের শিরোনাম *") },
                    placeholder = { Text("যেমন: পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                )
                Text("ক্যাটাগরি *", style = MaterialTheme.typography.labelLarge)
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { categoryMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving,
                    ) {
                        Text(selectedCategory?.name ?: "ক্যাটাগরি বাছাই করুন ▾", modifier = Modifier.fillMaxWidth())
                    }
                    DropdownMenu(
                        expanded = categoryMenuOpen,
                        onDismissRequest = { categoryMenuOpen = false },
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.name) },
                                onClick = {
                                    categoryId = category.categoryId
                                    categoryMenuOpen = false
                                    validationError = null
                                },
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { newCategoryName = ""; newCategoryVisible = true },
                    enabled = !saving,
                ) { Text("＋ নতুন ক্যাটাগরি") }
                OutlinedTextField(
                    value = subjectLine,
                    onValueChange = { subjectLine = it },
                    label = { Text("বিষয় লাইন (প্রশ্নপত্রের ওপরে)") },
                    placeholder = { Text("যেমন: বিষয়: পদার্থবিজ্ঞান ১ম পত্র") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !saving,
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("দ্রষ্টব্য (প্রশ্নপত্রের হেডারের নিচে)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    enabled = !saving,
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("সময়") },
                    placeholder = { Text("২ ঘণ্টা ৩০ মিনিট") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                )
                OutlinedTextField(
                    value = totalMarks,
                    onValueChange = { totalMarks = it; validationError = null },
                    label = { Text("পূর্ণমান") },
                    placeholder = { Text("৫০") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                )
                Text(
                    "${selectedQuestionCount} টি নির্বাচিত CQ এই ক্রমে প্রশ্নপত্রে যোগ হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                validationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    val error = CreatePaperFormRules.validationError(title, categoryId, selectedQuestionCount, totalMarks)
                    if (error != null) validationError = error
                    else {
                        val parsedMarks = CreatePaperFormRules.parseTotalMarks(totalMarks)
                        onSubmit(
                            NewPaperFormData(
                                title = title.trim(),
                                categoryId = categoryId,
                                subjectLine = subjectLine.trim(),
                                noteText = note.trim(),
                                durationText = duration.trim(),
                                totalMarks = parsedMarks,
                            )
                        )
                    }
                },
            ) { Text(if (saving) "সংরক্ষণ হচ্ছে…" else "সংরক্ষণ করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("বাতিল") }
        },
    )

    if (newCategoryVisible) {
        AlertDialog(
            onDismissRequest = { newCategoryVisible = false },
            title = { Text("নতুন ক্যাটাগরি") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it.take(60) },
                    label = { Text("ক্যাটাগরির নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newCategoryName.isBlank()) return@TextButton
                    onCreateCategory(newCategoryName.trim()) { createdId ->
                        categoryId = createdId
                        newCategoryVisible = false
                    }
                }) { Text("তৈরি করুন") }
            },
            dismissButton = { TextButton(onClick = { newCategoryVisible = false }) { Text("বাতিল") } },
        )
    }
}
