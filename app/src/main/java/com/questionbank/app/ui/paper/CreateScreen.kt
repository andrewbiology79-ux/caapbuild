package com.questionbank.app.ui.paper

import androidx.compose.foundation.background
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
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateListRules
import com.questionbank.app.data.repository.SelectedQuestionStore
import com.questionbank.app.data.settings.AppSettings
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.noFunctionColor

/**
 * The Create window (design from the legacy caapbuild app, "তৈরি (Create)").
 *
 * Plan 2026-11-30, step E: the paper list, global CQ selection banner, and new-paper form are functional.
 * Saving creates the paper and ordered CQ snapshots together; the existing PaperBuilderScreen is still temporary until step F.
 */

/** Options of the Create header ⋮ menu that still have no function (grey). Step C made the other two work. */
val createDesignMenuLabels: List<String> = listOf(
    "ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন",
)

/** The two ⋮ options that work since step C (legacy wording). */
const val CREATE_MENU_SELECT = "প্রশ্নপত্র নির্বাচন করুন"
const val CREATE_MENU_PASTE = "পেস্ট করুন"

/** Temporary route to the existing builder; step I removes it after the Create editor is complete. */
const val CREATE_OPEN_CURRENT_LABEL = "বর্তমান প্রশ্নপত্র নির্মাতা খুলুন (কাজ করে)"

/** Texts of the real list (Bengali, legacy wording). */
const val CREATE_SEARCH_HINT = "নাম বা শিরোনাম দিয়ে খুঁজুন"
const val CREATE_EMPTY_NO_PAPER = "এখনো কোনো প্রশ্নপত্র নেই। নির্বাচিত CQ থেকে নতুন প্রশ্নপত্র তৈরি করুন।"
const val CREATE_EMPTY_NO_MATCH = "কোনো প্রশ্নপত্র মেলেনি"
const val CREATE_EMPTY_CATEGORY = "এই ক্যাটাগরিতে কোনো প্রশ্নপত্র নেই"

/** The five buttons of the bottom bar in selection mode (legacy order). */
val createDesignActionBarLabels: List<String> = listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট")


