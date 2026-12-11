package com.questionbank.app.ui.paper

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import com.questionbank.app.data.repository.PaperSnapshotCodec
import com.questionbank.app.domain.paper.DraftCard
import com.questionbank.app.domain.paper.EditorInfo
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.PaperEditor
import com.questionbank.app.domain.paper.PaperEditorDraft
import com.questionbank.app.domain.paper.PaperEditorTexts
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.question.RichLatexText
import org.json.JSONObject

/**
 * Plan 2026-12-01, step F (part 2): the question-paper editor, opened from the Create list and after the new-paper form.
 *
 * It edits a DRAFT ([PaperEditorDraft]); nothing is written until "সংরক্ষণ". A card = one full CQ (stimulus once, then ক/খ/গ/ঘ).
 * Per card: marks box, up / down (sections are hidden, so a card moves inside the one list), "শুধু এই প্রশ্নপত্রের জন্য সম্পাদনা",
 * "সমাধান দেখো", "বাদ দাও", and the "আগে ব্যবহৃত" warning. A marks sum that differs from the declared full marks is only a warning.
 * ⋮ menu: "প্রশ্নপত্রের তথ্য". Back with unsaved changes asks first (an open dialog takes Back before the screen does).
 */
@Composable
fun PaperEditorScreen(
    viewModel: PaperEditorViewModel,
    onBack: () -> Unit,
    onGoToCollection: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    val pickedCount by viewModel.pickedCount.collectAsState()
    val context = LocalContext.current

    var menuOpen by remember { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var leaveAsk by rememberSaveable { mutableStateOf(false) }
    var removeAsk by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    val draft = state.draft
    val dirty = draft?.isDirty() == true

    fun requestBack() {
        if (dirty) leaveAsk = true else onBack()
    }
    BackHandler(enabled = true) { requestBack() }

    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = draft?.info?.title?.ifBlank { null } ?: PaperEditorTexts.SCREEN_TITLE_FALLBACK,
            onBack = { requestBack() },
            actions = {
                if (draft != null) {
                    TextButton(
                        enabled = dirty && !state.saving,
                        onClick = { viewModel.save() },
                    ) {
                        Text(
                            PaperEditorTexts.SAVE,
                            color = if (dirty && !state.saving) Color.White else Color.White.copy(alpha = 0.5f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(PaperEditorTexts.MENU_INFO) },
                                onClick = {
                                    menuOpen = false
                                    infoOpen = true
                                },
                            )
                        }
                    }
                }
            },
        )

        when {
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            draft == null -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(PaperEditorTexts.NOT_FOUND, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> EditorBody(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                draft = draft,
                views = state.views,
                showErrors = state.showErrors,
                pickedCount = pickedCount,
                adding = state.adding,
                onMarksText = { id, text -> viewModel.setMarksText(id, text) },
                onMove = { id, direction -> viewModel.move(id, direction) },
                onEdit = { id -> editingId = id },
                onRemove = { id -> removeAsk = id },
                onAddSelected = { viewModel.addSelectedCards() },
                onGoToCollection = onGoToCollection,
            )
        }
    }

    if (infoOpen && draft != null) {
        InfoDialog(
            start = draft.info,
            onDismiss = { infoOpen = false },
            onApply = { info ->
                viewModel.updateInfo(info)
                infoOpen = false
            },
        )
    }

    removeAsk?.let { itemId ->
        AlertDialog(
            onDismissRequest = { removeAsk = null },
            title = { Text(PaperEditorTexts.REMOVE_TITLE) },
            text = { Text(PaperEditorTexts.REMOVE_BODY) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.remove(itemId)
                    removeAsk = null
                }) { Text(PaperEditorTexts.BTN_REMOVE, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removeAsk = null }) { Text(PaperEditorTexts.CANCEL) } },
        )
    }

    val editingCard = editingId?.let { id -> draft?.cards?.firstOrNull { it.itemId == id } }
    if (editingCard != null && draft != null) {
        val view = state.views[editingCard.itemId]
        OverrideDialog(
            start = startOverrideOf(draft.overrides[editingCard.itemId], view),
            onDismiss = { editingId = null },
            onApply = { edit -> viewModel.applyOverride(editingCard.itemId, edit) },
            onApplied = { editingId = null },
        )
    }

    if (leaveAsk) {
        AlertDialog(
            onDismissRequest = { leaveAsk = false },
            title = { Text(PaperEditorTexts.LEAVE_TITLE) },
            text = { Text(PaperEditorTexts.LEAVE_BODY) },
            confirmButton = {
                TextButton(onClick = {
                    leaveAsk = false
                    // The title or a marks box may stop the save; then the person stays and sees the error.
                    viewModel.save(onSaved = onBack)
                }) { Text(PaperEditorTexts.LEAVE_SAVE) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { leaveAsk = false }) { Text(PaperEditorTexts.LEAVE_STAY) }
                    TextButton(onClick = {
                        leaveAsk = false
                        onBack()
                    }) { Text(PaperEditorTexts.LEAVE_DISCARD, color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

@Composable
private fun EditorBody(
    modifier: Modifier,
    draft: PaperEditorDraft,
    views: Map<String, EditorCardView>,
    showErrors: Boolean,
    pickedCount: Int,
    adding: Boolean,
    onMarksText: (String, String) -> Unit,
    onMove: (String, Int) -> Unit,
    onEdit: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAddSelected: () -> Unit,
    onGoToCollection: () -> Unit,
) {
    val invalid = draft.invalidMarksIds()
    Column(modifier = modifier) {
        SummaryStrip(draft = draft, showErrors = showErrors)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (draft.cards.isEmpty()) {
                item(key = "empty") {
                    Text(
                        PaperEditorTexts.EMPTY,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    )
                }
            }
            items(draft.cards, key = { it.itemId }) { card ->
                EditorCardItem(
                    number = draft.cards.indexOfFirst { it.itemId == card.itemId },
                    card = card,
                    view = views[card.itemId],
                    draftOverride = draft.overrides[card.itemId],
                    marksInvalid = card.itemId in invalid,
                    canUp = draft.canMove(card.itemId, -1),
                    canDown = draft.canMove(card.itemId, 1),
                    onMarksText = { text -> onMarksText(card.itemId, text) },
                    onMove = { direction -> onMove(card.itemId, direction) },
                    onEdit = { onEdit(card.itemId) },
                    onRemove = { onRemove(card.itemId) },
                )
            }
            item(key = "add") {
                AddSelectedRow(
                    pickedCount = pickedCount,
                    adding = adding,
                    onAddSelected = onAddSelected,
                    onGoToCollection = onGoToCollection,
                )
            }
        }
    }
}

/** Count, sum of marks, and the warnings: a marks sum that differs from the declared full marks (warning only), a blocking error after a failed save try. */
@Composable
private fun SummaryStrip(draft: PaperEditorDraft, showErrors: Boolean) {
    val warning = draft.marksWarning()
    val blocking = if (showErrors) draft.blockingError() else null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            PaperEditorTexts.summary(draft.cards.size, PaperEditor.bn(draft.total())),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (warning != null) {
            Text("⚠ $warning", color = MaterialTheme.colorScheme.tertiary, fontSize = 12.sp)
        }
        if (blocking != null) {
            Text(blocking, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
    }
}

@Composable
private fun EditorCardItem(
    number: Int,
    card: DraftCard,
    view: EditorCardView?,
    draftOverride: EditorOverride?,
    marksInvalid: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onMarksText: (String) -> Unit,
    onMove: (Int) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    var solutionShown by rememberSaveable(card.itemId) { mutableStateOf(false) }
    val json = view?.snapshotJson.orEmpty()
    val saved = view?.savedOverride
    // The paper-only edit typed in this draft wins over the saved one.
    val stimulus = draftOverride?.stimulusText ?: saved?.stimulusTextOverride ?: PaperSnapshotCodec.stimulusText(json)
    val questionOverride = draftOverride?.questionText ?: saved?.questionTextOverride?.takeIf { it.isNotBlank() }
    val parts = remember(json) { PaperSnapshotCodec.parts(json) }
    val solutionText = remember(json, draftOverride, saved) {
        val effective: PaperItemOverridesEntity? = when {
            draftOverride != null -> PaperItemOverridesEntity(
                card.itemId, draftOverride.questionText, draftOverride.stimulusText, draftOverride.shortAnswer, draftOverride.solutionJson, null, 0L,
            )
            else -> saved
        }
        PaperSnapshotCodec.solutionPreview(json, effective)
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                PaperEditorTexts.cardNumber(number),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = card.marksText,
                onValueChange = { onMarksText(it.take(10)) },
                label = { Text(PaperEditorTexts.MARKS_LABEL, fontSize = 11.sp) },
                isError = marksInvalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(92.dp),
            )
            TextButton(
                enabled = canUp,
                onClick = { onMove(-1) },
                modifier = Modifier.semantics { contentDescription = "উপরে সরাও" },
            ) { Text(PaperEditorTexts.BTN_UP, fontSize = 18.sp) }
            TextButton(
                enabled = canDown,
                onClick = { onMove(1) },
                modifier = Modifier.semantics { contentDescription = "নিচে সরাও" },
            ) { Text(PaperEditorTexts.BTN_DOWN, fontSize = 18.sp) }
        }

        view?.topStimulusImages?.forEach { image -> PaperImageThumbnail(image) }
        if (stimulus.isNotBlank()) {
            RichLatexText(
                text = stimulus,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(10.dp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        view?.stimulusImages?.forEach { image -> PaperImageThumbnail(image) }

        if (questionOverride != null) {
            RichLatexText(text = questionOverride, color = MaterialTheme.colorScheme.onSurface)
        } else {
            parts.forEach { part ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (part.label.isNotEmpty()) {
                        Text(part.label + ")", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    RichLatexText(text = part.text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                    Text(PaperEditor.bn(part.marks), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }

        view?.usedBefore?.let { text ->
            Text("⚠ $text", color = MaterialTheme.colorScheme.tertiary, fontSize = 12.sp)
        }

        if (solutionShown) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (solutionText.isBlank() && view?.solutionImages.isNullOrEmpty()) {
                    Text(PaperEditorTexts.NO_SOLUTION, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                } else {
                    if (solutionText.isNotBlank()) RichLatexText(text = solutionText, color = MaterialTheme.colorScheme.onSurface)
                    view?.solutionImages?.forEach { image -> PaperImageThumbnail(image) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onEdit) { Text(PaperEditorTexts.BTN_EDIT, fontSize = 12.sp) }
            TextButton(onClick = { solutionShown = !solutionShown }) {
                Text(if (solutionShown) PaperEditorTexts.BTN_SOLUTION_HIDE else PaperEditorTexts.BTN_SOLUTION_SHOW, fontSize = 12.sp)
            }
            TextButton(onClick = onRemove) {
                Text(PaperEditorTexts.BTN_REMOVE, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        }
    }
}

/** The end of the list: the cards picked in the collection can be added here; with none picked, a button opens the collection. */
@Composable
private fun AddSelectedRow(
    pickedCount: Int,
    adding: Boolean,
    onAddSelected: () -> Unit,
    onGoToCollection: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (pickedCount > 0) {
            Button(enabled = !adding, onClick = onAddSelected, modifier = Modifier.fillMaxWidth()) {
                Text(PaperEditorTexts.addButton(pickedCount))
            }
        } else {
            Text(PaperEditorTexts.ADD_NONE_HINT, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            OutlinedButton(onClick = onGoToCollection, modifier = Modifier.fillMaxWidth()) {
                Text(PaperEditorTexts.ADD_GO_COLLECTION)
            }
        }
    }
}

/** The five boxes of the paper's details. "ঠিক আছে" puts them into the draft (saved with the rest); a blank title is refused. */
@Composable
private fun InfoDialog(start: EditorInfo, onDismiss: () -> Unit, onApply: (EditorInfo) -> Unit) {
    var title by rememberSaveable { mutableStateOf(start.title) }
    var subject by rememberSaveable { mutableStateOf(start.subjectLine) }
    var duration by rememberSaveable { mutableStateOf(start.durationText) }
    var note by rememberSaveable { mutableStateOf(start.noteText) }
    var marks by rememberSaveable { mutableStateOf(start.marksText) }
    var triedApply by rememberSaveable { mutableStateOf(false) }
    val candidate = EditorInfo(title, subject, duration, note, marks)
    val error = PaperEditor.blockingError(candidate)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PaperEditorTexts.MENU_INFO) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(com.questionbank.app.domain.paper.NewPaperForm.MAX_TITLE) },
                    label = { Text(PaperEditorTexts.INFO_TITLE_LABEL) },
                    isError = triedApply && title.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it.take(com.questionbank.app.domain.paper.NewPaperForm.MAX_SUBJECT) },
                    label = { Text(PaperEditorTexts.INFO_SUBJECT_LABEL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it.take(com.questionbank.app.domain.paper.NewPaperForm.MAX_DURATION) },
                    label = { Text(PaperEditorTexts.INFO_DURATION_LABEL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(com.questionbank.app.domain.paper.NewPaperForm.MAX_NOTE) },
                    label = { Text(PaperEditorTexts.INFO_NOTE_LABEL) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = marks,
                    onValueChange = { marks = it.take(10) },
                    label = { Text(PaperEditorTexts.INFO_MARKS_LABEL) },
                    isError = triedApply && marks.isNotBlank() && error == PaperEditor.ERR_TOTAL,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (triedApply && error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                triedApply = true
                if (error == null) onApply(candidate)
            }) { Text(PaperEditorTexts.OK) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(PaperEditorTexts.CANCEL) } },
    )
}

/** The boxes' start values: the edit typed in this draft, else the saved paper-only edit, else the snapshot's own text. */
private fun startOverrideOf(draft: EditorOverride?, view: EditorCardView?): EditorOverride {
    if (draft != null) return draft
    val saved = view?.savedOverride
    val snapshot = runCatching { JSONObject(view?.snapshotJson.orEmpty()) }.getOrDefault(JSONObject())
    return EditorOverride(
        questionText = saved?.questionTextOverride ?: snapshot.optString("question"),
        stimulusText = saved?.stimulusTextOverride ?: snapshot.optString("stimulus"),
        shortAnswer = saved?.shortAnswerOverride ?: snapshot.optString("shortAnswer"),
        solutionJson = saved?.solutionJsonOverride,
    )
}

/**
 * "শুধু এই প্রশ্নপত্রের জন্য সম্পাদনা": question, stimulus, short answer and solution JSON of ONE card in this paper. The bank's
 * question never changes. [onApply] returns the Bengali problem text, or null when the edit went into the draft.
 */
@Composable
private fun OverrideDialog(
    start: EditorOverride,
    onDismiss: () -> Unit,
    onApply: (EditorOverride) -> String?,
    onApplied: () -> Unit,
) {
    var question by rememberSaveable { mutableStateOf(start.questionText.orEmpty()) }
    var stimulus by rememberSaveable { mutableStateOf(start.stimulusText.orEmpty()) }
    var answer by rememberSaveable { mutableStateOf(start.shortAnswer.orEmpty()) }
    var solution by rememberSaveable { mutableStateOf(start.solutionJson.orEmpty()) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PaperEditorTexts.EDIT_TITLE) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question, onValueChange = { question = it },
                    label = { Text(PaperEditorTexts.EDIT_QUESTION_LABEL) }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                )
                OutlinedTextField(
                    value = stimulus, onValueChange = { stimulus = it },
                    label = { Text(PaperEditorTexts.EDIT_STIMULUS_LABEL) }, modifier = Modifier.fillMaxWidth(), minLines = 2,
                )
                OutlinedTextField(
                    value = answer, onValueChange = { answer = it },
                    label = { Text(PaperEditorTexts.EDIT_ANSWER_LABEL) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = solution, onValueChange = { solution = it },
                    label = { Text(PaperEditorTexts.EDIT_SOLUTION_LABEL) }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                )
                Text(PaperEditorTexts.EDIT_NOTE, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val edit = EditorOverride(
                    questionText = question,
                    stimulusText = stimulus,
                    shortAnswer = answer,
                    solutionJson = solution.takeIf { it.isNotBlank() },
                )
                if (edit == start) {
                    // Nothing was changed: no paper-only edit is made.
                    onDismiss()
                } else {
                    val result = onApply(edit)
                    problem = result
                    if (result == null) onApplied()
                }
            }) { Text(PaperEditorTexts.OK) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(PaperEditorTexts.CANCEL) } },
    )
}
