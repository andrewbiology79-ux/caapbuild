package com.questionbank.app.ui.paper

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateActionTexts
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateListRules
import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.PdfBatchTexts
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.SelectedQuestionTexts
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.SearchGlyph

/** Options of the Create header menu that still have no function (grey/disabled). */
val createDesignMenuLabels: List<String> = listOf("ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন")

const val CREATE_MENU_SELECT = "প্রশ্নপত্র নির্বাচন করুন"
const val CREATE_MENU_PASTE = "পেস্ট করুন"
/** Kept for the existing UI text contract; the redundant notice is no longer rendered on Create Home. */
const val CREATE_GREY_NOTICE = "ধূসর অংশ এখনো কাজ করে না (ফোল্ডার সিঙ্ক)। বাকি সব কাজ করে।"
const val CREATE_SEARCH_HINT = "নাম বা শিরোনাম দিয়ে খুঁজুন"
const val CREATE_EMPTY_NO_PAPER = "এখনো কোনো প্রশ্নপত্র নেই"
const val CREATE_EMPTY_NO_MATCH = "কোনো প্রশ্নপত্র মেলেনি"
const val CREATE_EMPTY_CATEGORY = "এই ক্যাটাগরিতে কোনো প্রশ্নপত্র নেই"
val createDesignActionBarLabels: List<String> = listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট")
val createFormFields: List<Pair<String, String>> = listOf(
    "প্রশ্নপত্রের শিরোনাম *" to "যেমন: পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট ২০২৬",
    "ক্যাটাগরি *" to "ক্যাটাগরি বাছাই করুন ▾",
    "বিষয় লাইন (প্রশ্নপত্রের ওপরে)" to "যেমন: বিষয়: পদার্থবিজ্ঞান ১ম পত্র",
    "দ্রষ্টব্য (প্রশ্নপত্রের হেডারের নিচে)" to "যেমন: [ দ্রষ্টব্য: ডান পাশের সংখ্যা প্রশ্নের পূর্ণমান নির্দেশক। ]",
    "সময়" to "যেমন: ২ ঘণ্টা ৩০ মিনিট",
    "পূর্ণমান" to "৫০",
)

private enum class PickerPurpose { MOVE, PASTE }