/** What a category picker dialog will do with the chosen category. */
private enum class PickerPurpose { MOVE, PASTE }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CreateScreen(
    viewModel: CreateViewModel,
    onOpenCurrent: () -> Unit,
    onOpenPaper: (PaperCardSummary) -> Unit,
    selectedQuestionsStore: SelectedQuestionStore,
    appSettings: AppSettings,
    onSelectQuestions: () -> Unit,
    onOpenCreatedPaper: (categoryId: String, paperId: String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showCreateForm by rememberSaveable { mutableStateOf(false) }
    var initialFormCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(query) { viewModel.setQuery(query) }
    val state by viewModel.state.collectAsState()
    val selectedQuestions by selectedQuestionsStore.selected.collectAsState()
    val message by viewModel.message.collectAsState()
    val savingPaper by viewModel.creatingPaper.collectAsState()
    var picker by remember { mutableStateOf<PickerPurpose?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current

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
    fun openNewPaperForm() {
        if (selectedQuestions.isEmpty()) {
            Toast.makeText(context, "প্রথমে Type CQ বা Chapter CQ থেকে প্রশ্ন নির্বাচন করুন", Toast.LENGTH_SHORT).show()
            return
        }
        initialFormCategoryId = state.categories.firstOrNull { it.categoryId == com.questionbank.app.domain.repository.PaperRepository.DEFAULT_CATEGORY_ID }?.categoryId
            ?: state.categories.firstOrNull()?.categoryId
        showCreateForm = true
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
                                onClick = { menuOpen = false; viewModel.startSelection() },
                            )
                            DropdownMenuItem(
                                text = { Text(CREATE_MENU_PASTE) },
                                enabled = state.canPaste(pasteTarget),
                                onClick = { menuOpen = false; startPaste() },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(CREATE_OPEN_CURRENT_LABEL) },
                                onClick = { menuOpen = false; onOpenCurrent() },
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
                item(key = "notice") {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            "তালিকা, নির্বাচন, কপি/কাট/পেস্ট, ডিলিট ও নতুন প্রশ্নপত্র তৈরি সচল। PDF পরের ধাপে যুক্ত হবে।",
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                    }
                }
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
                item(key = "banner") { SelectedQuestionsBanner(selectedQuestions.size, onSelectQuestions, ::openNewPaperForm) }
                item(key = "title") {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            CreateListRules.listTitle(state.totalCount),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = ::openNewPaperForm, enabled = selectedQuestions.isNotEmpty()) {
                            Text("+ নতুন প্রশ্নপত্র", fontSize = 12.sp)
                        }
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
                    onClick = ::openNewPaperForm,
                    enabled = selectedQuestions.isNotEmpty(),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                ) { Text("+ নতুন প্রশ্নপত্র") }
            }
        }
        if (state.selecting) {
            SelectionBar(
                hasSelection = state.selectedIds.isNotEmpty(),
                onCategory = { picker = PickerPurpose.MOVE },
                onCopy = { viewModel.copySelected() },
                onCut = { viewModel.cutSelected() },
                onDelete = { deleteConfirm = true },
            )
        }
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
    if (showCreateForm) {
        NewPaperFormDialog(
            categories = state.categories,
            initialTitle = appSettings.effectiveDefaultPaperTitle,
            initialCategoryId = initialFormCategoryId,
            initialNote = appSettings.defaultPaperNote,
            initialDuration = appSettings.defaultPaperDuration,
            initialTotalMarks = appSettings.defaultPaperTotalMarks,
            selectedQuestionCount = selectedQuestions.size,
            saving = savingPaper,
            onDismiss = { showCreateForm = false },
            onCreateCategory = { name, onCreated -> viewModel.createCategory(name, onCreated) },
            onSubmit = { form ->
                val selectedSnapshot = selectedQuestions.toList()
                viewModel.createPaperFromSelected(
                    title = form.title,
                    categoryId = form.categoryId,
                    subjectLine = form.subjectLine,
                    noteText = form.noteText,
                    durationText = form.durationText,
                    totalMarks = form.totalMarks,
                    selectedQuestions = selectedSnapshot,
                ) { paperId ->
                    selectedQuestionsStore.setSelected(selectedSnapshot, false)
                    showCreateForm = false
                    onOpenCreatedPaper(form.categoryId, paperId)
                }
            },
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

/** Bottom bar of the selection mode (legacy order). The first four work; PDF stays grey until step H. */
@Composable
private fun SelectionBar(hasSelection: Boolean, onCategory: () -> Unit, onCopy: () -> Unit, onCut: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            createDesignActionBarLabels.forEach { label ->
                val works = label != "PDF"
                val action: () -> Unit = when (label) {
                    "ক্যাটাগরি" -> onCategory
                    "কপি" -> onCopy
                    "কাট" -> onCut
                    "ডিলিট" -> onDelete
                    else -> ({})
                }
                val color = when {
                    !works -> noFunctionColor()
                    !hasSelection -> noFunctionColor()
                    label == "ডিলিট" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .then(if (works && hasSelection) Modifier.clickable(onClick = action) else Modifier),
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

@Composable
private fun SelectedQuestionsBanner(
    selectedCount: Int,
    onSelectQuestions: () -> Unit,
    onCreatePaper: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (selectedCount > 0) "✓" else "＋",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (selectedCount > 0) CreateActionTexts.selectedQuestions(selectedCount) else "কোনো প্রশ্ন নির্বাচন করা হয়নি",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (selectedCount > 0) "নির্বাচিত CQ দিয়ে নতুন প্রশ্নপত্র তৈরি করুন" else "কালেকশন ট্যাবে গিয়ে প্রশ্ন নির্বাচন করুন",
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                )
            }
            if (selectedCount > 0) {
                TextButton(onClick = onCreatePaper) { Text("+ তৈরি করো", color = MaterialTheme.colorScheme.onSecondaryContainer) }
            } else {
                TextButton(onClick = onSelectQuestions) { Text("নির্বাচন করো", color = MaterialTheme.colorScheme.onSecondaryContainer) }
            }
        }
    }
}
