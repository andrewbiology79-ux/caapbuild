package com.questionbank.app.ui.question

import androidx.compose.material3.AlertDialog
import com.questionbank.app.data.repository.SelectedQuestionStore
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.media.ImagePipeline
import kotlinx.coroutines.flow.Flow
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.local.SeedData
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.DesignOnlyButton
import com.questionbank.app.ui.components.DesignOnlyChipSection
import com.questionbank.app.ui.components.DesignOnlyNotice
import com.questionbank.app.ui.components.DesignOnlySegmented
import com.questionbank.app.ui.components.DesignOnlySectionTitle
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.noFunctionColor
import com.questionbank.app.ui.format.toBengali

/**
 * The Filter tab (design from the legacy caapbuild app). Working: search, result count, "ফিল্টার মুছুন", result cards (plan F2),
 * the ten dropdowns (F3), the filter sheet (F4), selection, rating and delete (F5). Still grey: saved filters (F6), PDF, copy
 * and cut (F5).
 */

/** The dropdown buttons of the control bar, in the legacy order ("উৎস" is the small one). */
val filterDesignDropdownLabels: List<String> = listOf("উৎস", "বিষয়", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান")

/** Options of the Filter header ⋮ menu (legacy order). Saved filters, PDF, copy and cut are still grey. */
val filterDesignMenuLabels: List<String> = listOf(
    "প্রশ্ন সার্চ",
    "এই ফিল্টার সংরক্ষণ করুন",
    "সংরক্ষিত ফিল্টার",
    "সংরক্ষিত ফিল্টার মুছুন",
    "সব সিলেক্ট করুন",
    "উল্টো সিলেক্ট",
    "সিলেকশন মুছুন",
    "PDF বানান",
    "রেটিং বদলান",
    "কপি করুন",
    "কাট করুন",
    "ডিলিট করুন",
)

/** The extra ⋮ item that opens the old global search page (until F7). */
const val FILTER_OPEN_CURRENT_LABEL = "বর্তমান সার্চ খুলুন (কাজ করে)"

val filterDesignSortLabels: List<String> = listOf("স্বাভাবিক ক্রম", "রেটিং: বেশি → কম", "রেটিং: কম → বেশি", "নম্বর: বেশি → কম", "টাইপ (ক → ঘ)")
val filterDesignQuestionTypes: List<String> = listOf("ক", "খ", "গ", "ঘ")
val filterDesignRatings: List<String> = (5 downTo 1).map { "★".repeat(it) }
val filterDesignMarks: List<String> = (1..4).map { it.toBengali() }
val filterDesignYears: List<String> = (2026 downTo 2020).map { it.toBengali() }

/** The board names of the filter sheet are the real built-in boards of the app (same list as the board catalog seed). */
fun filterDesignBoardLabels(): List<String> = SeedData.builtinBoards.map { it.name }

/** Titles of the filter sheet sections, top to bottom (legacy order). */
val filterDesignSheetSectionTitles: List<String> = listOf(
    "উৎস", "সাজান", "বিষয়", "অধ্যায়", "টাইপ / টপিক (Type CQ)", "প্রশ্নের ধরন", "রেটিং", "নম্বর", "বোর্ড", "সাল",
    "যে ক্যাটাগরিতে ব্যবহৃত হয়েছে", "বোর্ডে এসেছে কিনা", "উদ্দীপক", "সমাধান",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterDesignScreen(
    viewModel: CardFilterViewModel,
    selectionStore: SelectedQuestionStore? = null,
    boardsFlow: Flow<List<BoardItem>>,
    typeCategoriesFlow: Flow<List<CqCategory>>,
    chapterCategoriesFlow: Flow<List<CqCategory>>,
    imagePipeline: ImagePipeline,
    onDetail: (FilterResultItem) -> Unit,
    onEdit: (FilterResultItem) -> Unit,
    onOpenCurrent: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val boards by boardsFlow.collectAsState(initial = emptyList())
    val typeCategories by typeCategoriesFlow.collectAsState(initial = emptyList())
    val chapterCategories by chapterCategoriesFlow.collectAsState(initial = emptyList())
    val filter = viewModel.filter
    val selectedItems = selectionStore?.items?.collectAsState()?.value.orEmpty()
    val selected = remember(selectedItems) { selectedItems.toSet() }
    val scope = rememberCoroutineScope()
    var action by remember { mutableStateOf<FilterAction?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val failedText = "কাজটি সম্পূর্ণ করা যায়নি। আবার চেষ্টা করুন।"
    val finished: (Boolean) -> Unit = { done ->
        if (!done) message = failedText
        selectionStore?.requestPrune()
    }
    val ready = filter.source != null && filter.subjects.isNotEmpty()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    fun openSearch() {
        searchOpen = true
        focusSearch = true
    }
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = "Filter",
            titleContent = if (!searchOpen) null else {
                {
                    BasicTextField(
                        value = filter.query,
                        onValueChange = viewModel::setQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f).focusRequester(searchFocus).testTag("filter_search"),
                        decorationBox = { field ->
                            if (filter.query.isEmpty()) Text("প্রশ্ন, উদ্দীপক বা সমাধান খুঁজুন...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1)
                            field()
                        },
                    )
                    LaunchedEffect(focusSearch) {
                        if (focusSearch) {
                            searchFocus.requestFocus()
                            focusSearch = false
                        }
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        if (searchOpen) {
                            viewModel.setQuery("")
                            searchOpen = false
                        } else openSearch()
                    },
                    modifier = Modifier.semantics { contentDescription = if (searchOpen) "সার্চ বন্ধ করুন" else "সার্চ" },
                ) { if (searchOpen) Text("✕", color = Color.White, fontSize = 18.sp) else Text("🔍", fontSize = 17.sp) }
                FilterHeaderButton(activeCount = filter.activeCount, onClick = { sheetOpen = true })
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                        Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(filterDesignMenuLabels.first()) },
                            onClick = {
                                menuOpen = false
                                openSearch()
                            },
                        )
                        filterDesignMenuLabels.drop(1).forEachIndexed { i, label ->
                            // 4..6 of the menu: select all, invert, clear.
                            val index = i + 1
                            // 8 and 11: change the rating and delete.
                            if ((index == 8 || index == 11) && selectionStore != null) DropdownMenuItem(
                                text = { Text(label) },
                                enabled = ready && selected.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        val cards = viewModel.selectedMatching(selected)
                                        if (cards == null) message = failedText
                                        else if (cards.isEmpty()) message = "নির্বাচিত কোনো কার্ড এই ফিল্টারে নেই।"
                                        else action = FilterAction(index == 11, cards, (selected.size - cards.size).coerceAtLeast(0))
                                    }
                                },
                            )
                            else if (index !in 4..6 || selectionStore == null) NotYetMenuItem(label)
                            else DropdownMenuItem(
                                text = { Text(label) },
                                enabled = if (index == 6) selected.isNotEmpty() else ready,
                                onClick = {
                                    menuOpen = false
                                    if (index == 6) selectionStore.clear()
                                    else scope.launch {
                                        val matching = viewModel.matchingRefs() ?: return@launch
                                        if (index == 4) selectionStore.setAll(matching, true)
                                        else {
                                            val (on, off) = matching.partition { it in selectionStore.items.value }
                                            selectionStore.setAll(on, false)
                                            selectionStore.setAll(off, true)
                                        }
                                    }
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(FILTER_OPEN_CURRENT_LABEL) },
                            onClick = {
                                menuOpen = false
                                onOpenCurrent()
                            },
                        )
                    }
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterDropdownRow(filter, viewModel.options, boards, typeCategories, chapterCategories, viewModel::update)
            if (ready) Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (viewModel.state.loading) "খোঁজা হচ্ছে…" else "${viewModel.state.total.toBengali()}টি ফলাফল" + if (selected.isEmpty()) "" else " · ${selected.size.toBengali()}টি নির্বাচিত",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "ফিল্টার মুছুন",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = viewModel::clearFilters).padding(vertical = 4.dp),
                )
            }
        }
        if (ready) {
            CardFilterResults(
                viewModel, boards, typeCategories, chapterCategories, imagePipeline, onDetail, onEdit,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                selected = selected,
                onToggleSelected = selectionStore?.let { store -> store::toggle },
                onSetRating = { card, rating -> viewModel.rate(listOf(card), rating, finished) },
            )
        } else {
            Text("প্রথমে উৎস ও বিষয় নির্বাচন করুন।", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
        }
    }
    action?.let { current ->
        FilterActionDialog(
            current,
            onRate = { rating -> action = null; viewModel.rate(current.cards, rating, finished) },
            onDelete = { action = null; viewModel.delete(current.cards, finished) },
            onDismiss = { action = null },
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("ঠিক আছে") } },
        )
    }
    if (sheetOpen) ModalBottomSheet(
        onDismissRequest = { sheetOpen = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        FilterSheetContent(
            sections = filterSections(filter, viewModel.options, boards, typeCategories, chapterCategories),
            resultText = when {
                !ready -> "উৎস ও বিষয় নির্বাচন করুন"
                viewModel.state.loading -> "খোঁজা হচ্ছে…"
                else -> "${viewModel.state.total.toBengali()}টি ফলাফল দেখুন"
            },
            canShow = ready,
            onChange = viewModel::update,
            onClearAll = viewModel::clearFilters,
            onDismiss = { sheetOpen = false },
        )
    }
}