@Composable
fun CreateScreen(
    viewModel: CreateViewModel,
    onOpenPaper: (PaperCardSummary) -> Unit,
    onGoToCollection: () -> Unit = {},
    onPaperCreated: (categoryId: String, paperId: String) -> Unit = { _, _ -> },
    defaultTitle: String = "",
    defaultNote: String = "",
    formHistory: Map<NewPaperField, List<String>> = emptyMap(),
    onRememberForm: (NewPaperFormInput) -> Unit = {},
    onRemoveHistory: (NewPaperField, String) -> Unit = { _, _ -> },
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(query) { viewModel.setQuery(query) }
    LaunchedEffect(Unit) { viewModel.pruneSelectedQuestions() }

    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    val pdfBatch by viewModel.pdfBatch.collectAsState()
    val creating by viewModel.creating.collectAsState()
    val addingCategory by viewModel.addingCategory.collectAsState()
    val context = LocalContext.current
    var picker by rememberSaveable { mutableStateOf<PickerPurpose?>(null) }
    var deleteConfirm by rememberSaveable { mutableStateOf(false) }
    var deselectConfirm by rememberSaveable { mutableStateOf(false) }
    var pdfOptionsOpen by rememberSaveable { mutableStateOf(false) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var formWithQuestions by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }
    BackHandler(enabled = state.selecting) { viewModel.clearSelection() }

    val pasteTarget = state.selectedCategoryId
    fun startPaste() {
        if (pasteTarget != null) viewModel.paste(pasteTarget) else picker = PickerPurpose.PASTE
    }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.selecting) {
            AppHeader(
                title = CreateActionTexts.selectedTitle(state.selectedIds.size),
                onBack = { viewModel.clearSelection() },
                actions = {
                    TextButton(
                        onClick = { viewModel.selectAllShown() },
                        enabled = state.cards.isNotEmpty(),
                        modifier = Modifier.semantics {
                            contentDescription = if (state.allShownSelected) "দেখানো প্রশ্নপত্রের নির্বাচন বাতিল করুন" else "বর্তমানে দেখানো সব প্রশ্নপত্র নির্বাচন করুন"
                        },
                    ) {
                        Text(
                            if (state.allShownSelected) "নির্বাচন বাতিল" else "সব নির্বাচন",
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        } else {
            AppHeader(
                title = "Create",
                subtitle = "প্রশ্নপত্র তৈরি ও ব্যবস্থাপনা",
                actions = {
                    CreateHeaderSearchButton(
                        open = searchOpen || query.isNotEmpty(),
                        onToggle = {
                            if (searchOpen || query.isNotEmpty()) { searchOpen = false; query = "" } else searchOpen = true
                        },
                    )
                    Box {
                        androidx.compose.material3.IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" },
                        ) { CreateGlyph("more", MaterialTheme.colorScheme.onPrimary, Modifier.size(20.dp)) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(CREATE_MENU_SELECT) },
                                enabled = state.cards.isNotEmpty(),
                                onClick = { menuOpen = false; viewModel.startSelection() },
                            )
                            DropdownMenuItem(
                                text = { Text(CREATE_MENU_PASTE) },
                                enabled = state.canPaste(pasteTarget),
                                onClick = { menuOpen = false; startPaste() },
                            )
                            HorizontalDivider()
                            createDesignMenuLabels.forEach { label -> NotYetMenuItem("$label · এখনো চালু নয়") }
                        }
                    }
                },
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(
                // widthIn must come before fillMaxSize, otherwise the 840dp cap is ignored on wide screens
                modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (state.selecting) 16.dp else 100.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "selected_questions") {
                        CreateSelectedQuestionsBanner(
                            count = state.selectedQuestionCount,
                            totalMarks = state.selectedTotalMarks,
                            onGoToCollection = onGoToCollection,
                            onCreate = { formWithQuestions = true; formOpen = true },
                            onDeselectAll = { deselectConfirm = true },
                        )
                    }
                    state.clipboard?.let { clip ->
                        item(key = "paste_banner") {
                            val destination = pasteTarget?.let { id -> state.categories.firstOrNull { it.categoryId == id }?.name }
                                ?: "পেস্টের জন্য ক্যাটাগরি বেছে নিন"
                            CreatePasteBanner(
                                text = CreateActionTexts.clipboardBanner(clip),
                                destination = "গন্তব্য: $destination",
                                canPaste = state.canPaste(pasteTarget),
                                onPaste = { startPaste() },
                                onClear = { viewModel.clearClipboard() },
                            )
                        }
                    }
                    item(key = "list_heading") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                CreateListRules.listTitle(state.totalCount),
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                "নতুন থেকে পুরোনো",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    if (searchOpen || query.isNotEmpty()) {
                        item(key = "search") {
                            CreateSearchField(value = query, onValueChange = { query = it }, autoFocus = searchOpen && query.isEmpty())
                        }
                    }
                    item(key = "chips") {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            CreateCategoryChips(
                                chips = state.chips,
                                selectedCategoryId = state.selectedCategoryId,
                                onSelect = { viewModel.selectCategory(it) },
                            )
                        }
                    }
                    if (state.loading) {
                        item(key = "loading") {
                            Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator()
                            }
                        }
                    } else if (state.cards.isEmpty()) {
                        item(key = "empty") {
                            when {
                                state.searching -> CreateEmptyState(
                                    title = CREATE_EMPTY_NO_MATCH,
                                    description = "অন্য নাম বা শিরোনাম দিয়ে খুঁজে দেখুন।",
                                    actionLabel = "সার্চ মুছুন",
                                    onAction = { query = "" },
                                )
                                state.totalCount == 0 -> CreateEmptyState(
                                    title = CREATE_EMPTY_NO_PAPER,
                                    description = "এখানে তৈরি করা প্রশ্নপত্রগুলো দেখা যাবে।",
                                    actionLabel = "নতুন প্রশ্নপত্র",
                                    onAction = { formWithQuestions = false; formOpen = true },
                                )
                                else -> CreateEmptyState(
                                    title = CREATE_EMPTY_CATEGORY,
                                    description = "অন্য ক্যাটাগরি নির্বাচন করে প্রশ্নপত্র দেখুন।",
                                    actionLabel = "সব ক্যাটাগরি",
                                    onAction = { viewModel.selectCategory(null) },
                                )
                            }
                        }
                    } else {
                        items(state.cards, key = { it.paperId }) { paper ->
                            CreatePaperCard(
                                paper = paper,
                                selecting = state.selecting,
                                selected = paper.paperId in state.selectedIds,
                                onClick = { if (state.selecting) viewModel.toggle(paper.paperId) else onOpenPaper(paper) },
                                onLongClick = { if (!state.selecting) viewModel.startSelection(paper.paperId) },
                            )
                        }
                    }
                    item(key = "end_space") { Spacer(Modifier.height(if (state.selecting) 8.dp else 18.dp)) }
                }

                if (!state.selecting && !keyboardVisible) {
                    ExtendedFloatingActionButton(
                        onClick = { formWithQuestions = false; formOpen = true },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                        icon = { CreateGlyph("add", MaterialTheme.colorScheme.onPrimary, Modifier.size(20.dp)) },
                        text = { Text("নতুন প্রশ্নপত্র", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }

        if (state.selecting) {
            CreateSelectionActionBar(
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
            onRemoveHistory = onRemoveHistory,
            categories = state.categories,
            initialCategoryId = state.selectedCategoryId,
            defaultTitle = defaultTitle,
            defaultNote = defaultNote,
            saving = creating,
            addingCategorySaving = addingCategory,
            onDismiss = { if (!creating) formOpen = false },
            onSave = { request, rememberedInput ->
                viewModel.createPaper(request, formWithQuestions) { categoryId, paperId ->
                    onRememberForm(rememberedInput)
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
            currentId = if (purpose == PickerPurpose.PASTE) pasteTarget else null,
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
            onConfirm = { mode, size -> pdfOptionsOpen = false; viewModel.savePdfs(mode, size) },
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
                TextButton(onClick = { deleteConfirm = false; viewModel.deleteSelected() }) {
                    Text("মুছুন", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text("বাতিল") } },
        )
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
                    TextButton(onClick = { deselectConfirm = false; viewModel.clearSelectedQuestions() }) {
                        Text(SelectedQuestionTexts.DESELECT_CONFIRM)
                    }
                },
                dismissButton = { TextButton(onClick = { deselectConfirm = false }) { Text(SelectedQuestionTexts.DESELECT_CANCEL) } },
            )
        }
    }
}

@Composable
private fun CategoryPickerDialog(
    title: String,
    categories: List<CreateCategory>,
    currentId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(categories, query) {
        if (query.isBlank()) categories else categories.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("ক্যাটাগরি খুঁজুন") },
                )
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    visible.forEach { category ->
                        TextButton(
                            onClick = { onPick(category.categoryId) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            val isCurrent = category.categoryId == currentId
                            Text(
                                if (isCurrent) "✓  ${category.name}" else category.name,
                                modifier = Modifier.fillMaxWidth().semantics { if (isCurrent) stateDescription = "বর্তমান" },
                                maxLines = 1,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    if (visible.isEmpty()) {
                        Text("কোনো ক্যাটাগরি পাওয়া যায়নি", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}
