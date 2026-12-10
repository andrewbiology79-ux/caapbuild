package com.questionbank.app.ui.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperForm
import com.questionbank.app.domain.paper.NewPaperHistoryMap
import com.questionbank.app.domain.paper.NewPaperFormErrors
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.NewPaperTexts
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import android.widget.Toast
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateActionTexts
import com.questionbank.app.domain.paper.SelectedQuestionTexts
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateListRules
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.PdfBatchTexts
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.DesignOnlyNotice
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.noFunctionColor

/**
 * The Create window (design from the legacy caapbuild app, "তৈরি (Create)").
 *
 * Plan 2026-11-30, step B: the paper LIST works (real cards, search, category chips with counts, tap opens the paper preview). Step C: selection mode, copy / cut / paste, move, delete. Step D: the selected-questions banner counts the
 * question cards picked in the Type CQ / Chapter CQ lists. Step E: "+ নতুন প্রশ্নপত্র" and "+ তৈরি করো" open the real six-box form
 * (title, category, subject line, note, time, full marks); saving makes the paper (with the picked cards, one item per CQ) and opens
 * it. Step H-2: the [PDF] button of the selection bar asks which copy and text size, saves every selected paper one after the other
 * (progress "X / Y"; a paper that fails does not stop the rest), and ends with a result (how many saved, the folder, the failures
 * with their reasons). Step I: the old "current paper builder" entry is removed. Still grey and without function: only the folder-sync option.
 */

/** Options of the Create header ⋮ menu that still have no function (grey). Step C made the other two work. */
val createDesignMenuLabels: List<String> = listOf(
    "ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন",
)

/** The two ⋮ options that work since step C (legacy wording). */
const val CREATE_MENU_SELECT = "প্রশ্নপত্র নির্বাচন করুন"
const val CREATE_MENU_PASTE = "পেস্ট করুন"

/** The grey notice at the top of the list: only the folder sync is still grey (step I). */
const val CREATE_GREY_NOTICE = "ধূসর অংশ এখনো কাজ করে না (ফোল্ডার সিঙ্ক)। বাকি সব কাজ করে।"

/** Texts of the real list (Bengali, legacy wording). */
const val CREATE_SEARCH_HINT = "নাম বা শিরোনাম দিয়ে খুঁজুন"
const val CREATE_EMPTY_NO_PAPER = "এখনো কোনো প্রশ্নপত্র নেই। \"+ নতুন প্রশ্নপত্র\" চেপে বানান।"
const val CREATE_EMPTY_NO_MATCH = "কোনো প্রশ্নপত্র মেলেনি"
const val CREATE_EMPTY_CATEGORY = "এই ক্যাটাগরিতে কোনো প্রশ্নপত্র নেই"

/** The five buttons of the bottom bar in selection mode (legacy order). */
val createDesignActionBarLabels: List<String> = listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট")

/** Boxes of the "new question paper" form: title above the box, hint inside (legacy texts). */
val createFormFields: List<Pair<String, String>> = listOf(
    "প্রশ্নপত্রের শিরোনাম *" to "যেমন: পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট ২০২৬",
    "ক্যাটাগরি *" to "ক্যাটাগরি বাছাই করুন ▾",
    "বিষয় লাইন (প্রশ্নপত্রের ওপরে)" to "যেমন: বিষয়: পদার্থবিজ্ঞান ১ম পত্র",
    "দ্রষ্টব্য (প্রশ্নপত্রের হেডারের নিচে)" to "যেমন: [ দ্রষ্টব্য: ডান পাশের সংখ্যা প্রশ্নের পূর্ণমান নির্দেশক। ]",
    "সময়" to "যেমন: ২ ঘণ্টা ৩০ মিনিট",
    "পূর্ণমান" to "৫০",
)

