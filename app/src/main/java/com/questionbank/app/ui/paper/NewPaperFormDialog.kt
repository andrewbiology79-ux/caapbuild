package com.questionbank.app.ui.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error as semanticsError
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperForm
import com.questionbank.app.domain.paper.NewPaperFormErrors
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.NewPaperHistoryMap
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.NewPaperTexts
import com.questionbank.app.ui.components.AppHeader

/** Full-screen, IME-aware creation surface. Business validation and request mapping remain in NewPaperForm. */
@Composable
internal fun NewPaperFormDialog(
    questionCount: Int,
    totalMarks: Double,
    history: NewPaperHistoryMap,
    onRemoveHistory: (NewPaperField, String) -> Unit,
    categories: List<CreateCategory>,
    initialCategoryId: String?,
    defaultTitle: String,
    defaultNote: String,
    saving: Boolean,
    addingCategorySaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (NewPaperRequest, NewPaperFormInput) -> Unit,
    onAddCategory: (String, (String) -> Unit) -> Unit,
) {
    val start = remember { NewPaperForm.initial(defaultTitle, defaultNote, initialCategoryId, history) }
    var title by rememberSaveable { mutableStateOf(start.title) }
    var categoryId by rememberSaveable { mutableStateOf(start.categoryId) }
    var subjectLine by rememberSaveable { mutableStateOf(start.subjectLine) }
    var note by rememberSaveable { mutableStateOf(start.noteText) }
    var duration by rememberSaveable { mutableStateOf(start.durationText) }
    var marks by rememberSaveable { mutableStateOf(start.marksText) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var categoryMenuOpen by rememberSaveable { mutableStateOf(false) }
    var addingCategory by rememberSaveable { mutableStateOf(false) }
    var newCategory by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current

    val input = NewPaperFormInput(title, categoryId, subjectLine, note, duration, marks)
    val errors = if (tried) NewPaperForm.validate(input) else NewPaperFormErrors()
    val categoryName = categories.firstOrNull { it.categoryId == categoryId }?.name
    val labels = createFormFields.map { it.first }
    val hints = createFormFields.map { it.second }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AppHeader(
                    title = "নতুন প্রশ্নপত্র",
                    subtitle = "প্রশ্নপত্রের তথ্য দিন",
                    onBack = { if (!saving) onDismiss() },
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp)
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (questionCount > 0) {
                            SelectedQuestionSummary(questionCount = questionCount, totalMarks = totalMarks)
                        }

                        FormSectionHeader(title = "প্রাথমিক তথ্য", index = "১")

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it.take(NewPaperForm.MAX_TITLE) },
                            modifier = Modifier.fillMaxWidth().semantics {
                                errors.title?.let { semanticsError(it) }
                            },
                            trailingIcon = {
                                HistoryDropdown(
                                    history[NewPaperField.TITLE].orEmpty(),
                                    { title = it.take(NewPaperForm.MAX_TITLE) },
                                    { onRemoveHistory(NewPaperField.TITLE, it) },
                                    description = "শিরোনামের আগের লেখা",
                                )
                            },
                            label = { Text(labels[0]) },
                            placeholder = { Text(hints[0], fontSize = 12.sp) },
                            isError = errors.title != null,
                            supportingText = {
                                if (errors.title != null) Text(errors.title!!)
                                else Text("${title.length}/${NewPaperForm.MAX_TITLE}", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            },
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(labels[1], color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text("আবশ্যক", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                            }
                            Box {
                                OutlinedButton(
                                    onClick = { categoryMenuOpen = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).semantics {
                                        errors.category?.let { semanticsError(it) }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(
                                        categoryName ?: hints[1].removeSuffix(" ▾"),
                                        modifier = Modifier.weight(1f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    CreateGlyph("chevron", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = { categoryMenuOpen = false }) {
                                    categories.forEach { category ->
                                        DropdownMenuItem(
                                            text = { Text(category.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            onClick = {
                                                categoryId = category.categoryId
                                                categoryMenuOpen = false
                                                addingCategory = false
                                            },
                                        )
                                    }
                                    if (categories.isNotEmpty()) HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("＋ নতুন ক্যাটাগরি", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                                        onClick = { categoryMenuOpen = false; addingCategory = true },
                                    )
                                }
                            }
                            if (errors.category != null) {
                                Text(errors.category!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            }
                            if (addingCategory) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("নতুন ক্যাটাগরি যোগ করুন", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        OutlinedTextField(
                                            value = newCategory,
                                            onValueChange = { newCategory = it.take(60) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            label = { Text("ক্যাটাগরির নাম") },
                                            placeholder = { Text("নতুন ক্যাটাগরির নাম", fontSize = 12.sp) },
                                            supportingText = { Text("${newCategory.length}/60", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End) },
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(onClick = { addingCategory = false; newCategory = "" }, enabled = !addingCategorySaving, modifier = Modifier.weight(1f)) {
                                                Text("বাতিল")
                                            }
                                            Button(
                                                enabled = newCategory.isNotBlank() && !addingCategorySaving,
                                                onClick = {
                                                    val submittedName = newCategory.trim()
                                                    if (submittedName.isNotEmpty()) {
                                                        onAddCategory(submittedName) { id ->
                                                            categoryId = id
                                                            addingCategory = false
                                                            newCategory = ""
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                            ) { Text(if (addingCategorySaving) "যোগ হচ্ছে…" else "যোগ করুন") }
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = subjectLine,
                            onValueChange = { subjectLine = it.take(NewPaperForm.MAX_SUBJECT) },
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                HistoryDropdown(
                                    history[NewPaperField.SUBJECT].orEmpty(),
                                    { subjectLine = it.take(NewPaperForm.MAX_SUBJECT) },
                                    { onRemoveHistory(NewPaperField.SUBJECT, it) },
                                    description = "বিষয় লাইনের আগের লেখা",
                                )
                            },
                            label = { Text(labels[2], fontSize = 13.sp, maxLines = 2, lineHeight = 16.sp) },
                            placeholder = { Text(hints[2], fontSize = 12.sp) },
                            supportingText = { Text("ঐচ্ছিক · সর্বোচ্চ ${NewPaperForm.MAX_SUBJECT} অক্ষর") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        )

                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it.take(NewPaperForm.MAX_NOTE) },
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                HistoryDropdown(
                                    history[NewPaperField.NOTE].orEmpty(),
                                    { note = it.take(NewPaperForm.MAX_NOTE) },
                                    { onRemoveHistory(NewPaperField.NOTE, it) },
                                    description = "দ্রষ্টব্যের আগের লেখা",
                                )
                            },
                            label = { Text(labels[3], fontSize = 13.sp, maxLines = 2, lineHeight = 16.sp) },
                            placeholder = { Text("প্রয়োজনীয় নির্দেশনা লিখুন…", fontSize = 12.sp) },
                            supportingText = { Text("ঐচ্ছিক · সর্বোচ্চ ${NewPaperForm.MAX_NOTE} অক্ষর") },
                            minLines = 2,
                            maxLines = 5,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        )

                        FormSectionHeader(title = "পরীক্ষার বিবরণ", index = "২")

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth < 520.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    DurationField(
                                        value = duration,
                                        onValueChange = { duration = it.take(NewPaperForm.MAX_DURATION) },
                                        history = history[NewPaperField.DURATION].orEmpty(),
                                        onRemoveHistory = { onRemoveHistory(NewPaperField.DURATION, it) },
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    )
                                    MarksField(
                                        value = marks,
                                        onValueChange = { marks = it.take(NewPaperForm.MAX_MARKS_TEXT) },
                                        history = history[NewPaperField.MARKS].orEmpty(),
                                        onRemoveHistory = { onRemoveHistory(NewPaperField.MARKS, it) },
                                        error = errors.marks,
                                        onDone = { focusManager.clearFocus() },
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    DurationField(
                                        value = duration,
                                        onValueChange = { duration = it.take(NewPaperForm.MAX_DURATION) },
                                        history = history[NewPaperField.DURATION].orEmpty(),
                                        onRemoveHistory = { onRemoveHistory(NewPaperField.DURATION, it) },
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                        modifier = Modifier.weight(1.15f),
                                    )
                                    MarksField(
                                        value = marks,
                                        onValueChange = { marks = it.take(NewPaperForm.MAX_MARKS_TEXT) },
                                        history = history[NewPaperField.MARKS].orEmpty(),
                                        onRemoveHistory = { onRemoveHistory(NewPaperField.MARKS, it) },
                                        error = errors.marks,
                                        onDone = { focusManager.clearFocus() },
                                        modifier = Modifier.weight(0.85f),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    shadowElevation = 5.dp,
                    modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Row(
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !saving,
                                modifier = Modifier.weight(0.85f).heightIn(min = 50.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text(NewPaperTexts.CANCEL) }
                            Button(
                                enabled = !saving,
                                onClick = {
                                    tried = true
                                    NewPaperForm.toRequest(input)?.let { request ->
                                        val rememberedInput = NewPaperFormInput(
                                            title = request.title,
                                            categoryId = request.categoryId,
                                            subjectLine = request.subjectLine,
                                            noteText = request.noteText,
                                            durationText = request.durationText,
                                            marksText = marks.trim(),
                                        )
                                        onSave(request, rememberedInput)
                                    }
                                },
                                modifier = Modifier.weight(1.35f).heightIn(min = 50.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                if (saving) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(if (saving) "সংরক্ষণ হচ্ছে…" else "প্রশ্নপত্র তৈরি করুন", maxLines = 2, lineHeight = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationField(
    value: String,
    onValueChange: (String) -> Unit,
    history: List<String>,
    onRemoveHistory: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        trailingIcon = {
            HistoryDropdown(history, { onValueChange(it.take(NewPaperForm.MAX_DURATION)) }, onRemoveHistory, "সময়ের আগের লেখা")
        },
        label = { Text("সময়") },
        placeholder = { Text("যেমন: ২ ঘণ্টা ৩০ মিনিট", fontSize = 11.sp) },
        supportingText = { Text("ঐচ্ছিক · সর্বোচ্চ ${NewPaperForm.MAX_DURATION} অক্ষর") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
    )
}

@Composable
private fun MarksField(
    value: String,
    onValueChange: (String) -> Unit,
    history: List<String>,
    onRemoveHistory: (String) -> Unit,
    error: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().semantics {
            error?.let { semanticsError(it) }
        },
        trailingIcon = {
            HistoryDropdown(history, { onValueChange(it.take(NewPaperForm.MAX_MARKS_TEXT)) }, onRemoveHistory, "পূর্ণমানের আগের লেখা")
        },
        label = { Text("পূর্ণমান") },
        placeholder = { Text("৫০", fontSize = 11.sp) },
        isError = error != null,
        supportingText = {
            if (error != null) Text(error)
            else Text("ঐচ্ছিক · সর্বোচ্চ ১০০০০০")
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

@Composable
private fun SelectedQuestionSummary(questionCount: Int, totalMarks: Double) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CreateGlyph("paper", MaterialTheme.colorScheme.primary, Modifier.size(25.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(NewPaperTexts.willAdd(questionCount), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(NewPaperTexts.totalMarks(totalMarks), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FormSectionHeader(title: String, index: String) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) { Text(index, color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun HistoryDropdown(
    items: List<String>,
    onPick: (String) -> Unit,
    onDelete: (String) -> Unit,
    description: String,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        androidx.compose.material3.IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = description },
        ) { CreateGlyph("clock", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(20.dp)) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            if (items.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("আগের কোনো লেখা নেই", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) },
                    onClick = { open = false },
                    enabled = false,
                )
            }
            items.forEach { savedText ->
                DropdownMenuItem(
                    text = { Text(savedText, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = { onPick(savedText); open = false },
                    trailingIcon = {
                        TextButton(
                            onClick = { onDelete(savedText) },
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) { Text("মুছুন", color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    },
                )
            }
        }
    }
}