/** What a category picker dialog will do with the chosen category. */
private enum class PickerPurpose { MOVE, PASTE }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CreateScreen(
    viewModel: CreateViewModel,
    onOpenPaper: (PaperCardSummary) -> Unit,
    /** Opens the collection (Type CQ tab), where the questions are picked. */
    onGoToCollection: () -> Unit = {},
    /** Step E: a paper was created from the form; the caller opens it in the editor. */
    onPaperCreated: (categoryId: String, paperId: String) -> Unit = { _, _ -> },
    /** Step E: what the form starts with (from the settings). */
    defaultTitle: String = "",
    defaultNote: String = "",
    /** The texts the form's boxes remember (newest first) and what to do when a saved form / a deleted text is reported. */
    formHistory: NewPaperHistoryMap = emptyMap(),
    onRememberForm: (NewPaperFormInput) -> Unit = {},
    onRemoveHistory: (NewPaperField, String) -> Unit = { _, _ -> },
) {
    var menuOpen by remember { mutableStateOf(false) }
    // The search text lives here (so typing never jumps) and is handed to the ViewModel; after a process restart the saved text is re-sent.
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) { viewModel.setQuery(query) }
    // Step D: a question deleted since the last visit leaves the selection.
    LaunchedEffect(Unit) { viewModel.pruneSelectedQuestions() }
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    var picker by remember { mutableStateOf<PickerPurpose?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }
    var deselectConfirm by remember { mutableStateOf(false) }
    // Step H-2: the options dialog of the [PDF] button; the progress and result dialogs follow the ViewModel's state.
    var pdfOptionsOpen by remember { mutableStateOf(false) }
    val pdfBatch by viewModel.pdfBatch.collectAsState()
    // Step E: the new-paper form (a dialog). [formWithQuestions] = it was opened by "+ তৈরি করো" and takes the picked cards along.
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var formWithQuestions by rememberSaveable { mutableStateOf(false) }
    val creating by viewModel.creating.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }
    // Back leaves the selection mode first.
    BackHandler(enabled = state.selecting) { viewModel.clearSelection() }

    // Paste goes into the chosen chip's category; with "সব" chosen the person picks the category first.
    val pasteTarget = state.selectedCategoryId
    fun startPaste() {
        if (pasteTarget != null) viewModel.paste(pasteTarget) else picker = PickerPurpose.PASTE
    }

    if (deselectConfirm) {
        if (state.selectedQuestionCount <= 0) {
            deselectConfirm = false
        } else {
            AlertDialog(
                onDismissRequest = { deselectConfirm = false },
                title = { Text(SelectedQuestionTexts.DESELECT_TITLE) },
                text = { Text(SelectedQuestionTexts.deselectMessage(state.selectedQuestionCount)) },
                confirmButton = {
                    TextButton(onClick = { deselectConfirm = false; viewModel.clearSelectedQuestions() }) { Text(SelectedQuestionTexts.DESELECT_CONFIRM) }
                },
                dismissButton = { TextButton(onClick = { deselectConfirm = false }) { Text(SelectedQuestionTexts.DESELECT_CANCEL) } },
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.selecting) {
            AppHeader(
                title = CreateActionTexts.selectedTitle(state.selectedIds.size),
                onBack = { viewModel.clearSelection() },
                actions = {
                    TextButton(onClick = { viewModel.selectAllShown() }) {
                        Text(if (state.allShownSelected) "নির্বাচন বাতিল" else "সব নির্বাচন", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        } else {
            AppHeader(
                title = "তৈরি (Create)",
                subtitle = "পরীক্ষা ও প্রশ্নপত্র ব্যবস্থাপনা",
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            createDesignMenuLabels.forEach { label -> NotYetMenuItem(label) }
                            DropdownMenuItem(
                                text = { Text(CREATE_MENU_SELECT) },
                                enabled = state.cards.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    viewModel.startSelection()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(CREATE_MENU_PASTE) },
                                enabled = state.canPaste(pasteTarget),
                                onClick = {
                                    menuOpen = false
                                    startPaste()
                                },
                            )
                        }
                    }
                },
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "notice") { DesignOnlyNotice(CREATE_GREY_NOTICE) }
                state.clipboard?.let { clip ->
                    item(key = "paste") {
                        PasteBanner(
                            text = CreateActionTexts.clipboardBanner(clip),
                            canPaste = state.canPaste(pasteTarget),
                            onPaste = { startPaste() },
                            onClear = { viewModel.clearClipboard() },
                        )
                    }
                }
                item(key = "banner") { SelectedQuestionsBanner(
                    count = state.selectedQuestionCount,
                    onGoToCollection = onGoToCollection,
                    onCreate = { formWithQuestions = true; formOpen = true },
                    onDeselectAll = { deselectConfirm = true },
                ) }
                item(key = "title") {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            CreateListRules.listTitle(state.totalCount),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            NewPaperTexts.NEW_BUTTON,
                            modifier = Modifier.clickable { formWithQuestions = false; formOpen = true }.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text(CREATE_SEARCH_HINT, fontSize = 12.sp) },
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                    )
                }
                item(key = "chips") {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.chips.forEach { chip ->
                            FilterChip(
                                selected = chip.categoryId == state.selectedCategoryId,
                                onClick = { viewModel.selectCategory(chip.categoryId) },
                                label = { Text(CreateListRules.chipLabel(chip), fontSize = 12.sp, maxLines = 1) },
                            )
                        }
                    }
                }
                if (!state.loading && state.cards.isEmpty()) {
                    item(key = "empty") {
                        val text = when {
                            state.searching -> CREATE_EMPTY_NO_MATCH
                            state.totalCount == 0 -> CREATE_EMPTY_NO_PAPER
                            else -> CREATE_EMPTY_CATEGORY
                        }
                        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
                items(state.cards, key = { it.paperId }) { paper ->
                    PaperCardView(
                        paper = paper,
                        selecting = state.selecting,
                        selected = paper.paperId in state.selectedIds,
                        onClick = { if (state.selecting) viewModel.toggle(paper.paperId) else onOpenPaper(paper) },
                        onLongClick = { if (!state.selecting) viewModel.startSelection(paper.paperId) },
                    )
                }

                item(key = "end") { Spacer(Modifier.height(88.dp)) }
            }
            if (!state.selecting) {
                Button(
                    onClick = { formWithQuestions = false; formOpen = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                ) { Text(NewPaperTexts.NEW_BUTTON, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
        if (state.selecting) {
            SelectionBar(
                hasSelection = state.selectedIds.isNotEmpty(),
                onCategory = { picker = PickerPurpose.MOVE },
                onCopy = { viewModel.copySelected() },
                onCut = { viewModel.cutSelected() },
                onPdf = { pdfOptionsOpen = true },
                onDelete = { deleteConfirm = true },
            )
        }
    }

    if (formOpen) {
        NewPaperFormDialog(
            questionCount = if (formWithQuestions) state.selectedQuestionCount else 0,
            totalMarks = state.selectedTotalMarks,
            history = formHistory,
            onRemember = onRememberForm,
            onRemoveHistory = onRemoveHistory,
            categories = state.categories,
            initialCategoryId = state.selectedCategoryId,
            defaultTitle = defaultTitle,
            defaultNote = defaultNote,
            saving = creating,
            onDismiss = { formOpen = false },
            onSave = { request ->
                viewModel.createPaper(request, formWithQuestions) { categoryId, paperId ->
                    formOpen = false
                    onPaperCreated(categoryId, paperId)
                }
            },
            onAddCategory = { name, done -> viewModel.addCategory(name, done) },
        )
    }
    picker?.let { purpose ->
        CategoryPickerDialog(
            title = if (purpose == PickerPurpose.MOVE) "ক্যাটাগরিতে সরান" else "কোন ক্যাটাগরিতে পেস্ট করবেন?",
            categories = state.categories,
            onPick = { id ->
                picker = null
                if (purpose == PickerPurpose.MOVE) viewModel.moveSelected(id) else viewModel.paste(id)
            },
            onDismiss = { picker = null },
        )
    }
    if (pdfOptionsOpen) {
        PdfOptionsDialog(
            subject = PdfBatchTexts.optionsSubject(
                count = state.selectedIds.size,
                singleLabel = state.selectedIds.singleOrNull()?.let { state.labelOfPaper[it] },
            ),
            initialZoom = PaperPreviewRules.DEFAULT_ZOOM,
            onConfirm = { mode, size ->
                pdfOptionsOpen = false
                viewModel.savePdfs(mode, size)
            },
            onDismiss = { pdfOptionsOpen = false },
        )
    }
    when (val batch = pdfBatch) {
        is PdfBatchUiState.Running -> PdfProgressDialog(progress = batch.progress, onStop = { viewModel.stopPdfs() })
        is PdfBatchUiState.Done -> PdfBatchResultDialog(entries = batch.entries, total = batch.total, onClose = { viewModel.closePdfResult() })
        PdfBatchUiState.Idle -> Unit
    }
    if (deleteConfirm) {
        AlertDialog(
            onDismissRequest = { deleteConfirm = false },
            title = { Text(CreateActionTexts.deleteTitle(state.selectedIds.size)) },
            text = { Text(CreateActionTexts.DELETE_BODY) },
            confirmButton = {
                TextButton(onClick = {
                    deleteConfirm = false
                    viewModel.deleteSelected()
                }) { Text("মুছুন") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text("বাতিল") } },
        )
    }
}

@Composable
private fun CategoryPickerDialog(title: String, categories: List<CreateCategory>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                categories.forEach { category ->
                    TextButton(onClick = { onPick(category.categoryId) }, modifier = Modifier.fillMaxWidth()) {
                        Text(category.name, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}

/** Bottom bar of the selection mode (legacy order). All five buttons work (the PDF button since step H-2). */
@Composable
private fun SelectionBar(hasSelection: Boolean, onCategory: () -> Unit, onCopy: () -> Unit, onCut: () -> Unit, onPdf: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            createDesignActionBarLabels.forEach { label ->
                val action: () -> Unit = when (label) {
                    "ক্যাটাগরি" -> onCategory
                    "কপি" -> onCopy
                    "কাট" -> onCut
                    "PDF" -> onPdf
                    "ডিলিট" -> onDelete
                    else -> ({})
                }
                val color = when {
                    !hasSelection -> noFunctionColor()
                    label == "ডিলিট" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .then(if (hasSelection) Modifier.clickable(onClick = action) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/** The "N টি প্রশ্নপত্র কপি/কাট করা আছে" banner in normal colours: paste button and ✕ (forget the clipboard). */
@Composable
private fun PasteBanner(text: String, canPaste: Boolean, onPaste: () -> Unit, onClear: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Button(onClick = onPaste, enabled = canPaste) { Text("পেস্ট", fontSize = 12.sp) }
        TextButton(onClick = onClear, modifier = Modifier.semantics { contentDescription = "ক্লিপবোর্ড খালি করুন" }) {
            Text("✕", color = MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 16.sp)
        }
    }
}

/** A real paper card in normal colours: short name tag, title, marks, question count, date, "দেখুন ›". In selection mode a tap selects. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaperCardView(paper: PaperCardSummary, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selecting) {
            Text(
                if (selected) "☑" else "☐",
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 20.sp,
                modifier = Modifier.semantics { contentDescription = if (selected) "নির্বাচিত" else "নির্বাচিত নয়" },
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (paper.shortName.isNotBlank()) {
                Text(
                    paper.shortName,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Text(
                paper.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CreateListRules.marksText(paper.totalMarks)?.let { marks ->
                    Text("◎ $marks নম্বর", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                }
                Text("▤ ${CreateListRules.questionCountText(paper.questionCount)}টি প্রশ্ন", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                Text("▦ ${CreateListRules.dateText(paper.createdAt)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
            }
        }
        if (!selecting) {
            Text("দেখুন ›", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * The selected-questions banner (step D), in normal colours: how many question cards (one CQ each) are picked in the Type CQ /
 * Chapter CQ lists. Nothing picked -> a working "নির্বাচন করো" button that opens the collection; something picked -> the count
 * and the "+ তৈরি করো" button, which opens the new-paper form with the picked cards (step E).
 */
@Composable
private fun SelectedQuestionsBanner(count: Int, onGoToCollection: () -> Unit, onCreate: () -> Unit, onDeselectAll: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = MaterialTheme.colorScheme.onPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                SelectedQuestionTexts.title(count),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(SelectedQuestionTexts.hint(count), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 11.sp)
        }
        if (count <= 0) {
            Button(onClick = onGoToCollection) { Text(SelectedQuestionTexts.GO_SELECT, fontSize = 12.sp) }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = onCreate) { Text(SelectedQuestionTexts.CREATE, fontSize = 12.sp) }
                TextButton(onClick = onDeselectAll) {
                    Text(SelectedQuestionTexts.DESELECT_ALL, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/**
 * Step E: the new-paper form as a dialog: title*, category* (with "নতুন ক্যাটাগরি"), subject line, note, time, full marks.
 * Errors show after the first save attempt. Nothing is written until "সংরক্ষণ করুন" passes the checks of [NewPaperForm].
 */
@Composable
private fun NewPaperFormDialog(
    questionCount: Int,
    totalMarks: Double,
    history: NewPaperHistoryMap,
    onRemember: (NewPaperFormInput) -> Unit,
    onRemoveHistory: (NewPaperField, String) -> Unit,
    categories: List<CreateCategory>,
    initialCategoryId: String?,
    defaultTitle: String,
    defaultNote: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (NewPaperRequest) -> Unit,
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
    var menuOpen by remember { mutableStateOf(false) }
    var addingCategory by rememberSaveable { mutableStateOf(false) }
    var newCategory by rememberSaveable { mutableStateOf("") }

    val input = NewPaperFormInput(title, categoryId, subjectLine, note, duration, marks)
    val errors = if (tried) NewPaperForm.validate(input) else NewPaperFormErrors()
    val categoryName = categories.firstOrNull { it.categoryId == categoryId }?.name
    val labels = createFormFields.map { it.first }
    val hints = createFormFields.map { it.second }

    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(NewPaperTexts.FORM_TITLE, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (questionCount > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            NewPaperTexts.willAdd(questionCount),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            NewPaperTexts.totalMarks(totalMarks),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(NewPaperForm.MAX_TITLE) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { HistoryDropdown(history[NewPaperField.TITLE].orEmpty(), { title = it.take(NewPaperForm.MAX_TITLE) }, { onRemoveHistory(NewPaperField.TITLE, it) }) },
                    label = { Text(labels[0]) },
                    placeholder = { Text(hints[0], fontSize = 12.sp) },
                    isError = errors.title != null,
                    supportingText = { errors.title?.let { Text(it) } },
                    maxLines = 3,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(labels[1], color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Box {
                        OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                (categoryName ?: hints[1]) + if (categoryName != null) " ▾" else "",
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            categories.forEach { category ->
                                DropdownMenuItem(
                                    text = { Text(category.name) },
                                    onClick = { categoryId = category.categoryId; menuOpen = false; addingCategory = false },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("+ নতুন ক্যাটাগরি") },
                                onClick = { menuOpen = false; addingCategory = true },
                            )
                        }
                    }
                    errors.category?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    if (addingCategory) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newCategory,
                                onValueChange = { newCategory = it.take(60) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("নতুন ক্যাটাগরির নাম", fontSize = 12.sp) },
                            )
                            Button(
                                enabled = newCategory.isNotBlank(),
                                onClick = {
                                    onAddCategory(newCategory) { id ->
                                        categoryId = id
                                        addingCategory = false
                                        newCategory = ""
                                    }
                                },
                            ) { Text("যোগ করুন", fontSize = 12.sp) }
                        }
                    }
                }
                OutlinedTextField(
                    value = subjectLine,
                    onValueChange = { subjectLine = it.take(NewPaperForm.MAX_SUBJECT) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { HistoryDropdown(history[NewPaperField.SUBJECT].orEmpty(), { subjectLine = it.take(NewPaperForm.MAX_SUBJECT) }, { onRemoveHistory(NewPaperField.SUBJECT, it) }) },
                    label = { Text(labels[2]) },
                    placeholder = { Text(hints[2], fontSize = 12.sp) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(NewPaperForm.MAX_NOTE) },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { HistoryDropdown(history[NewPaperField.NOTE].orEmpty(), { note = it.take(NewPaperForm.MAX_NOTE) }, { onRemoveHistory(NewPaperField.NOTE, it) }) },
                    label = { Text(labels[3]) },
                    placeholder = { Text(hints[3], fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 5,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.take(NewPaperForm.MAX_DURATION) },
                        modifier = Modifier.weight(1.4f),
                        trailingIcon = { HistoryDropdown(history[NewPaperField.DURATION].orEmpty(), { duration = it.take(NewPaperForm.MAX_DURATION) }, { onRemoveHistory(NewPaperField.DURATION, it) }) },
                        label = { Text(labels[4]) },
                        placeholder = { Text(hints[4], fontSize = 12.sp) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = marks,
                        onValueChange = { marks = it.take(NewPaperForm.MAX_MARKS_TEXT) },
                        modifier = Modifier.weight(1f),
                        trailingIcon = { HistoryDropdown(history[NewPaperField.MARKS].orEmpty(), { marks = it.take(NewPaperForm.MAX_MARKS_TEXT) }, { onRemoveHistory(NewPaperField.MARKS, it) }) },
                        label = { Text(labels[5]) },
                        placeholder = { Text(hints[5], fontSize = 12.sp) },
                        isError = errors.marks != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
                errors.marks?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) { Text(NewPaperTexts.CANCEL) }
                    Button(
                        enabled = !saving,
                        onClick = {
                            tried = true
                            NewPaperForm.toRequest(input)?.let { request ->
                                // only a saved form is remembered (Cancel remembers nothing); the cleaned texts of the request are what is kept
                                onRemember(
                                    NewPaperFormInput(
                                        title = request.title,
                                        categoryId = request.categoryId,
                                        subjectLine = request.subjectLine,
                                        noteText = request.noteText,
                                        durationText = request.durationText,
                                        marksText = marks.trim(),
                                    ),
                                )
                                onSave(request)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(if (saving) "সংরক্ষণ হচ্ছে…" else NewPaperTexts.SAVE) }
                }
            }
        }
    }
}


/**
 * The small "▾" button at the right end of a form box. It opens the texts remembered for THAT box (newest first); a tap on a text
 * puts it into the box, the 🗑 beside a text deletes it at once (no question asked). [onPick] / [onDelete] get the text.
 */
@Composable
private fun HistoryDropdown(items: List<String>, onPick: (String) -> Unit, onDelete: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            if (items.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("আগের কোনো লেখা নেই", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) },
                    onClick = { open = false },
                    enabled = false,
                )
            }
            items.forEach { text ->
                DropdownMenuItem(
                    text = { Text(text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = { onPick(text); open = false },
                    trailingIcon = {
                        Text("🗑", fontSize = 16.sp, modifier = Modifier.clickable { onDelete(text) }.padding(8.dp))
                    },
                )
            }
        }
    }
}
